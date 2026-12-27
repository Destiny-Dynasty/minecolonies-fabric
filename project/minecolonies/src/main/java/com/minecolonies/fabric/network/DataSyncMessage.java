package com.minecolonies.fabric.network;

import com.minecolonies.api.network.IMessage;
import com.minecolonies.fabric.LogicalSide;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import org.jetbrains.annotations.NotNull;

import java.util.function.Consumer;

/** A reusable data pack payload. Network and client callbacks each own their reader index. */
public abstract class DataSyncMessage implements IMessage
{
    private byte[] payload;

    protected DataSyncMessage()
    {
    }

    protected DataSyncMessage(final FriendlyByteBuf source)
    {
        copy(source);
    }

    protected DataSyncMessage(final Consumer<FriendlyByteBuf> writer)
    {
        final var buffer = new FriendlyByteBuf(Unpooled.buffer());
        try
        {
            writer.accept(buffer);
            copy(buffer);
        }
        finally
        {
            buffer.release();
        }
    }

    private void copy(final FriendlyByteBuf source)
    {
        payload = new byte[source.readableBytes()];
        source.getBytes(source.readerIndex(), payload);
    }

    @Override
    public final void fromBytes(@NotNull final FriendlyByteBuf buf)
    {
        payload = new byte[buf.readableBytes()];
        buf.readBytes(payload);
    }

    @Override
    public final void toBytes(@NotNull final FriendlyByteBuf buf)
    {
        buf.writeBytes(payload);
    }

    @Override
    public final LogicalSide getExecutionSide()
    {
        return LogicalSide.CLIENT;
    }

    @Override
    public final void onExecute(final NetworkEvent.Context context, final boolean isLogicalServer)
    {
        final var client = ClientMessageBridge.get();
        if (isLogicalServer || client == null) return;
        final var reader = new FriendlyByteBuf(Unpooled.wrappedBuffer(payload));
        try
        {
            deliver(client, reader);
        }
        finally
        {
            reader.release();
        }
    }

    protected abstract void deliver(ClientMessageBridge client, FriendlyByteBuf data);
}
