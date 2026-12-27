package com.minecolonies.coremod.client.render;

import com.minecolonies.api.colony.ICitizenDataView;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.IColonyView;
import com.minecolonies.api.colony.requestsystem.manager.IRequestManager;
import com.minecolonies.api.colony.requestsystem.resolver.player.IPlayerRequestResolver;
import com.minecolonies.api.colony.requestsystem.resolver.retrying.IRetryingRequestResolver;
import com.minecolonies.api.colony.requestsystem.token.IToken;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import com.minecolonies.fabric.client.IItemDecorator;

import java.lang.ref.WeakReference;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static com.minecolonies.coremod.items.ItemClipboard.TAG_COLONY;

public class ClipBoardDecorator implements IItemDecorator
{
    private int cachedId;
    private long cachedTick = Long.MIN_VALUE;
    private WeakReference<IColonyView> cachedView = new WeakReference<>(null);
    private Component label;

    @Override
    public boolean render(final GuiGraphics graphics, final Font font, final ItemStack stack, final int xOffset, final int yOffset)
    {
        final Minecraft client = Minecraft.getInstance();
        final CompoundTag tag = stack.getTag();
        if (client.level == null || tag == null) return false;
        final long tick = client.level.getGameTime();
        if ((tick / 40 & 1L) == 0L) return false;

        final int id = tag.getInt(TAG_COLONY);
        final IColonyView colony = IColonyManager.getInstance().getColonyView(id, client.level.dimension());
        if (colony == null) return false;
        if (tick != cachedTick || id != cachedId || cachedView.get() != colony)
        {
            final int count = countOutstanding(colony);
            label = count == 0 ? null : Component.literal(Integer.toString(count));
            cachedTick = tick;
            cachedId = id;
            if (cachedView.get() != colony) cachedView = new WeakReference<>(colony);
        }
        if (label == null) return false;
        final PoseStack pose = graphics.pose();
        pose.pushPose();
        try
        {
            pose.translate(0, 0, 500);
            graphics.drawCenteredString(font, label, xOffset + 15, yOffset - 2, 0xFFFF4500);
            return true;
        }
        finally
        {
            pose.popPose();
        }
    }

    private static int countOutstanding(final IColonyView colony)
    {
        final IRequestManager manager = colony.getRequestManager();
        if (manager == null) return 0;
        final IPlayerRequestResolver player = manager.getPlayerResolver();
        final IRetryingRequestResolver retrying = manager.getRetryingRequestResolver();
        if (player == null || retrying == null) return 0;
        final List<IToken<?>> assigned = player.getAllAssignedRequests();
        final List<IToken<?>> retries = retrying.getAllAssignedRequests();
        if (assigned.isEmpty() && retries.isEmpty()) return 0;

        final Set<IToken<?>> pending = new HashSet<>(assigned);
        pending.addAll(retries);
        for (final ICitizenDataView citizen : colony.getCitizens().values())
        {
            if (citizen.getJobView() == null) continue;
            pending.removeAll(citizen.getJobView().getAsyncRequests());
            if (pending.isEmpty()) break;
        }
        return pending.size();
    }
}
