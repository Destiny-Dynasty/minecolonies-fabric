package com.minecolonies.coremod.entity.pathfinding.pathjobs;

import com.minecolonies.coremod.entity.pathfinding.MNode;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.Path;
import org.jetbrains.annotations.NotNull;

/**
 * Pathing job for moving into vision of the given entity
 */
public class PathJobCanSee extends AbstractPathJob
{
    private final double eyeHeight;
    private SightLine sightLine;

    /** Construct the entity collision context on the server thread only. */
    private static final class SightLine extends ClipContext
    {
        private Vec3 origin;

        private SightLine(final LivingEntity guard, final LivingEntity target)
        {
            super(guard.getEyePosition(), target.getEyePosition(), Block.COLLIDER, Fluid.NONE, guard);
            origin = super.getFrom();
        }

        @Override
        public Vec3 getFrom()
        {
            return origin;
        }
    }

    public PathJobCanSee(
      final LivingEntity searchingEntity,
      final LivingEntity lookTarget,
      final Level world,
      @NotNull final BlockPos pos, final int range)
    {
        super(world, prepareStart(searchingEntity), pos, range, searchingEntity);
        eyeHeight = searchingEntity.getEyeHeight();
        sightLine = new SightLine(searchingEntity, lookTarget);
    }

    @Override
    protected Path search()
    {
        try
        {
            return super.search();
        }
        finally
        {
            sightLine = null;
        }
    }

    @Override
    protected double computeHeuristic(final BlockPos pos)
    {
        return start.distManhattan(pos);
    }

    @Override
    protected boolean isAtDestination(final MNode n)
    {
        if (end.getY() - n.pos.getY() > 2)
        {
            return false;
        }

        return canSeeTargetFromPos(n.pos);
    }

    /**
     * Calculate the distance to the target.
     *
     * @param n Node to test.
     * @return double of the distance.
     */
    @Override
    protected double getNodeResultScore(@NotNull final MNode n)
    {
        //  For Result Score lower is better
        return start.distManhattan(n.pos);
    }

    private boolean canSeeTargetFromPos(final BlockPos pos)
    {
        sightLine.origin = new Vec3(pos.getX() + 0.5, pos.getY() + eyeHeight, pos.getZ() + 0.5);
        return world.clip(sightLine).getType() == HitResult.Type.MISS;
    }
}
