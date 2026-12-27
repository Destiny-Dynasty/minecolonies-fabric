package com.ldtteam.structurize.storage;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.WeakHashMap;
import java.nio.file.StandardOpenOption;
import java.nio.file.StandardCopyOption;
import java.nio.file.LinkOption;
import java.nio.file.InvalidPathException;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.Level;
import net.minecraft.resources.ResourceKey;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import com.ldtteam.structurize.Structurize;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.ldtteam.structurize.Network;
import com.ldtteam.structurize.api.util.Log;
import com.ldtteam.structurize.api.util.Utils;
import com.ldtteam.structurize.api.util.constant.Constants;
import com.ldtteam.structurize.blocks.interfaces.ISpecialCreativeHandlerAnchorBlock;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.management.Manager;
import com.ldtteam.structurize.network.messages.BlueprintSyncMessage;
import com.ldtteam.structurize.network.messages.BuildToolPlacementMessage;
import com.ldtteam.structurize.network.messages.ClientBlueprintRequestMessage;
import com.ldtteam.structurize.placement.StructurePlacer;
import com.ldtteam.structurize.placement.structure.CreativeStructureHandler;
import com.ldtteam.structurize.placement.structure.IStructureHandler;
import com.ldtteam.structurize.util.IOPool;
import com.ldtteam.structurize.util.PlacementSettings;
import com.ldtteam.structurize.util.TickedWorldOperation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.state.BlockState;
import net.fabricmc.loader.api.FabricLoader;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static com.ldtteam.structurize.api.util.constant.Constants.*;

/**
 * Class where blueprint placement is handled.
 */
public class BlueprintPlacementHandling
{
    private record Request(BuildToolPlacementMessage.HandlerType type, String handler, String pack, String path,
                           ResourceKey<Level> dimension, BlockPos pos, Rotation rotation, Mirror mirror)
    {
    }

    // Accessed only on the server thread. Do not carry a previous player's
    // pending placements to a replacement connection or another dimension.
    private static final Map<ServerPlayer, Map<Request, Long>> requested = new WeakHashMap<>();

    private static boolean canPlace(final BuildToolPlacementMessage message)
    {
        final ServerPlayer player = message.player;
        if (!(message.world instanceof ServerLevel level) || player == null || player.level() != level || player.isRemoved()
            || !player.isAlive() || !player.mayBuild() || player.isSpectator()
            || level.getServer().getPlayerList().getPlayer(player.getUUID()) != player
            || !level.isInWorldBounds(message.pos) || !level.hasChunkAt(message.pos) || !level.mayInteract(player, message.pos)) return false;
        if (message.type != BuildToolPlacementMessage.HandlerType.Survival) return player.isCreative();
        return SurvivalBlueprintHandlers.getHandler(message.handlerId) != null;
    }

    @Nullable
    private static String relativeBlueprint(@Nullable final String supplied)
    {
        if (supplied == null || !supplied.endsWith(".blueprint")) return null;
        try
        {
            final String path = supplied.replace('\\', '/');
            if (path.indexOf(':') != -1 || path.startsWith("/")) return null;
            final Path relative = Path.of(path).normalize();
            return relative.isAbsolute() || relative.startsWith("..") ? null : relative.toString().replace('\\', '/');
        }
        catch (final InvalidPathException invalid)
        {
            return null;
        }
    }

    private static boolean isPackName(final String name)
    {
        return !name.isBlank() && !name.equals(".") && !name.equals("..") && name.indexOf('/') < 0
          && name.indexOf('\\') < 0 && name.indexOf(':') < 0;
    }

    /**
     * Handle placement with the help of a placement message.
     * @param message the placement message.
     */
    public static void handlePlacement(final BuildToolPlacementMessage message)
    {
        if (!canPlace(message)) return;
        final String path = relativeBlueprint(message.blueprintPath);
        if (path == null) return;
        if (StructurePacks.hasPack(message.structurePackId))
        {
            final var plan = StructurePacks.getBlueprintFuture(message.structurePackId, path);
            ServerFutureProcessor.queueBlueprint(new ServerFutureProcessor.BlueprintProcessingData(plan, message.world, blueprint -> process(blueprint, message)));
            return;
        }

        if (!Structurize.getConfig().getServer().allowPlayerSchematics.get() || !isPackName(message.structurePackId)) return;
        final var pending = requested.computeIfAbsent(message.player, ignored -> new LinkedHashMap<>());
        final long now = message.world.getGameTime();
        pending.values().removeIf(deadline -> deadline < now);
        final var key = new Request(message.type, message.handlerId, message.structurePackId, path,
          message.world.dimension(), message.pos, message.rotation, message.mirror);
        if (pending.size() >= 32 || pending.putIfAbsent(key, now + 1200) != null) return;
        Network.getNetwork().sendToPlayer(new ClientBlueprintRequestMessage(message), message.player);
    }

    /**
     * Do the actual on-thread placement of the blueprint.
     * @param blueprint the blueprint.
     * @param message the context.
     */
    private static void process(final @Nullable Blueprint blueprint, final @NotNull BuildToolPlacementMessage message)
    {
        if (!canPlace(message)) return;
        if (blueprint == null)
        {
            Log.getLogger().warn("Couldn't retrieve blueprint: " + message.blueprintPath);
            return;
        }
        if (message.type == BuildToolPlacementMessage.HandlerType.Survival)
        {
            final ISurvivalBlueprintHandler handler = SurvivalBlueprintHandlers.getHandler(message.handlerId);
            if (handler != null)
            {
                handler.handle(blueprint,
                        message.structurePackId,
                        message.blueprintPath,
                        message.clientPack,
                        message.world,
                        message.player,
                        message.pos,
                        new PlacementSettings(message.mirror, message.rotation));
            }
            return;
        }

        final BlockState anchor = blueprint.getBlockState(blueprint.getPrimaryBlockOffset());
        blueprint.rotateWithMirror(message.rotation, message.mirror == Mirror.NONE ? Mirror.NONE : Mirror.FRONT_BACK, message.world);

        final IStructureHandler structure;
        if (anchor.getBlock() instanceof ISpecialCreativeHandlerAnchorBlock)
        {
           if (!((ISpecialCreativeHandlerAnchorBlock) anchor.getBlock()).setup(message.player, message.world, message.pos, blueprint, new PlacementSettings(message.mirror, message.rotation),
              message.type == BuildToolPlacementMessage.HandlerType.Pretty, message.structurePackId, message.blueprintPath))
           {
               return;
           }
            structure =
              ((ISpecialCreativeHandlerAnchorBlock) anchor.getBlock()).getStructureHandler(message.world, message.pos, blueprint, new PlacementSettings(message.mirror, message.rotation),
                message.type == BuildToolPlacementMessage.HandlerType.Pretty);
        }
        else
        {
            structure = new CreativeStructureHandler(message.world,
              message.pos,
              blueprint,
              new PlacementSettings(message.mirror, message.rotation),
              message.type == BuildToolPlacementMessage.HandlerType.Pretty);
        }

        final StructurePlacer instantPlacer = new StructurePlacer(structure);
        Manager.addToQueue(new TickedWorldOperation(instantPlacer, message.player));
        Utils.playSuccessSound(message.player);
    }

    /** Complete a requested custom plan on the same server level and player session. */
    public static void handlePlacement(final BlueprintSyncMessage reply, final ServerPlayer player)
    {
        if (player == null || !Structurize.getConfig().getServer().allowPlayerSchematics.get()) return;
        final String path = relativeBlueprint(reply.blueprintPath);
        final var pending = requested.get(player);
        if (path == null || pending == null || !isPackName(reply.structurePackId)) return;
        final ServerLevel level = player.serverLevel();
        final Long deadline = pending.remove(new Request(reply.type, reply.handlerId, reply.structurePackId, path,
          level.dimension(), reply.pos, reply.rotation, reply.mirror));
        if (pending.isEmpty()) requested.remove(player);
        if (deadline == null || deadline < level.getGameTime()) return;

        final String owner = player.getStringUUID();
        final String id = owner + reply.structurePackId;
        final var placement = new BuildToolPlacementMessage(reply.type, reply.handlerId, id, path, reply.pos, reply.rotation, reply.mirror);
        placement.player = player;
        placement.world = level;
        placement.clientPack = true;
        if (!canPlace(placement)) return;
        final var plan = IOPool.submit(() -> storeClientPlan(owner, id, reply.structurePackId, path, reply.blueprintData));
        ServerFutureProcessor.queueBlueprint(new ServerFutureProcessor.BlueprintProcessingData(plan, level, blueprint -> process(blueprint, placement)));
    }

    @Nullable
    private static Blueprint storeClientPlan(final String owner, final String id, final String pack, final String relative, final byte[] bytes) throws IOException
    {
        final Path root = Path.of(BLUEPRINT_FOLDER, CLIENT_FOLDER, owner).toAbsolutePath().normalize();
        final Path directory = root.resolve(pack).normalize();
        final Path destination = directory.resolve(relative).normalize();
        if (!root.equals(directory.getParent()) || !destination.startsWith(directory)) return null;
        Files.createDirectories(root);
        final Path canonicalRoot = root.toRealPath();
        Path parent = root;
        for (final Path component : root.relativize(destination.getParent()))
        {
            parent = parent.resolve(component);
            if (Files.notExists(parent, LinkOption.NOFOLLOW_LINKS)) Files.createDirectory(parent);
            if (!Files.isDirectory(parent, LinkOption.NOFOLLOW_LINKS) || !parent.toRealPath().startsWith(canonicalRoot)) return null;
        }

        // Validate a temporary copy before replacing the cached blueprint.
        final Path temporary = Files.createTempFile(parent, "upload-", ".tmp");
        try
        {
            Files.write(temporary, bytes);
            final Blueprint blueprint = StructurePacks.getBlueprint(id, temporary);
            if (blueprint == null) return null;
            final Path metadata = directory.resolve("pack.json");
            if (Files.notExists(metadata, LinkOption.NOFOLLOW_LINKS))
            {
                final JsonObject json = new JsonObject();
                json.addProperty("version", 1);
                json.addProperty("pack-format", 1);
                json.addProperty("desc", "Player blueprints");
                json.add("authors", new JsonArray());
                final JsonArray mods = new JsonArray();
                mods.add(Constants.MOD_ID);
                json.add("mods", mods);
                json.addProperty("name", id);
                json.addProperty("icon", "");
                Files.writeString(metadata, json.toString(), StandardOpenOption.CREATE_NEW);
            }
            if (!Files.isRegularFile(metadata, LinkOption.NOFOLLOW_LINKS)) return null;
            if (StructurePacks.getStructurePack(id) == null)
            {
                final List<String> mods = new ArrayList<>();
                FabricLoader.getInstance().getAllMods().forEach(mod -> mods.add(mod.getMetadata().getId()));
                StructurePacks.discoverPackAtPath(directory, false, mods, true, LOCAL);
            }
            final var registered = StructurePacks.getStructurePack(id);
            if (registered == null || !registered.getPath().toRealPath().equals(directory.toRealPath())) return null;
            Files.move(temporary, destination, StandardCopyOption.REPLACE_EXISTING);
            final String file = destination.getFileName().toString();
            blueprint.setFileName(file.substring(0, file.length() - ".blueprint".length()));
            return blueprint;
        }
        finally
        {
            Files.deleteIfExists(temporary);
        }
    }
}
