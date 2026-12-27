package com.ldtteam.structurize.storage.rendering;

import com.ldtteam.structurize.Network;
import com.ldtteam.structurize.config.BlueprintRenderSettings;
import com.ldtteam.structurize.network.messages.SyncPreviewCacheToClient;
import com.ldtteam.structurize.storage.rendering.types.BlueprintPreviewData;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Tuple;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static com.ldtteam.structurize.api.util.constant.Constants.DISPLAY_SHARED;
import static com.ldtteam.structurize.api.util.constant.Constants.SHARE_PREVIEWS;

/** Distributes positions and blueprint keys. Only clients need to open blueprint files. */
public final class ServerPreviewDistributor
{
    // Server thread only. A respawn replaces the player instance, so keep just IDs here.
    private static final Set<UUID> viewers = new HashSet<>();
    private static final Map<UUID, Set<UUID>> recipients = new HashMap<>();
    private static boolean registered;

    private ServerPreviewDistributor()
    {
    }

    public static synchronized void register()
    {
        if (registered) return;
        registered = true;
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            final UUID id = handler.getPlayer().getUUID();
            viewers.remove(id);
            clearOwner(server, id);
            removeViewer(id, null);
        });
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, from, to) -> resetWorld(player));
        ServerPlayerEvents.AFTER_RESPAWN.register((old, player, alive) -> resetWorld(player));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            viewers.clear();
            recipients.clear();
        });
    }

    private static void resetWorld(final ServerPlayer player)
    {
        clearOwner(player.server, player.getUUID());
        removeViewer(player.getUUID(), player);
    }

    private static void removeViewer(final UUID viewer, final ServerPlayer online)
    {
        recipients.entrySet().removeIf(entry -> {
            if (entry.getValue().remove(viewer) && online != null)
            {
                Network.getNetwork().sendToPlayer(clearMessage(entry.getKey()), online);
            }
            return entry.getValue().isEmpty();
        });
    }

    private static SyncPreviewCacheToClient clearMessage(final UUID owner)
    {
        return new SyncPreviewCacheToClient(new BlueprintPreviewData(), owner.toString());
    }

    private static void clearOwner(final MinecraftServer server, final UUID owner)
    {
        final Set<UUID> previous = recipients.remove(owner);
        if (previous == null) return;
        final var message = clearMessage(owner);
        for (final UUID id : previous)
        {
            final ServerPlayer viewer = server.getPlayerList().getPlayer(id);
            if (viewer != null) Network.getNetwork().sendToPlayer(message, viewer);
        }
    }

    public static void distribute(final BlueprintPreviewData preview, final Player player)
    {
        if (!(player instanceof ServerPlayer sender) || viewers.isEmpty()) return;
        final UUID owner = sender.getUUID();
        if (!preview.hasSharedSelection() || preview.getPos() == null)
        {
            clearOwner(sender.server, owner);
            return;
        }

        final Set<UUID> previous = recipients.remove(owner);
        final ArrayList<ServerPlayer> targets = new ArrayList<>();
        final Set<UUID> next = new HashSet<>();
        for (final UUID id : viewers)
        {
            if (owner.equals(id)) continue;
            final ServerPlayer viewer = sender.server.getPlayerList().getPlayer(id);
            if (viewer == null || !viewer.isAlive() || sender.level() != viewer.level()
              || viewer.blockPosition().distSqr(preview.getPos()) >= 128 * 128) continue;
            next.add(id);
            targets.add(viewer);
            if (previous != null) previous.remove(id);
        }
        if (previous != null && !previous.isEmpty())
        {
            recipients.put(owner, previous);
            clearOwner(sender.server, owner);
        }
        if (!targets.isEmpty())
        {
            recipients.put(owner, next);
            Network.getNetwork().sendToPlayers(new SyncPreviewCacheToClient(preview, owner.toString()), targets);
        }
    }

    public static void register(final UUID uuid, final Tuple<ServerPlayer, BlueprintRenderSettings> settings)
    {
        final Map<String, Boolean> values = settings.getB().renderSettings;
        if (Boolean.TRUE.equals(values.get(DISPLAY_SHARED))) viewers.add(uuid);
        else if (viewers.remove(uuid)) removeViewer(uuid, settings.getA());
        if (!Boolean.TRUE.equals(values.get(SHARE_PREVIEWS))) clearOwner(settings.getA().server, uuid);
    }
}
