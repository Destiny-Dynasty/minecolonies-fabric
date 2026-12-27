package com.minecolonies.fabric.client.network;

import com.minecolonies.fabric.capability.CapabilityHooks;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import com.minecolonies.fabric.common.MinecraftForge;
import com.minecolonies.fabric.client.event.ClientPlayerNetworkEvent;
import com.minecolonies.coremod.Network;
import com.ldtteam.structurize.config.fabric.ConfigSnapshotCodec;
import com.minecolonies.fabric.config.FabricConfiguration;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.network.chat.Component;

/** Client-only network entrypoint; common configuration code never loads Minecraft client classes. */
public final class ClientConfigurationHooks
{
    private static ClientPacketListener connection;
    private static ClientLevel level;

    private ClientConfigurationHooks() { }

    public static void register()
    {
        ClientPlayNetworking.registerGlobalReceiver(FabricConfiguration.CHANNEL, (client, handler, buffer, sender) -> {
            final String json = buffer.readUtf(ConfigSnapshotCodec.MAX_LENGTH);
            client.execute(() -> {
                // Integrated servers share the live objects; a network override must not replace their local snapshot.
                if (client.getSingleplayerServer() != null || handler != client.getConnection()) { return; }
                try { FabricConfiguration.applyRemote(json); }
                catch (final RuntimeException exception)
                {
                    org.slf4j.LoggerFactory.getLogger("minecolonies/config").error("Rejected invalid server configuration", exception);
                    handler.getConnection().disconnect(Component.literal("MineColonies: invalid or incompatible server configuration. Update both client and server."));
                }
            });
        });
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) ->
        {
            if (connection != null && connection != handler) close(connection);
            connection = handler;
            level = handler.getLevel();
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> close(handler)));
        ClientTickEvents.END_CLIENT_TICK.register(client ->
        {
            if (connection == null) return;
            // A rapid disconnect while joining can clear the client before Fabric
            // dispatches the play disconnect event. The next connection must start clean.
            if (client.level == null && client.getConnection() == null)
            {
                close(connection);
            }
            else if (client.level != null && client.level != level && connection == client.getConnection())
            {
                CapabilityHooks.releaseLevel(level);
                level = client.level;
            }
        });
    }

    private static void close(final ClientPacketListener handler)
    {
        if (handler != connection) return;
        connection = null;
        CapabilityHooks.releaseLevel(level);
        level = null;
        FabricConfiguration.restoreLocal();
        com.ldtteam.structurize.config.ServerConfigurationPersistence.restoreLocal();
        Network.getNetwork().fragments().clearClient();
        MinecraftForge.EVENT_BUS.post(new ClientPlayerNetworkEvent.LoggingOut());
    }
}
