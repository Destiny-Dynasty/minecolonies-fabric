package com.minecolonies.api.entity.ai.statemachine.tickratestatemachine;

import com.minecolonies.api.entity.ai.statemachine.basestatemachine.BasicStateMachine;
import com.minecolonies.api.entity.ai.statemachine.states.AIBlockingEventType;
import com.minecolonies.api.entity.ai.statemachine.states.IState;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static com.minecolonies.api.entity.ai.statemachine.tickratestatemachine.TickRateConstants.MAX_TICKRATE;
import static com.minecolonies.api.entity.ai.statemachine.tickratestatemachine.TickRateConstants.MAX_TICKRATE_VARIANT;

/**
 * Statemachine with an added tickrate limiting of transitions, allowing transitions to be checked at a lower rate. Default tickrate is 20 tps (Minecraft default).
 */
public class TickRateStateMachine<S extends IState> extends BasicStateMachine<ITickingTransition<S>, S> implements ITickRateStateMachine<S>
{
    /**
     * TPS factor of the server
     */
    public static double slownessFactor = 1.0D;

    /** Per-owner cadence of normal state actions; blocking/event checks keep their own schedule. */
    private double actionSpeedMultiplier = 1.0D;

    public void setActionSpeedMultiplier(final double multiplier)
    {
        actionSpeedMultiplier = Double.isFinite(multiplier) ? Math.max(0.25D, Math.min(8.0D, multiplier)) : 1.0D;
    }

    /**
     * Counter keeping track of ticks
     */
    private int tickCounter = 0;

    /**
     * The rate the statemachine currently ticks at. Sets the amount of ticks - 1 which are skipped.
     */
    private int tickRate = 1;

    /**
     * The counter for the statemachine's tickrate.
     */
    private int tickRateCounter = 0;

    /**
     * Stable owner seed used to spread transition checks across citizens.
     */
    private long tickOffsetSeed;

    /**
     * Registration order used to give transitions different deterministic phases.
     */
    private long transitionOffsetSequence;

    /**
     * Whether this machine received a stable owner seed before transition registration.
     */
    private boolean hasTickOffsetSeed;

    /**
     * Currently used transition
     */
    private ITickingTransition<S> executedTransition = null;

    /**
     * Reference to our used global transition lists
     */
    private final List<ITickingTransition<S>> aiBlockingTransitions;
    private final List<ITickingTransition<S>> stateBlockingTransitions;
    private final List<ITickingTransition<S>> eventTransitions;

    /**
     * Construct a new StateMachine
     *
     * @param exceptionHandler the exception handler.
     * @param initialState     the initial state.
     */
    public TickRateStateMachine(@NotNull final S initialState, @NotNull final Consumer<RuntimeException> exceptionHandler)
    {
        super(initialState, exceptionHandler);

        // Initial Lists
        aiBlockingTransitions = new ArrayList<>();
        this.eventTransitionMap.put(AIBlockingEventType.AI_BLOCKING, aiBlockingTransitions);
        stateBlockingTransitions = new ArrayList<>();
        this.eventTransitionMap.put(AIBlockingEventType.STATE_BLOCKING, stateBlockingTransitions);
        eventTransitions = new ArrayList<>();
        this.eventTransitionMap.put(AIBlockingEventType.EVENT, eventTransitions);
    }

    /**
     * Seed the initial transition phases from a stable owner identity. Call this
     * before registering transitions so the same citizen keeps the same schedule
     * after chunk reloads and server restarts.
     *
     * @param seed stable owner seed
     */
    public void setInitialTickOffsetSeed(final long seed)
    {
        tickOffsetSeed = seed;
        transitionOffsetSequence = 0L;
        hasTickOffsetSeed = true;
        tickRateCounter = deterministicOffset(tickOffsetSeed, -1L, tickRate);
    }

    @Override
    public void addTransition(final ITickingTransition<S> transition)
    {
        super.addTransition(transition);
        if (hasTickOffsetSeed)
        {
            transition.setTicksToUpdate(deterministicOffset(
              tickOffsetSeed,
              transitionOffsetSequence,
              Math.min(transition.getTickRate(), MAX_TICKRATE_VARIANT)));
        }
        transitionOffsetSequence++;
    }

    /**
     * Tick the statemachine.
     */
    @Override
    public void tick()
    {
        if (tickRateCounter > 1)
        {
            tickRateCounter--;
            return;
        }
        tickRateCounter = tickRate;

        if (runTransitions(aiBlockingTransitions, 1.0D) || runTransitions(eventTransitions, 1.0D)
              || runTransitions(stateBlockingTransitions, 1.0D)) return;
        runTransitions(currentStateTransitions, actionSpeedMultiplier);
    }

    private boolean runTransitions(final List<ITickingTransition<S>> transitions, final double speed)
    {
        final int before = interruption;
        for (int i = 0, count = transitions.size(); i < count; ++i)
        {
            if (checkTransition(transitions.get(i), speed) || before != interruption) return true;
        }
        return false;
    }

    /**
     * Check the condition for a transition
     *
     * @param transition the target to check
     * @return true if this target worked and we should stop executing this tick
     */
    @Override
    public boolean checkTransition(@NotNull final ITickingTransition<S> transition)
    {
        return checkTransition(transition, 1.0D);
    }

    private boolean checkTransition(@NotNull final ITickingTransition<S> transition, final double actionSpeed)
    {
        // Check if the target should be run this Tick
        if (transition.countdownTicksToUpdate() > 0)
        {
            return false;
        }

        final int rate = transition.getTickRate();
        final double speed = slownessFactor * actionSpeed;
        transition.setTicksToUpdate(speed == 1.0D ? Math.max(1, rate) : Math.max(1, (int) Math.ceil(rate / speed)));
        final ITickingTransition<S> outer = executedTransition;
        executedTransition = transition;
        try
        {
            return super.checkTransition(transition);
        }
        finally
        {
            executedTransition = outer;
        }
    }

    @Override
    public int getTickRate()
    {
        return tickRate;
    }

    @Override
    public void setTickRate(final int tickRate)
    {
        this.tickRate = Math.max(1, Math.min(tickRate, MAX_TICKRATE));
        tickRateCounter = deterministicOffset(tickOffsetSeed, -1L, this.tickRate);
    }

    /**
     * Pick a reproducible phase within a transition interval.
     *
     * @param seed stable machine seed
     * @param sequence transition registration order
     * @param rate transition interval
     * @return initial countdown offset
     */
    private static int deterministicOffset(final long seed, final long sequence, final int rate)
    {
        final int safeRate = Math.max(1, rate);
        long value = seed + 0x9E3779B97F4A7C15L * (sequence + 1L);
        value = (value ^ (value >>> 30)) * 0xBF58476D1CE4E5B9L;
        value = (value ^ (value >>> 27)) * 0x94D049BB133111EBL;
        value ^= value >>> 31;
        // Countdown decrements before checking. Values 0 and 1 both run on tick one.
        return 1 + (int) Long.remainderUnsigned(value, safeRate);
    }

    @Override
    public void setCurrentDelay(final int ticksToNext)
    {
        if (executedTransition != null) executedTransition.setTicksToUpdate(Math.max(1, ticksToNext));
    }
}
