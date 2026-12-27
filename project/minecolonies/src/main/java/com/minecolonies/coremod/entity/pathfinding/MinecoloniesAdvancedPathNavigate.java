package com.minecolonies.coremod.entity.pathfinding;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.crafting.ItemStorage;
import com.minecolonies.api.entity.MinecoloniesMinecart;
import com.minecolonies.api.entity.ModEntities;
import com.minecolonies.api.entity.citizen.AbstractEntityCitizen;
import com.minecolonies.api.entity.pathfinding.*;
import com.minecolonies.api.util.*;
import com.minecolonies.coremod.MineColonies;
import com.minecolonies.coremod.entity.pathfinding.pathjobs.*;
import com.minecolonies.coremod.util.WorkerUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.DebugPackets;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.function.Consumer;

/**
 * Minecolonies async PathNavigate.
 */
public class MinecoloniesAdvancedPathNavigate extends AbstractAdvancedPathNavigate
{
    private static final double ON_PATH_SPEED_MULTIPLIER = 1.3D;
    public static final  double MIN_Y_DISTANCE           = 0.001;
    public static final  int    MAX_SPEED_ALLOWED        = 2;
    public static final  double MIN_SPEED_ALLOWED        = 0.1;

    @Nullable
    private PathResult<AbstractPathJob> pathResult;

    // Survives stop()/replacement of a failed path. A completed async job is not
    // necessarily a successful route, and must not be resubmitted every AI tick.
    @Nullable private PathResult<AbstractPathJob> failedPathResult;
    @Nullable private BlockPos failedDestination;
    @Nullable private Class<?> failedJobType;
    private Vec3 failedAt = Vec3.ZERO;
    private int noProgressFailures;
    private long retryAfterTick;
    private long jobQueuedNanos;
    private long nextDiagnosticTick;
    private String lastDiagnosticOutcome = "";
    private int diagnosticJobs;
    private int diagnosticDeferred;
    private int diagnosticFailures;
    private boolean cacheableMove;

    @Nullable
    private WanderRequest wander;

    private record WanderRequest(double range, @Nullable BlockPos from, @Nullable BlockPos to, RestrictionType type, boolean prioritizeDoors)
    {
    }

    /**
     * The world time when a path was added.
     */
    private long pathStartTime = 0;

    /**
     * Spawn pos of minecart.
     */
    private BlockPos spawnedPos = BlockPos.ZERO;

    /**
     * Desired position to reach
     */
    private BlockPos desiredPos;

    /**
     * Timeout for the desired pos, resets when its no longer wanted
     */
    private int desiredPosTimeout = 0;

    /**
     * The stuck handler to use
     */
    private IStuckHandler stuckHandler;

    /**
     * Whether we did set sneaking
     */
    private boolean isSneaking = true;

    /**
     * Speed factor for swimming
     */
    private double swimSpeedFactor = 1.0;

    /**
     * Instantiates the navigation of an ourEntity.
     *
     * @param entity the ourEntity.
     * @param world  the world it is in.
     */
    public MinecoloniesAdvancedPathNavigate(@NotNull final Mob entity, final Level world)
    {
        super(entity, world);

        com.minecolonies.fabric.compat.MobAccess.setMoveControl(entity, new MovementHandler(entity));
        this.nodeEvaluator = new WalkNodeEvaluator();
        this.nodeEvaluator.setCanPassDoors(true);
        getPathingOptions().setEnterDoors(true);
        this.nodeEvaluator.setCanOpenDoors(true);
        getPathingOptions().setCanOpenDoors(true);
        this.nodeEvaluator.setCanFloat(true);
        getPathingOptions().setCanSwim(true);

        stuckHandler = PathingStuckHandler.createStuckHandler().withTakeDamageOnStuck(0.2f).withTeleportSteps(6).withTeleportOnFullStuck()
                         .withDebugLogging(MineColonies.getConfig().getServer().citizenAiDebugLogging.get());
    }

    @Override
    public BlockPos getDestination()
    {
        return destination;
    }

    @Nullable
    public PathResult<AbstractPathJob> moveAwayFromXYZ(final BlockPos avoid, final double range, final double speedFactor, final boolean safeDestination)
    {
        @NotNull final BlockPos start = AbstractPathJob.prepareStart(ourEntity);

        return setPathJob(new PathJobMoveAwayFromLocation(CompatibilityUtils.getWorldFromEntity(ourEntity),
          start,
          avoid,
          (int) range,
          (int) ourEntity.getAttribute(Attributes.FOLLOW_RANGE).getValue(),
          ourEntity), null, speedFactor, safeDestination);
    }

    private boolean reuseWander(final double range, @Nullable final BlockPos from, @Nullable final BlockPos to,
      final RestrictionType type, final boolean prioritizeDoors, final double speed)
    {
        if (wander == null || pathResult == null || pathResult.isCancelled() || wander.range != range
              || wander.type != type || wander.prioritizeDoors != prioritizeDoors
              || !java.util.Objects.equals(wander.from, from) || !java.util.Objects.equals(wander.to, to))
        {
            return false;
        }
        walkSpeedFactor = speed;
        return true;
    }

    @Nullable
    public PathResult<AbstractPathJob> moveToRandomPos(final double range, final double speedFactor)
    {
        if (!validSpeed(speedFactor) || !Double.isFinite(range) || range < 0) return null;
        if (reuseWander(range, null, null, RestrictionType.NONE, false, speedFactor)) return pathResult;
        final int theRange = Math.max(1, (int) (mob.getRandom().nextInt(Math.max(1, (int) range)) + range / 2));
        final BlockPos start = AbstractPathJob.prepareStart(ourEntity);
        final PathResult<AbstractPathJob> result = setPathJob(new PathJobRandomPos(ourEntity.level(), start, theRange,
          (int) ourEntity.getAttributeValue(Attributes.FOLLOW_RANGE), ourEntity), null, speedFactor, true);
        wander = new WanderRequest(range, null, null, RestrictionType.NONE, false);
        return result;
    }

    @Nullable
    public PathResult<AbstractPathJob> moveToRandomPosAroundX(final int range, final double speedFactor, final BlockPos pos)
    {
        if (!validSpeed(speedFactor) || pos == null || range < 1) return null;
        if (pathResult != null && !pathResult.isCancelled() && pathResult.getJob() instanceof PathJobRandomPos job
              && job.posAndRangeMatch(range, pos))
        {
            walkSpeedFactor = speedFactor;
            return pathResult;
        }

        return setPathJob(new PathJobRandomPos(CompatibilityUtils.getWorldFromEntity(ourEntity),
          AbstractPathJob.prepareStart(ourEntity),
          3,
          (int) ourEntity.getAttribute(Attributes.FOLLOW_RANGE).getValue(),
          range,
          ourEntity, pos), pos, speedFactor, true,
          options -> options.withToggleCost(1).withJumpCost(1).withDropCost(1));
    }

    @Override
    public PathResult<AbstractPathJob> moveToRandomPos(final int range, final double speedFactor, final net.minecraft.util.Tuple<BlockPos, BlockPos> corners, final RestrictionType restrictionType, final boolean prioDoors)
    {
        if (!validSpeed(speedFactor) || range < 0) return null;
        if (reuseWander(range, corners.getA(), corners.getB(), restrictionType, prioDoors, speedFactor)) return pathResult;
        final int theRange = Math.max(1, mob.getRandom().nextInt(Math.max(1, range)) + range / 2);
        final BlockPos start = AbstractPathJob.prepareStart(ourEntity);
        final PathResult<AbstractPathJob> result = setPathJob(new PathJobRandomPos(ourEntity.level(), start, theRange,
          (int) ourEntity.getAttributeValue(Attributes.FOLLOW_RANGE), ourEntity, corners.getA(), corners.getB(), restrictionType),
          null, speedFactor, true, options -> options.withToggleCost(prioDoors ? 5 : 1).withJumpCost(1).withDropCost(1));
        wander = new WanderRequest(range, corners.getA().immutable(), corners.getB().immutable(), restrictionType, prioDoors);
        return result;
    }

    @Nullable
    public PathResult<AbstractPathJob> setPathJob(
      @NotNull final AbstractPathJob job,
      final BlockPos dest,
      final double speedFactor, final boolean safeDestination)
    {
        return setPathJob(job, dest, speedFactor, safeDestination, null);
    }

    /**
     * Starts a path job after applying optional job-specific pathing settings.
     *
     * @param job the path job.
     * @param dest the destination used by navigation and stuck recovery.
     * @param speedFactor the movement speed factor.
     * @param safeDestination whether to expose the destination as safe for recovery.
     * @param configureOptions optional job-specific options, applied before async search starts.
     * @return the path result.
     */
    public PathResult<AbstractPathJob> setPathJob(
      @NotNull final AbstractPathJob job,
      final BlockPos dest,
      final double speedFactor,
      final boolean safeDestination,
      @Nullable final Consumer<PathingOptions> configureOptions)
    {
        if (!validSpeed(speedFactor)) return null;
        // A custom predicate or cost policy may find a route an ordinary move
        // could not. Never key those searches by coordinates alone.
        final boolean regularMove = job.getClass() == PathJobMoveToLocation.class && configureOptions == null && dest != null;
        if (regularMove && reuseFailedPath(dest, speedFactor, safeDestination, job.getClass()))
        {
            return failedPathResult;
        }
        if (!regularMove || !java.util.Objects.equals(failedDestination, dest))
        {
            clearFailedPath();
        }
        final boolean repath = pathResult != null && pathResult.isInProgress();
        stop();

        cacheableMove = regularMove;
        destination = dest == null ? null : dest.immutable();
        originalDestination = destination;
        if (safeDestination || dest != null)
        {
            desiredPos = safeDestination ? destination : null;
            desiredPosTimeout = desiredPos == null ? 0 : 50 * 20;
        }
        walkSpeedFactor = speedFactor;

        job.setPathingOptions(getPathingOptions());
        if (configureOptions != null)
        {
            configureOptions.accept(job.getPathingOptions());
        }
        pathResult = job.getResult();
        MinecoloniesAIMetrics.recordPathJobStarted(repath);
        jobQueuedNanos = System.nanoTime();
        diagnosticJobs++;
        pathResult.startJob(Pathfinding.getExecutor());
        return pathResult;
    }

    private void clearFailedPath()
    {
        failedPathResult = null;
        failedDestination = null;
        failedJobType = null;
        noProgressFailures = 0;
        retryAfterTick = 0;
    }

    private boolean reuseFailedPath(@Nullable final BlockPos goal, final double speed, final boolean safe, final Class<?> jobType)
    {
        if (failedPathResult == null) return false;
        if (goal == null || !goal.equals(failedDestination) || failedJobType != jobType
              || ourEntity.position().distanceToSqr(failedAt) > 0.25D)
        {
            clearFailedPath();
            return false;
        }
        if (level.getGameTime() >= retryAfterTick || (pathResult != null && pathResult.isInProgress())) return false;
        // Keep the goal visible to stuck recovery throughout the cooldown, without
        // pretending a failed result is an active or successful path.
        destination = failedDestination;
        originalDestination = failedDestination;
        if (safe)
        {
            desiredPos = failedDestination;
            desiredPosTimeout = 50 * 20;
        }
        else if (goal.equals(desiredPos))
        {
            desiredPos = null;
            desiredPosTimeout = 0;
        }
        walkSpeedFactor = speed;
        diagnosticDeferred++;
        return true;
    }

    @Override
    public boolean isDone()
    {
        return (pathResult == null || pathResult.isDone() && pathResult.getStatus() != PathFindingStatus.CALCULATION_COMPLETE) && super.isDone();
    }

    @Override
    public void tick()
    {
        if (failedPathResult != null && level.getGameTime() >= retryAfterTick)
        {
            // Keep only the failure count and goal after the cooldown.
            failedPathResult = null;
        }
        if (desiredPosTimeout > 0)
        {
            if (--desiredPosTimeout <= 0)
            {
                desiredPos = null;
            }
        }

        if (pathResult != null)
        {
            if (!pathResult.isDone())
            {
                return;
            }
            else if (pathResult.getStatus() == PathFindingStatus.CALCULATION_COMPLETE)
            {
                processCompletedCalculationResult();
            }
            else if (pathResult.isCancelled())
            {
                stop();
            }
        }

        int oldIndex = this.isDone() ? 0 : this.getPath().getNextNodeIndex();

        this.ourEntity.setYya(0);
        if (handleLadders(oldIndex))
        {
            followThePath();
            stuckHandler.checkStuck(this);
            return;
        }

        if (isSneaking)
        {
            isSneaking = false;
            mob.setShiftKeyDown(false);
        }

        if (handleRails())
        {
            stuckHandler.checkStuck(this);
            return;
        }

        ++this.tick;
        if (this.hasDelayedRecomputation)
        {
            this.recomputePath();
        }

        // The following block replaces mojangs super.tick(). Why you may ask? Because it's broken, that's why.
        // The moveHelper won't move up if standing in a block with an empty bounding box (put grass, 1 layer snow, mushroom in front of a solid block and have them try jump up).
        if (!this.isDone())
        {
            if (this.canUpdatePath())
            {
                this.followThePath();
            }
            else if (this.path != null && !this.path.isDone())
            {
                Vec3 vector3d = this.getTempMobPos();
                Vec3 vector3d1 = this.path.getNextEntityPos(this.mob);
                if (vector3d.y > vector3d1.y && !this.mob.onGround() && Mth.floor(vector3d.x) == Mth.floor(vector3d1.x) && Mth.floor(vector3d.z) == Mth.floor(vector3d1.z))
                {
                    this.path.advance();
                }
            }

            DebugPackets.sendPathFindingPacket(this.level, this.mob, this.path, this.maxDistanceToWaypoint);

            if (!this.isDone())
            {
                Vec3 vector3d2 = path.getNextEntityPos(mob);
                BlockPos blockpos = BlockPos.containing(vector3d2);

                if (WorldUtil.isEntityBlockLoaded(level, blockpos))
                {
                    mob.getMoveControl()
                      .setWantedPosition(vector3d2.x,
                        level.getBlockState(blockpos.below()).isAir() ? vector3d2.y : getSmartGroundY(this.level, blockpos),
                        vector3d2.z,
                        speedModifier);
                }
            }
        }
        // End of super.tick.

        if (pathResult != null && isDone())
        {
            stop();
        }

        stuckHandler.checkStuck(this);
    }

    /**
     * Similar to WalkNodeProcessor.getGroundY but not broken.
     * This checks if the block below the position we're trying to move to reaches into the block above, if so, it has to aim a little bit higher.
     *
     * @param world the world.
     * @param pos   the position to check.
     * @return the next y level to go to.
     */
    public static double getSmartGroundY(final BlockGetter world, final BlockPos pos)
    {
        final BlockPos blockpos = pos.below();
        final VoxelShape voxelshape = world.getBlockState(blockpos).getCollisionShape(world, blockpos);
        if (voxelshape.isEmpty())
        {
            return pos.getY();
        }
        return blockpos.getY() + voxelshape.max(Direction.Axis.Y);
    }

    @Nullable
    public PathResult<AbstractPathJob> moveToXYZ(final double x, final double y, final double z, final double speedFactor)
    {
        if (!validSpeed(speedFactor) || !Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) return null;
        final BlockPos goal = BlockPos.containing(x, y, z);
        if (reuseFailedPath(goal, speedFactor, true, PathJobMoveToLocation.class)) return failedPathResult;

        // An in-flight computation belongs to a specific destination. An
        // unrelated order must supersede it, even before the first tick.
        if (cacheableMove && pathResult != null && !pathResult.isCancelled()
              && (goal.equals(destination) || goal.equals(originalDestination)))
        {
            walkSpeedFactor = speedFactor;
            desiredPos = goal;
            desiredPosTimeout = 50 * 20;
            return pathResult;
        }

        return setPathJob(new PathJobMoveToLocation(ourEntity.level(), AbstractPathJob.prepareStart(ourEntity),
          goal, (int) ourEntity.getAttributeValue(Attributes.FOLLOW_RANGE), ourEntity), goal, speedFactor, true);
    }

    @Override
    public boolean tryMoveToBlockPos(final BlockPos pos, final double speedFactor)
    {
        final PathResult<AbstractPathJob> result = moveToXYZ(pos.getX(), pos.getY(), pos.getZ(), speedFactor);
        return result != null && !result.isCancelled();
    }

    @Override
    protected PathFinder createPathFinder(final int p_179679_1_)
    {
        return null;
    }

    @Override
    protected boolean canUpdatePath()
    {
        final Entity vehicle = ourEntity.getVehicle();
        if (vehicle == null || path == null || path.isDone()) return true;
        final Node node = path.getNextNode();
        final boolean onRails = node instanceof PathPointExtended point && point.isOnRails();
        final boolean leaving = node instanceof PathPointExtended point && point.isRailsExit();
        if (leaving || (onRails && (Math.abs(node.x - mob.getX()) > 7 || Math.abs(node.z - mob.getZ()) > 7))
              || (!onRails && (vehicle instanceof MinecoloniesMinecart || destination == null
                   || mob.distanceToSqr(destination.getX(), destination.getY(), destination.getZ()) > 2)))
        {
            ourEntity.stopRiding();
            // Only the cart created for this route is disposable. A boat,
            // mount or vanilla minecart can belong to a player.
            if (vehicle instanceof MinecoloniesMinecart) vehicle.discard();
        }
        return true;
    }

    @NotNull
    @Override
    protected Vec3 getTempMobPos()
    {
        return this.ourEntity.position();
    }

    @Override
    public Path createPath(final BlockPos pos, final int p_179680_2_)
    {
        //Because this directly returns Path we can't do it async.
        return null;
    }

    @Override
    protected boolean canMoveDirectly(final Vec3 start, final Vec3 end)
    {
        // TODO improve road walking. This is better in some situations, but still not great.
        return !WorkerUtil.isPathBlock(level.getBlockState(BlockPos.containing(start.x, start.y - 1, start.z)).getBlock())
                 && super.canMoveDirectly(start, end);
    }

    public double getSpeedFactor()
    {
        if (ourEntity.isInWater())
        {
            speedModifier = walkSpeedFactor * swimSpeedFactor;
            return speedModifier;
        }

        speedModifier = walkSpeedFactor;
        return walkSpeedFactor;
    }

    private boolean validSpeed(final double speed)
    {
        if (speed >= MIN_SPEED_ALLOWED && speed <= MAX_SPEED_ALLOWED) return true;
        Log.getLogger().warn("Ignoring invalid speed {} for {}", speed, ourEntity);
        return false;
    }

    @Override
    public void setSpeedModifier(final double speedFactor)
    {
        if (validSpeed(speedFactor)) walkSpeedFactor = speedFactor;
    }

    /**
     * Deprecated - try to use BlockPos instead
     */
    @Override
    public boolean moveTo(final double x, final double y, final double z, final double speedFactor)
    {
        if (x == 0 && y == 0 && z == 0)
        {
            return false;
        }

        final PathResult<AbstractPathJob> result = moveToXYZ(x, y, z, speedFactor);
        return result != null && !result.isCancelled();
    }

    @Override
    public boolean moveTo(final Entity entityIn, final double speedFactor)
    {
        return tryMoveToBlockPos(entityIn.blockPosition(), speedFactor);
    }

    // Removes stupid vanilla stuff, causing our pathpoints to occasionally be replaced by vanilla ones.
    @Override
    protected void trimPath() {}

    @Override
    public boolean moveTo(@Nullable final Path path, final double speedFactor)
    {
        if (path == null)
        {
            stop();
            return false;
        }
        pathStartTime = level.getGameTime();
        return super.moveTo(convertPath(path), speedFactor);
    }

    /**
     * Converts the given path to a minecolonies path if needed.
     *
     * @param path given path
     * @return resulting path
     */
    private Path convertPath(final Path path)
    {
        final int pathLength = path.getNodeCount();
        Path tempPath = null;
        if (pathLength > 0 && !(path.getNode(0) instanceof PathPointExtended))
        {
            //  Fix vanilla PathPoints to be PathPointExtended
            @NotNull final PathPointExtended[] newPoints = new PathPointExtended[pathLength];

            for (int i = 0; i < pathLength; ++i)
            {
                final Node point = path.getNode(i);
                if (!(point instanceof PathPointExtended))
                {
                    newPoints[i] = new PathPointExtended(new BlockPos(point.x, point.y, point.z));
                }
                else
                {
                    newPoints[i] = (PathPointExtended) point;
                }
            }

            tempPath = new Path(Arrays.asList(newPoints), path.getTarget(), path.canReach());

            final PathPointExtended finalPoint = newPoints[pathLength - 1];
            destination = new BlockPos(finalPoint.x, finalPoint.y, finalPoint.z);
        }

        return tempPath == null ? path : tempPath;
    }

    private boolean processCompletedCalculationResult()
    {
        final AbstractPathJob job = pathResult.getJob();
        final Path calculatedPath = pathResult.getPath();
        final boolean noProgress = job instanceof PathJobMoveToLocation
          && (calculatedPath == null || !calculatedPath.canReach() && calculatedPath.getNodeCount() <= 1);
        if (noProgress && cacheableMove && destination != null)
        {
            if (!java.util.Objects.equals(failedDestination, destination) || failedJobType != job.getClass()
                  || ourEntity.position().distanceToSqr(failedAt) > 0.25D)
                clearFailedPath();
            failedDestination = destination == null ? null : destination.immutable();
            failedJobType = job.getClass();
            failedAt = ourEntity.position();
            noProgressFailures = Math.min(noProgressFailures + 1, 30);
            retryAfterTick = level.getGameTime() + Math.min(100, 10 << Math.min(noProgressFailures - 1, 4));
            diagnosticFailures++;
        }
        else clearFailedPath();

        final String outcome = noProgress ? "NO_PROGRESS" : calculatedPath == null ? "NO_PATH"
          : calculatedPath.canReach() ? "REACHABLE" : job instanceof PathJobRandomPos ? "WANDER" : "PARTIAL";
        if (CitizenAIDiagnostics.shouldLog(ourEntity)
              && (level.getGameTime() >= nextDiagnosticTick
                    || !outcome.equals(lastDiagnosticOutcome) && level.getGameTime() >= nextDiagnosticTick - 80))
        {
            Log.getLogger().info("[AI-NAV] path-summary entity={} uuid={} job={} outcome={} pos={} feetY={} start={} destination={} nodes={} end={} computeMs={} queueAndComputeMs={} jobs={} deferred={} failures={} consecutiveNoProgress={} retryInTicks={}",
              ourEntity.getName().getString(), ourEntity.getUUID(), job.getClass().getSimpleName(), outcome,
              ourEntity.blockPosition(), ourEntity.getY(), job.getStart(), destination,
              calculatedPath == null ? 0 : calculatedPath.getNodeCount(),
              calculatedPath == null || calculatedPath.getEndNode() == null ? "none" : calculatedPath.getEndNode().asBlockPos(),
              job.getCalculationNanos() / 1_000_000.0D, (System.nanoTime() - jobQueuedNanos) / 1_000_000.0D,
              diagnosticJobs, diagnosticDeferred, diagnosticFailures, noProgressFailures,
              Math.max(0, retryAfterTick - level.getGameTime()));
            nextDiagnosticTick = level.getGameTime() + 100;
            lastDiagnosticOutcome = outcome;
            diagnosticJobs = diagnosticDeferred = diagnosticFailures = 0;
        }
        pathResult.getJob().synchToClient(mob);
        if (noProgress)
        {
            pathResult.setStatus(PathFindingStatus.CANCELLED);
            // Jobs without an explicit navigation goal include combat searches.
            // Do not cache unrelated moving combat targets under a null key.
            if (cacheableMove && destination != null) failedPathResult = pathResult;
            pathResult = null;
            super.stop();
            // Retain destination/desiredPos so the existing recovery timer can
            // advance even while no useful route is available.
            return false;
        }
        if (!moveTo(calculatedPath, getSpeedFactor()))
        {
            if (pathResult != null) stop();
            return false;
        }
        if (pathResult != null)
        {
            pathResult.setStatus(PathFindingStatus.IN_PROGRESS_FOLLOWING);
        }
        return false;
    }

    private boolean handleLadders(int oldIndex)
    {
        //  Ladder Workaround
        if (!this.isDone())
        {
            @NotNull final PathPointExtended pEx = (PathPointExtended) this.getPath().getNode(this.getPath().getNextNodeIndex());
            final PathPointExtended pExNext = getPath().getNodeCount() > this.getPath().getNextNodeIndex() + 1
                                                ? (PathPointExtended) this.getPath()
              .getNode(this.getPath()
                .getNextNodeIndex() + 1) : null;


            final BlockPos pos = new BlockPos(pEx.x, pEx.y, pEx.z);
            if (pEx.isOnLadder() && pExNext != null && (pEx.y != pExNext.y || mob.getY() > pEx.y) && com.minecolonies.fabric.compat.FabricVanillaCompat.isLadder(level.getBlockState(pos), level, pos, ourEntity))
            {
                return handlePathPointOnLadder(pEx);
            }
            else if (ourEntity.isInWater())
            {
                return handleEntityInWater(oldIndex, pEx);
            }
            else if (level.random.nextInt(20) == 0)
            {
                if (!pEx.isOnLadder() && pExNext != null && pExNext.isOnLadder())
                {
                    speedModifier = getSpeedFactor() / 4.0;
                }
                else if (WorkerUtil.isPathBlock(level.getBlockState(findBlockUnderEntity(ourEntity)).getBlock()))
                {
                    speedModifier = ON_PATH_SPEED_MULTIPLIER * getSpeedFactor();
                }
                else
                {
                    speedModifier = getSpeedFactor();
                }
            }
        }
        return false;
    }

    /**
     * Determine what block the entity stands on
     *
     * @param parEntity the entity that stands on the block
     * @return the Blockstate.
     */
    private BlockPos findBlockUnderEntity(@NotNull final Entity parEntity)
    {
        int blockX = (int) Math.round(parEntity.getX());
        int blockY = Mth.floor(parEntity.getY() - 0.2D);
        int blockZ = (int) Math.round(parEntity.getZ());
        return new BlockPos(blockX, blockY, blockZ);
    }

    /**
     * Handle rails navigation.
     *
     * @return true if block.
     */
    private boolean handleRails()
    {
        if (!this.isDone())
        {
            @NotNull final PathPointExtended pEx = (PathPointExtended) this.getPath().getNode(this.getPath().getNextNodeIndex());
            PathPointExtended pExNext = getPath().getNodeCount() > this.getPath().getNextNodeIndex() + 1
                                          ? (PathPointExtended) this.getPath()
              .getNode(this.getPath()
                .getNextNodeIndex() + 1) : null;

            if (pExNext != null && pEx.x == pExNext.x && pEx.z == pExNext.z)
            {
                pExNext = getPath().getNodeCount() > this.getPath().getNextNodeIndex() + 2
                            ? (PathPointExtended) this.getPath()
                  .getNode(this.getPath()
                    .getNextNodeIndex() + 2) : null;
            }

            if (pEx.isOnRails() || pEx.isRailsExit())
            {
                return handlePathOnRails(pEx, pExNext);
            }
        }
        return false;
    }

    /**
     * Handle pathing on rails.
     *
     * @param pEx     the current path point.
     * @param pExNext the next path point.
     * @return if go to next point.
     */
    private boolean handlePathOnRails(final PathPointExtended pEx, final PathPointExtended pExNext)
    {
        if (pEx.isRailsEntry())
        {
            final BlockPos blockPos = new BlockPos(pEx.x, pEx.y, pEx.z);
            if (!spawnedPos.equals(blockPos))
            {
                final BlockState blockstate = level.getBlockState(blockPos);
                RailShape railshape = blockstate.getBlock() instanceof BaseRailBlock
                                        ? blockstate.getValue(((BaseRailBlock) blockstate.getBlock()).getShapeProperty())
                                        : RailShape.NORTH_SOUTH;
                double yOffset = 0.0D;
                if (railshape.isAscending())
                {
                    yOffset = 0.5D;
                }

                if (mob.getVehicle() instanceof MinecoloniesMinecart)
                {
                    ((MinecoloniesMinecart) mob.getVehicle()).setHurtDir(1);
                }
                else
                {
                    MinecoloniesMinecart minecart = ModEntities.MINECART.create(level);
                    final double x = pEx.x + 0.5D;
                    final double y = pEx.y + 0.625D + yOffset;
                    final double z = pEx.z + 0.5D;
                    minecart.setPos(x, y, z);
                    minecart.setDeltaMovement(Vec3.ZERO);
                    minecart.xo = x;
                    minecart.yo = y;
                    minecart.zo = z;


                    level.addFreshEntity(minecart);
                    minecart.setHurtDir(1);
                    mob.startRiding(minecart, true);
                }
                spawnedPos = blockPos;
            }
        }
        else
        {
            spawnedPos = BlockPos.ZERO;
        }

        if (mob.getVehicle() instanceof MinecoloniesMinecart && pExNext != null)
        {
            final BlockPos blockPos = new BlockPos(pEx.x, pEx.y, pEx.z);
            final BlockPos blockPosNext = new BlockPos(pExNext.x, pExNext.y, pExNext.z);
            final Vec3 motion = mob.getVehicle().getDeltaMovement();
            double forward;
            switch (BlockPosUtil.getXZFacing(blockPos, blockPosNext).getOpposite())
            {
                case EAST:
                    forward = Math.min(Math.max(motion.x() - 1 * 0.01D, -1), 0);
                    mob.getVehicle().setDeltaMovement(motion.add(forward == -1 ? -1 : -0.01D, 0.0D, 0.0D));
                    break;
                case WEST:
                    forward = Math.max(Math.min(motion.x() + 0.01D, 1), 0);
                    mob.getVehicle().setDeltaMovement(motion.add(forward == 1 ? 1 : 0.01D, 0.0D, 0.0D));
                    break;
                case NORTH:
                    forward = Math.max(Math.min(motion.z() + 0.01D, 1), 0);
                    mob.getVehicle().setDeltaMovement(motion.add(0.0D, 0.0D, forward == 1 ? 1 : 0.01D));
                    break;
                case SOUTH:
                    forward = Math.min(Math.max(motion.z() - 1 * 0.01D, -1), 0);
                    mob.getVehicle().setDeltaMovement(motion.add(0.0D, 0.0D, forward == -1 ? -1 : -0.01D));
                    break;

                case DOWN:
                case UP:
                    // unreachable
                    break;
            }
        }
        return false;
    }

    private boolean handlePathPointOnLadder(final PathPointExtended pEx)
    {
        Vec3 vec3 = this.getPath().getNextEntityPos(this.ourEntity);
        final BlockPos entityPos = this.ourEntity.blockPosition();
        if (vec3.distanceToSqr(ourEntity.getX(), vec3.y, ourEntity.getZ()) < 0.6 && Math.abs(vec3.y - entityPos.getY()) <= 2.0)
        {
            //This way he is less nervous and gets up the ladder
            double newSpeed = 0.3;
            switch (pEx.getLadderFacing())
            {
                //  Any of these values is climbing, so adjust our direction of travel towards the ladder
                case NORTH:
                    vec3 = vec3.add(0, 0, 0.4);
                    break;
                case SOUTH:
                    vec3 = vec3.add(0, 0, -0.4);
                    break;
                case WEST:
                    vec3 = vec3.add(0.4, 0, 0);
                    break;
                case EAST:
                    vec3 = vec3.add(-0.4, 0, 0);
                    break;
                case UP:
                    vec3 = vec3.add(0, 1, 0);
                    break;
                //  Any other value is going down, so lets not move at all
                default:
                    newSpeed = 0;
                    if (!isSneaking)
                    {
                        mob.setShiftKeyDown(true);
                        isSneaking = true;
                    }
                    this.ourEntity.getMoveControl().setWantedPosition(vec3.x, vec3.y, vec3.z, 0.2);
                    break;
            }

            if (newSpeed > 0)
            {
                if (!(level.getBlockState(ourEntity.blockPosition()).getBlock() instanceof LadderBlock))
                {
                    this.ourEntity.setDeltaMovement(this.ourEntity.getDeltaMovement().add(0, 0.1D, 0));
                }
                this.ourEntity.getMoveControl().setWantedPosition(vec3.x, vec3.y, vec3.z, newSpeed);
            }
            else
            {
                if (com.minecolonies.fabric.compat.FabricVanillaCompat.isLadder(level.getBlockState(entityPos.below()), level, entityPos.below(), ourEntity))
                {
                    this.ourEntity.setYya(-0.5f);
                }
                else
                {
                    return false;
                }
                return true;
            }
        }
        return false;
    }

    private boolean handleEntityInWater(int oldIndex, final PathPointExtended pEx)
    {
        //  Prevent shortcuts when swimming
        final int curIndex = this.getPath().getNextNodeIndex();
        if (curIndex > 0
              && (curIndex + 1) < this.getPath().getNodeCount()
              && this.getPath().getNode(curIndex - 1).y != pEx.y)
        {
            //  Work around the initial 'spin back' when dropping into water
            oldIndex = curIndex + 1;
        }

        this.getPath().setNextNodeIndex(oldIndex);

        Vec3 Vector3d = this.getPath().getNextEntityPos(this.ourEntity);

        if (Vector3d.distanceToSqr(new Vec3(ourEntity.getX(), Vector3d.y, ourEntity.getZ())) < 0.1
              && Math.abs(ourEntity.getY() - Vector3d.y) < 0.5)
        {
            this.getPath().advance();
            if (this.isDone())
            {
                return true;
            }

            Vector3d = this.getPath().getNextEntityPos(this.ourEntity);
        }

        this.ourEntity.getMoveControl().setWantedPosition(Vector3d.x, Vector3d.y, Vector3d.z, getSpeedFactor());
        return false;
    }

    @Override
    protected void followThePath()
    {
        getSpeedFactor();
        final int curNode = path.getNextNodeIndex();
        final int curNodeNext = curNode + 1;
        if (curNodeNext < path.getNodeCount())
        {
            if (!(path.getNode(curNode) instanceof PathPointExtended))
            {
                path = convertPath(path);
            }

            final PathPointExtended pEx = (PathPointExtended) path.getNode(curNode);
            final PathPointExtended pExNext = (PathPointExtended) path.getNode(curNodeNext);

            //  If current node is bottom of a ladder, then stay on this node until
            //  the ourEntity reaches the bottom, otherwise they will try to head out early
            if (pEx.isOnLadder() && pEx.getLadderFacing() == Direction.DOWN
                  && !pExNext.isOnLadder())
            {
                final Vec3 vec3 = getTempMobPos();
                if ((vec3.y - (double) pEx.y) < MIN_Y_DISTANCE)
                {
                    this.path.setNextNodeIndex(curNodeNext);
                }
                return;
            }
        }

        this.maxDistanceToWaypoint = 0.5F;
        // The mob may have passed several nodes in one tick. Never extend the
        // window while advancing, or skip a rail/ladder transition.
        final int limit = Math.min(path.getNodeCount(), curNode + 4);
        for (int i = curNode; i < limit; i++)
        {
            final Vec3 next = path.getEntityPosAtNode(mob, i);
            final double dy = Math.abs(mob.getY() - next.y);
            final double tolerance = maxDistanceToWaypoint - dy * 0.1;
            if (dy <= 1.0D && Math.abs(mob.getX() - next.x) < tolerance && Math.abs(mob.getZ() - next.z) < tolerance)
            {
                path.setNextNodeIndex(i + 1);
                if (!AbstractPathJob.trackingMap.isEmpty() && AbstractPathJob.trackingMap.containsValue(ourEntity.getUUID()))
                {
                    final HashSet<BlockPos> reached = new HashSet<>();
                    for (int j = curNode; j <= i; j++) reached.add(path.getNode(j).asBlockPos());
                    AbstractPathJob.synchToClient(reached, ourEntity);
                }
                if (path.isDone()) stop();
                return;
            }
            if (path.getNode(i) instanceof PathPointExtended point
                  && (point.isOnLadder() || point.isOnRails() || point.isRailsExit() || point.isRailsEntry())) break;
        }

        if (curNode <= 1 || curNode >= path.getNodeCount()) return;
        final Vec3 feet = mob.position();
        if (feet.distanceToSqr(path.getEntityPosAtNode(mob, curNode - 1)) < 4.0D
              || feet.distanceToSqr(path.getEntityPosAtNode(mob, curNode)) < 4.0D) return;

        // Recover the most recent matching waypoint, not an earlier crossing
        // of the same route. Unreached nodes must not be reported as reached.
        for (int i = curNode - 2; i >= 0; --i)
        {
            if (feet.distanceToSqr(path.getEntityPosAtNode(mob, i)) <= 1.0D)
            {
                path.setNextNodeIndex(i);
                break;
            }
        }
    }

    /** Worker paths are managed by asynchronous jobs. Vanilla's recalculation is already a no-op here. */
    @Override
    public boolean shouldRecomputePath(final BlockPos changed)
    {
        return false;
    }

    @Override
    public void recomputePath() {}

    /**
     * Don't let vanilla rapidly discard paths, set a timeout before its allowed to use stuck.
     */
    @Override
    protected void doStuckDetection(@NotNull final Vec3 positionVec3)
    {
        // Do nothing, unstuck is checked on tick, not just when we have a path
    }

    /** A superseded AI must never cancel the order that replaced its own. */
    public void stopIfFollowing(@Nullable final PathResult<?> expected)
    {
        if (expected != null && pathResult == expected)
        {
            stop();
            desiredPos = null;
            desiredPosTimeout = 0;
        }
    }

    @Override
    public void stop()
    {
        final boolean reachedDestination = pathResult != null
          && !pathResult.isCancelled()
          && path != null
          && path.isDone()
          && pathResult.isPathReachingDestination();
        if (pathResult != null)
        {
            if (MinecoloniesAIMetrics.isEnabled() && pathResult.isCalculatingPath())
            {
                MinecoloniesAIMetrics.recordPathJobCancelled();
            }
            pathResult.cancel();
            pathResult.setStatus(reachedDestination ? PathFindingStatus.COMPLETE : PathFindingStatus.CANCELLED);
            pathResult = null;
        }

        destination = null;
        originalDestination = null;
        cacheableMove = false;
        wander = null;
        super.stop();
    }

    @Nullable
    @Override
    public WaterPathResult moveToWater(final int range, final double speed, final List<Tuple<BlockPos, BlockPos>> ponds)
    {
        @NotNull final BlockPos start = AbstractPathJob.prepareStart(ourEntity);
        return (WaterPathResult) setPathJob(
          new PathJobFindWater(CompatibilityUtils.getWorldFromEntity(ourEntity),
            start,
            ((AbstractEntityCitizen) ourEntity).getCitizenColonyHandler().getWorkBuilding().getPosition(),
            range,
            ponds,
            ourEntity), null, speed, true);
    }

    @Override
    public TreePathResult moveToTree(
      final BlockPos startRestriction,
      final BlockPos endRestriction,
      final double speed,
      final List<ItemStorage> excludedTrees,
      final int dyntreesize,
      final IColony colony)
    {
        @NotNull final BlockPos start = AbstractPathJob.prepareStart(ourEntity);
        final BlockPos buildingPos = ((AbstractEntityCitizen) mob).getCitizenColonyHandler().getWorkBuilding().getPosition();

        final BlockPos furthestRestriction = BlockPosUtil.getFurthestCorner(start, startRestriction, endRestriction);

        final PathJobFindTree job =
          new PathJobFindTree(CompatibilityUtils.getWorldFromEntity(mob),
            start,
            buildingPos,
            startRestriction,
            endRestriction,
            furthestRestriction,
            excludedTrees,
            dyntreesize,
            colony,
            ourEntity);

        return (TreePathResult) setPathJob(job, null, speed, true);
    }

    @Override
    public TreePathResult moveToTree(final int range, final double speed, final List<ItemStorage> excludedTrees, final int dyntreesize, final IColony colony)
    {
        @NotNull BlockPos start = AbstractPathJob.prepareStart(ourEntity);
        final BlockPos buildingPos = ((AbstractEntityCitizen) mob).getCitizenColonyHandler().getWorkBuilding().getPosition();

        if (BlockPosUtil.getDistance2D(buildingPos, ((AbstractEntityCitizen) mob).blockPosition()) > range * 4)
        {
            start = buildingPos;
        }

        return (TreePathResult) setPathJob(
          new PathJobFindTree(CompatibilityUtils.getWorldFromEntity(mob), start, buildingPos, range, excludedTrees, dyntreesize, colony, ourEntity), null, speed, true);
    }

    @Nullable
    @Override
    public PathResult<AbstractPathJob> moveToLivingEntity(@NotNull final Entity e, final double speed)
    {
        return moveToXYZ(e.getX(), e.getY(), e.getZ(), speed);
    }

    @Nullable
    @Override
    public PathResult<AbstractPathJob> moveAwayFromLivingEntity(@NotNull final Entity e, final double distance, final double speed)
    {
        return moveAwayFromXYZ(e.blockPosition(), distance, speed, true);
    }

    @Override
    public void setCanFloat(boolean canSwim)
    {
        super.setCanFloat(canSwim);
        getPathingOptions().setCanSwim(canSwim);
    }

    public BlockPos getDesiredPos()
    {
        return desiredPos;
    }

    /**
     * Sets the stuck handler
     *
     * @param stuckHandler handler to set
     */
    @Override
    public void setStuckHandler(final IStuckHandler stuckHandler)
    {
        this.stuckHandler = stuckHandler;
    }

    /**
     * Whether the active handler has moved past its initial path retries.
     *
     * @return true while the handler is performing stronger stuck recovery.
     */
    public boolean isPathingStuck()
    {
        return stuckHandler.isStuck();
    }

    @Override
    public void setSwimSpeedFactor(final double factor)
    {
        this.swimSpeedFactor = factor;
    }
}
