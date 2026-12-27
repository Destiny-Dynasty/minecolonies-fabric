package com.minecolonies.coremod.research;

import com.minecolonies.fabric.network.DataSyncMessage;
import com.minecolonies.fabric.network.ClientMessageBridge;
import net.minecraft.network.FriendlyByteBuf;

/**
 * The message used to synchronize global research trees from a server to a remote client.
 */
public class GlobalResearchTreeMessage extends DataSyncMessage
{
    public GlobalResearchTreeMessage()
    {
    }

    public GlobalResearchTreeMessage(final FriendlyByteBuf buffer)
    {
        super(buffer);
    }

    public GlobalResearchTreeMessage(final java.util.function.Consumer<FriendlyByteBuf> writer)
    {
        super(writer);
    }

    @Override
    protected void deliver(final ClientMessageBridge client, final FriendlyByteBuf data)
    {
        client.handleGlobalResearchTreeMessage(data);
    }
}
