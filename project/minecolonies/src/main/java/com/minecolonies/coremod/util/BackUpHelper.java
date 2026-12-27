package com.minecolonies.coremod.util;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.util.Log;
import com.minecolonies.coremod.MineColonies;
import com.minecolonies.coremod.colony.Colony;
import com.minecolonies.fabric.capability.CapabilityHooks;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.server.ServerLifecycleHooks;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static com.minecolonies.api.util.constant.ColonyManagerConstants.*;
import static com.minecolonies.api.util.constant.NbtTagConstants.TAG_DIMENSION;
import static com.minecolonies.api.util.constant.NbtTagConstants.TAG_ID;
import static com.minecolonies.coremod.MineColonies.COLONY_MANAGER_CAP;

public final class BackUpHelper
{
    private static boolean shuttingDown;

    /**
     * Base name of region data folders
     */
    private static final String REGION_FOLDER = "region";

    /**
     * Export colony filename scheme
     */
    public static final String FILENAME_EXPORT = "colony%dExport.zip";

    /**
     * Last backup timer before the next is allowed
     */
    public static        long lastBackupTime          = 0;
    private static final long MAX_TIME_TO_NEXT_BACKUP = 1000 * 60 * 5;

    /**
     * Private constructor to hide implicit one.
     */
    private BackUpHelper()
    {
        /*
         * Intentionally left empty.
         */
    }

    /**
     * Backup the colony
     *
     * @return true after publishing a new archive.
     */
    public static boolean backupColonyData()
    {
        return backup(false, false);
    }

    /** Deletion and export need current files even when ZIP creation is throttled. */
    public static boolean saveCurrentFiles()
    {
        return backup(true, false);
    }

    public static void serverStarting()
    {
        lastBackupTime = 0;
        shuttingDown = false;
    }

    /** Fabric fires one unload per dimension after STOPPING. Capture the live state exactly once. */
    public static void serverStopping()
    {
        shuttingDown = true;
        backup(false, true);
    }

    public static void beforeWorldUnload()
    {
        if (!shuttingDown) backupColonyData();
    }

    private static boolean backup(final boolean allowThrottled, final boolean skipEmpty)
    {
        try
        {
            final List<IColony> colonies = IColonyManager.getInstance().getAllColonies();
            if (!saveColonies(colonies)) return false;
            if (skipEmpty && colonies.isEmpty()) return true;
            if (System.currentTimeMillis() - lastBackupTime < MAX_TIME_TO_NEXT_BACKUP) return allowThrottled;

            final Path manager = getSaveLocation().toPath();
            final Path root = manager.getParent();
            final String stamp = new SimpleDateFormat("yyyy-MM-dd_HH.mm.ss", Locale.ROOT).format(new Date());
            Path target = root.resolve(String.format(FILENAME_MINECOLONIES_BACKUP, stamp));
            for (int index = 1; Files.exists(target, java.nio.file.LinkOption.NOFOLLOW_LINKS); ++index)
            {
                target = root.resolve(String.format(FILENAME_MINECOLONIES_BACKUP, stamp + "-" + index));
            }

            ColonyBackupFiles.zip(target, zip ->
            {
                for (final ResourceKey<Level> key : ServerLifecycleHooks.getCurrentServer().levelKeys())
                {
                    final Path folder = folder(root, key);
                    for (final var entry : ColonyBackupFiles.list(folder))
                    {
                        // Only explicit deletions move a file. A failed load must never mark good data as deleted.
                        ColonyBackupFiles.add(zip, root.relativize(entry.path()).toString(), entry.path());
                    }
                }
                ColonyBackupFiles.add(zip, manager.getFileName().toString(), manager);
            });
            lastBackupTime = System.currentTimeMillis();
            try
            {
                ColonyBackupFiles.rotate(target, MineColonies.getConfig().getServer().maxkeptbackups.get());
            }
            catch (final IOException failure)
            {
                Log.getLogger().warn("Could not rotate old colony archives in {}", root, failure);
            }
            return true;
        }
        catch (final IOException | RuntimeException failure)
        {
            Log.getLogger().warn("Unable to back up colony data", failure);
            return false;
        }
    }

    private static Path folder(final Path root, final ResourceKey<Level> dimension) throws IOException
    {
        final ResourceLocation id = dimension.location();
        return ColonyBackupFiles.dimension(root, id.getNamespace(), id.getPath());
    }

    /** Load the manager from its legacy copy when native SavedData is absent. */
    public static void loadManagerBackup()
    {
        try
        {
            @NotNull final File file = BackUpHelper.getSaveLocation();
            @Nullable final CompoundTag data = BackUpHelper.loadNBTFromPath(file);
            if (data != null)
            {
                Log.getLogger().info("Loading Minecolonies colony manager Backup Data");
                IColonyManager.getInstance().read(data);
                Log.getLogger().info("Backup Load Complete");
            }
        }
        catch (Exception e)
        {
            Log.getLogger().error("Error during restoring colony manager:", e);
        }
    }

    /**
     * Loads all colonies from backup files which the world cap is missing.
     */
    public static void loadMissingColonies()
    {
        for (final ResourceKey<Level> dimensionType : ServerLifecycleHooks.getCurrentServer().levelKeys())
        {
            loadMissingColonies(dimensionType);
        }
    }

    /** One-time legacy migration must not restore colonies belonging to an already-loaded native dimension. */
    public static void loadMissingColonies(final ResourceKey<Level> dimensionType)
    {
        restoreDimension(dimensionType, true);
    }

    private static void restoreDimension(final ResourceKey<Level> dimension, final boolean onlyMissing)
    {
        try
        {
            final Path folder = folder(getSaveLocation().toPath().getParent(), dimension);
            for (final var entry : ColonyBackupFiles.list(folder))
            {
                if (entry.deleted() || (onlyMissing && IColonyManager.getInstance().getColonyByDimension(entry.id(), dimension) != null))
                {
                    continue;
                }
                loadColonyBackup(entry.id(), dimension, false, onlyMissing);
            }
        }
        catch (final IOException failure)
        {
            Log.getLogger().error("Unable to list colony backups in {}", dimension.location(), failure);
        }
    }

    /**
     * Get save location for Minecolonies data, from the world/save directory.
     *
     * @return Save file for minecolonies.
     */
    @NotNull
    public static File getSaveLocation()
    {
        @NotNull final File saveDir = new File(ServerLifecycleHooks.getCurrentServer().getWorldPath(LevelResource.ROOT).toFile(), FILENAME_MINECOLONIES_PATH);
        return new File(saveDir, FILENAME_MINECOLONIES);
    }

    /**
     * Save an CompoundTag to a file.  Does so in a safe manner using an intermediate tmp file.
     *
     * @param file     The destination file to write the data to.
     * @param compound The CompoundTag to write to the file.
     */
    public static void saveNBTToPath(@Nullable final File file, @NotNull final CompoundTag compound)
    {
        if (file != null) writeTag(file.toPath(), compound);
    }

    private static boolean writeTag(final Path path, final CompoundTag tag)
    {
        try
        {
            ColonyBackupFiles.publish(path, temp -> NbtIo.write(tag, temp.toFile()));
            return true;
        }
        catch (final IOException | RuntimeException failure)
        {
            Log.getLogger().error("Could not save colony data to {}", path, failure);
            return false;
        }
    }

    /**
     * Load a file and return the data as an CompoundTag.
     *
     * @param file The path to the file.
     * @return the data from the file as an CompoundTag, or null.
     */
    public static CompoundTag loadNBTFromPath(@Nullable final File file)
    {
        try
        {
            if (file != null && Files.isRegularFile(file.toPath(), java.nio.file.LinkOption.NOFOLLOW_LINKS))
            {
                return NbtIo.read(file);
            }
        }
        catch (final IOException | RuntimeException exception)
        {
            Log.getLogger().error("Could not load colony data from {}", file, exception);
        }
        return null;
    }

    /**
     * Save all the Colonies.
     */
    public static void saveColonies()
    {
        saveColonies(IColonyManager.getInstance().getAllColonies());
    }

    private static boolean saveColonies(final List<IColony> colonies)
    {
        final CompoundTag manager = new CompoundTag();
        IColonyManager.getInstance().write(manager);
        final Path file = getSaveLocation().toPath();
        boolean success = writeTag(file, manager);
        for (final IColony colony : colonies)
        {
            try
            {
                final Path folder = folder(file.getParent(), colony.getDimension());
                final Path path = folder.resolve(String.format(Locale.ROOT, FILENAME_COLONY, colony.getID()));
                // Force a fresh snapshot for shutdown and manual backups. Native SavedData reuses this tag.
                final CompoundTag data = new CompoundTag();
                colony.write(data);
                success &= writeTag(path, data);
            }
            catch (final IOException | RuntimeException failure)
            {
                success = false;
                Log.getLogger().error("Could not save colony {} in {}", colony.getID(), colony.getDimension().location(), failure);
            }
        }
        return success;
    }

    /**
     * Marks a colony's backup file as deleted.
     *
     * @param colonyID    id of the colony to delete
     * @param dimensionID dimension of the colony to delete
     */
    public static void markColonyDeleted(final int colonyID, final ResourceKey<Level> dimensionID)
    {
        try
        {
            final Path folder = folder(getSaveLocation().toPath().getParent(), dimensionID);
            final Path active = folder.resolve(String.format(Locale.ROOT, FILENAME_COLONY, colonyID));
            if (Files.isRegularFile(active, java.nio.file.LinkOption.NOFOLLOW_LINKS))
            {
                ColonyBackupFiles.move(active, folder.resolve(String.format(Locale.ROOT, FILENAME_COLONY_DELETED, colonyID)));
            }
        }
        catch (final IOException failure)
        {
            Log.getLogger().error("Could not mark colony {} as deleted in {}", colonyID, dimensionID.location(), failure);
        }
    }

    /**
     * Loads all colonies from the backup files, skips deleted colonies.
     */
    public static void loadAllBackups()
    {
        ServerLifecycleHooks.getCurrentServer().levelKeys().forEach(dimension -> restoreDimension(dimension, false));
    }

    /**
     * Load the colony backup by colony, also works for backups of deleted colonies.
     *
     * @param colonyId    of the colony.
     * @param dimension   the colony dimension.
     * @param loadDeleted whether to load deleted colonies aswell.
     * @param claimChunks if chunks shall be claimed on loading.
     */
    public static void loadColonyBackup(final int colonyId, final ResourceKey<Level> dimension, boolean loadDeleted, boolean claimChunks)
    {
        final Path folder;
        try
        {
            folder = folder(getSaveLocation().toPath().getParent(), dimension);
        }
        catch (final IOException failure)
        {
            Log.getLogger().warn("Invalid backup directory for {}", dimension.location(), failure);
            return;
        }
        final Path backupFile = folder.resolve(String.format(Locale.ROOT, FILENAME_COLONY, colonyId));
        CompoundTag compound = loadNBTFromPath(backupFile.toFile());
        if (compound == null && loadDeleted)
        {
            compound = loadNBTFromPath(folder.resolve(String.format(Locale.ROOT, FILENAME_COLONY_DELETED, colonyId)).toFile());
        }
        if (compound == null || compound.getInt(TAG_ID) != colonyId || !dimension.location().toString().equals(compound.getString(TAG_DIMENSION)))
        {
            Log.getLogger().warn("Missing or mismatched colony data at {}", backupFile);
            return;
        }

        IColony colony = IColonyManager.getInstance().getColonyByDimension(colonyId, dimension);
        if (colony != null)
        {
            colony.read(compound);
        }
        else
        {
            Log.getLogger().warn("Colony:" + colonyId + " is missing, loading backup!");
            final Level colonyWorld = net.minecraftforge.server.ServerLifecycleHooks.getCurrentServer().getLevel(dimension);
            final Colony loadedColony = colonyWorld == null ? null : Colony.loadColony(compound, colonyWorld);
            if (loadedColony == null)
            {
                Log.getLogger().warn("Colony:" + colonyId + " loadBackup failed!");
                return;
            }

            com.minecolonies.fabric.capability.CapabilityHooks.getCapability(colonyWorld, COLONY_MANAGER_CAP, null).ifPresent(cap -> cap.addColony(loadedColony));

            if (claimChunks)
            {
                final LevelChunk chunk = ((LevelChunk) colonyWorld.getChunk(loadedColony.getCenter()));
                final int id = CapabilityHooks.getOwningColony(chunk);
                if (id != colonyId)
                {
                    reclaimChunks(loadedColony);
                }
            }
        }

        Log.getLogger().warn("Successfully restored colony:" + colonyId);
    }

    /**
     * Reclaims chunks for a colony
     * @param colony
     */
    public static void reclaimChunks(final IColony colony)
    {
        ChunkDataHelper.claimColonyChunks(colony.getWorld(), true, colony.getID(), colony.getCenter());
        for (final IBuilding building : colony.getBuildingManager().getBuildings().values())
        {
            ChunkDataHelper.claimBuildingChunks(colony,
              true,
              building.getPosition(),
              building.getClaimRadius(building.getBuildingLevel()),
              building.getCorners());
        }
    }

    /** Exports a colony with relative world paths, without replacing a working export on failure. */
    @Nullable
    public static String exportColony(final IColony colony)
    {
        final MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        final Path world = server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
        final String prefix = world.getFileName() + "/";
        final Path saveDir = world.resolve(FILENAME_MINECOLONIES_PATH);
        final Path target = saveDir.resolve(String.format(Locale.ROOT, FILENAME_EXPORT, colony.getID()));
        try
        {
            ColonyBackupFiles.zip(target, zip ->
            {
                addRegions(colony, world, prefix, zip);
                final Path folder = folder(saveDir, colony.getDimension());
                final Path data = folder.resolve(String.format(Locale.ROOT, FILENAME_COLONY, colony.getID()));
                final Path deleted = folder.resolve(String.format(Locale.ROOT, FILENAME_COLONY_DELETED, colony.getID()));
                ColonyBackupFiles.add(zip, prefix + world.relativize(data), data);
                if (Files.isRegularFile(deleted)) ColonyBackupFiles.add(zip, prefix + world.relativize(deleted), deleted);
                final Path manager = saveDir.resolve(FILENAME_MINECOLONIES);
                ColonyBackupFiles.add(zip, prefix + world.relativize(manager), manager);
                final Path level = world.resolve("level.dat");
                if (Files.isRegularFile(level)) ColonyBackupFiles.add(zip, prefix + "level.dat", level);

                final String configName = "serverconfig/minecolonies-server.toml";
                final Path active = com.minecolonies.fabric.config.FabricConfiguration.activeServerFile();
                final Path config = active == null ? world.resolve(configName) : active;
                if (Files.isRegularFile(config)) ColonyBackupFiles.add(zip, prefix + configName, config);

                final Path game = net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir();
                final String[] mods = game.resolve("mods").toFile().list();
                if (mods != null && mods.length > 0)
                {
                    Arrays.sort(mods);
                    zip.putNextEntry(new ZipEntry(prefix + "mods.txt"));
                    for (final String mod : mods) zip.write((mod + "\n").getBytes(StandardCharsets.UTF_8));
                    zip.closeEntry();
                }
                final Path log = game.resolve("logs/latest.log");
                if (Files.isRegularFile(log)) ColonyBackupFiles.add(zip, prefix + "latest.log", log);
            });
            return target.toString();
        }
        catch (final IOException | RuntimeException failure)
        {
            Log.getLogger().warn("Unable to create colony export {}", target, failure);
            return null;
        }
    }

    private static void addRegions(final IColony colony, final Path world, final String prefix, final ZipOutputStream zip) throws IOException
    {
        final Path region = DimensionType.getStorageFolder(colony.getDimension(), world).resolve(REGION_FOLDER);
        if (!Files.isDirectory(region)) return;

        int maxX = colony.getCenter().getX() >> 9;
        int minX = maxX;
        int maxZ = colony.getCenter().getZ() >> 9;
        int minZ = maxZ;
        for (final BlockPos pos : colony.getBuildingManager().getBuildings().keySet())
        {
            maxX = Math.max(maxX, pos.getX() >> 9);
            minX = Math.min(minX, pos.getX() >> 9);
            maxZ = Math.max(maxZ, pos.getZ() >> 9);
            minZ = Math.min(minZ, pos.getZ() >> 9);
        }
        try (var files = Files.newDirectoryStream(region, "r.*.*.mca"))
        {
            for (final Path file : files)
            {
                final String[] parts = file.getFileName().toString().split("\\.");
                if (parts.length != 4) continue;
                try
                {
                    final int x = Integer.parseInt(parts[1]);
                    final int z = Integer.parseInt(parts[2]);
                    if (x >= minX && x <= maxX && z >= minZ && z <= maxZ)
                    {
                        ColonyBackupFiles.add(zip, prefix + world.relativize(file), file);
                    }
                }
                catch (final NumberFormatException ignored)
                {
                    // Not a region file.
                }
            }
        }
    }
}
