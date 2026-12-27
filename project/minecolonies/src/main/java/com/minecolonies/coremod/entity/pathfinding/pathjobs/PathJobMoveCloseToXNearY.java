package com.minecolonies.coremod.entity.pathfinding.pathjobs;

import net.minecraft.util.Mth;
import com.minecolonies.api.entity.pathfinding.PathResult;
import com.minecolonies.api.entity.pathfinding.SurfaceType;
import com.minecolonies.coremod.entity.pathfinding.MNode;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;

/**
 * Finds a safe work position close to a target while preferring positions near a second point.
 */
public class PathJobMoveCloseToXNearY extends AbstractPathJob
{
    private final BlockPos desiredPosition;
    private final BlockPos nearbyPosition;
    private final int distanceToDesired;
    private final double eyeHeight;
    private final Vec3 initialFeetPosition;
    private final boolean verticalConstructionReach;

    public PathJobMoveCloseToXNearY(final Level world,
                                    @NotNull final BlockPos start,
                                    @NotNull final BlockPos desiredPosition,
                                    @NotNull final BlockPos nearbyPosition,
                                    final int distanceToDesired,
                                    final int searchRange,
                                    @NotNull final LivingEntity entity)
    {
        this(world, start, desiredPosition, nearbyPosition, distanceToDesired, searchRange, entity, false);
    }

    public PathJobMoveCloseToXNearY(final Level world,
                                    @NotNull final BlockPos start,
                                    @NotNull final BlockPos desiredPosition,
                                    @NotNull final BlockPos nearbyPosition,
                                    final int distanceToDesired,
                                    final int searchRange,
                                    @NotNull final LivingEntity entity,
                                    final boolean verticalConstructionReach)
    {
        super(world, start, desiredPosition, searchRange, new PathResult<PathJobMoveCloseToXNearY>(), entity);
        this.desiredPosition = desiredPosition.immutable();
        this.nearbyPosition = nearbyPosition.immutable();
        this.distanceToDesired = distanceToDesired;
        this.eyeHeight = entity.getEyeHeight();
        this.initialFeetPosition = entity.position();
        this.verticalConstructionReach = verticalConstructionReach;
    }

    @Override
    protected double computeHeuristic(@NotNull final BlockPos pos)
    {
        return workDistance(desiredPosition, pos) + workDistance(nearbyPosition, pos) * 2.0D;
    }

    @Override
    protected boolean isAtDestination(@NotNull final MNode node)
    {
        final boolean inReach;
        if (node.parent == null)
        {
            inReach = verticalConstructionReach
              ? isWithinHorizontalWorkRange(initialFeetPosition, desiredPosition, distanceToDesired)
              : isWithinWorkRange(initialFeetPosition, desiredPosition, eyeHeight, distanceToDesired);
        }
        else
        {
            inReach = verticalConstructionReach
              ? isWithinHorizontalWorkRange(node.pos, desiredPosition, distanceToDesired)
              : isWithinWorkRange(node.pos, desiredPosition, eyeHeight, distanceToDesired);
        }
        if (!inReach) return false;
        final BlockPos below = node.pos.below();
        return SurfaceType.getSurfaceType(world, cachedBlockLookup.getBlockState(below), below, getPathingOptions()) == SurfaceType.WALKABLE;
    }

    /** Shared by route selection and the Builder so a reachable endpoint stays usable. */
    public static boolean isWithinWorkRange(final BlockPos standingPosition, final BlockPos target,
                                             final double eyeHeight, final int range)
    {
        return isWithinHorizontalWorkRange(standingPosition, target, range)
                 && withinEyeRange(standingPosition.getX() + 0.5D, standingPosition.getY() + eyeHeight,
                   standingPosition.getZ() + 0.5D, target, range);
    }

    /** Use real feet coordinates for the live worker, and node centers for planned positions. */
    public static boolean isWithinWorkRange(final Vec3 standingPosition, final BlockPos target,
                                             final double eyeHeight, final int range)
    {
        return isWithinHorizontalWorkRange(standingPosition, target, range)
                 && withinEyeRange(standingPosition.x, standingPosition.y + eyeHeight, standingPosition.z, target, range);
    }

    private static boolean withinEyeRange(final double x, final double y, final double z, final BlockPos target, final int range)
    {
        final double dx = distanceToBlockAxis(x, target.getX());
        final double dy = distanceToBlockAxis(y, target.getY());
        final double dz = distanceToBlockAxis(z, target.getZ());
        return dx * dx + dy * dy + dz * dz <= (double) range * range;
    }

    private static double distanceToBlockAxis(final double coordinate, final int blockCoordinate)
    {
        return Math.max(0.0D, Math.max(blockCoordinate - coordinate, coordinate - (blockCoordinate + 1.0D)));
    }

    /** Legacy Builder reach: vertical blueprint work is allowed from nearby safe ground. */
    public static boolean isWithinHorizontalWorkRange(final Vec3 feet, final BlockPos target, final int range)
    {
        return inColumnRange(Mth.floor(feet.x), feet.y, Mth.floor(feet.z), target, range);
    }

    public static boolean isWithinHorizontalWorkRange(final BlockPos feet, final BlockPos target, final int range)
    {
        return inColumnRange(feet.getX(), feet.getY(), feet.getZ(), target, range);
    }

    private static boolean inColumnRange(final int x, final double y, final int z, final BlockPos target, final int range)
    {
        final int dx = x - target.getX();
        final int dz = z - target.getZ();
        return Math.abs(dx) + Math.abs(dz) <= range
                 && !(dx == 0 && dz == 0 && y >= target.getY());
    }

    private int workDistance(final BlockPos first, final BlockPos second)
    {
        return verticalConstructionReach
                 ? Math.abs(first.getX() - second.getX()) + Math.abs(first.getZ() - second.getZ())
                 : manhattanDistance(first, second);
    }

    @Override
    protected double getNodeResultScore(@NotNull final MNode node)
    {
        if (node.pos.getX() == desiredPosition.getX() && node.pos.getZ() == desiredPosition.getZ()
              && node.pos.getY() >= desiredPosition.getY())
        {
            return 1000.0D;
        }

        double score = workDistance(desiredPosition, node.pos) * 2.0D + workDistance(nearbyPosition, node.pos);
        if (node.isSwimming() || SurfaceType.isWater(world, node.pos.below()))
        {
            score += 50.0D;
        }
        return score;
    }

    private static int manhattanDistance(@NotNull final BlockPos first, @NotNull final BlockPos second)
    {
        return Math.abs(first.getX() - second.getX())
                 + Math.abs(first.getY() - second.getY())
                 + Math.abs(first.getZ() - second.getZ());
    }
}
