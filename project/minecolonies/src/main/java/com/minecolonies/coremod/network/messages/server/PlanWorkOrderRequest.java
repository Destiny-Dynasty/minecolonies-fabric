package com.minecolonies.coremod.network.messages.server;

import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.storage.ServerFutureProcessor;
import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.permissions.Action;
import com.minecolonies.api.colony.workorders.IWorkOrder;
import com.minecolonies.api.util.Log;
import com.minecolonies.api.util.WorldUtil;
import com.minecolonies.coremod.colony.buildings.AbstractBuildingStructureBuilder;
import com.minecolonies.coremod.colony.workorders.AbstractWorkOrder;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import org.apache.commons.lang3.text.WordUtils;
import org.jetbrains.annotations.Nullable;

import java.util.function.BiFunction;

/** Shared server-side lifecycle for decoration and plantation requests. */
final class PlanWorkOrderRequest
{
    private PlanWorkOrderRequest() {}

    static void toggle(@Nullable final ServerPlayer player, final ResourceKey<Level> dimension, final BlockPos pos,
      final String pack, final String path, final BlockPos builder, final Class<? extends AbstractWorkOrder> kind,
      final BiFunction<Blueprint, String, AbstractWorkOrder> create)
    {
        if (player == null || player.level().dimension() != dimension || !WorldUtil.isBlockLoaded(player.level(), pos)) return;
        final var level = player.serverLevel();
        final IColony colony = IColonyManager.getInstance().getColonyByPosFromWorld(level, pos);
        if (colony == null || !colony.getPermissions().hasPermission(player, Action.MANAGE_HUTS)) return;
        final IWorkOrder current = find(colony, kind, pos);
        if (current != null)
        {
            colony.getWorkManager().removeWorkOrder(current);
            return;
        }
        if (pack.isBlank() || path.isBlank()) return;
        final var source = StructurePacks.getStructurePack(pack);
        if (source == null) return;

        ServerFutureProcessor.queueBlueprint(new ServerFutureProcessor.BlueprintProcessingData(StructurePacks.getBlueprintFuture(pack, path), level, plan ->
        {
            if (plan == null)
            {
                Log.getLogger().warn("Missing blueprint {} in {}", path, pack);
                return;
            }
            if (player.isRemoved() || level.getServer().getPlayerList().getPlayer(player.getUUID()) != player
                  || player.level() != level || colony.getWorld() != level || StructurePacks.getStructurePack(pack) != source
                  || !WorldUtil.isBlockLoaded(level, pos) || IColonyManager.getInstance().getColonyByPosFromWorld(level, pos) != colony
                  || !colony.getPermissions().hasPermission(player, Action.MANAGE_HUTS) || find(colony, kind, pos) != null) return;

            final String name = path.substring(path.lastIndexOf('/') + 1).replace(".blueprint", "");
            final AbstractWorkOrder order = create.apply(plan, WordUtils.capitalizeFully(name));
            if (!builder.equals(BlockPos.ZERO) && colony.getBuildingManager().getBuilding(builder) instanceof AbstractBuildingStructureBuilder)
            {
                order.setClaimedBy(builder);
            }
            order.measureBounds(level, plan);
            colony.getWorkManager().addWorkOrder(order, false);
        }));
    }

    @Nullable
    private static IWorkOrder find(final IColony colony, final Class<? extends AbstractWorkOrder> kind, final BlockPos pos)
    {
        for (final IWorkOrder order : colony.getWorkManager().getWorkOrders().values())
        {
            if (kind.isInstance(order) && pos.equals(order.getLocation())) return order;
        }
        return null;
    }
}
