package com.minecolonies.coremod.entity.pathfinding.pathjobs;

import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.modules.IAltersBuildingFootprint;
import com.minecolonies.api.util.BlockPosUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Tuple;

/** Copy geometry before dispatch. Reading corners can trigger schematic calculation. */
record BuildingBounds(BlockPos lower, BlockPos upper)
{
    BuildingBounds
    {
        lower = lower.immutable();
        upper = upper.immutable();
    }

    static BuildingBounds capture(final IBuilding building, final boolean includeExtensions)
    {
        final Tuple<BlockPos, BlockPos> corners = building.getCorners();
        if (includeExtensions && building.hasModule(IAltersBuildingFootprint.class))
        {
            final Tuple<BlockPos, BlockPos> extra = building.getFirstModuleOccurance(IAltersBuildingFootprint.class).getAdditionalCorners();
            return new BuildingBounds(corners.getA().offset(extra.getA()), corners.getB().offset(extra.getB()));
        }
        return new BuildingBounds(corners.getA(), corners.getB());
    }

    boolean contains(final BlockPos pos)
    {
        // Includes the same one-block margin as AbstractSchematicProvider.
        return BlockPosUtil.isInArea(lower, upper, pos);
    }
}
