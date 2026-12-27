package com.minecolonies.coremod.network.messages.client;

import com.minecolonies.fabric.network.DataSyncMessage;
import net.minecraft.network.FriendlyByteBuf;

import com.minecolonies.fabric.network.ClientMessageBridge;

/**
 * The message used to synchronize global quest data from a server to a remote client.
 */
public class GlobalQuestSyncMessage extends DataSyncMessage
{
    public GlobalQuestSyncMessage()
    {
    }

    public GlobalQuestSyncMessage(final FriendlyByteBuf buffer)
    {
        super(buffer);
    }

    public GlobalQuestSyncMessage(final java.util.function.Consumer<FriendlyByteBuf> writer)
    {
        super(writer);
    }

    @Override
    protected void deliver(final ClientMessageBridge client, final FriendlyByteBuf data)
    {
        client.handleGlobalQuestSyncMessage(data);
    }
}
