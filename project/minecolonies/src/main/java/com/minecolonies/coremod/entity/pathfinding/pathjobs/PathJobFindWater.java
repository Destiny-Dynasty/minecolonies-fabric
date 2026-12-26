package com.minecolonies.coremod.entity.pathfinding.pathjobs;

import com.minecolonies.api.entity.pathfinding.WaterPathResult;
import com.minecolonies.api.util.Pond;
import com.minecolonies.api.util.Tuple;
import com.minecolonies.coremod.entity.pathfinding.MNode;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * Find and return a path to the nearest water. Created: March 25, 2016
 */
public class PathJobFindWater extends AbstractPathJob
{
    private static final int MIN_DISTANCE_SQUARED = 40;
    private static final int MAX_RANGE_SQUARED = 250;
    private final BlockPos hutLocation;
    private final List<Tuple<BlockPos, BlockPos>> ponds;
    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

    /**
     * AbstractPathJob constructor.
     *
     * @param world  the world within which to path.
     * @param start  the start position from which to path from.
     * @param home   the position of the worker hut.
     * @param range  maximum path range.
     * @param ponds  already visited fishing places.
     * @param entity the entity.
     */
    public PathJobFindWater(
      final Level world,
      @NotNull final BlockPos start,
      final BlockPos home,
      final int range,
      @NotNull final List<Tuple<BlockPos, BlockPos>> ponds,
      final LivingEntity entity)
    {
        super(world, start, start, range, new WaterPathResult(), entity);
        this.ponds = List.copyOf(ponds);
        hutLocation = home.immutable();
    }

    private static double squareDistance(@NotNull final BlockPos currentPond, @NotNull final BlockPos nextPond)
    {
        return currentPond.distSqr(nextPond);
    }

    @NotNull
    @Override
    public WaterPathResult getResult()
    {
        return (WaterPathResult) super.getResult();
    }

    @Override
    protected double computeHeuristic(@NotNull final BlockPos pos)
    {
        final int dx = pos.getX() - hutLocation.getX();
        final int dy = pos.getY() - hutLocation.getY();
        final int dz = pos.getZ() - hutLocation.getZ();

        //  Manhattan Distance with a 1/1000th tie-breaker - halved
        return (Math.abs(dx) + Math.abs(dy) + Math.abs(dz)) * 0.501D;
    }

    //Overrides the Superclass in order to find only ponds of water with follow the wished conditions
    @Override
    protected boolean isAtDestination(@NotNull final MNode node)
    {
        final BlockPos stand = node.pos;
        if (node.parent == null || squareDistance(hutLocation, stand) > MAX_RANGE_SQUARED
              || world.getBlockState(stand).is(Blocks.WATER)
              || world.getBlockState(cursor.setWithOffset(stand, 0, -1, 0)).is(Blocks.WATER)) return false;

        // The old dry-land branch accepted water before checking known spots.
        // Do not write the result until both the bank and pond have passed.
        for (int i = 0; i < ponds.size(); ++i)
        {
            if (squareDistance(ponds.get(i).getB(), stand) < MIN_DISTANCE_SQUARED) return false;
        }
        final boolean accepted;
        if (stand.getX() == node.parent.pos.getX())
        {
            final int dz = stand.getZ() > node.parent.pos.getZ() ? 1 : -1;
            accepted = accepts(stand, 0, dz) || accepts(stand, -1, 0) || accepts(stand, 1, 0);
        }
        else
        {
            final int dx = stand.getX() > node.parent.pos.getX() ? 1 : -1;
            accepted = accepts(stand, dx, 0) || accepts(stand, 0, -1) || accepts(stand, 0, 1);
        }
        if (accepted)
        {
            getResult().parent = stand;
            getResult().isEmpty = ponds.isEmpty();
        }
        return accepted;
    }

    private boolean accepts(final BlockPos stand, final int dx, final int dz)
    {
        final BlockPos water = cursor.setWithOffset(stand, dx, -1, dz);
        if (!world.getBlockState(water).is(Blocks.WATER)) return false;
        for (int i = 0; i < ponds.size(); ++i)
        {
            if (water.equals(ponds.get(i).getA())) return false;
        }
        return Pond.checkWater(world, water, getResult());
    }

    @Override
    protected double getNodeResultScore(final MNode n)
    {
        return 0;
    }
}

