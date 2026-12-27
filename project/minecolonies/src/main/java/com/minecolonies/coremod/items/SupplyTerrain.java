package com.minecolonies.coremod.items;

import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.blueprints.v1.BlueprintTagUtils;
import com.ldtteam.structurize.placement.handlers.placement.PlacementError;
import com.ldtteam.structurize.util.BlockUtils;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.permissions.Action;
import com.minecolonies.api.entity.pathfinding.SurfaceType;
import com.minecolonies.api.util.WorldUtil;
import com.minecolonies.coremod.MineColonies;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluids;
import org.jetbrains.annotations.Nullable;

import java.util.List;

import static com.ldtteam.structurize.placement.handlers.placement.PlacementError.PlacementErrorType.*;

/** Checks loaded chunks once per footprint. A server validation can stop on the first error. */
final class SupplyTerrain
{
    private SupplyTerrain() {}

    static boolean fits(final Level world, final Player placer, final BlockPos pos, final Blueprint plan,
                        final boolean ship, @Nullable final List<PlacementError> errors)
    {
        if (plan == null) return false;
        if (MineColonies.getConfig().getServer().noSupplyPlacementRestrictions.get()) return true;
        final BlockPos origin = pos.subtract(plan.getPrimaryBlockOffset());
        final int endX = origin.getX() + plan.getSizeX();
        final int endZ = origin.getZ() + plan.getSizeZ();
        final int surface = origin.getY() + BlueprintTagUtils.getNumberOfGroundLevels(plan, ship ? 3 : 1);
        final int base = ship ? origin.getY() : surface - 1;
        final int top = ship ? surface + 7 : surface;
        final boolean water = ship && WorldUtil.isOverworldType(world);
        final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        if (world.isOutsideBuildHeight(base) || world.isOutsideBuildHeight(top)) return false;
        for (int z0 = origin.getZ(); z0 < endZ; z0 = (z0 | 15) + 1)
        {
            for (int x0 = origin.getX(); x0 < endX; x0 = (x0 | 15) + 1)
            {
                cursor.set(x0, base, z0);
                if (!world.hasChunkAt(cursor)) return false;
                final var colony = IColonyManager.getInstance().getColonyByPosFromWorld(world, cursor);
                final boolean allowed = colony == null || colony.getPermissions().hasPermission(placer, Action.PLACE_BLOCKS);
                if (!allowed && errors == null) return false;
                final int maxX = Math.min(endX, (x0 | 15) + 1);
                final int maxZ = Math.min(endZ, (z0 | 15) + 1);
                for (int z = z0; z < maxZ; z++)
                {
                    for (int x = x0; x < maxX; x++)
                    {
                        for (int y = base; y <= top; y++)
                        {
                            final var state = world.getBlockState(cursor.set(x, y, z));
                            if (y < surface)
                            {
                                final boolean valid = ship
                                  ? (water ? SurfaceType.isWater(world, cursor, state, state.getFluidState())
                                    : state.getFluidState().getType().isSame(Fluids.LAVA))
                                  : BlockUtils.isAnySolid(state);
                                if (!valid)
                                {
                                    if (errors == null) return false;
                                    errors.add(new PlacementError(ship ? NOT_WATER : NOT_SOLID, cursor.immutable()));
                                }
                                if (!allowed) errors.add(new PlacementError(INSIDE_COLONY, cursor.immutable()));
                            }
                            else if (BlockUtils.isAnySolid(state))
                            {
                                if (errors == null) return false;
                                errors.add(new PlacementError(NEEDS_AIR_ABOVE, cursor.immutable()));
                            }
                        }
                    }
                }
            }
        }
        return errors == null || errors.isEmpty();
    }
}
