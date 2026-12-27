package com.minecolonies.coremod.entity.mobs.aitasks;

import com.minecolonies.api.colony.colonyEvents.EventStatus;
import com.minecolonies.api.colony.colonyEvents.IColonyEvent;
import com.minecolonies.api.colony.colonyEvents.IColonyRaidEvent;
import com.minecolonies.api.entity.ai.IStateAI;
import com.minecolonies.api.entity.ai.statemachine.states.IState;
import com.minecolonies.api.entity.ai.statemachine.tickratestatemachine.ITickRateStateMachine;
import com.minecolonies.api.entity.ai.statemachine.tickratestatemachine.TickingTransition;
import com.minecolonies.api.entity.combat.CombatAIStates;
import com.minecolonies.api.entity.mobs.AbstractEntityRaiderMob;
import com.minecolonies.api.entity.pathfinding.AbstractAdvancedPathNavigate;
import com.minecolonies.api.entity.pathfinding.PathResult;
import com.minecolonies.api.util.BlockPosUtil;
import com.minecolonies.coremod.colony.buildings.AbstractBuilding;
import com.minecolonies.coremod.colony.colonyEvents.raidEvents.HordeRaidEvent;
import com.minecolonies.coremod.colony.colonyEvents.raidEvents.pirateEvent.ShipBasedRaiderUtils;
import net.minecraft.core.BlockPos;

import java.util.List;

import static com.minecolonies.api.util.constant.Constants.TICKS_SECOND;

/**
 * AI for handling the raiders walking directions
 */
public class RaiderWalkAI implements IStateAI
{
    /**
     * The entity using this AI
     */
    private final AbstractEntityRaiderMob raider;

    /**
     * Target block we're walking to
     */
    private BlockPos targetBlock = null;

    /**
     * Campfire walk timer
     */
    private long nextCampWalk;
    private long walkTimer;
    private boolean waitingForWaypoints;

    /**
     * Random path result.
     */
    private PathResult randomPathResult;

    /**
     * If we are currently trying to move to a random block.
     */
    private boolean walkInBuildingState = false;

    public RaiderWalkAI(final AbstractEntityRaiderMob raider, final ITickRateStateMachine<IState> stateMachine)
    {
        this.raider = raider;
        stateMachine.addTransition(new TickingTransition<>(CombatAIStates.NO_TARGET, this::walk, () -> null, TICKS_SECOND));
    }

    /**
     * Walk raider towards the colony or campfires
     *
     * @return
     */
    private boolean walk()
    {
        if (raider.getColony() != null)
        {
            final IColonyEvent event = raider.getColony().getEventManager().getEventByID(raider.getEventID());
            if (event == null)
            {
                return false;
            }

            if (event.getStatus() == EventStatus.PREPARING && event instanceof HordeRaidEvent horde)
            {
                walkToCampFire(horde);
                return false;
            }
            raider.setTempEnvDamageImmunity(false);

            if (targetBlock == null || raider.level().getGameTime() > walkTimer)
            {
                targetBlock = raider.getColony().getRaiderManager().getRandomBuilding();
                walkTimer = raider.level().getGameTime() + TICKS_SECOND * 240;

                if (event instanceof IColonyRaidEvent raidEvent && targetBlock != null)
                {
                    moveTowardsTarget(raidEvent.getWayPoints(), targetBlock);
                }
                walkInBuildingState = false;
                randomPathResult = null;
            }
            else if (walkInBuildingState)
            {
                final BlockPos moveToPos = findRandomPositionToWalkTo();
                if (moveToPos != null)
                {
                    if (moveToPos == BlockPos.ZERO)
                    {
                        walkInBuildingState = false;
                        targetBlock = null;
                        return false;
                    }
                    // moveToRandomPos already submitted this walk. Replacing it with
                    // an XYZ request cancels the very route that selected the endpoint.
                    if (raider.getNavigation().isDone() && raider.blockPosition().distSqr(moveToPos) >= 4)
                    {
                        randomPathResult = null;
                        return false;
                    }
                    if (raider.blockPosition().distSqr(moveToPos) < 4)
                    {
                        if (raider.getRandom().nextDouble() < 0.25)
                        {
                            walkInBuildingState = false;
                            targetBlock = null;
                        }
                        else
                        {
                            randomPathResult = null;
                            walkTimer = raider.level().getGameTime() + TICKS_SECOND * 60;
                            findRandomPositionToWalkTo();
                        }
                    }
                }
            }
            else if (raider.blockPosition().distSqr(targetBlock) < 25)
            {
                findRandomPositionToWalkTo();
                walkTimer = raider.level().getGameTime() + TICKS_SECOND * 30;
                walkInBuildingState = true;
            }
            else if (event instanceof IColonyRaidEvent raidEvent && (raider.getNavigation().isDone()
                    || raider.getNavigation().getDesiredPos() == null || waitingForWaypoints && !raidEvent.getWayPoints().isEmpty()))
            {
                moveTowardsTarget(raidEvent.getWayPoints(), targetBlock);
            }
        }

        return false;
    }

    /**
     * Sends the raider towards the target, falling back to direct navigation
     * while the asynchronous raid path has no usable waypoints yet.
     *
     * @param wayPoints the optional raid path waypoints
     * @param target the building or colony position to reach
     */
    private void moveTowardsTarget(final List<BlockPos> wayPoints, final BlockPos target)
    {
        waitingForWaypoints = wayPoints.isEmpty();
        final BlockPos moveToPos = waitingForWaypoints
          ? target
          : ShipBasedRaiderUtils.chooseWaypointFor(wayPoints, raider.blockPosition(), target);
        final boolean distantFromFirstWaypoint = !wayPoints.isEmpty()
          && !moveToPos.equals(target)
          && moveToPos.distManhattan(wayPoints.get(0)) > 50;
        raider.getNavigation().moveToXYZ(moveToPos.getX(), moveToPos.getY(), moveToPos.getZ(), distantFromFirstWaypoint ? 1.8 : 1.1);
    }

    protected BlockPos findRandomPositionToWalkTo()
    {
        if (randomPathResult == null || randomPathResult.failedToReachDestination())
        {
            if (raider.getColony().getBuildingManager().getBuilding(targetBlock) instanceof AbstractBuilding building
                  && building.getBuildingLevel() > 0
                  && !building.getCorners().getA().equals(building.getCorners().getB()))
            {
                randomPathResult = raider.getNavigation().moveToRandomPos(10, 0.9, building.getCorners(), AbstractAdvancedPathNavigate.RestrictionType.XYZ, true);
            }
            else
            {
                return BlockPos.ZERO;
            }
        }

        if (randomPathResult == null) return null;
        if (randomPathResult.isPathReachingDestination() && randomPathResult.getPath().getEndNode() != null)
        {
            return randomPathResult.getPath().getEndNode().asBlockPos();
        }

        if (randomPathResult.isCancelled())
        {
            randomPathResult = null;
            return null;
        }

        return null;
    }

    /**
     * Chooses and walks to a random campfire
     */
    private void walkToCampFire(final HordeRaidEvent event)
    {
        final long now = raider.level().getGameTime();
        if (now < nextCampWalk) return;
        final BlockPos campFire = event.getRandomCampfire();
        if (campFire == null) return;
        // Neither the camp destination nor its idle deadline belongs to the attack phase.
        nextCampWalk = now + raider.getRandom().nextInt(1000);
        final BlockPos campTarget = BlockPosUtil.getRandomPosition(raider.level(), campFire, BlockPos.ZERO, 3, 6);
        if (campTarget != null && campTarget != BlockPos.ZERO)
        {
            raider.getNavigation().moveToXYZ(campTarget.getX(), campTarget.getY(), campTarget.getZ(), 1.0);
        }
    }
}

