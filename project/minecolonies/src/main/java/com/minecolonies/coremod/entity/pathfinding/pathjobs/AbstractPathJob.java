package com.minecolonies.coremod.entity.pathfinding.pathjobs;

import com.ldtteam.domumornamentum.block.decorative.FloatingCarpetBlock;
import com.ldtteam.domumornamentum.block.decorative.PanelBlock;
import com.minecolonies.api.blocks.decorative.AbstractBlockMinecoloniesConstructionTape;
import com.minecolonies.api.blocks.huts.AbstractBlockMinecoloniesDefault;
import com.minecolonies.api.entity.pathfinding.*;
import com.minecolonies.api.util.BlockPosUtil;
import com.minecolonies.api.util.CitizenAIDiagnostics;
import com.minecolonies.api.util.Log;
import com.minecolonies.api.util.MinecoloniesAIMetrics;
import com.minecolonies.coremod.MineColonies;
import com.minecolonies.coremod.Network;
import com.minecolonies.coremod.blocks.BlockDecorationController;
import com.minecolonies.coremod.entity.pathfinding.CachingBlockLookup;
import com.minecolonies.coremod.entity.pathfinding.ChunkCache;
import com.minecolonies.coremod.entity.pathfinding.MNode;
import com.minecolonies.coremod.entity.pathfinding.PathPointExtended;
import com.minecolonies.coremod.network.messages.client.SyncPathMessage;
import com.minecolonies.coremod.network.messages.client.SyncPathReachedMessage;
import com.minecolonies.coremod.util.WorkerUtil;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.pathfinder.BlockPathTypes;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.lang.ref.WeakReference;
import java.util.*;
import java.util.concurrent.Callable;

import static com.minecolonies.api.util.constant.PathingConstants.*;

/**
 * Abstract class for Jobs that run in the multithreaded path finder.
 */
public abstract class AbstractPathJob implements Callable<Path>, IPathJob
{
    /**
     * Start position to path from.
     */
    @NotNull
    protected final BlockPos start;

    // A fixed world coordinate such as -100 can be valid in custom dimensions.
    private static final int INVALID_HEIGHT = Integer.MIN_VALUE;

    /**
     * End position trying to reach.
     */
    protected BlockPos end = null;

    /**
     * Captured terrain, available during search only. A retained result must
     * not keep every traversable chunk alive for the lifetime of a path.
     */
    protected LevelReader world;

    /**
     * Cached block lookup
     */
    protected CachingBlockLookup cachedBlockLookup;

    /**
     * The result of the path calculation.
     */
    protected final PathResult result;

    /**
     * Max range used to calculate the number of nodes we visit (square of maxrange).
     */
    protected final int maxRange;

    // Borrow only on the path thread. Queued/cancelled requests need neither
    // a queue nor a visited table. Keep at most one modest, empty pair per worker.
    private static final ThreadLocal<SearchBuffers> BUFFERS = ThreadLocal.withInitial(SearchBuffers::new);
    private SearchBuffers scratch;

    private static final class SearchBuffers
    {
        private final PriorityQueue<MNode> open = new PriorityQueue<>(64);
        private final Long2ObjectOpenHashMap<MNode> visited = new Long2ObjectOpenHashMap<>();
        // Short-lived probes never become keys or waypoints. MNode freezes
        // accepted positions, so rejected neighbors allocate no coordinates.
        private final BlockPos.MutableBlockPos candidate = new BlockPos.MutableBlockPos();
        private final BlockPos.MutableBlockPos head = new BlockPos.MutableBlockPos();
        private final BlockPos.MutableBlockPos floor = new BlockPos.MutableBlockPos();
        private final BlockPos.MutableBlockPos move = new BlockPos.MutableBlockPos();
        private boolean busy;

        private void release()
        {
            if (visited.size() > 4096)
            {
                if (BUFFERS.get() == this) BUFFERS.remove();
                return;
            }
            open.clear();
            visited.clear();
            busy = false;
        }
    }

    protected boolean debugDrawEnabled;
    protected Set<MNode> debugNodesVisited = Set.of();
    protected Set<MNode> debugNodesNotVisited = Set.of();
    protected Set<MNode> debugNodesPath = Set.of();

    //  May be faster, but can produce strange results
    private final boolean    allowJumpPointSearchTypeWalk;
    private       int        totalNodesAdded      = 0;
    private       int        totalNodesVisited    = 0;

    /**
     * Which citizens are being tracked by which players.
     */
    public static final Map<Player, UUID> trackingMap = new HashMap<>();

    /**
     * Type of restriction.
     */
    private final AbstractAdvancedPathNavigate.RestrictionType restrictionType;

    /**
     * Are xz restrictions hard or soft.
     */
    private final boolean hardXzRestriction;

    /**
     * The cost values for certain nodes.
     */
    private final PathingOptions pathingOptions = new PathingOptions();

    /**
     * The restriction parameters
     */
    private int maxX;
    private int minX;
    private int maxZ;
    private int minZ;
    private int maxY;
    private int minY;

    /**
     * The entity this job belongs to.
     */
    protected WeakReference<LivingEntity> entity;
    private final int diagnosticVerbosity;
    private final double entityHeight;
    private volatile long calculationNanos;

    /**
     * AbstractPathJob constructor.
     *
     * @param world  the world within which to path.
     * @param start  the start position from which to path from.
     * @param end    the end position to path to.
     * @param range  maximum path range.
     * @param entity the entity.
     */
    public AbstractPathJob(final Level world, @NotNull final BlockPos start, @NotNull final BlockPos end, final int range, final LivingEntity entity)
    {
        this(world, start, end, range, new PathResult<AbstractPathJob>(), entity);
    }

    /**
     * AbstractPathJob constructor.
     *
     * @param world  the world within which to path.
     * @param start  the start position from which to path from.
     * @param end    the end position to path to
     * @param range  maximum path range.
     * @param result path result.
     * @param entity the entity.
     * @see AbstractPathJob#AbstractPathJob(Level, BlockPos, BlockPos, int, LivingEntity)
     */
    public AbstractPathJob(final Level world, @NotNull final BlockPos start, @NotNull final BlockPos end, final int range, final PathResult result, final LivingEntity entity)
    {
        final int minX = Math.min(start.getX(), end.getX()) - (range / 2);
        final int minZ = Math.min(start.getZ(), end.getZ()) - (range / 2);
        final int maxX = Math.max(start.getX(), end.getX()) + (range / 2);
        final int maxZ = Math.max(start.getZ(), end.getZ()) + (range / 2);

        this.restrictionType = AbstractAdvancedPathNavigate.RestrictionType.NONE;
        this.hardXzRestriction = false;

        this.world = new ChunkCache(world, new BlockPos(minX, world.getMinBuildHeight(), minZ), new BlockPos(maxX, world.getMaxBuildHeight(), maxZ), range, world.dimensionType());

        this.start = start.immutable();
        this.end = end.immutable();

        cachedBlockLookup = new CachingBlockLookup(start, this.world);
        this.maxRange = range;

        this.result = result;
        result.setJob(this);
        allowJumpPointSearchTypeWalk = false;

        if (entity != null && !trackingMap.isEmpty() && trackingMap.containsValue(entity.getUUID()))
        {
            debugDrawEnabled = true;
            debugNodesVisited = new HashSet<>();
            debugNodesNotVisited = new HashSet<>();
            debugNodesPath = new HashSet<>();
        }
        this.entity = new WeakReference<>(entity);
        diagnosticVerbosity = CitizenAIDiagnostics.isSelected(entity)
          ? MineColonies.getConfig().getServer().pathfindingDebugVerbosity.get() : 0;
        entityHeight = entity == null ? 2.0D : entity.getBbHeight();
    }

    /**
     * AbstractPathJob constructor.
     *
     * @param world            the world within which to path.
     * @param start            the start position from which to path from.
     * @param startRestriction start of restricted area.
     * @param endRestriction   end of restricted area.
     * @param range            range^2 is used as cap for visited node count
     * @param hardRestriction  if <code>true</code> start has to be inside the restricted area (otherwise the search immidiately finishes) -
     *                         node visits outside the area are not allowed, isAtDestination is called on every node, if <code>false</code>
     *                         restricted area only applies to calling isAtDestination thus searching outside area is allowed
     * @param result           path result.
     * @param entity           the entity.
     */
    public AbstractPathJob(
      final Level world,
      final BlockPos start,
      final BlockPos startRestriction,
      final BlockPos endRestriction,
      final int range,
      final boolean hardRestriction,
      final PathResult result,
      final LivingEntity entity,
      final AbstractAdvancedPathNavigate.RestrictionType restrictionType)
    {
        this(world, start, startRestriction, endRestriction, range, Vec3i.ZERO, hardRestriction, result, entity, restrictionType);
    }

    /**
     * AbstractPathJob constructor.
     *
     * @param world            the world within which to path.
     * @param start            the start position from which to path from.
     * @param startRestriction start of restricted area.
     * @param endRestriction   end of restricted area.
     * @param range            range^2 is used as cap for visited node count
     * @param grow             adjustment for restricted area, can be either shrink or grow, is applied in both of xz directions after
     *                         getting min/max box values
     * @param hardRestriction  if <code>true</code> start has to be inside the restricted area (otherwise the search immidiately finishes) -
     *                         node visits outside the area are not allowed, isAtDestination is called on every node, if <code>false</code>
     *                         restricted area only applies to calling isAtDestination thus searching outside area is allowed
     * @param result           path result.
     * @param entity           the entity.
     */
    public AbstractPathJob(
      final Level world,
      @NotNull final BlockPos start,
      final BlockPos startRestriction,
      final BlockPos endRestriction,
      final int range,
      final Vec3i grow,
      final boolean hardRestriction,
      final PathResult result,
      final LivingEntity entity,
      final AbstractAdvancedPathNavigate.RestrictionType restrictionType)
    {
        this.minX = Math.min(startRestriction.getX(), endRestriction.getX()) - grow.getX();
        this.minZ = Math.min(startRestriction.getZ(), endRestriction.getZ()) - grow.getZ();
        this.maxX = Math.max(startRestriction.getX(), endRestriction.getX()) + grow.getX();
        this.maxZ = Math.max(startRestriction.getZ(), endRestriction.getZ()) + grow.getZ();
        this.minY = Math.min(startRestriction.getY(), endRestriction.getY()) - grow.getY();
        this.maxY = Math.max(startRestriction.getY(), endRestriction.getY()) + grow.getY();

        this.restrictionType = restrictionType;
        this.hardXzRestriction = hardRestriction;

        this.world = new ChunkCache(world, new BlockPos(minX, world.getMinBuildHeight(), minZ), new BlockPos(maxX, world.getMaxBuildHeight(), maxZ), range, world.dimensionType());

        this.start = start.immutable();
        cachedBlockLookup = new CachingBlockLookup(start, this.world);
        this.maxRange = range;

        this.result = result;
        result.setJob(this);

        this.allowJumpPointSearchTypeWalk = false;

        if (entity != null && !trackingMap.isEmpty() && trackingMap.containsValue(entity.getUUID()))
        {
            debugDrawEnabled = true;
            debugNodesVisited = new HashSet<>();
            debugNodesNotVisited = new HashSet<>();
            debugNodesPath = new HashSet<>();
        }
        this.entity = new WeakReference<>(entity);
        diagnosticVerbosity = CitizenAIDiagnostics.isSelected(entity)
          ? MineColonies.getConfig().getServer().pathfindingDebugVerbosity.get() : 0;
        entityHeight = entity == null ? 2.0D : entity.getBbHeight();
    }

    /**
     * Sync the path of a given mob to the client.
     *
     * @param mob the tracked mob.
     */
    public void synchToClient(final LivingEntity mob)
    {
        if (!debugDrawEnabled || trackingMap.isEmpty()) return;
        for (final Iterator<Map.Entry<Player, UUID>> iter = trackingMap.entrySet().iterator(); iter.hasNext(); )
        {
            final Map.Entry<Player, UUID> entry = iter.next();
            if (entry.getKey().isRemoved())
            {
                iter.remove();
            }
            else if (entry.getValue().equals(mob.getUUID()))
            {
                Network.getNetwork().sendToPlayer(new SyncPathMessage(debugNodesVisited, debugNodesNotVisited, debugNodesPath), (ServerPlayer) entry.getKey());
            }
        }
    }

    /**
     * Set the set of reached blocks to the client.
     *
     * @param reached the reached blocks.
     * @param mob     the tracked mob.
     */
    public static void synchToClient(final HashSet<BlockPos> reached, final Mob mob)
    {
        if (reached.isEmpty())
        {
            return;
        }

        for (final Map.Entry<Player, UUID> entry : trackingMap.entrySet())
        {
            if (entry.getValue().equals(mob.getUUID()))
            {
                Network.getNetwork().sendToPlayer(new SyncPathReachedMessage(reached), (ServerPlayer) entry.getKey());
            }
        }
    }

    protected boolean onLadderGoingUp(@NotNull final MNode currentNode, @NotNull final BlockPos dPos)
    {
        return currentNode.isLadder() && (dPos.getY() >= 0 || dPos.getX() != 0 || dPos.getZ() != 0);
    }

    /**
     * @return true if a restricted area has been defined.
     */
    public boolean isRestricted()
    {
        return restrictionType != AbstractAdvancedPathNavigate.RestrictionType.NONE;
    }

    /**
     * Generates a good path starting location for the entity to path from, correcting for the following conditions. - Being in water: pathfinding in water occurs along the
     * surface; adjusts position to surface. - Being in a fence space: finds correct adjacent position which is not a fence space, to prevent starting path. from within the fence
     * block.
     *
     * @param entity Entity for the pathfinding operation.
     * @return ChunkCoordinates for starting location.
     */
    public static BlockPos prepareStart(@NotNull final LivingEntity entity)
    {
        @NotNull BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(Mth.floor(entity.getX()),
          Mth.floor(entity.getY()),
          Mth.floor(entity.getZ()));
        final Level level = entity.level();
        BlockState bs = level.getBlockState(pos);
        // 1 Up when we're standing within this collision shape
        final VoxelShape collisionShape = bs.getCollisionShape(level, pos);
        final boolean isFineToStandIn = canStandInSolidBlock(bs);
        if (bs.blocksMotion() && !isFineToStandIn && collisionShape.max(Direction.Axis.Y) > 0)
        {
            final double relPosX = entity.getX() - Mth.floor(entity.getX());
            final double relPosZ = entity.getZ() - Mth.floor(entity.getZ());

            for (final AABB box : collisionShape.toAabbs())
            {
                if (relPosX >= box.minX && relPosX <= box.maxX
                      && relPosZ >= box.minZ && relPosZ <= box.maxZ
                      && box.maxY > 0)
                {
                    pos.set(pos.getX(), pos.getY() + 1, pos.getZ());
                    bs = level.getBlockState(pos);
                    break;
                }
            }
        }

        BlockState down = level.getBlockState(pos.below());
        while (canStandInSolidBlock(bs) && down.getCollisionShape(level, pos.below()).isEmpty()
                 && !com.minecolonies.fabric.compat.FabricVanillaCompat.isLadder(down, level, pos.below(), entity)
                 && down.getFluidState().isEmpty())
        {
            // Opacity is unrelated to physical support: Domum timber frames, glass,
            // slabs and closed trapdoors must not project the start through a floor.
            // Sweep the whole body so a mob supported at a platform edge also keeps
            // its elevation even when the block directly below its center is air.
            final AABB descent = entity.getBoundingBox()
                                   .move(0.0D, pos.getY() - entity.getY(), 0.0D)
                                   .expandTowards(0.0D, -1.0D, 0.0D);
            if (!level.noCollision(entity, descent))
            {
                break;
            }

            pos.move(Direction.DOWN, 1);
            bs = down;
            down = level.getBlockState(pos.below());

            if (pos.getY() < entity.getCommandSenderWorld().getMinBuildHeight())
            {
                return entity.blockPosition();
            }
        }

        final Block b = bs.getBlock();

        if (entity.isInWater())
        {
            while (!bs.getFluidState().isEmpty())
            {
                pos.set(pos.getX(), pos.getY() + 1, pos.getZ());
                bs = level.getBlockState(pos);
            }
        }
        else if (b instanceof FenceBlock || b instanceof WallBlock || b instanceof AbstractBlockMinecoloniesDefault || (bs.blocksMotion() && !canStandInSolidBlock(bs)))
        {
            //Push away from fence
            final double dX = entity.getX() - Math.floor(entity.getX());
            final double dZ = entity.getZ() - Math.floor(entity.getZ());

            if (dX < HALF_A_BLOCK && dZ < HALF_A_BLOCK)
            {
                if (dZ < dX)
                {
                    pos.set(pos.getX(), pos.getY(), pos.getZ() - 1);
                }
                else
                {
                    pos.set(pos.getX() - 1, pos.getY(), pos.getZ());
                }
            }
            else
            {
                if (dZ > dX)
                {
                    pos.set(pos.getX(), pos.getY(), pos.getZ() + 1);
                }
                else
                {
                    pos.set(pos.getX() + 1, pos.getY(), pos.getZ());
                }
            }
        }

        return pos.immutable();
    }

    /**
     * Check if this a valid state to stand in.
     *
     * @param state the state to check.
     * @return true if so.
     */
    private static boolean canStandInSolidBlock(final BlockState state)
    {
        return state.getBlock() instanceof DoorBlock || state.getBlock() instanceof TrapDoorBlock || (state.getBlock() instanceof PanelBlock && state.getValue(PanelBlock.OPEN))
                 || !state.canOcclude();
    }

    /**
     * Sets the direction where the ladder is facing.
     *
     * @param world the world in.
     * @param pos   the position.
     * @param p     the path.
     */
    private static void setLadderFacing(@NotNull final LevelReader world, final BlockPos pos, @NotNull final PathPointExtended p)
    {
        final BlockState state = world.getBlockState(pos);
        final Block block = state.getBlock();
        if (block instanceof VineBlock)
        {
            if (state.getValue(VineBlock.SOUTH))
            {
                p.setLadderFacing(Direction.NORTH);
            }
            else if (state.getValue(VineBlock.WEST))
            {
                p.setLadderFacing(Direction.EAST);
            }
            else if (state.getValue(VineBlock.NORTH))
            {
                p.setLadderFacing(Direction.SOUTH);
            }
            else if (state.getValue(VineBlock.EAST))
            {
                p.setLadderFacing(Direction.WEST);
            }
        }
        else if (block instanceof LadderBlock)
        {
            p.setLadderFacing(state.getValue(LadderBlock.FACING));
        }
        else
        {
            p.setLadderFacing(Direction.UP);
        }
    }

    /**
     * Checks if entity is on a ladder.
     *
     * @param node       the path node.
     * @param nextInPath the next path point.
     * @param pos        the position.
     * @return true if on a ladder.
     */
    private static boolean onALadder(@NotNull final MNode node, @Nullable final MNode nextInPath, @NotNull final BlockPos pos)
    {
        return nextInPath != null && node.isLadder()
                 &&
                 (nextInPath.pos.getX() == pos.getX() && nextInPath.pos.getZ() == pos.getZ());
    }

    /**
     * Compute the cost (immediate 'g' value) of moving from the parent space to the new space.
     *
     * @param dPos       The delta from the parent to the new space; assumes dx,dy,dz in range of [-1..1].
     * @param isSwimming true is the current node would require the citizen to swim.
     * @param onPath     checks if the node is on a path.
     * @param onRails    checks if the node is a rail block.
     * @param railsExit  the exit of the rails.
     * @param blockPos   the position.
     * @param swimStart  if its the swim start.
     * @return cost to move from the parent to the new position.
     */
    protected double computeCost(
      @NotNull final BlockPos dPos,
      final boolean isSwimming,
      final boolean onPath,
      final boolean onRails,
      final boolean railsExit,
      final boolean swimStart,
      final boolean corner,
      final BlockState state,
      final BlockPos blockPos)
    {
        double cost = Math.sqrt(dPos.getX() * dPos.getX() + dPos.getZ() * dPos.getZ());

        if (dPos.getY() != 0 && !(Math.abs(dPos.getY()) <= 1 && state.getBlock() instanceof StairBlock))
        {
            if (dPos.getY() > 0 && pathingOptions.jumpCost != 1)
            {
                cost *= pathingOptions.jumpCost * Math.abs(dPos.getY());
            }
            else if (pathingOptions.dropCost != 1)
            {
                cost *= pathingOptions.dropCost * Math.abs(dPos.getY());
            }
        }

        if (state.hasProperty(BlockStateProperties.OPEN))
        {
            cost *= pathingOptions.traverseToggleAbleCost;
        }

        if (onPath)
        {
            cost *= pathingOptions.onPathCost;
        }

        if (onRails)
        {
            cost *= pathingOptions.onRailCost;
        }

        if (railsExit)
        {
            cost *= pathingOptions.railsExitCost;
        }

        if (state.getBlock() instanceof VineBlock)
        {
            cost *= pathingOptions.vineCost;
        }

        if (isSwimming)
        {
            if (swimStart)
            {
                cost *= pathingOptions.swimCostEnter;
            }
            else
            {
                cost *= pathingOptions.swimCost;
            }
        }

        return cost;
    }

    private static boolean nodeClosed(@Nullable final MNode node)
    {
        return node != null && node.isClosed();
    }

    @Override
    public PathResult getResult()
    {
        return result;
    }

    /** @return the prepared search origin, which may differ from the entity's feet position. */
    public final BlockPos getStart()
    {
        return start;
    }

    public final long getCalculationNanos() { return calculationNanos; }

    protected final boolean isVerboseEnabled() { return diagnosticVerbosity > DEBUG_VERBOSITY_NONE; }

    @Override
    public PathingOptions getPathingOptions()
    {
        return pathingOptions;
    }

    /**
     * Callable method for initiating asynchronous task.
     *
     * @return path to follow or null.
     */
    @Override
    public final Path call()
    {
        // A synchronous nested search must not reset its caller's open set.
        final SearchBuffers local = BUFFERS.get();
        scratch = local.busy ? new SearchBuffers() : local;
        scratch.busy = true;
        final boolean metricsEnabled = MinecoloniesAIMetrics.isEnabled();
        final long startNanos = System.nanoTime();
        Path path = null;
        try
        {
            path = search();
            return path;
        }
        catch (final Exception e)
        {
            // Log everything, so exceptions of the pathfinding-thread show in Log
            Log.getLogger().warn("Pathfinding Exception", e);
        }
        finally
        {
            scratch.release();
            scratch = null;
            cachedBlockLookup = null;
            world = null;
            calculationNanos = System.nanoTime() - startNanos;
            if (metricsEnabled)
            {
                MinecoloniesAIMetrics.recordPathJobCompleted(calculationNanos,
                  totalNodesVisited,
                  totalNodesAdded,
                  path == null ? 0 : path.getNodeCount());
            }
        }

        return null;
    }

    /**
     * Perform the search.
     *
     * @return Path of a path to the given location, a best-effort, or null.
     */
    @Nullable
    protected Path search()
    {
        MNode bestNode = getAndSetupStartNode();
        boolean reachedDestination = false;

        double bestNodeResultScore = Double.MAX_VALUE;

        while (!scratch.open.isEmpty())
        {
            if (Thread.currentThread().isInterrupted())
            {
                return null;
            }

            final MNode currentNode = scratch.open.poll();

            totalNodesVisited++;

            // Limiting max amount of nodes mapped
            if (totalNodesVisited > (long) maxRange * maxRange)
            {
                break;
            }
            currentNode.setCounterVisited(totalNodesVisited);

            handleDebugOptions(currentNode);
            currentNode.setClosed();

            final BlockPos floor = scratch.floor.setWithOffset(currentNode.pos, Direction.DOWN);
            final boolean isViablePosition = isInRestrictedArea(currentNode.pos)
                                               && SurfaceType.getSurfaceType(world, world.getBlockState(floor), floor, pathingOptions) == SurfaceType.WALKABLE;
            if (isViablePosition && isAtDestination(currentNode))
            {
                bestNode = currentNode;
                reachedDestination = true;
                break;
            }

            //  If this is the closest node to our destination, treat it as our best node
            final double nodeResultScore =
              getNodeResultScore(currentNode);
            if (isViablePosition && nodeResultScore < bestNodeResultScore && !currentNode.isCornerNode())
            {
                bestNode = currentNode;
                bestNodeResultScore = nodeResultScore;
            }

            // if xz soft-restricted we can walk outside the restricted area to be able to find ways around back to the area
            if (!hardXzRestriction || isViablePosition)
            {
                walkCurrentNode(currentNode);
            }
        }

        result.setPathReachesDestination(reachedDestination);
        return finalizePath(bestNode, reachedDestination);
    }

    private void handleDebugOptions(final MNode currentNode)
    {
        if (debugDrawEnabled)
        {
            addNodeToDebug(currentNode);
        }

        if (diagnosticVerbosity >= DEBUG_VERBOSITY_FULL)
        {
            Log.getLogger().info(String.format("Examining node [%d,%d,%d] ; g=%f ; f=%f",
              currentNode.pos.getX(), currentNode.pos.getY(), currentNode.pos.getZ(), currentNode.getCost(), currentNode.getScore()));
        }
    }

    private void addNodeToDebug(final MNode currentNode)
    {
        debugNodesNotVisited.remove(currentNode);
        debugNodesVisited.add(currentNode);
    }

    private void addPathNodeToDebug(final MNode node)
    {
        debugNodesVisited.remove(node);
        debugNodesPath.add(node);
    }

    private void walkCurrentNode(@NotNull final MNode currentNode)
    {
        cachedBlockLookup.resetToNextPos(currentNode.pos);

        BlockPos dPos = BLOCKPOS_IDENTITY;
        if (currentNode.parent != null)
        {
            dPos = scratch.move.set(currentNode.pos.getX() - currentNode.parent.pos.getX(),
              currentNode.pos.getY() - currentNode.parent.pos.getY(), currentNode.pos.getZ() - currentNode.parent.pos.getZ());
        }

        //  On a ladder, we can go 1 straight-up
        if (onLadderGoingUp(currentNode, dPos))
        {
            walk(currentNode, BLOCKPOS_UP);
        }

        //  We can also go down 1, if the lower block is a ladder
        if (onLadderGoingDown(currentNode, dPos))
        {
            walk(currentNode, BLOCKPOS_DOWN);
        }

        // Only explore downwards when dropping
        if (currentNode.isCornerNode() && (currentNode.parent == null || !currentNode.parent.pos.equals(currentNode.pos.below())))
        {
            walk(currentNode, BLOCKPOS_DOWN);
            return;
        }

        // Walk downwards node if passable
        final BlockPos below = scratch.floor.setWithOffset(currentNode.pos, Direction.DOWN);
        if (!currentNode.isSwimming() && isLiquid(cachedBlockLookup.getBlockState(below)) && isPassable(below, false, currentNode.parent))
        {
            walk(currentNode, BLOCKPOS_DOWN);
        }

        // N
        if (dPos.getZ() <= 0)
        {
            walk(currentNode, BLOCKPOS_NORTH);
        }

        // E
        if (dPos.getX() >= 0)
        {
            walk(currentNode, BLOCKPOS_EAST);
        }

        // S
        if (dPos.getZ() >= 0)
        {
            walk(currentNode, BLOCKPOS_SOUTH);
        }

        // W
        if (dPos.getX() <= 0)
        {
            walk(currentNode, BLOCKPOS_WEST);
        }
    }

    protected boolean onLadderGoingDown(@NotNull final MNode currentNode, @NotNull final BlockPos dPos)
    {
        return (dPos.getY() <= 0 || dPos.getX() != 0 || dPos.getZ() != 0) && isLadder(scratch.floor.setWithOffset(currentNode.pos, Direction.DOWN));
    }

    @NotNull
    private MNode getAndSetupStartNode()
    {
        @NotNull final MNode startNode = new MNode(start,
          computeHeuristic(start));

        if (isLadder(start))
        {
            startNode.setLadder();
        }
        else if (isLiquid(world.getBlockState(start.below())))
        {
            startNode.setSwimming();
        }

        startNode.setOnRails(pathingOptions.canUseRails() && world.getBlockState(start).getBlock() instanceof BaseRailBlock);

        scratch.open.offer(startNode);
        scratch.visited.put(start.asLong(), startNode);

        ++totalNodesAdded;

        return startNode;
    }

    /**
     * Check if this is a liquid state for swimming.
     *
     * @param state the state to check.
     * @return true if so.
     */
    public boolean isLiquid(final BlockState state)
    {
        return state.liquid() || (!state.blocksMotion() && !state.getFluidState().isEmpty());
    }

    /**
     * Generate the path to the target node.
     *
     * @param targetNode the node to path to.
     * @param reachedDestination whether the search accepted this node.
     * @return the path.
     */
    @NotNull
    private Path finalizePath(final MNode targetNode, final boolean reachedDestination)
    {
        //  Compute length of path, since we need to allocate an array.  This is cheaper/faster than building a List
        //  and converting it.  Yes, we have targetNode.steps, but I do not want to rely on that being accurate (I might
        //  fudge that value later on for cutoff purposes
        int pathLength = 1;
        int railsLength = 0;
        @Nullable MNode node = targetNode;
        while (node.parent != null)
        {
            ++pathLength;
            if (node.isOnRails())
            {
                ++railsLength;
            }
            node = node.parent;
        }

        @NotNull final Node[] points = new Node[pathLength];
        points[0] = new PathPointExtended(node.pos);
        if (debugDrawEnabled)
        {
            addPathNodeToDebug(node);
        }


        final int minimumRails = MineColonies.getConfig().getServer().minimumRailsToPath.get();
        @Nullable MNode nextInPath = null;
        @Nullable Node next = null;
        node = targetNode;
        while (node.parent != null)
        {
            if (debugDrawEnabled)
            {
                addPathNodeToDebug(node);
            }

            --pathLength;

            @NotNull final BlockPos pos = node.pos;

            @NotNull final PathPointExtended p = new PathPointExtended(pos);
            if (railsLength >= minimumRails)
            {
                p.setOnRails(node.isOnRails());
                if (p.isOnRails() && (!node.parent.isOnRails() || node.parent.parent == null))
                {
                    p.setRailsEntry();
                }
                else if (p.isOnRails() && points.length > pathLength + 1)
                {
                    final PathPointExtended point = ((PathPointExtended) points[pathLength + 1]);
                    if (!point.isOnRails())
                    {
                        point.setRailsExit();
                    }
                }
            }

            //  Climbing on a ladder?
            if (nextInPath != null && onALadder(node, nextInPath, pos))
            {
                p.setOnLadder(true);
                if (nextInPath.pos.getY() > pos.getY())
                {
                    //  We only care about facing if going up
                    //In the case of BlockVines (Which does not have Direction) we have to check the metadata of the vines... bitwise...
                    setLadderFacing(world, pos, p);
                }
            }
            else if (onALadder(node.parent, node.parent, pos))
            {
                p.setOnLadder(true);
            }

            if (next != null)
            {
                next.cameFrom = p;
            }
            next = p;
            points[pathLength] = p;

            nextInPath = node;
            node = node.parent;
        }

        // Destination predicates for wandering and patrols sample randomness.
        // Tree and pond searches can also change their result while checking.
        doDebugPrinting(points, reachedDestination);

        return new Path(Arrays.asList(points), getPathTargetPos(targetNode), reachedDestination);
    }

    /**
     * Creates the path for the given points
     *
     * @param finalNode
     * @return
     */
    protected BlockPos getPathTargetPos(final MNode finalNode)
    {
        return finalNode.pos;
    }

    /**
     * Turns on debug printing.
     *
     * @param points the points to print.
     */
    private void doDebugPrinting(@NotNull final Node[] points, final boolean reachesGoal)
    {
        if (isVerboseEnabled())
        {
            Log.getLogger().info("Path search outcome={} nodes={} visited={} added={}",
              reachesGoal ? "REACHABLE" : this instanceof PathJobRandomPos ? "WANDER"
                : points.length <= 1 ? "NO_PROGRESS" : "PARTIAL",
              points.length, totalNodesVisited, totalNodesAdded);

            if (diagnosticVerbosity >= DEBUG_VERBOSITY_FULL)
            {
                for (@NotNull final Node p : points)
                {
                    Log.getLogger().info("Step: [{},{},{}]", p.x, p.y, p.z);
                }
            }
        }
    }

    /**
     * Compute the heuristic cost ('h' value) of a given position x,y,z.
     * <p>
     * Returning a value of 0 performs a breadth-first search. Returning a value less than actual possible cost to goal guarantees shortest path, but at computational expense.
     * Returning a value exactly equal to the cost to the goal guarantees shortest path and least expense (but generally. only works when path is straight and unblocked). Returning
     * a value greater than the actual cost to goal produces good, but not perfect paths, and is fast. Returning a very high value (such that 'h' is very high relative to 'g') then
     * only 'h' (the heuristic) matters as the search will be a very fast greedy best-first-search, ignoring cost weighting and distance.
     *
     * @param pos Position to compute heuristic from.
     * @return the heuristic.
     */
    protected abstract double computeHeuristic(BlockPos pos);

    /**
     * Return true if the given node is a viable final destination, and the path should generate to here.
     *
     * @param n Node to test.
     * @return true if the node is a viable destination.
     */
    protected abstract boolean isAtDestination(MNode n);

    /**
     * Compute a 'result score' for the Node; if no destination is determined, the node that had the highest 'result' score is used.
     *
     * @param n Node to test.
     * @return score for the node.
     */
    protected abstract double getNodeResultScore(MNode n);

    /**
     * "Walk" from the parent in the direction specified by the delta, determining the new x,y,z position for such a move and adding or updating a node, as appropriate.
     *
     * @param parent Node being walked from.
     * @param dPos   Delta from parent, expected in range of [-1..1].
     * @return true if a node was added or updated when attempting to move in the given direction.
     */
    protected final boolean walk(@NotNull final MNode parent, @NotNull BlockPos dPos)
    {
        BlockPos pos = scratch.candidate.setWithOffset(parent.pos, dPos);

        //  Can we traverse into this node?  Fix the y up
        final int newY = getGroundHeight(parent, pos);

        if (newY < world.getMinBuildHeight() || newY >= world.getMaxBuildHeight())
        {
            return false;
        }

        boolean corner = false;
        if (pos.getY() != newY)
        {
            if (parent.isCornerNode() && (dPos.getX() != 0 || dPos.getZ() != 0))
            {
                return false;
            }

            // if the new position is above the current node, we're taking the node directly above
            if (!parent.isCornerNode() && newY - parent.pos.getY() > 0 && (parent.parent == null || !parent.parent.pos.equals(parent.pos.offset(new BlockPos(0,
              newY - pos.getY(),
              0)))))
            {
                dPos = new BlockPos(0, newY - pos.getY(), 0);
                pos = parent.pos.offset(dPos);
                corner = true;
            }
            // If we're going down, take the air-corner before going to the lower node
            else if (!parent.isCornerNode() && newY - parent.pos.getY() < 0 && (dPos.getX() != 0 || dPos.getZ() != 0) && (parent.parent == null || !parent.pos.below()
              .equals(parent.parent.pos)))
            {
                dPos = new BlockPos(dPos.getX(), 0, dPos.getZ());
                pos = parent.pos.offset(dPos);
                corner = true;
            }
            // Fix up normal y
            else
            {
                dPos = dPos.offset(0, newY - pos.getY(), 0);
                pos = new BlockPos(pos.getX(), newY, pos.getZ());
            }
        }

        final long nodeKey = pos.asLong();
        MNode node = scratch.visited.get(nodeKey);
        if (nodeClosed(node))
        {
            //  Early out on closed nodes (closed = expanded from)
            return false;
        }

        final BlockPos floor = scratch.floor.setWithOffset(pos, Direction.DOWN);
        final BlockState floorState = cachedBlockLookup.getBlockState(floor);
        final boolean isSwimming = node == null ? SurfaceType.isWater(world, floor, floorState, null) : node.isSwimming();

        if (isSwimming && !pathingOptions.canSwim())
        {
            return false;
        }

        final boolean swimStart = isSwimming && !parent.isSwimming();
        final BlockState state = cachedBlockLookup.getBlockState(pos);
        final boolean onRoad = WorkerUtil.isPathBlock(floorState.getBlock());
        final boolean onRails = pathingOptions.canUseRails() && (corner ? floorState : state).getBlock() instanceof BaseRailBlock;
        final boolean railsExit = !onRails && parent != null && parent.isOnRails();
        //  Cost may have changed due to a jump up or drop
        double stepCost = computeCost(dPos, isSwimming, onRoad, onRails, railsExit, swimStart, corner, state, pos);
        stepCost = calcAdditionalCost(stepCost, parent, pos, state);

        final double heuristic = computeHeuristic(pos);
        final double cost = parent.getCost() + stepCost;
        final double score = cost + heuristic;

        if (node == null)
        {
            node = createNode(parent, pos, nodeKey, isSwimming, heuristic, cost, score);
            node.setOnRails(onRails);
            node.setCornerNode(corner);
        }
        else if (updateCurrentNode(parent, node, heuristic, cost, score))
        {
            return false;
        }

        scratch.open.offer(node);

        //  Jump Point Search-ish optimization:
        // If this node was a (heuristic-based) improvement on our parent,
        // lets go another step in the same direction...
        performJumpPointSearch(parent, dPos, node);

        return true;
    }

    /**
     * Calculates additional costs if needed for node
     *
     * @param stepCost
     * @param parent
     * @param pos
     * @param state
     * @return
     */
    protected double calcAdditionalCost(final double stepCost, final MNode parent, final BlockPos pos, final BlockState state)
    {
        final int dX = pos.getX() - parent.pos.getX();
        final int dZ = pos.getZ() - parent.pos.getZ();
        if (dX == 0 && dZ == 0)
        {
            return stepCost;
        }

        final BlockState below = cachedBlockLookup.getBlockState(pos.getX(), pos.getY() - 1, pos.getZ());
        final BlockState parentState = cachedBlockLookup.getBlockState(parent.pos);
        final BlockState parentBelow = cachedBlockLookup.getBlockState(parent.pos.getX(), parent.pos.getY() - 1, parent.pos.getZ());
        return stepCost
                 + getFacingCost(state, dX, dZ)
                 + getFacingCost(below, dX, dZ)
                 + getFacingCost(parentState, dX, dZ)
                 + getFacingCost(parentBelow, dX, dZ);
    }

    /**
     * Penalizes crossing a horizontal directional block perpendicular to its facing.
     *
     * @param state block being crossed.
     * @param dX movement on the X axis.
     * @param dZ movement on the Z axis.
     * @return the added cost.
     */
    private double getFacingCost(final BlockState state, final int dX, final int dZ)
    {
        if (state.hasProperty(HorizontalDirectionalBlock.FACING))
        {
            final Direction facing = state.getValue(HorizontalDirectionalBlock.FACING);
            if ((facing.getStepX() != 0 && dZ != 0) || (facing.getStepZ() != 0 && dX != 0))
            {
                return pathingOptions.badDirectionCost;
            }
        }
        return 0.0D;
    }

    private void performJumpPointSearch(@NotNull final MNode parent, @NotNull final BlockPos dPos, @NotNull final MNode node)
    {
        if (allowJumpPointSearchTypeWalk && node.getHeuristic() <= parent.getHeuristic())
        {
            walk(node, dPos);
        }
    }

    @NotNull
    private MNode createNode(
      final MNode parent, @NotNull final BlockPos pos, final long nodeKey,
      final boolean isSwimming, final double heuristic, final double cost, final double score)
    {
        final MNode node;
        node = new MNode(parent, pos, cost, heuristic, score);
        scratch.visited.put(nodeKey, node);
        if (debugDrawEnabled)
        {
            debugNodesNotVisited.add(node);
        }

        if (isLadder(pos))
        {
            node.setLadder();
        }

        if (isSwimming)
        {
            node.setSwimming();
        }

        totalNodesAdded++;
        node.setCounterAdded(totalNodesAdded);
        return node;
    }

    private boolean updateCurrentNode(@NotNull final MNode parent, @NotNull final MNode node, final double heuristic, final double cost, final double score)
    {
        //  This node already exists
        if (score >= node.getScore())
        {
            return true;
        }

        if (!scratch.open.remove(node))
        {
            return true;
        }

        node.parent = parent;
        node.setSteps(parent.getSteps() + 1);
        node.setCost(cost);
        node.setHeuristic(heuristic);
        node.setScore(score);
        return false;
    }

    /**
     * Get the height of the ground at the given x,z coordinate, within 1 step of y.
     *
     * @param parent parent node.
     * @param pos    coordinate of block.
     * @return y height of first open, viable block above ground, or -1 if blocked or too far a drop.
     */
    protected int getGroundHeight(final MNode parent, @NotNull final BlockPos pos)
    {
        final BlockPos head = scratch.head.setWithOffset(pos, Direction.UP);
        final BlockState headState = cachedBlockLookup.getBlockState(head);
        if (isLiquid(headState))
        {
            return INVALID_HEIGHT;
        }
        //  Check (y+1) first, as it's always needed, either for the upper body (level),
        //  lower body (headroom drop) or lower body (jump up)
        final BlockState target = cachedBlockLookup.getBlockState(pos);
        // A liquid with an empty collision shape can otherwise be accepted
        // as ordinary air over a solid floor, including a single block of lava.
        if (isLiquid(target) && (!pathingOptions.canSwim() || !SurfaceType.isWater(world, pos, target, target.getFluidState())))
        {
            return INVALID_HEIGHT;
        }
        if (checkHeadBlock(parent, pos, target, head, headState))
        {
            return handleTargetNotPassable(parent, head, headState);
        }

        //  Now check the block we want to move to
        if (!isPassable(target, pos, parent, false))
        {
            return handleTargetNotPassable(parent, pos, target);
        }

        //  Do we have something to stand on in the target space?
        final BlockPos floor = scratch.floor.setWithOffset(pos, Direction.DOWN);
        final BlockState below = cachedBlockLookup.getBlockState(floor);
        final SurfaceType walkability = SurfaceType.getSurfaceType(world, below, floor, pathingOptions);
        if (walkability == SurfaceType.WALKABLE)
        {
            //  Level path
            return pos.getY();
        }
        else if (walkability == SurfaceType.NOT_PASSABLE)
        {
            return INVALID_HEIGHT;
        }

        return handleNotStanding(parent, pos, below);
    }

    private int handleNotStanding(@Nullable final MNode parent, @NotNull final BlockPos pos, @NotNull final BlockState below)
    {
        final BlockPos floor = scratch.floor.setWithOffset(pos, Direction.DOWN);
        if (isLiquid(below))
        {
            return pathingOptions.canSwim() && SurfaceType.isWater(world, floor, below, below.getFluidState()) ? pos.getY() : INVALID_HEIGHT;
        }

        if (isLadder(below.getBlock(), floor))
        {
            return pos.getY();
        }

        return checkDrop(parent, pos);
    }

    private int checkDrop(@Nullable final MNode parent, @NotNull final BlockPos pos)
    {
        if (!pathingOptions.canDrop() || parent == null || parent.isLadder()) return INVALID_HEIGHT;
        final BlockPos.MutableBlockPos floor = scratch.floor;
        if ((parent.pos.getX() != pos.getX() || parent.pos.getZ() != pos.getZ())
              && isPassable(floor.setWithOffset(parent.pos, Direction.DOWN), false, parent)
              && SurfaceType.getSurfaceType(world, cachedBlockLookup.getBlockState(floor), floor, pathingOptions) == SurfaceType.DROPABLE)
        {
            return INVALID_HEIGHT;
        }

        for (int i = 2; i <= 10; i++)
        {
            floor.set(pos.getX(), pos.getY() - i, pos.getZ());
            if (floor.getY() < world.getMinBuildHeight()) break;
            final BlockState below = cachedBlockLookup.getBlockState(floor);
            if (below.isAir()) continue;

            // The longer drop is only safe into water. In particular do not
            // bypass NOT_PASSABLE just because the landing block is a fluid.
            if (isLiquid(below))
            {
                return pathingOptions.canSwim() && SurfaceType.isWater(world, floor, below, below.getFluidState())
                         ? floor.getY() + 1 : INVALID_HEIGHT;
            }
            return i <= 3 && SurfaceType.getSurfaceType(world, below, floor, pathingOptions) == SurfaceType.WALKABLE
                     ? floor.getY() + 1 : INVALID_HEIGHT;
        }

        return INVALID_HEIGHT;
    }

    private int handleTargetNotPassable(@Nullable final MNode parent, @NotNull final BlockPos pos, @NotNull final BlockState target)
    {
        final boolean canJump = parent != null && !parent.isLadder() && !parent.isSwimming();
        //  Need to try jumping up one, if we can
        if (!canJump || SurfaceType.getSurfaceType(world, target, pos, pathingOptions) != SurfaceType.WALKABLE)
        {
            return INVALID_HEIGHT;
        }

        //  Check for headroom in the target space
        if (!isPassable(pos.above(2), false, parent))
        {
            final VoxelShape bb1 = cachedBlockLookup.getBlockState(pos).getCollisionShape(world, pos);
            final VoxelShape bb2 = cachedBlockLookup.getBlockState(pos.above(2)).getCollisionShape(world, pos.above(2));
            if ((pos.above(2).getY() + getStartY(bb2, 1)) - (pos.getY() + getEndY(bb1, 0)) < entityHeight)
            {
                return INVALID_HEIGHT;
            }
        }

        if (!canLeaveBlock(pos.above(2), parent, true))
        {
            return INVALID_HEIGHT;
        }

        //  Check for jump room from the origin space
        if (!isPassable(parent.pos.above(2), false, parent))
        {
            final VoxelShape bb1 = cachedBlockLookup.getBlockState(pos).getCollisionShape(world, pos);
            final VoxelShape bb2 = cachedBlockLookup.getBlockState(parent.pos.above(2)).getCollisionShape(world, parent.pos.above(2));
            if ((parent.pos.above(2).getY() + getStartY(bb2, 1)) - (pos.getY() + getEndY(bb1, 0)) < entityHeight)
            {
                return INVALID_HEIGHT;
            }
        }


        final BlockState parentBelow = cachedBlockLookup.getBlockState(parent.pos.below());
        final VoxelShape parentBB = parentBelow.getCollisionShape(world, parent.pos.below());

        double parentY = parentBB.max(Direction.Axis.Y);
        double parentMaxY = parentY + parent.pos.below().getY();
        final double targetMaxY = target.getCollisionShape(world, pos).max(Direction.Axis.Y) + pos.getY();
        if (targetMaxY - parentMaxY < MAX_JUMP_HEIGHT)
        {
            return pos.getY() + 1;
        }
        if (target.getBlock() instanceof StairBlock
              && parentY - HALF_A_BLOCK < MAX_JUMP_HEIGHT
              && target.getValue(StairBlock.HALF) == Half.BOTTOM
              && BlockPosUtil.getXZFacing(parent.pos, pos) == target.getValue(StairBlock.FACING))
        {
            return pos.getY() + 1;
        }
        return INVALID_HEIGHT;
    }

    private boolean checkHeadBlock(@Nullable final MNode parent, final BlockPos pos, final BlockState target,
                                   final BlockPos head, final BlockState headState)
    {
        if (!canLeaveBlock(head, parent, true)) return true;

        if (!isPassable(head, true, parent))
        {
            final BlockPos floor = scratch.floor.setWithOffset(pos, Direction.DOWN);
            final BlockState belowState = cachedBlockLookup.getBlockState(floor);
            final VoxelShape floorShape = isLiquid(belowState) ? Shapes.block() : belowState.getCollisionShape(world, floor);
            final double ceiling = head.getY() + getStartY(headState.getCollisionShape(world, head), 1);
            if (ceiling - (floor.getY() + getEndY(floorShape, 0)) + 1.0E-6D < entityHeight) return true;
            if (parent != null)
            {
                final BlockPos origin = parent.pos.below();
                final VoxelShape originShape = cachedBlockLookup.getBlockState(origin).getCollisionShape(world, origin);
                if (ceiling - (origin.getY() + getEndY(originShape, 0)) + 1.0E-6D < entityHeight) return true;
            }
        }

        // The extra clearance test can only reject a liquid cell. Dry air is
        // the common case and needs no second pair of collision shapes.
        if (parent == null || target.isAir()) return false;
        final VoxelShape shape = target.getCollisionShape(world, pos);
        final boolean low = shape.max(Direction.Axis.Y) < 1;
        final BlockState here = low ? target : cachedBlockLookup.getBlockState(pos.getX(), pos.getY() - 1, pos.getZ());
        if (!isLiquid(here)) return false;
        final BlockPos top = low ? head.above() : head;
        final VoxelShape ceilingShape = cachedBlockLookup.getBlockState(top).getCollisionShape(world, top);
        return (top.getY() + getStartY(ceilingShape, 1)) - (pos.getY() + getEndY(shape, 0)) + 1.0E-6D < entityHeight
                 && !isPassable(pos, false, parent);
    }

    /**
     * Get the start y of a voxelshape.
     *
     * @param bb  the voxelshape.
     * @param def the default if empty.
     * @return the start y.
     */
    private double getStartY(final VoxelShape bb, final int def)
    {
        return bb.isEmpty() ? def : bb.min(Direction.Axis.Y);
    }

    /**
     * Get the end y of a voxelshape.
     *
     * @param bb  the voxelshape.
     * @param def the default if empty.
     * @return the end y.
     */
    private double getEndY(final VoxelShape bb, final int def)
    {
        return bb.isEmpty() ? def : bb.max(Direction.Axis.Y);
    }

    /**
     * Is the space passable.
     *
     * @param block  the block we are checking.
     * @param parent the parent node.
     * @param head   the head position.
     * @return true if the block does not block movement.
     */
    protected boolean isPassable(@NotNull final BlockState block, final BlockPos pos, final MNode parent, final boolean head)
    {
        if (!canLeaveBlock(pos, parent, head))
        {
            return false;
        }

        if (!block.isAir())
        {
            final VoxelShape shape = block.getCollisionShape(world, pos);
            if (block.blocksMotion() && !(shape.isEmpty() || shape.max(Direction.Axis.Y) <= 0.1))
            {
                if (block.getBlock() instanceof TrapDoorBlock || block.getBlock() instanceof PanelBlock)
                {
                    BlockPos parentPos = parent == null ? start : parent.pos;
                    if (head)
                    {
                        parentPos = parentPos.above();
                    }
                    final BlockPos dir = pos.subtract(parentPos);
                    final Direction direction = BlockPosUtil.getXZFacing(parentPos, pos);
                    final Direction facing = block.getValue(TrapDoorBlock.FACING);

                    if (block.getBlock() instanceof PanelBlock && !block.getValue(PanelBlock.OPEN))
                    {
                        if (dir.getY() == 0)
                        {
                            return (head && block.getValue(PanelBlock.HALF) == Half.TOP);
                        }

                        if (head && dir.getY() == 1 && block.getValue(PanelBlock.HALF) == Half.TOP)
                        {
                            return true;
                        }

                        if (!head && dir.getY() == -1 && block.getValue(PanelBlock.HALF) == Half.BOTTOM)
                        {
                            return true;
                        }

                        return false;
                    }

                    // We can enter a space of a trapdoor if it's facing the same direction
                    if (direction == facing.getOpposite())
                    {
                        return true;
                    }

                    // We cannot enter a space of a trapdoor if its facing the opposite direction.
                    if (direction == facing)
                    {
                        return false;
                    }

                    return true;
                }
                else
                {
                    return pathingOptions.canEnterDoors() && (block.getBlock() instanceof DoorBlock || block.getBlock() instanceof FenceGateBlock)
                             || block.getBlock() instanceof AbstractBlockMinecoloniesConstructionTape
                             || block.getBlock() instanceof PressurePlateBlock
                             || block.getBlock() instanceof BlockDecorationController
                             || block.getBlock() instanceof SignBlock
                             || block.getBlock() instanceof AbstractBannerBlock;
                }
            }
            else if (block.getBlock() instanceof BaseFireBlock || block.getBlock() instanceof SweetBerryBushBlock || block.getBlock() instanceof PowderSnowBlock)
            {
                return false;
            }
            else
            {
                if (isLadder(block.getBlock(), pos))
                {
                    return true;
                }

                if (shape.isEmpty() || shape.max(Direction.Axis.Y) <= 0.1 && !isLiquid((block)) && (block.getBlock() != Blocks.SNOW || block.getValue(SnowLayerBlock.LAYERS) == 1))
                {
                    return true;
                }
                return false;
            }
        }

        return true;
    }

    protected boolean isPassable(final BlockPos pos, final boolean head, final MNode parent)
    {
        final BlockState state = cachedBlockLookup.getBlockState(pos);
        final VoxelShape shape = state.getCollisionShape(world, pos);
        if (shape.isEmpty() || shape.max(Direction.Axis.Y) <= 0.1)
        {
            return !head
                     || !(state.getBlock() instanceof WoolCarpetBlock || state.getBlock() instanceof FloatingCarpetBlock)
                     || isLadder(state.getBlock(), pos);
        }
        return isPassable(state, pos, parent, head);
    }

    /**
     * Check if we can leave the block at this pos.
     *
     * @param pos    the pos to go to.
     * @param parent the parent pos (to check if we can leave)
     * @return true if so.
     */
    private boolean canLeaveBlock(final BlockPos pos, final MNode parent, final boolean head)
    {
        final BlockPos origin = parent == null ? start : parent.pos;
        final BlockState parentBlock = cachedBlockLookup.getBlockState(origin.getX(), origin.getY() + (head ? 1 : 0), origin.getZ());
        if (parentBlock.getBlock() instanceof TrapDoorBlock || parentBlock.getBlock() instanceof PanelBlock)
        {
            final BlockPos parentPos = head ? origin.above() : origin;
            final BlockPos dir = pos.subtract(parentPos);
            if (!parentBlock.getValue(TrapDoorBlock.OPEN))
            {
                if (dir.getY() != 0)
                {
                    return (head && parentBlock.getValue(PanelBlock.HALF) == Half.TOP && dir.getY() < 0) || (!head && parentBlock.getValue(PanelBlock.HALF) == Half.BOTTOM
                                                                                                               && dir.getY() > 0);
                }
                return true;
            }
            if (dir.getX() != 0 || dir.getZ() != 0)
            {
                // Check if we can leave the current block, there might be a trapdoor or panel blocking us.
                final Direction direction = BlockPosUtil.getXZFacing(parentPos, pos);
                final Direction facing = parentBlock.getValue(TrapDoorBlock.FACING);
                if (direction == facing.getOpposite())
                {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * Is the block a ladder.
     *
     * @param block block to check.
     * @param pos   location of the block.
     * @return true if the block is a ladder.
     */
    protected boolean isLadder(@NotNull final Block block, final BlockPos pos)
    {
        return com.minecolonies.fabric.compat.FabricVanillaCompat.isLadder(this.cachedBlockLookup.getBlockState(pos), world, pos, entity.get()) && (block != Blocks.VINE || pathingOptions.canClimbVines());
    }

    protected boolean isLadder(final BlockPos pos)
    {
        return isLadder(cachedBlockLookup.getBlockState(pos).getBlock(), pos);
    }

    /**
     * Sets the pathing options
     *
     * @param pathingOptions the pathing options to set.
     */
    public void setPathingOptions(final PathingOptions pathingOptions)
    {
        this.pathingOptions.importFrom(pathingOptions);
    }

    /**
     * Check if in restricted area.
     *
     * @param pos the pos to check.
     * @return true if so.
     */
    public boolean isInRestrictedArea(final BlockPos pos)
    {
        if (restrictionType == AbstractAdvancedPathNavigate.RestrictionType.NONE)
        {
            return true;
        }

        final boolean isInXZ = pos.getX() <= maxX && pos.getZ() <= maxZ && pos.getZ() >= minZ && pos.getX() >= minX;
        if (!isInXZ)
        {
            return false;
        }

        if (restrictionType == AbstractAdvancedPathNavigate.RestrictionType.XZ)
        {
            return true;
        }
        return pos.getY() <= maxY && pos.getY() >= minY;
    }
}
