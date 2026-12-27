package com.minecolonies.api.entity.pathfinding;

import net.minecraft.world.phys.AABB;
import com.minecolonies.api.util.WorldUtil;
import com.ldtteam.structurize.util.BlockUtils;
import com.minecolonies.api.entity.ai.citizen.builder.IBuilderUndestroyable;
import com.minecolonies.api.items.ModTags;
import com.minecolonies.api.util.BlockPosUtil;
import com.minecolonies.api.util.DamageSourceKeys;
import com.minecolonies.api.util.Log;
import com.minecolonies.api.util.MinecoloniesAIMetrics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * Stuck handler for pathing
 */
public class PathingStuckHandler implements IStuckHandler
{
    /**
     * The distance at which we consider a target to arrive
     */
    private static final double MIN_TARGET_DIST = 3;

    /**
     * All directions.
     */
    public static final List<Direction> HORIZONTAL_DIRS = Arrays.asList(Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST);

    /**
     * Constants related to tp.
     */
    private static final int MIN_TP_DELAY    = 120 * 20;
    private static final int MIN_DIST_FOR_TP = 10;

    /** Sample real movement periodically so blocked motion is caught even when the path cursor changes. */
    private static final int STUCK_POSITION_SAMPLE_INTERVAL = 20;
    private static final int STATIONARY_TICKS_BEFORE_REPATH = 100;
    private static final double MIN_MOVEMENT_PER_SAMPLE_SQR = 0.04D;

    /**
     * Initial recovery level gives the current path several chances to advance before stronger actions.
     */
    private static final int STARTING_STUCK_LEVEL = -5;

    /**
     * Amount of path steps allowed to teleport on stuck, 0 = disabled
     */
    private int teleportRange = 0;

    /**
     * Max timeout per block to go, default = 10sec per block
     */
    private int timePerBlockDistance = 200;

    /**
     * The current stucklevel, determines actions taken
     */
    private int stuckLevel = STARTING_STUCK_LEVEL;

    /**
     * Global timeout counter, used to determine when we're completly stuck
     */
    private int globalTimeout = 0;

    /**
     * The previously desired go to position of the entity
     */
    private BlockPos prevDestination;

    /**
     * Whether breaking blocks is enabled
     */
    private boolean canBreakBlocks = false;

    /**
     * Whether placing ladders is enabled
     */
    private boolean canPlaceLadders = false;

    /**
     * Whether leaf bridges are enabled
     */
    private boolean canBuildLeafBridges = false;

    /**
     * Whether teleport to goal at full stuck is enabled
     */
    private boolean canTeleportGoal = false;

    /**
     * Whether take damage on stuck is enabled
     */
    private boolean takeDamageOnCompleteStuck = false;
    private float   damagePct                 = 0.2f;

    /**
     * BLock break range on complete stuck
     */
    private int completeStuckBlockBreakRange = 0;

    /**
     * Chance to bypass moving away.
     */
    private double chanceToByPassMovingAway = 0;

    /**
     * Temporary comparison variables to compare with last update
     */
    private boolean hadPath         = false;
    private int     lastPathIndex   = -1;
    private int     progressedNodes = 0;
    private Vec3    lastPositionSample;
    private int     ticksSincePositionSample;
    private int     stationaryTicks;
    private boolean debugLogging;

    /**
     * Delay before taking unstuck actions in ticks, default 60 seconds
     */
    private int delayBeforeActions       = 5 * 20;
    private int delayToNextUnstuckAction = delayBeforeActions;

    /**
     * The start position of moving away unstuck
     */
    private BlockPos moveAwayStartPos = BlockPos.ZERO;

    private final Random rand = new Random();

    private PathingStuckHandler()
    {
    }

    /**
     * Creates a new stuck handler
     *
     * @return new stuck handler
     */
    public static PathingStuckHandler createStuckHandler()
    {
        return new PathingStuckHandler();
    }

    /**
     * Checks the entity for stuck
     *
     * @param navigator navigator to check
     */
    @Override
    public void checkStuck(final AbstractAdvancedPathNavigate navigator)
    {
        final BlockPos safeDestination = navigator.getDesiredPos();
        final BlockPos navigationDestination = navigator.getDestination();
        final boolean hasSafeDestination = safeDestination != null
                                             && safeDestination.equals(navigationDestination);
        final BlockPos currentDestination = hasSafeDestination ? safeDestination : navigationDestination;
        if (currentDestination == null)
        {
            // A new path must provide its own movement samples. Keep the action
            // cooldown across a stop/repath for the same goal.
            if (lastPositionSample != null) resetMovementStuckTracking();
            return;
        }

        if (navigator.getOurEntity() instanceof IStuckHandlerEntity && !((IStuckHandlerEntity) navigator.getOurEntity()).canBeStuck())
        {
            resetGlobalStuckTimers();
            resetMovementStuckTracking();
            return;
        }

        final Mob entity = navigator.getOurEntity();
        if (hasSafeDestination && (navigator.getPath() == null || navigator.getPath().isDone())
              && entity.distanceToSqr(currentDestination.getX(), currentDestination.getY(), currentDestination.getZ()) < MIN_TARGET_DIST * MIN_TARGET_DIST)
        {
            resetGlobalStuckTimers();
            resetMovementStuckTracking();
            return;
        }

        if (!currentDestination.equals(prevDestination))
        {
            resetGlobalStuckTimers();
            resetMovementStuckTracking();
            prevDestination = currentDestination.immutable();
        }
        else if (hasSafeDestination && ++globalTimeout > MIN_TP_DELAY)
        {
            final double distance = Math.sqrt(entity.distanceToSqr(currentDestination.getX(), currentDestination.getY(), currentDestination.getZ()));
            if (globalTimeout > timePerBlockDistance * Math.max(MIN_DIST_FOR_TP, distance))
            {
                MinecoloniesAIMetrics.recordStuckEvent();
                MinecoloniesAIMetrics.recordStuckRecovery();
                completeStuckAction(navigator);
                return;
            }
        }
        if (!hasSafeDestination) globalTimeout = 0;
        delayToNextUnstuckAction--;

        // A null path while the async job is still computing is not a stuck state.
        if (navigator.getPath() == null && !navigator.isDone())
        {
            resetMovementStuckTracking();
            return;
        }

        if (navigator.getPath() == null || navigator.getPath().isDone())
        {
            resetMovementStuckTracking();
            // With no path reset the last path index point to -1
            lastPathIndex = -1;
            progressedNodes = 0;

            // Stuck when we have no path and had no path last update before
            if (!hadPath)
            {
                tryUnstuck(navigator);
            }
        }
        else
        {
            final boolean physicallyStationary = updateMovementStuckTracking(navigator);
            if (navigator.getPath().getNextNodeIndex() == lastPathIndex || physicallyStationary)
            {
                // A path cursor can advance while collision keeps the entity in place.
                // Drop the path and let the worker AI plan a fresh route after five seconds without movement.
                if (physicallyStationary && stuckLevel <= 0 && stationaryTicks == STATIONARY_TICKS_BEFORE_REPATH
                    && ticksSincePositionSample == 0)
                {
                    // Expedite the initial repath only. Remaining stationary for another
                    // tick is not a new obstruction and must not skip the recovery delays.
                    stuckLevel = 0;
                    delayToNextUnstuckAction = 0;
                }
                tryUnstuck(navigator);
            }
            else
            {
                if (lastPathIndex != -1)
                {
                    delayToNextUnstuckAction = Math.max(delayToNextUnstuckAction, 100);
                    if (stuckLevel == 0 || navigator.getPath().getTarget().distSqr(currentDestination) < 25)
                    {
                        if (navigator.getPath().getNextNodeIndex() > lastPathIndex)
                        {
                            progressedNodes++;
                        }

                        if (progressedNodes > 5 && (navigator.getPath().getEndNode() == null || !moveAwayStartPos.equals(navigator.getPath().getEndNode().asBlockPos())))
                        {
                            // Not stuck when progressing
                            resetStuckTimers();
                        }
                    }
                }
            }
        }

        lastPathIndex = navigator.getPath() != null ? navigator.getPath().getNextNodeIndex() : -1;

        hadPath = navigator.getPath() != null && !navigator.getPath().isDone();
    }

    /**
     * Resets global stuck timers
     */
    private void resetGlobalStuckTimers()
    {
        globalTimeout = 0;
        prevDestination = null;
        hadPath = false;
        resetStuckTimers();
    }

    /**
     * Final action when completly stuck before resetting stuck handler and path
     */
    private void completeStuckAction(final AbstractAdvancedPathNavigate navigator)
    {
        final BlockPos desired = navigator.getDesiredPos();
        final Level world = navigator.getOurEntity().level();
        final Mob entity = navigator.getOurEntity();

        if (canTeleportGoal)
        {
            final BlockPos tpPos = BlockPosUtil.findAround(world, desired, 10, 10, (view, pos) -> safeLanding(entity, pos));
            if (tpPos != null)
            {
                entity.teleportTo(tpPos.getX() + 0.5, tpPos.getY(), tpPos.getZ() + 0.5);
            }
        }
        if (takeDamageOnCompleteStuck)
        {
            entity.hurt(world.damageSources().source(DamageSourceKeys.STUCK_DAMAGE), entity.getMaxHealth() * damagePct);
        }

        if (completeStuckBlockBreakRange > 0)
        {
            final Direction facing = BlockPosUtil.getFacing(entity.blockPosition(), desired);

            for (int i = 1; i <= completeStuckBlockBreakRange; i++)
            {
                if (!world.isEmptyBlock(entity.blockPosition().relative(facing, i)) || !world.isEmptyBlock(entity.blockPosition().relative(facing, i).above()))
                {
                    breakBlocksAhead(world, entity.blockPosition().relative(facing, i - 1), facing);
                    break;
                }
            }
        }

        navigator.stop();
        resetGlobalStuckTimers();
    }

    /**
     * Tries unstuck options depending on the level
     */
    /** Revalidate a route against live terrain, including the actual size of the mob. */
    private static boolean safeLanding(final Mob entity, final BlockPos target)
    {
        final Level world = entity.level();
        if (!WorldUtil.isEntityBlockLoaded(world, target) || !world.getWorldBorder().isWithinBounds(target)
              || target.getY() <= world.getMinBuildHeight() || target.getY() + entity.getBbHeight() > world.getMaxBuildHeight())
        {
            return false;
        }
        final BlockPos floor = target.below();
        if (SurfaceType.getSurfaceType(world, world.getBlockState(floor), floor) != SurfaceType.WALKABLE
              || SurfaceType.getSurfaceType(world, world.getBlockState(target), target) != SurfaceType.DROPABLE) return false;
        final BlockPos head = target.above();
        if (SurfaceType.getSurfaceType(world, world.getBlockState(head), head) != SurfaceType.DROPABLE) return false;
        final AABB bounds = entity.getBoundingBox().move(target.getX() + 0.5 - entity.getX(), target.getY() - entity.getY(), target.getZ() + 0.5 - entity.getZ());
        return world.noCollision(entity, bounds);
    }

    private void tryUnstuck(final AbstractAdvancedPathNavigate navigator)
    {
        if (delayToNextUnstuckAction > 0)
        {
            return;
        }
        if (debugLogging && com.minecolonies.api.util.CitizenAIDiagnostics.shouldLog(navigator.getOurEntity()))
        {
            Log.getLogger().info("[AI-NAV] recovery entity={} uuid={} pos={} destination={} safeDestination={} stuckLevel={} actionDelay={}",
              navigator.getOurEntity().getName().getString(), navigator.getOurEntity().getUUID(), navigator.getOurEntity().blockPosition(),
              navigator.getDestination(), navigator.getDesiredPos(), stuckLevel, delayToNextUnstuckAction);
        }
        MinecoloniesAIMetrics.recordStuckEvent();
        delayToNextUnstuckAction = 100;

        if (stuckLevel < 0)
        {
            if (navigator.getPath() != null
                  && !navigator.getPath().isDone()
                  && navigator.getPath().getNextNodeIndex() < navigator.getPath().getNodeCount() - 1)
            {
                navigator.getPath().setNextNodeIndex(navigator.getPath().getNextNodeIndex() + 1);
                delayToNextUnstuckAction = 30;
                stuckLevel++;
            }
            else
            {
                stuckLevel = 0;
            }
            return;
        }

        // Clear path
        if (stuckLevel == 0)
        {
            MinecoloniesAIMetrics.recordStuckRecovery();
            stuckLevel++;
            delayToNextUnstuckAction = 100;
            resetMovementStuckTracking();
            navigator.getOurEntity().stopRiding();
            navigator.stop();
            return;
        }

        // Move away, with chance to skip this.
        if (stuckLevel == 1 && rand.nextDouble() >= chanceToByPassMovingAway)
        {
            MinecoloniesAIMetrics.recordStuckRecovery();
            stuckLevel++;
            delayToNextUnstuckAction = 300;

            if (navigator.getPath() != null && !navigator.getPath().isDone())
            {
                moveAwayStartPos = navigator.getPath().getNodePos(navigator.getPath().getNextNodeIndex());
            }
            else
            {
                moveAwayStartPos = navigator.getOurEntity().blockPosition().above();
            }

            navigator.stop();
            resetMovementStuckTracking();
            navigator.moveAwayFromXYZ(navigator.getOurEntity().blockPosition(), 10, 1.0f, false);
            return;
        }

        // Skip ahead
        if (stuckLevel == 2 && teleportRange > 0 && hadPath && navigator.getPath() != null && !navigator.getPath().isDone())
        {
            final var path = navigator.getPath();
            final Mob entity = navigator.getOurEntity();
            final int next = path.getNextNodeIndex();
            for (int index = Math.min(next + teleportRange, path.getNodeCount() - 1); index >= next; --index)
            {
                final BlockPos target = path.getNodePos(index);
                if (!safeLanding(entity, target)) continue;
                entity.teleportTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5);
                path.setNextNodeIndex(index);
                MinecoloniesAIMetrics.recordStuckRecovery();
                delayToNextUnstuckAction = 300;
                break;
            }
        }

        // Place ladders & leaves
        if (stuckLevel >= 3 && stuckLevel <= 5)
        {
            delayToNextUnstuckAction = 200;
            if (canPlaceLadders && rand.nextBoolean())
            {
                MinecoloniesAIMetrics.recordStuckRecovery();
                placeLadders(navigator);
            }
            else if (canBuildLeafBridges && rand.nextBoolean())
            {
                MinecoloniesAIMetrics.recordStuckRecovery();
                delayToNextUnstuckAction = 100;
                placeLeaves(navigator);
            }
            else if (canPlaceLadders || canBuildLeafBridges)
            {
                return;
            }
        }

        // break blocks
        if (stuckLevel >= 6 && stuckLevel <= 8 && canBreakBlocks)
        {
            MinecoloniesAIMetrics.recordStuckRecovery();
            delayToNextUnstuckAction = 200;
            breakBlocks(navigator);
        }

        chanceStuckLevel();

        if (stuckLevel == 9)
        {
            MinecoloniesAIMetrics.recordStuckRecovery();
            if (navigator.getDesiredPos() != null && navigator.getDesiredPos().equals(navigator.getDestination()))
            {
                completeStuckAction(navigator);
            }
            else
            {
                navigator.stop();
            }
            resetStuckTimers();
        }
    }

    /**
     * Random chance to decrease to a previous level of stuck
     */
    private void chanceStuckLevel()
    {
        stuckLevel++;
        // 20 % to decrease to the previous level again
        if (stuckLevel > 1 && rand.nextInt(6) == 0)
        {
            stuckLevel -= 2;
        }
    }

    /**
     * Resets timers
     */
    private void resetStuckTimers()
    {
        delayToNextUnstuckAction = delayBeforeActions;
        lastPathIndex = -1;
        progressedNodes = 0;
        stuckLevel = STARTING_STUCK_LEVEL;
        moveAwayStartPos = BlockPos.ZERO;
    }

    /**
     * Records actual entity displacement independently of path-node progress.
     *
     * @param navigator the active navigator.
     * @return whether the entity has remained stationary long enough to force a replan.
     */
    private boolean updateMovementStuckTracking(final AbstractAdvancedPathNavigate navigator)
    {
        final Vec3 currentPosition = navigator.getOurEntity().position();
        if (lastPositionSample == null)
        {
            lastPositionSample = currentPosition;
            ticksSincePositionSample = 0;
            stationaryTicks = 0;
            return false;
        }

        if (++ticksSincePositionSample < STUCK_POSITION_SAMPLE_INTERVAL)
        {
            return stationaryTicks >= STATIONARY_TICKS_BEFORE_REPATH;
        }

        ticksSincePositionSample = 0;
        final double movementSqr = currentPosition.distanceToSqr(lastPositionSample);
        if (movementSqr < MIN_MOVEMENT_PER_SAMPLE_SQR)
        {
            stationaryTicks += STUCK_POSITION_SAMPLE_INTERVAL;
            if (debugLogging && com.minecolonies.api.util.CitizenAIDiagnostics.shouldLog(navigator.getOurEntity()))
            {
                final var entity = navigator.getOurEntity();
                final var path = navigator.getPath();
                final int nextNodeIndex = path == null ? -1 : path.getNextNodeIndex();
                final String nextNode = path == null || nextNodeIndex < 0 || nextNodeIndex >= path.getNodeCount()
                                          ? "none" : path.getNode(nextNodeIndex).asBlockPos().toString();
                Log.getLogger().info("[AI-NAV] stationary entity={} uuid={} pos={} destination={} desired={} pathNode={}/{} nextNode={} movementSqr={} stationaryTicks={} stuckLevel={}",
                  entity.getName().getString(), entity.getUUID(), currentPosition, navigator.getDestination(), navigator.getDesiredPos(),
                  nextNodeIndex, path == null ? 0 : path.getNodeCount(), nextNode, movementSqr, stationaryTicks, stuckLevel);
            }
        }
        else
        {
            stationaryTicks = 0;
        }
        lastPositionSample = currentPosition;
        return stationaryTicks >= STATIONARY_TICKS_BEFORE_REPATH;
    }

    /** Resets the movement sample when the active route changes or ends. */
    private void resetMovementStuckTracking()
    {
        lastPositionSample = null;
        ticksSincePositionSample = 0;
        stationaryTicks = 0;
    }

    /**
     * Attempt to break blocks that are blocking the entity to reach its destination.
     *
     * @param world  the world it is in.
     * @param start  the position the entity is at.
     * @param facing the direction the goal is in.
     */
    private boolean breakBlocksAhead(final Level world, final BlockPos start, final Direction facing)
    {
        // In entity
        if (!world.isEmptyBlock(start))
        {
            return setAirIfPossible(world, start);
        }

        // Above entity
        if (!world.isEmptyBlock(start.above(3)))
        {
            return setAirIfPossible(world, start.above(3));
        }

        // Goal direction up
        if (!world.isEmptyBlock(start.above().relative(facing)))
        {
            return setAirIfPossible(world, start.above().relative(facing));
        }

        // In goal direction
        if (!world.isEmptyBlock(start.relative(facing)))
        {
            return setAirIfPossible(world, start.relative(facing));
        }
        return false;
    }

    /**
     * Check if the block at the position is indestructible, if not, attempt to break it.
     *
     * @param world the world the block is in.
     * @param pos   the pos the block is at.
     */
    private boolean setAirIfPossible(final Level world, final BlockPos pos)
    {
        final BlockState state = world.getBlockState(pos);
        final Block blockAtPos = state.getBlock();
        if (state.hasBlockEntity() || state.getDestroySpeed(world, pos) < 0 || blockAtPos instanceof IBuilderUndestroyable || state.is(ModTags.indestructible))
        {
            return false;
        }
        return world.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
    }

    /**
     * Places ladders
     *
     * @param navigator navigator to use
     */
    private void placeLadders(final AbstractAdvancedPathNavigate navigator)
    {
        final Level world = navigator.getOurEntity().level();
        final Mob entity = navigator.getOurEntity();

        BlockPos entityPos = entity.blockPosition();

        while (world.getBlockState(entityPos).getBlock() == Blocks.LADDER)
        {
            entityPos = entityPos.above();
        }

        tryPlaceLadderAt(world, entityPos);
        tryPlaceLadderAt(world, entityPos.above());
        tryPlaceLadderAt(world, entityPos.above(2));
    }

    /**
     * Tries to place leaves
     *
     * @param navigator navigator to use
     */
    private void placeLeaves(final AbstractAdvancedPathNavigate navigator)
    {
        final Level world = navigator.getOurEntity().level();
        final Mob entity = navigator.getOurEntity();

        final Direction badFacing = BlockPosUtil.getFacing(entity.blockPosition(), navigator.getDestination()).getOpposite();

        for (final Direction dir : HORIZONTAL_DIRS)
        {
            if (dir == badFacing)
            {
                continue;
            }

            for (int i = 1; i <= (dir == badFacing.getOpposite() ? 3 : 1); i++)
            {
                if (!tryPlaceLeaveOnPos(world, entity.blockPosition().below().relative(dir, i)))
                {
                    break;
                }
            }
        }
    }

    /**
     * Places a leave block in the world
     *
     * @param world
     * @param pos
     * @return
     */
    private boolean tryPlaceLeaveOnPos(final Level world, final BlockPos pos)
    {
        if (world.isEmptyBlock(pos))
        {
            world.setBlockAndUpdate(pos, Blocks.ACACIA_LEAVES.defaultBlockState());
            return true;
        }
        return false;
    }

    /**
     * Tries to randomly break blocks
     *
     * @param navigator navigator to use
     */
    private void breakBlocks(final AbstractAdvancedPathNavigate navigator)
    {
        final Level world = navigator.getOurEntity().level();
        final Mob entity = navigator.getOurEntity();

        final Direction facing = BlockPosUtil.getFacing(entity.blockPosition(), navigator.getDestination());

        if (breakBlocksAhead(world, entity.blockPosition(), facing) && entity.getHealth() >= entity.getMaxHealth() / 3)
        {
            entity.hurt(world.damageSources().source(DamageSourceKeys.STUCK_DAMAGE), (float) Math.max(0.5, entity.getHealth() / 20.0));
        }
    }

    /**
     * Tries to place a ladder at the given position
     *
     * @param world world to use
     * @param pos   position to set
     */
    private void tryPlaceLadderAt(final Level world, final BlockPos pos)
    {
        final BlockState state = world.getBlockState(pos);
        if (state.canBeReplaced() && !state.hasBlockEntity() && !(state.getBlock() instanceof IBuilderUndestroyable) && !state.is(ModTags.indestructible))
        {
            for (final Direction dir : HORIZONTAL_DIRS)
            {
                final BlockState toPlace = Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, dir.getOpposite());
                if (BlockUtils.isAnySolid(world.getBlockState(pos.relative(dir))) && Blocks.LADDER.canSurvive(toPlace, world, pos))
                {
                    world.setBlockAndUpdate(pos, toPlace);
                    break;
                }
            }
        }
    }

    public PathingStuckHandler withBlockBreaks()
    {
        canBreakBlocks = true;
        return this;
    }

    public PathingStuckHandler withPlaceLadders()
    {
        canPlaceLadders = true;
        return this;
    }

    public PathingStuckHandler withBuildLeafBridges()
    {
        canBuildLeafBridges = true;
        return this;
    }

    public PathingStuckHandler withChanceToByPassMovingAway(final double chance)
    {
        chanceToByPassMovingAway = chance;
        return this;
    }

    /**
     * Enables teleporting a certain amount of steps along a generated path
     *
     * @param steps steps to teleport
     * @return this
     */
    public PathingStuckHandler withTeleportSteps(int steps)
    {
        teleportRange = steps;
        return this;
    }

    public PathingStuckHandler withTeleportOnFullStuck()
    {
        canTeleportGoal = true;
        return this;
    }

    public PathingStuckHandler withTakeDamageOnStuck(float damagePct)
    {
        this.damagePct = damagePct;
        takeDamageOnCompleteStuck = true;
        return this;
    }

    /**
     * Sets the time per block distance to travel, before timing out
     *
     * @param time in ticks to set
     * @return this
     */
    public PathingStuckHandler withTimePerBlockDistance(int time)
    {
        timePerBlockDistance = time;
        return this;
    }

    /**
     * Sets the delay before taking stuck actions
     *
     * @param delay to set
     * @return this
     */
    public PathingStuckHandler withDelayBeforeStuckActions(int delay)
    {
        delayBeforeActions = delay;
        return this;
    }

    /**
     * Sets the block break range on complete stuck
     *
     * @param range to set
     * @return this
     */
    public PathingStuckHandler withCompleteStuckBlockBreak(int range)
    {
        completeStuckBlockBreakRange = range;
        return this;
    }

    /** Enables event-level pathing diagnostics while investigating citizen navigation. */
    public PathingStuckHandler withDebugLogging(final boolean enabled)
    {
        debugLogging = enabled;
        return this;
    }

    @Override
    public boolean isStuck()
    {
        return stuckLevel > 0;
    }
}
