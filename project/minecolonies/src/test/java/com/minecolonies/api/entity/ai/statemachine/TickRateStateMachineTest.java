package com.minecolonies.api.entity.ai.statemachine;

import com.minecolonies.api.entity.ai.statemachine.states.AIBlockingEventType;
import com.minecolonies.api.entity.ai.statemachine.states.IState;
import com.minecolonies.api.entity.ai.statemachine.tickratestatemachine.TickRateStateMachine;
import com.minecolonies.api.entity.ai.statemachine.tickratestatemachine.TickingTransition;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class TickRateStateMachineTest
{
    private enum State implements IState { WORK, SLEEP }

    private static TickRateStateMachine<State> machine(final int id)
    {
        final TickRateStateMachine<State> machine = new TickRateStateMachine<>(State.WORK, e -> fail(e));
        machine.setInitialTickOffsetSeed((17L << 32) | id);
        return machine;
    }

    @Test
    void allPhasesAreUsedAndThroughputIsStable()
    {
        for (final int rate : new int[] {2, 5, 10, 20, 50})
        {
            final int[] counts = new int[rate];
            for (int citizen = 1; citizen <= 1024; ++citizen)
            {
                final var machine = machine(citizen);
                final AtomicInteger work = new AtomicInteger();
                machine.addTransition(new TickingTransition<>(State.WORK, () -> true, () -> {
                    work.incrementAndGet();
                    return State.WORK;
                }, rate));
                for (int tick = 0; tick < rate * 3; ++tick)
                {
                    final int before = work.get();
                    machine.tick();
                    if (tick < rate && before != work.get()) ++counts[tick];
                }
                assertEquals(3, work.get(), "An initial offset changed steady work over three complete cycles");
            }
            for (final int jobs : counts) assertTrue(jobs > 0, "An initial phase was unreachable at rate " + rate);
        }
    }

    @Test
    void aPredicateMayRemoveItselfAndItsNeighbour()
    {
        final var machine = machine(1);
        final List<TickingTransition<State>> handlers = new ArrayList<>();
        final AtomicInteger count = new AtomicInteger();
        handlers.add(new TickingTransition<>(State.WORK, () -> {
            handlers.forEach(machine::removeTransition);
            return false;
        }, () -> null, 1));
        handlers.add(new TickingTransition<>(State.WORK, () -> fail("Removed handler ran"), () -> null, 1));
        handlers.forEach(machine::addTransition);
        machine.addTransition(new TickingTransition<>(State.WORK, () -> true, () -> {
            count.incrementAndGet();
            return State.WORK;
        }, 1));
        machine.tick();
        machine.tick();
        assertEquals(1, count.get());
        handlers.forEach(machine::removeTransition);
        machine.removeTransition(new TickingTransition<>(State.SLEEP, () -> false, () -> null, 1));
    }

    @Test
    void currentDelayAppliesToTheActiveCallbackOnly()
    {
        final var machine = machine(2);
        final AtomicInteger count = new AtomicInteger();
        final var inner = new TickingTransition<>(State.WORK, () -> false, () -> null, 1);
        machine.setCurrentDelay(99);
        machine.addTransition(new TickingTransition<>(State.WORK, () -> true, () -> {
            machine.checkTransition(inner);
            machine.setCurrentDelay(3);
            count.incrementAndGet();
            return State.WORK;
        }, 1));
        machine.tick();
        machine.setCurrentDelay(100);
        machine.tick();
        machine.tick();
        assertEquals(1, count.get());
        machine.tick();
        assertEquals(2, count.get());
    }

    @Test
    void oneTimeInterruptsPrecedeActionsAndDoNotRepeat()
    {
        final var machine = machine(3);
        final List<String> seen = new ArrayList<>();
        machine.setActionSpeedMultiplier(0.25);
        machine.addTransition(new AIEventTarget<>(AIBlockingEventType.AI_BLOCKING, () -> {
            seen.add("check");
            return false;
        }, State.WORK, 1));
        machine.addTransition(new AIOneTimeEventTarget<State>(() -> {
            seen.add("once");
            return State.SLEEP;
        }));
        machine.addTransition(new TickingTransition<>(State.SLEEP, () -> true, () -> {
            seen.add("sleep");
            return State.SLEEP;
        }, 1));
        machine.tick();
        machine.tick();
        machine.tick();
        assertEquals(List.of("check", "once", "check", "sleep", "check"), seen);
        assertEquals(State.SLEEP, machine.getState());
    }
}
