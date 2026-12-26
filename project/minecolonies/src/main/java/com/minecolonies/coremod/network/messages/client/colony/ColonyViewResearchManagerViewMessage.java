package com.minecolonies.coremod.network.messages.client.colony;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.IColonyView;
import com.minecolonies.api.network.IMessage;
import com.minecolonies.api.research.IResearchManager;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import com.minecolonies.fabric.LogicalSide;
import com.minecolonies.fabric.network.NetworkEvent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Message to synch research manager to colony.
 */
public class ColonyViewResearchManagerViewMessage implements IMessage
{
    private int             colonyId;
    private FriendlyByteBuf researchManagerData;
    private IResearchManager source;

    /**
     * Dimension of the colony.
     */
    private ResourceKey<Level> dimension;

    /**
     * Empty constructor used when registering the
     */
    public ColonyViewResearchManagerViewMessage()
    {
        super();
    }

    /**
     * Creates a message to send the research manager to the client.
     * @param colony the colony.
     * @param researchManager the research manager.
     */
    public ColonyViewResearchManagerViewMessage(final IColony colony, @NotNull final IResearchManager researchManager)
    {
        this.colonyId = colony.getID();
        this.dimension = colony.getDimension();
        this.source = researchManager;
    }

    @Override
    public void fromBytes(@NotNull final FriendlyByteBuf buf)
    {
        colonyId = buf.readInt();
        dimension = ResourceKey.create(Registries.DIMENSION, new ResourceLocation(buf.readUtf(32767)));
        researchManagerData = new FriendlyByteBuf(buf.readRetainedSlice(buf.readableBytes()));
    }

    @Override
    public void toBytes(@NotNull final FriendlyByteBuf buf)
    {
        buf.writeInt(colonyId);
        buf.writeUtf(dimension.location().toString());
        if (researchManagerData != null)
        {
            buf.writeBytes(researchManagerData, researchManagerData.readerIndex(), researchManagerData.readableBytes());
            return;
        }
        final CompoundTag research = new CompoundTag();
        source.writeToNBT(research);
        buf.writeNbt(research);
    }

    @Nullable
    @Override
    public LogicalSide getExecutionSide()
    {
        return LogicalSide.CLIENT;
    }

    @Override
    public void onExecute(final NetworkEvent.Context ctxIn, final boolean isLogicalServer)
    {
        try
        {
            final IColonyView colonyView = IColonyManager.getInstance().getColonyView(colonyId, dimension);
            if (colonyView != null)
            {
                colonyView.handleColonyViewResearchManagerUpdate(researchManagerData.readNbt());
            }
        }
        finally
        {
            researchManagerData.release();
        }
    }
}
