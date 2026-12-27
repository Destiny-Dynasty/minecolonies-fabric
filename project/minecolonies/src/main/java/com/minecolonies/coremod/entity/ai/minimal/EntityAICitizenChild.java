package com.minecolonies.coremod.entity.ai.minimal;

import com.minecolonies.coremod.colony.CitizenData;
import com.minecolonies.api.entity.ai.statemachine.tickratestatemachine.ITickingTransition;
import com.minecolonies.api.entity.ai.IStateAI;
import com.minecolonies.api.entity.ai.statemachine.AIEventTarget;
import com.minecolonies.api.entity.ai.statemachine.AITarget;
import com.minecolonies.api.entity.ai.statemachine.states.AIBlockingEventType;
import com.minecolonies.api.entity.ai.statemachine.states.CitizenAIState;
import com.minecolonies.api.entity.ai.statemachine.states.IAIState;
import com.minecolonies.api.entity.ai.statemachine.states.IState;
import com.minecolonies.api.entity.citizen.AbstractCivilianEntity;
import com.minecolonies.api.entity.pathfinding.PathResult;
import com.minecolonies.api.util.MessageUtils;
import com.minecolonies.coremod.colony.colonyEvents.citizenEvents.CitizenGrownUpEvent;
import com.minecolonies.coremod.entity.citizen.EntityCitizen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.NotNull;

import java.lang.ref.WeakReference;
import java.util.List;

import static com.minecolonies.api.research.util.ResearchConstants.GROWTH;
import static com.minecolonies.api.util.constant.TranslationConstants.MESSAGE_INFO_COLONY_CHILD_GREW_UP;

/**
 * AI which controls child behaviour and growing.
 */
public class EntityAICitizenChild implements IStateAI
{

    /**
     * States used for this AI
     */
    public enum State implements IAIState
    {
        BORED,
        PLAYING,
        VISITING,
        FOLLOWING;

        @Override
        public boolean isOkayToEat()
        {
            return true;
        }
    }

    protected final EntityCitizen child;
    private final List<ITickingTransition<IState>> transitions;

    /**
     * Timer for actions/between actions
     */
    private int actionTimer = 0;

    /**
     * Distance at which the child starts following around.
     */
    private final static int START_FOLLOW_DISTANCE = 10;

    /**
     * Timer for how long the AI is active
     */
    private int aiActiveTime = 0;

    /**
     * Minimum ticks the AI is active before it is allowed to grow
     */
    private static final int MIN_ACTIVE_TIME = 4000;

    /**
     * Bonus ticks a child can get from a colony
     */
    private static final int BONUS_TIME_COLONY = 2000;

    /**
     * The entity we're following around
     */
    private WeakReference<Entity> followTarget = new WeakReference<>(null);

    /**
     * The position we started following on
     */
    private BlockPos followStart;

    /**
     * The blockpos the child is visiting
     */
    private BlockPos visitHutPos;

    /**
     * The path for visiting the hut
     */
    private PathResult<?> visitingPath;

    /**
     * Instantiates this task.
     *
     * @param citizen the citizen.
     */
    public EntityAICitizenChild(@NotNull final EntityCitizen citizen)
    {
        this.child = citizen;
        if (child.getCitizenData() instanceof CitizenData data) aiActiveTime = data.getChildGrowthTicks();
        transitions = List.of(
          new AITarget<IState>(CitizenAIState.IDLE, this::isReadyForActivity, () -> State.VISITING, 200),
          new AIEventTarget<IState>(AIBlockingEventType.EVENT, this::tryGrowUp, () -> citizen.getCitizenAI().getState(), 500),
          new AITarget<IState>(CitizenAIState.IDLE, this::searchEntityToFollow, () -> State.FOLLOWING, 200),
          new AITarget<IState>(State.FOLLOWING, this::followingEntity, 20),
          new AITarget<IState>(State.VISITING, this::visitHuts, 120));
        transitions.forEach(citizen.getCitizenAI()::addTransition);
    }

    public void detach()
    {
        final var machine = child.getCitizenAI();
        transitions.forEach(machine::removeTransition);
        if (machine.getState() instanceof State)
        {
            child.getNavigation().stop();
            machine.reset();
        }
        if (visitingPath != null && visitingPath.isInProgress()) visitingPath.cancel();
        visitingPath = null;
        followTarget.clear();
    }

    /**
     * Whether the child moves to a new activity
     *
     * @return whether the child moves to a new activity
     */
    private boolean isReadyForActivity()
    {
        if (actionTimer > 0)
        {
            actionTimer -= 100;
        }

        if (canUse() && actionTimer <= 0 && child.getRandom().nextInt(10) == 0)
        {
            setDelayForNextAction();
            return true;
        }
        return false;
    }

    /**
     * Sets the delay till the next activity can start
     */
    private void setDelayForNextAction()
    {
        // Delay next activity by 3-5min
        actionTimer = child.getRandom().nextInt(2 * 60 * 20) + 3 * 60 * 20;
    }

    /**
     * Follow activity preconditions Search for someone to follow around
     *
     * @return whether a entity to follow was found
     */
    private boolean searchEntityToFollow()
    {
        if (!isReadyForActivity()) return false;
        Entity closest = null;
        double distance = START_FOLLOW_DISTANCE * START_FOLLOW_DISTANCE;
        for (final Entity target : child.level().getEntities(child,
          child.getBoundingBox().inflate(START_FOLLOW_DISTANCE, 1, START_FOLLOW_DISTANCE),
          e -> e.isAlive() && !e.isSpectator() && (e instanceof AbstractCivilianEntity || e instanceof Player)))
        {
            final double squared = child.distanceToSqr(target);
            if (squared < distance)
            {
                distance = squared;
                closest = target;
            }
        }
        if (closest == null) return false;
        followTarget = new WeakReference<>(closest);
        actionTimer = child.getRandom().nextInt(30 * 20) + 30 * 20;
        followStart = child.blockPosition();
        return true;
    }

    /**
     * Follow an entity around
     *
     * @return the next ai state to go into
     */
    private IState followingEntity()
    {
        actionTimer -= 20;
        final Entity target = followTarget.get();
        if (actionTimer <= 0 || target == null || !target.isAlive() || target.isSpectator() || target.level() != child.level())
        {
            followTarget.clear();
            if (followStart != null) child.getNavigation().moveToXYZ(followStart.getX(), followStart.getY(), followStart.getZ(), 1.0d);
            setDelayForNextAction();
            return CitizenAIState.IDLE;
        }
        if (child.distanceToSqr(target) > 4.0) child.getNavigation().moveToLivingEntity(target, 1.0d);
        return State.FOLLOWING;
    }

    /**
     * Child visits random buildings
     *
     * @return the next ai state to go into
     */
    private IState visitHuts()
    {
        final var colony = child.getCitizenColonyHandler().getColony();
        if (colony == null) return finishVisit();
        final var buildings = colony.getBuildingManager().getBuildings();
        if (buildings.isEmpty()) return finishVisit();
        if (visitHutPos == null)
        {
            int skip = child.getRandom().nextInt(buildings.size());
            final var positions = buildings.keySet().iterator();
            while (skip-- > 0) positions.next();
            visitHutPos = positions.next();
            if (actionTimer <= 0) actionTimer = 3 * 60 * 20;
        }
        actionTimer -= 120;
        if (actionTimer <= 0 || !buildings.containsKey(visitHutPos) || child.blockPosition().closerThan(visitHutPos, 3)) return finishVisit();
        if (visitingPath == null)
        {
            visitingPath = child.getNavigation().moveToXYZ(visitHutPos.getX(), visitHutPos.getY(), visitHutPos.getZ(), 1.0d);
        }
        // A completed or unreachable hut should not queue the identical route for several minutes.
        return visitingPath != null && visitingPath.isInProgress() ? State.VISITING : finishVisit();
    }

    private IState finishVisit()
    {
        if (visitingPath != null && visitingPath.isInProgress()) child.getNavigation().stop();
        visitingPath = null;
        visitHutPos = null;
        setDelayForNextAction();
        return CitizenAIState.IDLE;
    }

    /**
     * Tries to grow up the child.
     *
     * @return true if it grew
     */
    private boolean tryGrowUp()
    {
        if (!canUse()) return false;
        final var colony = child.getCitizenColonyHandler().getColony();
        if (colony == null) return false;
        if (colony.useAdditionalChildTime(BONUS_TIME_COLONY))
        {
            aiActiveTime = (int) Math.min(Integer.MAX_VALUE, (long) aiActiveTime + BONUS_TIME_COLONY);
            if (child.getCitizenData() instanceof CitizenData data) data.setChildGrowthTicks(aiActiveTime);
        }
        if (aiActiveTime < MIN_ACTIVE_TIME) return false;

        final double growthModifier = 1 + colony.getResearchManager().getResearchEffects().getEffectStrength(GROWTH);
        if (child.getRandom().nextInt((int) (70 / growthModifier) + 1) != 0 && aiActiveTime <= 70000 / growthModifier) return false;

        colony.getEventDescriptionManager().addEventDescription(new CitizenGrownUpEvent(child.blockPosition(), child.getCitizenData().getName()));
        MessageUtils.format(MESSAGE_INFO_COLONY_CHILD_GREW_UP, child.getName().getString()).sendTo(colony).forAllPlayers();
        child.getCitizenData().setIsChild(false);
        child.setIsChild(false);
        child.setTextureDirty();
        return true;
    }

    /**
     * Growth and play only apply to registered children.
     */
    public boolean canUse()
    {
        return child.isBaby() && child.getCitizenData() != null;
    }
}
