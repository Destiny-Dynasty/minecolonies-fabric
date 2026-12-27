package com.minecolonies.coremod.client.render.worldevent;

import com.ldtteam.structurize.client.BlueprintHandler;
import com.ldtteam.structurize.storage.rendering.types.BlueprintPreviewData;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.IColonyView;
import com.minecolonies.api.colony.buildings.views.IBuildingView;
import com.minecolonies.api.items.ModItems;
import com.minecolonies.api.util.BlockPosUtil;
import com.minecolonies.coremod.colony.buildings.AbstractBuildingGuards;
import net.minecraft.nbt.CompoundTag;


import static com.minecolonies.api.util.constant.NbtTagConstants.TAG_ID;
import static com.minecolonies.api.util.constant.NbtTagConstants.TAG_POS;

public class ColonyPatrolPointRenderer
{
    private static final MarkerTemplate TEMPLATE = new MarkerTemplate("infrastructure/misc/patrolpoint.blueprint");

    static void cleanup()
    {
        TEMPLATE.clear();
    }

    static void render(final WorldEventContext ctx)
    {
        if (ctx.mainHandItem.getItem() != ModItems.scepterGuard || !ctx.mainHandItem.hasTag())
        {
            return;
        }

        final CompoundTag itemStackNbt = ctx.mainHandItem.getTag();
        final IColonyView colony = IColonyManager.getInstance().getColonyView(itemStackNbt.getInt(TAG_ID), ctx.clientLevel.dimension());

        if (colony == null)
        {
            return;
        }

        final IBuildingView guardTowerView = colony.getBuilding(BlockPosUtil.read(itemStackNbt, TAG_POS));
        if (guardTowerView instanceof AbstractBuildingGuards.View guardTower && !guardTower.getPatrolTargets().isEmpty())
        {
            final BlueprintPreviewData preview = TEMPLATE.get();
            if (preview != null) BlueprintHandler.getInstance().drawAtListOfPositions(preview, guardTower.getPatrolTargets(), ctx.renderContext);
        }
    }
}
