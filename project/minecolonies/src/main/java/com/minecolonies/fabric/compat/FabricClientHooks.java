package com.minecolonies.fabric.compat;

import com.minecolonies.fabric.network.ClientMessageBridge;
import net.minecraft.core.BlockPos;

/** Client conveniences that remain safe to call from common code. */
public final class FabricClientHooks
{
    private FabricClientHooks()
    {
    }

    public static void openReactivationWindow(final BlockPos pos)
    {
        final ClientMessageBridge client = ClientMessageBridge.get();
        if (client != null) client.openReactivationWindow(pos);
    }

    public static boolean isClientWorldEmpty()
    {
        final ClientMessageBridge client = ClientMessageBridge.get();
        return client != null && client.isClientWorldEmpty();
    }
}
