package com.minecolonies.coremod.network.messages.splitting;

import com.minecolonies.api.network.IMessage;
import com.minecolonies.api.util.Log;
import com.minecolonies.coremod.Network;
import com.minecolonies.coremod.network.NetworkChannel;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import com.minecolonies.fabric.LogicalSide;
import com.minecolonies.fabric.network.NetworkEvent;

/**
 * Represents a class that wrappers other messages in byte form and is used to split the wrapped messages data into several chunks.
 */
public class SplitPacketMessage implements IMessage
{
    /**
     * Internal communication id. Used to indicate to what wrapped message this belongs to.
     */
    private int communicationId = -1;

    /**
     * The index of the split message in the wrapped message.
     */
    private int packetIndex = -1;

    /**
     * Indicates if this is the last message in the chain.
     */
    private boolean terminator = false;

    /**
     * The id of the message inside the splitting logic. Identical to the index codec system in SimpleChannel-
     */
    private int innerMessageId = -1;

    /**
     * The payload.
     */
    private byte[] payload;

    /**
     * The network receiving constructor.
     */
    public SplitPacketMessage()
    {
    }

    public SplitPacketMessage(final int communicationId, final int packetIndex, final boolean terminator, final int innerMessageId, final byte[] payload)
    {
        this.communicationId = communicationId;
        this.packetIndex = packetIndex;
        this.terminator = terminator;
        this.innerMessageId = innerMessageId;
        this.payload = payload;
    }

    @Override
    public void toBytes(final FriendlyByteBuf buf)
    {
        buf.writeVarInt(this.communicationId);
        buf.writeVarInt(this.packetIndex);
        buf.writeBoolean(this.terminator);
        buf.writeVarInt(this.innerMessageId);
        buf.writeByteArray(this.payload);
    }

    @Override
    public void fromBytes(final FriendlyByteBuf buf)
    {
        this.communicationId = buf.readVarInt();
        this.packetIndex = buf.readVarInt();
        this.terminator = buf.readBoolean();
        this.innerMessageId = buf.readVarInt();
        this.payload = buf.readByteArray();
    }

    @Override
    public void onExecute(final NetworkEvent.Context ctxIn, final boolean isLogicalServer)
    {
        final NetworkChannel channel = Network.getNetwork();
        final NetworkChannel.NetworkingMessageEntry<?> entry = channel.getMessagesTypes().get(innerMessageId);
        if (entry == null)
        {
            Log.getLogger().error("Unknown MineColonies inner packet id {}", innerMessageId);
            return;
        }

        final LogicalSide origin = ctxIn.getDirection().getOriginationSide();
        final boolean toServer = origin == LogicalSide.CLIENT;
        final byte[] data = channel.fragments().accept(toServer, ctxIn.getSender() == null ? null : ctxIn.getSender().getUUID(),
          communicationId, innerMessageId, packetIndex, terminator, payload);
        if (data == null) return;

        final IMessage message = entry.getCreator().get();
        if (origin == message.getExecutionSide())
        {
            Log.getLogger().warn("Receiving {} at wrong side!", message.getClass().getName());
            return;
        }

        final ByteBuf buffer = Unpooled.wrappedBuffer(data);
        try
        {
            message.fromBytes(new FriendlyByteBuf(buffer));
        }
        catch (final Exception e)
        {
            Log.getLogger().error("Failed to decode {}", message.getClass().getName(), e);
            return;
        }
        finally
        {
            buffer.release();
        }

        ctxIn.enqueueWork(() ->
        {
            try
            {
                message.onExecute(ctxIn, toServer);
            }
            catch (final Exception e)
            {
                Log.getLogger().error("Failed to handle {}", message.getClass().getName(), e);
            }
        });
    }
}
