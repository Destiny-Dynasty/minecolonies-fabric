package com.ldtteam.structurize.storage;

import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import com.ldtteam.structurize.Network;
import com.ldtteam.structurize.api.util.Log;
import com.ldtteam.structurize.network.messages.NotifyClientAboutStructurePacksMessage;
import com.ldtteam.structurize.network.messages.TransferStructurePackToClient;
import com.ldtteam.structurize.util.IOPool;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;

import java.io.File;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Stream;

import static com.ldtteam.structurize.api.util.constant.Constants.*;

/**
 * Here we load the structure packs on the server side.
 */
public class ServerStructurePackLoader
{
    /**
     * Different states of the client structure loading progress.
     */
    public enum ServerLoadingState
    {
        UNINITIALIZED,
        LOADING,
        FINISHED_LOADING,
        FINISHED_SYNCING
    }

    // Accessed only on the logical server. A pack awaiting several clients
    // is compressed once. Never queue a full ZIP per player and per pack.
    private static final Map<StructurePackMeta, Set<UUID>> pending = new LinkedHashMap<>();
    private static final Map<UUID, Integer> remaining = new HashMap<>();
    private static Future<byte[]> encoding;
    private static StructurePackMeta current;

    /**
     * Map of the client sync requests that have to be handled yet.
     */
    private static final Map<UUID, Map<String, Integer>> clientSyncRequests = new HashMap<>();

    /**
     * Set after the client finished loading the schematics.
     */
    public static volatile ServerStructurePackLoader.ServerLoadingState loadingState = ServerLoadingState.UNINITIALIZED;

    private static boolean registered;

    /** Registers the server tick hook used for deferred pack transfers. */
    public static synchronized void register()
    {
        if (registered)
        {
            return;
        }
        registered = true;
        ServerLifecycleEvents.SERVER_STARTING.register(server -> onServerStarting());
        ServerTickEvents.END_WORLD_TICK.register(ServerStructurePackLoader::onWorldTick);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> forget(handler.player.getUUID()));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            if (encoding != null) encoding.cancel(false);
            current = null;
            encoding = null;
            pending.clear();
            remaining.clear();
            clientSyncRequests.clear();
            loadingState = ServerLoadingState.UNINITIALIZED;
        });
    }

    /**
     * Called on server mod construction.
     */
    public static void onServerStarting()
    {
        loadingState = ServerLoadingState.LOADING;
        final List<Path> modPaths = new ArrayList<>();
        final List<String> modOrigins = new ArrayList<>();
        final List<String> modList = new ArrayList<>();
        FabricLoader.getInstance().getAllMods().forEach(mod -> {
            final String modId = mod.getMetadata().getId();
            modList.add(modId);
            mod.findPath(BLUEPRINT_FOLDER).ifPresent(path -> {
                modPaths.add(path);
                modOrigins.add(modId);
            });
        });

        final Path gameFolder = new File(".").toPath();

        IOPool.execute(() ->
        {
            try
            {
                // This loads from the jar
                for (int modIndex = 0; modIndex < modPaths.size(); modIndex++)
                        {
                            final Path modPath = modPaths.get(modIndex);
                            final String modOrigin = modOrigins.get(modIndex);
                            try
                            {
                                try (final Stream<Path> paths = Files.list(modPath))
                                {
                                    paths.forEach(element -> StructurePacks.discoverPackAndNestedStyles(element, modList, modOrigin));
                                }
                            }
                    catch (IOException e)
                    {
                        Log.getLogger().warn("Failed loading packs from mod path: " + modPath.toString());
                    }
                }

                // Now we load from the main folder.
                try
                {
                    if (Files.isDirectory(gameFolder.resolve(BLUEPRINT_FOLDER)))
                    try (final Stream<Path> paths = Files.list(gameFolder.resolve(BLUEPRINT_FOLDER)))
                    {
                        paths.forEach(element -> StructurePacks.discoverPackAtPath(element, false, modList, false, LOCAL));
                    }
                }
                catch (IOException e)
                {
                    Log.getLogger().warn("Failed loading packs from main folder path: " + gameFolder);
                }

                // Now we load from the client caches.
                try
                {
                    if (Files.isDirectory(gameFolder.resolve(BLUEPRINT_FOLDER).resolve(CLIENT_FOLDER)))
                    try (final Stream<Path> paths = Files.list(gameFolder.resolve(BLUEPRINT_FOLDER).resolve(CLIENT_FOLDER)))
                    {
                        paths.forEach(element ->
                        {
                            try
                            {
                                try (final Stream<Path> subPaths = Files.list(element))
                                {
                                    subPaths.forEach(subElement -> StructurePacks.discoverPackAtPath(subElement, false, modList, true, LOCAL));
                                }
                            }
                            catch (IOException e)
                            {
                                Log.getLogger().warn("Failed loading client pack from folder path: " + element);
                            }
                        });
                    }
                }
                catch (IOException e)
                {
                    Log.getLogger().warn("Failed loading client packs from main folder path: " + gameFolder);
                }

                Log.getLogger().info("Finished discovering server structure packs");
            }
            catch (final Exception e)
            {
                Log.getLogger().error("Schematic discovery failed", e);
            }
            finally
            {
                loadingState = ServerLoadingState.FINISHED_LOADING;
                StructurePacks.setFinishedLoading();
            }
        });
    }

    /**
     * Called on client sync attempt.
     * @param clientStructurePacks the client structure packs.
     */
    public static void onClientSyncAttempt(final Map<String, Integer> clientStructurePacks, final ServerPlayer player)
    {
        if (loadingState == ServerLoadingState.UNINITIALIZED)
        {
            Network.getNetwork().sendToPlayer(new NotifyClientAboutStructurePacksMessage(Collections.emptyMap()), player);
            // Noop Single Player, Nothing to do here.
            return;
        }

        if (loadingState == ServerLoadingState.FINISHED_LOADING || loadingState == ServerLoadingState.FINISHED_SYNCING)
        {
            handleClientUpdate(clientStructurePacks, player);
        }
        else
        {
            clientSyncRequests.put(player.getUUID(), clientStructurePacks);
        }
    }

    public static void onWorldTick(final ServerLevel level)
    {
        if (level != level.getServer().overworld()) return;
        if (loadingState == ServerLoadingState.FINISHED_LOADING && !clientSyncRequests.isEmpty())
        {
            loadingState = ServerLoadingState.FINISHED_SYNCING;
            final var queued = new HashMap<>(clientSyncRequests);
            clientSyncRequests.clear();
            queued.forEach((id, packs) -> {
                final ServerPlayer player = level.getServer().getPlayerList().getPlayer(id);
                if (player != null) handleClientUpdate(packs, player);
            });
        }
        if (encoding == null || !encoding.isDone()) return;

        final StructurePackMeta pack = current;
        final var clients = pending.remove(pack);
        byte[] data;
        try
        {
            data = encoding.get();
        }
        catch (final InterruptedException e)
        {
            Thread.currentThread().interrupt();
            data = new byte[0];
        }
        catch (final ExecutionException | CancellationException e)
        {
            Log.getLogger().warn("Could not transfer structure pack {}", pack.getName(), e);
            // Still terminate this transfer so other packs and the UI are not blocked.
            data = new byte[0];
        }
        current = null;
        encoding = null;
        startNext();
        if (clients == null || clients.isEmpty()) return;

        final List<ServerPlayer> more = new ArrayList<>();
        final List<ServerPlayer> done = new ArrayList<>();
        for (final UUID id : clients)
        {
            final Integer count = remaining.get(id);
            if (count == null) continue;
            if (count == 1) remaining.remove(id);
            else remaining.put(id, count - 1);
            final ServerPlayer player = level.getServer().getPlayerList().getPlayer(id);
            if (player != null) (count == 1 ? done : more).add(player);
        }
        if (!more.isEmpty()) Network.getNetwork().sendToPlayers(new TransferStructurePackToClient(pack.getName(), data, false), more);
        if (!done.isEmpty()) Network.getNetwork().sendToPlayers(new TransferStructurePackToClient(pack.getName(), data, true), done);
    }

    private static void forget(final UUID id)
    {
        clientSyncRequests.remove(id);
        if (remaining.remove(id) != null)
        {
            pending.entrySet().removeIf(entry -> {
                entry.getValue().remove(id);
                return entry.getValue().isEmpty() && entry.getKey() != current;
            });
        }
    }

    private static void startNext()
    {
        if (encoding == null && !pending.isEmpty())
        {
            current = pending.keySet().iterator().next();
            final Path root = current.getPath();
            encoding = IOPool.submit(() -> StructurePackArchive.encode(root));
        }
    }

    private static void handleClientUpdate(final Map<String, Integer> clientStructurePacks, final ServerPlayer player)
    {
        final UUID id = player.getUUID();
        forget(id);
        final var offered = new HashMap<String, StructurePackMeta>();
        int count = 0;
        for (final StructurePackMeta pack : StructurePacks.getPackMetas())
        {
            if (pack.isImmutable()) continue;
            offered.put(pack.getName(), pack);
            if (clientStructurePacks.getOrDefault(pack.getName(), -1) != pack.getVersion())
            {
                pending.computeIfAbsent(pack, ignored -> new HashSet<>()).add(id);
                count++;
            }
        }
        Network.getNetwork().sendToPlayer(new NotifyClientAboutStructurePacksMessage(offered), player);
        if (count > 0)
        {
            remaining.put(id, count);
            startNext();
        }
    }
}
