package com.minecolonies.coremod.network.messages.client;

import com.minecolonies.fabric.network.DataSyncMessage;
import com.minecolonies.api.IMinecoloniesAPI;
import net.minecraft.network.FriendlyByteBuf;

import com.minecolonies.fabric.network.ClientMessageBridge;

/**
 * Message to update the recipes on the client side.
 */
public class UpdateClientWithCompatibilityMessage extends DataSyncMessage
{
    public UpdateClientWithCompatibilityMessage()
    {
    }

    public UpdateClientWithCompatibilityMessage(final boolean dummy)
    {
        super(buffer -> IMinecoloniesAPI.getInstance().getColonyManager().getCompatibilityManager().serialize(buffer));
    }

    @Override
    protected void deliver(final ClientMessageBridge client, final FriendlyByteBuf data)
    {
        client.handleUpdateClientWithCompatibilityMessage(data);
    }
}
