package com.ldtteam.structurize.storage;

import io.netty.buffer.ByteBufUtil;
import java.util.HashMap;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.ldtteam.structurize.Network;
import com.ldtteam.structurize.Structurize;
import com.ldtteam.structurize.api.util.Log;
import com.ldtteam.structurize.api.util.constant.Constants;
import com.ldtteam.structurize.network.messages.NotifyServerAboutStructurePacksMessage;
import com.ldtteam.structurize.network.messages.SyncSettingsToServer;
import com.ldtteam.structurize.storage.rendering.RenderingCache;
import com.ldtteam.structurize.util.IOPool;
import io.netty.buffer.ByteBuf;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;

import static com.ldtteam.structurize.api.util.constant.Constants.*;

/**
 * Client side structure pack discovery.
 */
public class ClientStructurePackLoader
{
    /**
     * Different states of the client structure loading progress.
     */
    public enum ClientLoadingState
    {
        LOADING,
        FINISHED_LOADING,
        SYNCING,
        FINISHED_SYNCING
    }

    /**
     * Set after the client finished loading the schematics.
     */
    public static volatile ClientLoadingState loadingState = ClientLoadingState.LOADING;

    private static boolean registered;
    private static final Map<String, Integer> expected = new HashMap<>();
    private static final List<StructurePackArchive> mounted = new ArrayList<>();
    private static volatile long session;
    private static volatile List<String> installedMods = List.of();

    /** Registers the client tick hook used for pack synchronization. */
    public static synchronized void register()
    {
        if (registered)
        {
            return;
        }
        registered = true;
        ClientTickEvents.END_CLIENT_TICK.register(client -> onWorldTick());
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> releasePacks());
    }

    /**
     * Called on client mod construction.
     */
    public static void onClientLoading()
    {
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

        if (Minecraft.getInstance() == null)
        {
            // RunData
            return;
        }

        final Path gameFolder = Minecraft.getInstance().gameDirectory.toPath();
        final String playerName = Minecraft.getInstance().getUser().getName();
        final long request = session;
        installedMods = List.copyOf(modList);

        IOPool.execute(() ->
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
                final Path outputPath = gameFolder.resolve(BLUEPRINT_FOLDER);
                if (!Files.exists(outputPath))
                {
                    Files.createDirectory(outputPath);
                }

                final Path clientPackPath = outputPath.resolve(playerName.toLowerCase(Locale.US));
                if (!Files.exists(clientPackPath))
                {
                    Files.createDirectory(clientPackPath);
                    Files.createDirectory(clientPackPath.resolve(SCANS_FOLDER));
                    JsonObject jsonObject = new JsonObject();
                    jsonObject.addProperty("version", 1);
                    jsonObject.addProperty("pack-format", 1);
                    jsonObject.addProperty("desc", "This is your local Structurepack. This is where all your scans go.");
                    final JsonArray authorArray = new JsonArray();
                    authorArray.add(playerName);
                    jsonObject.add("authors", authorArray);
                    final JsonArray modsArray = new JsonArray();
                    modsArray.add(Constants.MOD_ID);
                    jsonObject.add("mods", modsArray);
                    jsonObject.addProperty("name", playerName);
                    jsonObject.addProperty("icon",  "");

                    Files.write(clientPackPath.resolve("pack.json"), jsonObject.toString().getBytes());
                }

                try (final Stream<Path> paths = Files.list(outputPath))
                {
                    paths.forEach(element -> StructurePacks.discoverPackAtPath(element, false, modList, false, LOCAL));
                }
            }
            catch (IOException e)
            {
                Log.getLogger().warn("Failed loading packs from main folder path: " + gameFolder.toString());
            }

            Log.getLogger().info("Finished discovering client structure packs");

            if (request == session)
            {
                loadingState = ClientLoadingState.FINISHED_LOADING;
                StructurePacks.setFinishedLoading();
            }
        });
    }

    public static void onWorldTick()
    {
        final var client = Minecraft.getInstance();
        if (loadingState == ClientLoadingState.FINISHED_LOADING && client.level != null && client.getConnection() != null)
        {
            loadingState = ClientLoadingState.SYNCING;
            Network.getNetwork().sendToServer(new NotifyServerAboutStructurePacksMessage(StructurePacks.getPackMetas()));
        }
        else if (client.level == null && client.getConnection() == null
            && (loadingState == ClientLoadingState.SYNCING || loadingState == ClientLoadingState.FINISHED_SYNCING))
        {
            releasePacks();
            RenderingCache.clear();
            onClientLoading();
        }
    }

    /**
     * On receiving server structure pack update.
     *
     * @param serverStructurePacks the server structure packs.
     */
    public static synchronized void onServerSyncAttempt(final Map<String, Integer> serverStructurePacks)
    {
        Network.getNetwork().sendToServer(new SyncSettingsToServer());
        final var player = Minecraft.getInstance().player;
        if (player != null && serverStructurePacks.containsKey(player.getGameProfile().getName()))
        {
            player.sendSystemMessage(Component.translatable("structurize.pack.equaluser.error"));
        }

        expected.clear();
        for (final StructurePackMeta local : StructurePacks.getPackMetas())
        {
            if (!local.isImmutable() && !serverStructurePacks.containsKey(local.getName())
                && !Structurize.getConfig().getServer().allowPlayerSchematics.get())
            {
                StructurePacks.disablePack(local.getName());
            }
        }
        serverStructurePacks.forEach((name, version) -> {
            final StructurePackMeta local = StructurePacks.getStructurePack(name);
            if (local == null || local.isImmutable() || local.getVersion() != version)
            {
                expected.put(name, version);
            }
        });
        if (expected.isEmpty()) finishSync();
    }

    private static void finishSync()
    {
        expected.clear();
        if (StructurePacks.selectedPack == null)
        {
            StructurePacks.selectedPack = StructurePacks.getPackMetas().stream().findFirst().orElse(null);
        }
        loadingState = ClientLoadingState.FINISHED_SYNCING;
        StructurePacks.setFinishedLoading();
    }

    private static synchronized void releasePacks()
    {
        ++session;
        expected.clear();
        loadingState = ClientLoadingState.LOADING;
        StructurePacks.clearPacks();
        for (final var archive : mounted) close(archive);
        mounted.clear();
    }

    private static void close(final StructurePackArchive archive)
    {
        try
        {
            archive.close();
        }
        catch (final IOException e)
        {
            Log.getLogger().warn("Cannot close temporary server structure pack", e);
        }
    }

    public static void onStructurePackTransfer(final String name, final ByteBuf payload, final boolean last)
    {
        try
        {
            onStructurePackTransfer(name, ByteBufUtil.getBytes(payload), last);
        }
        finally
        {
            payload.release();
        }
    }

    public static synchronized void onStructurePackTransfer(final String name, final byte[] payload, final boolean last)
    {
        final Integer version = expected.remove(name);
        if (version == null) return;
        final long request = session;
        IOPool.execute(() -> {
            if (request != session) return;
            StructurePackArchive archive = null;
            try
            {
                archive = StructurePackArchive.open(payload);
                final StructurePackMeta pack = StructurePacks.readPack(archive.root(), true, installedMods, LOCAL);
                if (pack == null || !name.equals(pack.getName()) || version != pack.getVersion())
                {
                    throw new IOException("The structure pack does not match the server manifest");
                }
                synchronized (ClientStructurePackLoader.class)
                {
                    if (request != session) return;
                    StructurePacks.registerPack(pack);
                    mounted.add(archive);
                    archive = null;
                }
            }
            catch (final IOException | RuntimeException e)
            {
                Log.getLogger().warn("Cannot load server structure pack {}", name, e);
            }
            finally
            {
                if (archive != null) close(archive);
                // Transfers and local discovery share a single ordered IO queue.
                synchronized (ClientStructurePackLoader.class)
                {
                    if (request == session && last) finishSync();
                }
            }
        });
    }

    public static Path zipSlipProtect(ZipEntry zipEntry, Path targetDir) throws IOException
    {
        Path targetDirResolved = targetDir.resolve(zipEntry.getName());
        Path normalizePath = targetDirResolved.normalize();
        if (!normalizePath.startsWith(targetDir.normalize()))
        {
            throw new IOException("Bad zip entry: " + zipEntry.getName());
        }

        return normalizePath;
    }

    /**
     * Handles the save message of scans.
     *
     * @param compound compound to store.
     * @param fileName milli seconds for fileName.
     */
    public static void handleSaveScanMessage(final CompoundTag compound, final String fileName)
    {
        final String packName = Minecraft.getInstance().getUser().getName().toLowerCase(Locale.US);
        StructurePacks.selectedPack = StructurePacks.getStructurePack(Minecraft.getInstance().getUser().getName());
        RenderingCache.getOrCreateBlueprintPreviewData("blueprint").setBlueprintFuture(
          StructurePacks.storeBlueprint(packName, compound, Minecraft.getInstance().gameDirectory.toPath()
            .resolve(BLUEPRINT_FOLDER)
            .resolve(Minecraft.getInstance().getUser().getName().toLowerCase(Locale.US))
            .resolve(SCANS_FOLDER).resolve(fileName)));
        RenderingCache.getOrCreateBlueprintPreviewData("blueprint").setPos(null);
        Minecraft.getInstance().player.displayClientMessage(Component.translatable("Scan successfully saved as %s", fileName), false);
    }
}
