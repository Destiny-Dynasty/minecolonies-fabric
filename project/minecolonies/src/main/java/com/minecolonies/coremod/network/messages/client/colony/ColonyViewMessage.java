package com.minecolonies.coremod.network.messages.client.colony;

import com.minecolonies.api.network.IMessage;
import com.minecolonies.coremod.colony.Colony;
import com.minecolonies.coremod.colony.ColonyView;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import com.minecolonies.fabric.dist.Dist;
import com.minecolonies.fabric.dist.OnlyIn;
import com.minecolonies.fabric.LogicalSide;
import com.minecolonies.fabric.network.ClientMessageBridge;
import com.minecolonies.fabric.network.NetworkEvent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Add or Update a ColonyView on the client.
 */
public class ColonyViewMessage implements IMessage
{
    /**
     * The colony id.
     */
    private int colonyId;

    /**
     * If this is a new subscription.
     */
    private boolean isNewSubscription;

    /**
     * The buffer with the data.
     */
    private FriendlyByteBuf colonyBuffer;
    private Colony source;

    /** Encoded synchronously by NetworkChannel, once per recipient group. */
    public ColonyViewMessage(final Colony colony, final boolean joining)
    {
        colonyId = colony.getID();
        dim = colony.getDimension();
        isNewSubscription = joining;
        source = colony;
    }

    /**
     * The dimension of the colony.
     */
    private ResourceKey<Level> dim;

    /**
     * Empty constructor used when registering the
     */
    public ColonyViewMessage()
    {
        super();
    }

    /**
     * Add or Update a ColonyView on the client.
     *
     * @param colonyId colony id of the view to update.
     * @param dimension dimension of the colony.
     * @param buf       the bytebuffer.
     */
    public ColonyViewMessage(final int colonyId, final ResourceKey<Level> dimension, final FriendlyByteBuf buf)
    {
        this.colonyId = colonyId;
        this.dim = dimension;
        this.colonyBuffer = new FriendlyByteBuf(buf.copy());
    }

    /**
     * Set whether the message is a new subscription(full view)
     *
     * @param newSubscription
     */
    public void setIsNewSubscription(boolean newSubscription)
    {
        isNewSubscription = newSubscription;
    }

    @Override
    public void fromBytes(@NotNull final FriendlyByteBuf buf)
    {
        colonyId = buf.readInt();
        isNewSubscription = buf.readBoolean();
        dim = ResourceKey.create(Registries.DIMENSION, new ResourceLocation(buf.readUtf(32767)));
        colonyBuffer = new FriendlyByteBuf(buf.readRetainedSlice(buf.readableBytes()));
    }

    @Override
    public void toBytes(@NotNull final FriendlyByteBuf buf)
    {
        buf.writeInt(colonyId);
        buf.writeBoolean(isNewSubscription);
        buf.writeUtf(dim.location().toString());
        if (colonyBuffer != null)
        {
            buf.writeBytes(colonyBuffer, colonyBuffer.readerIndex(), colonyBuffer.readableBytes());
        }
        else
        {
            ColonyView.serializeNetworkData(source, buf, isNewSubscription);
        }
    }

    @Nullable
    @Override
    public LogicalSide getExecutionSide()
    {
        return LogicalSide.CLIENT;
    }

    @OnlyIn(Dist.CLIENT)
    @Override
    public void onExecute(final NetworkEvent.Context ctxIn, final boolean isLogicalServer)
    {
        try
        {
            final ClientMessageBridge client = ClientMessageBridge.get();
            if (client != null)
            {
                client.handleColonyViewMessage(colonyId, colonyBuffer, isNewSubscription, dim);
            }
        }
        finally
        {
            colonyBuffer.release();
        }
    }
}
