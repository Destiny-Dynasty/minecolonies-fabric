package com.ldtteam.structurize.network.messages.splitting;

import com.ldtteam.structurize.Network;
import com.ldtteam.structurize.api.util.Log;
import com.ldtteam.structurize.network.NetworkChannel;
import com.ldtteam.structurize.network.messages.IMessage;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import com.ldtteam.structurize.network.LogicalSide;
import com.ldtteam.structurize.network.NetworkEvent;
import org.jetbrains.annotations.Nullable;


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
    public SplitPacketMessage(final FriendlyByteBuf buf)
    {
        this.communicationId = buf.readVarInt();
        this.packetIndex = buf.readVarInt();
        this.terminator = buf.readBoolean();
        this.innerMessageId = buf.readVarInt();
        this.payload = buf.readByteArray();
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

    @Nullable
    @Override
    public LogicalSide getExecutionSide()
    {
        return null;
    }

    @Override
    public void onExecute(final NetworkEvent.Context ctxIn, final boolean isLogicalServer)
    {
        final NetworkChannel channel = Network.getNetwork();
        final var entry = channel.getMessagesTypes().get(innerMessageId);
        if (entry == null) return;
        final LogicalSide origin = ctxIn.getDirection().getOriginationSide();
        final boolean toServer = origin == LogicalSide.CLIENT;
        if (isLogicalServer != toServer || toServer && ctxIn.getSender() == null) return;
        final byte[] packetData = channel.fragments().accept(toServer, toServer ? ctxIn.getSender().getUUID() : null,
          communicationId, innerMessageId, packetIndex, terminator, payload);
        if (packetData == null) return;

        final ByteBuf buffer = Unpooled.wrappedBuffer(packetData);
        final IMessage message;
        try
        {
            message = entry.getCreator().apply(new FriendlyByteBuf(buffer));
        }
        catch (final RuntimeException e)
        {
            Log.getLogger().warn("Could not decode structure message {}", innerMessageId, e);
            return;
        }
        finally
        {
            buffer.release();
        }
        if (origin == message.getExecutionSide()) return;
        ctxIn.enqueueWork(() -> message.onExecute(ctxIn, toServer));
    }
}
