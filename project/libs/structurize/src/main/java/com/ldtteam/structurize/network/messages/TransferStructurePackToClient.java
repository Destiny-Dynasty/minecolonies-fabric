package com.ldtteam.structurize.network.messages;

import com.ldtteam.structurize.storage.ClientStructurePackLoader;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.FriendlyByteBuf;
import com.ldtteam.structurize.network.LogicalSide;
import com.ldtteam.structurize.network.NetworkEvent;
import org.jetbrains.annotations.Nullable;

/**
 * Transfer a zipped structure pack to the client.
 */
public class TransferStructurePackToClient implements IMessage
{
    /**
     * Payload of the message (to transfer to client).
     */
    private final byte[] payload;

    /**
     * The name of the structure pack.
     */
    private final String packname;

    /**
     * If the last message.
     */
    private final boolean eol;

    /**
     * Public standard constructor.
     */
    public TransferStructurePackToClient(final FriendlyByteBuf buf)
    {
        this.packname = buf.readUtf(32767);
        this.eol = buf.readBoolean();
        this.payload = buf.readByteArray();
    }

    /**
     * Transfer a zipped structure pack to the client.
     * @param packName the name of the structure pack.
     * @param payload the payload.
     * @param eol if last message to client.
     */
    public TransferStructurePackToClient(final String packName, final ByteBuf payload, final boolean eol)
    {
        this.packname = packName;
        this.eol = eol;
        try
        {
            this.payload = io.netty.buffer.ByteBufUtil.getBytes(payload);
        }
        finally
        {
            payload.release();
        }
    }

    public TransferStructurePackToClient(final String packName, final byte[] payload, final boolean eol)
    {
        this.packname = packName;
        this.payload = payload;
        this.eol = eol;
    }

    @Override
    public void toBytes(final FriendlyByteBuf buf)
    {
        buf.writeUtf(this.packname);
        buf.writeBoolean(this.eol);
        buf.writeByteArray(payload);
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
        if (!isLogicalServer)
        {
            ClientStructurePackLoader.onStructurePackTransfer(this.packname, this.payload, this.eol);
        }
    }
}
