package com.minecolonies.coremod.util;

import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.minecolonies.api.util.BlockPosUtil;
import com.minecolonies.fabric.capability.CapabilityHooks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.util.Tuple;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/**
 * Contains colony specific utility.
 */
public final class ColonyUtils
{
    /**
     * Private constructor to hide implicit one.
     */
    private ColonyUtils()
    {
        /*
         * Intentionally left empty.
         */
    }

    /**
     * Calculated the corner of a building.
     *
     * @param pos        the central position.
     * @param world      the world.
     * @param blueprint  the structureWrapper.
     * @param rotation   the rotation.
     * @param isMirrored if its mirrored.
     * @return a tuple with the required corners.
     */
    public static Tuple<BlockPos, BlockPos> calculateCorners(
      final BlockPos pos,
      final Level world,
      final Blueprint blueprint,
      final int rotation,
      final boolean isMirrored)
    {
        if (blueprint == null)
        {
            return new Tuple<>(pos, pos);
        }

        blueprint.rotateWithMirror(BlockPosUtil.getRotationFromRotations(rotation), isMirrored ? Mirror.FRONT_BACK : Mirror.NONE, world);
        final BlockPos zeroPos = pos.subtract(blueprint.getPrimaryBlockOffset());

        return new Tuple<>(zeroPos, zeroPos.offset(blueprint.getSizeX() - 1, blueprint.getSizeY() - 1, blueprint.getSizeZ() - 1));
    }

    /**
     * Check every chunk touched by the interior, including a partially covered last row or column.
     * Keep the one-block blueprint margin where possible. A thin plan still needs a claimed cell.
     */
    public static boolean ownsBlueprintArea(final Level world, final int colonyId, final BlockPos first, final BlockPos last)
    {
        final int padX = Math.abs(last.getX() - first.getX()) >= 2 ? 1 : 0;
        final int padZ = Math.abs(last.getZ() - first.getZ()) >= 2 ? 1 : 0;
        final int minX = (Math.min(first.getX(), last.getX()) + padX) >> 4;
        final int minZ = (Math.min(first.getZ(), last.getZ()) + padZ) >> 4;
        final int maxX = (Math.max(first.getX(), last.getX()) - padX) >> 4;
        final int maxZ = (Math.max(first.getZ(), last.getZ()) - padZ) >> 4;
        for (int x = minX; x <= maxX; x++)
        {
            for (int z = minZ; z <= maxZ; z++)
            {
                if (CapabilityHooks.getOwningColony(world.getChunk(x, z)) != colonyId) return false;
            }
        }
        return true;
    }
}
