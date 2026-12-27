package com.minecolonies.coremod.entity.pathfinding.pathjobs;

import com.minecolonies.api.entity.pathfinding.AbstractAdvancedPathNavigate;
import com.minecolonies.api.entity.pathfinding.PathResult;
import com.minecolonies.api.entity.pathfinding.SurfaceType;
import com.minecolonies.api.util.Log;
import com.minecolonies.coremod.entity.pathfinding.MNode;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.concurrent.ThreadLocalRandom;


/**
 * Job that handles random pathing.
 */
public class PathJobRandomPos extends AbstractPathJob
{
    /**
     * Direction to walk to.
     */
    @NotNull
    protected final BlockPos destination;

    /**
     * Required avoidDistance.
     */
    protected final int minDistFromStart;

    /** Randomized once at submission. Workers never contend on a shared random source. */
    private final BlockPos aim;
    private int alternatives;
    private BlockPos fallback;

    /** Radius around the requested center, or -1 for a free or rectangular walk. */
    private final int maxDistToDest;

    /**
     * Prepares the PathJob for the path finding system.
     *
     * @param world    world the entity is in.
     * @param start    starting location.
     * @param minDistFromStart how far to move away.
     * @param range    max range to search.
     * @param entity   the entity.
     */
    public PathJobRandomPos(
      final Level world,
      @NotNull final BlockPos start,
      final int minDistFromStart,
      final int range,
      final LivingEntity entity)
    {
        super(world, start, start, range, new PathResult<PathJobRandomPos>(), entity);
        this.minDistFromStart = minDistFromStart;
        this.maxDistToDest = -1;
        this.aim = chooseHeading(this.start, minDistFromStart);
        this.destination = aim;
    }

    /**
     * Prepares the PathJob for the path finding system.
     *
     * @param world            world the entity is in.
     * @param start            starting location.
     * @param minDistFromStart how far to move away.
     * @param searchRange            max range to search.
     * @param entity           the entity.
     */
    public PathJobRandomPos(
      final Level world,
      @NotNull final BlockPos start,
      final int minDistFromStart,
      final int searchRange,
      final int maxDistToDest,
      final LivingEntity entity,
      @NotNull final BlockPos dest)
    {
        super(world, start, dest, searchRange, new PathResult<PathJobRandomPos>(), entity);
        this.maxDistToDest = maxDistToDest;
        this.destination = dest.immutable();
        this.aim = chooseInRadius(this.start, destination, maxDistToDest, minDistFromStart);
        this.minDistFromStart = reachableMinimum(this.start, aim, minDistFromStart);
    }

    /**
     * Prepares the PathJob for the path finding system.
     *
     * @param world    world the entity is in.
     * @param start    starting location.
     * @param minDistFromStart how far to move away.
     * @param range    max range to search.
     * @param entity   the entity.
     */
    public PathJobRandomPos(
      final Level world,
      @NotNull final BlockPos start,
      final int minDistFromStart,
      final int range,
      final LivingEntity entity,
      final BlockPos startRestriction,
      final BlockPos endRestriction,
      final AbstractAdvancedPathNavigate.RestrictionType restrictionType)
    {
        super(world, start, startRestriction, endRestriction, range, false, new PathResult<PathJobRandomPos>(), entity, restrictionType);

        this.maxDistToDest = -1;
        this.aim = restrictionType == AbstractAdvancedPathNavigate.RestrictionType.NONE
                     ? chooseHeading(this.start, minDistFromStart)
                     : chooseInRoom(this.start, startRestriction, endRestriction, minDistFromStart, restrictionType);
        this.destination = aim;
        this.minDistFromStart = reachableMinimum(this.start, aim, minDistFromStart);
    }

    private static BlockPos chooseHeading(final BlockPos start, final int minimum)
    {
        final ThreadLocalRandom random = ThreadLocalRandom.current();
        final double angle = random.nextDouble(2 * Math.PI);
        final double radius = minimum + 1.0 + random.nextDouble() * minimum * 0.35;
        return start.offset((int) Math.round(Math.cos(angle) * radius), 0, (int) Math.round(Math.sin(angle) * radius));
    }

    /** The requested stride can be larger than the entire room or patrol area. */
    private static int reachableMinimum(final BlockPos start, final BlockPos goal, final int minimum)
    {
        return Math.min(minimum, Math.max(0, (int) Math.ceil(Math.sqrt(start.distSqr(goal))) - 1));
    }

    private static BlockPos chooseInRadius(final BlockPos start, final BlockPos center, final int radius, final int minimum)
    {
        if (radius <= 1) return center;
        final ThreadLocalRandom random = ThreadLocalRandom.current();
        BlockPos best = center;
        for (int i = 0; i < 6; i++)
        {
            final double angle = random.nextDouble(2 * Math.PI);
            final double r = Math.sqrt(random.nextDouble()) * (radius - 0.75);
            final BlockPos sample = center.offset((int) Math.round(Math.cos(angle) * r), 0, (int) Math.round(Math.sin(angle) * r));
            final double distance = start.distSqr(sample);
            if (distance > (long) minimum * minimum) return sample;
            if (distance > start.distSqr(best)) best = sample;
        }
        return best;
    }

    private static BlockPos chooseInRoom(final BlockPos start, final BlockPos a, final BlockPos b, final int minimum,
      final AbstractAdvancedPathNavigate.RestrictionType type)
    {
        final int x0 = Math.min(a.getX(), b.getX());
        final int x1 = Math.max(a.getX(), b.getX());
        final int z0 = Math.min(a.getZ(), b.getZ());
        final int z1 = Math.max(a.getZ(), b.getZ());
        final int y = type == AbstractAdvancedPathNavigate.RestrictionType.XYZ
                        ? Math.max(Math.min(a.getY(), b.getY()), Math.min(start.getY(), Math.max(a.getY(), b.getY()))) : start.getY();
        final int x = Math.max(x0, Math.min(start.getX(), x1));
        final int z = Math.max(z0, Math.min(start.getZ(), z1));
        final int span = Math.max(1, minimum + 1);
        final ThreadLocalRandom random = ThreadLocalRandom.current();
        BlockPos best = start;
        for (int i = 0; i < 6; i++)
        {
            final BlockPos sample = new BlockPos(random.nextInt(Math.max(x - span, x0), Math.min(x + span, x1) + 1), y,
              random.nextInt(Math.max(z - span, z0), Math.min(z + span, z1) + 1));
            final double distance = start.distSqr(sample);
            if (distance > (long) minimum * minimum) return sample;
            if (distance > start.distSqr(best)) best = sample;
        }
        return best;
    }

    @Nullable
    @Override
    protected Path search()
    {
        if (isVerboseEnabled())
        {
            Log.getLogger().info(String.format("Pathfinding from [%d,%d,%d] in the direction of [%d,%d,%d]",
              start.getX(), start.getY(), start.getZ(), destination.getX(), destination.getY(), destination.getZ()));
        }

        return super.search();
    }

    @Override
    protected double computeHeuristic(@NotNull final BlockPos pos)
    {
        // The route only needs a safe wandering destination. Bias the open list toward the sampled point.
        return 1.5 * Math.sqrt(aim.distSqr(pos));
    }

    @Override
    protected boolean isAtDestination(@NotNull final MNode n)
    {
        // The base search has already checked the bounds and walkable ground. Avoid
        // water and hazards even when a raider is allowed to cross them on the way.
        if (n.isCornerNode() || n.isSwimming() || start.equals(n.pos)
              || (maxDistToDest >= 0 && destination.distSqr(n.pos) >= (long) maxDistToDest * maxDistToDest)) return false;
        if (getPathingOptions().canPassDanger())
        {
            final BlockPos floor = n.pos.below();
            if (SurfaceType.getSurfaceType(world, world.getBlockState(floor), floor) != SurfaceType.WALKABLE) return false;
        }
        fallback = n.pos;
        if (start.distSqr(n.pos) <= (long) minDistFromStart * minDistFromStart) return false;
        return aim.distSqr(n.pos) <= 1.0 || ++alternatives >= 8;
    }

    @Override
    protected double getNodeResultScore(@NotNull final MNode n)
    {
        return fallback == n.pos ? aim.distSqr(n.pos) : Double.POSITIVE_INFINITY;
    }
    
    /**
     * Checks if position and range match the given parameters
     *
     * @param range max dist to dest range
     * @param pos   dest to look from
     * @return
     */
    public boolean posAndRangeMatch(final int range, final BlockPos pos)
    {
        return destination != null && pos != null && range == maxDistToDest && destination.equals(pos);
    }
}
