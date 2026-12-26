package com.minecolonies.api.util;

import com.minecolonies.api.entity.pathfinding.WaterPathResult;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import org.jetbrains.annotations.NotNull;

/**
 * Utility class to search for fisher ponds.
 */
public final class Pond
{
    /**
     * The minimum pond requirements.
     */
    private static final int WATER_POOL_WIDTH_REQUIREMENT  = 6;
    private static final int WATER_POOL_LENGTH_REQUIREMENT = 2;

    /**
     * Check for open water with a continuous casting lane and space on both sides.
     *
     * @param world  The world the player is in.
     * @param water  The coordinate to check.
     * @param result the water path result.
     * @return true if water.
     */
    public static boolean checkWater(@NotNull final LevelReader world, @NotNull final BlockPos water, final WaterPathResult result)
    {
        if (checkWater(world, water, WATER_POOL_WIDTH_REQUIREMENT, WATER_POOL_LENGTH_REQUIREMENT))
        {
            result.pond = water.immutable();
            return true;
        }
        return false;
    }

    /**
     * Check for open water with a continuous casting lane and space on both sides.
     *
     * @param world  The world the player is in.
     * @param water  The coordinate to check.
     * @param width  which has to be water.
     * @param length which has to be water.
     * @return true if water.
     */
    public static boolean checkWater(@NotNull final LevelReader world, @NotNull final BlockPos water, final int width, final int length)
    {
        if (width < 1 || length < 0 || !world.getBlockState(water).is(Blocks.WATER) || !world.isEmptyBlock(water.above()))
        {
            return false;
        }
        final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        return hasLane(world, water, cursor, 1, 0, width, length)
                 || hasLane(world, water, cursor, -1, 0, width, length)
                 || hasLane(world, water, cursor, 0, 1, width, length)
                 || hasLane(world, water, cursor, 0, -1, width, length);
    }

    /** The old loops only inspected the endpoints, even across solid ground. */
    private static boolean hasLane(final LevelReader world, final BlockPos start, final BlockPos.MutableBlockPos cursor,
      final int dx, final int dz, final int width, final int length)
    {
        for (int i = 1; i <= width; ++i)
        {
            if (!world.getBlockState(cursor.setWithOffset(start, dx * i, 0, dz * i)).is(Blocks.WATER)) return false;
        }
        final int center = Math.min(width, length);
        for (int i = 1; i <= length; ++i)
        {
            if (!world.getBlockState(cursor.setWithOffset(start, dx * center + dz * i, 0, dz * center + dx * i)).is(Blocks.WATER)
                  || !world.getBlockState(cursor.setWithOffset(start, dx * center - dz * i, 0, dz * center - dx * i)).is(Blocks.WATER)) return false;
        }
        return true;
    }
}
