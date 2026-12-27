package com.minecolonies.coremod.colony.crafting;

import com.minecolonies.fabric.network.DataSyncMessage;
import com.minecolonies.fabric.network.ClientMessageBridge;
import net.minecraft.network.FriendlyByteBuf;

/**
 * The message used to synchronize crafter recipes from a server to a client.
 */
public class CustomRecipeManagerMessage extends DataSyncMessage
{
    public CustomRecipeManagerMessage()
    {
    }

    public CustomRecipeManagerMessage(final FriendlyByteBuf buffer)
    {
        super(buffer);
    }

    public CustomRecipeManagerMessage(final java.util.function.Consumer<FriendlyByteBuf> writer)
    {
        super(writer);
    }

    @Override
    protected void deliver(final ClientMessageBridge client, final FriendlyByteBuf data)
    {
        client.handleCustomRecipeManagerMessage(data);
    }
}
