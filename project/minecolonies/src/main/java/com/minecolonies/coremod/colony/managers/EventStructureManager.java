package com.minecolonies.coremod.colony.managers;

import java.util.concurrent.Future;
import org.jetbrains.annotations.Nullable;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.server.level.ServerLevel;
import com.minecolonies.coremod.colony.colonyEvents.raidEvents.AbstractShipRaidEvent;
import com.minecolonies.api.util.WorldUtil;
import com.minecolonies.api.colony.colonyEvents.EventStatus;
import com.ldtteam.structurize.util.IOPool;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.blueprints.v1.BlueprintTagUtils;
import com.ldtteam.structurize.blueprints.v1.BlueprintUtil;
import com.ldtteam.structurize.management.Manager;
import com.ldtteam.structurize.placement.StructurePlacer;
import com.ldtteam.structurize.placement.structure.CreativeStructureHandler;
import com.ldtteam.structurize.placement.structure.IStructureHandler;
import com.ldtteam.structurize.storage.ServerFutureProcessor;
import com.ldtteam.structurize.storage.StructurePacks;
import com.ldtteam.structurize.util.PlacementSettings;
import com.ldtteam.structurize.util.TickedWorldOperation;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.colonyEvents.IColonyRaidEvent;
import com.minecolonies.api.colony.managers.interfaces.IEventStructureManager;
import com.minecolonies.api.util.BlockPosUtil;
import com.minecolonies.api.util.Log;
import com.minecolonies.coremod.util.CreativeRaiderStructureHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import org.jetbrains.annotations.NotNull;

import java.io.File;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import static com.ldtteam.structurize.api.util.constant.Constants.BLUEPRINT_FOLDER;
import static com.minecolonies.api.util.constant.NbtTagConstants.*;

/**
 * Manager for event structures
 */
public class EventStructureManager implements IEventStructureManager
{
    /**
     * NBT Tags
     */
    private static final String TAG_EVENT_STRUCTURE_MANAGER = "eventstructure_manager";

    /**
     * Backup schematics folder name.
     */
    public static final String STRUCTURE_BACKUP_FOLDER = "structbackup";

    private static final String TERRAIN = "terrain";

    /** Only legacy references have no inline terrain. A pending operation is never persisted as a completed one. */
    private static final class Backup
    {
        private final int eventId;
        @Nullable private final CompoundTag terrain;
        @Nullable private final BoundingBox bounds;
        private boolean restoring;

        private Backup(final int eventId, final BlockPos anchor, @Nullable final CompoundTag terrain)
        {
            this.eventId = eventId;
            this.terrain = terrain;
            this.bounds = terrain == null ? null : bounds(anchor, terrain.getShort("size_x"), terrain.getShort("size_y"), terrain.getShort("size_z"));
        }
    }

    private final Map<BlockPos, Backup> backups = new HashMap<>();
    private final EventManager eventManager;
    private final IColony colony;
    private boolean checkOrphans;

    public EventStructureManager(final EventManager eventManager, final IColony colony)
    {
        this.eventManager = eventManager;
        this.colony = colony;
    }

    private static BoundingBox bounds(final BlockPos anchor, final int x, final int y, final int z)
    {
        final BlockPos min = anchor.offset(-x / 2, 0, -z / 2);
        return BoundingBox.fromCorners(min, min.offset(x - 1, y - 1, z - 1));
    }

    private static boolean loaded(final ServerLevel world, final BoundingBox bounds)
    {
        return !world.isOutsideBuildHeight(bounds.minY()) && !world.isOutsideBuildHeight(bounds.maxY())
          && WorldUtil.areChunksLoaded(world, bounds.minX(), bounds.minZ(), bounds.maxX(), bounds.maxZ());
    }

    @Override
    public boolean spawnTemporaryStructure(final Blueprint structure, final BlockPos targetSpawnPoint, final int eventID)
    {
        if (!(eventManager.getEventByID(eventID) instanceof IColonyRaidEvent event)
              || !(colony.getWorld() instanceof ServerLevel world) || structure == null)
        {
            return false;
        }

        final int y = BlueprintTagUtils.getNumberOfGroundLevels(structure, 4) - 1;
        final BlockPos spawnPos = targetSpawnPoint.below(y).above(structure.getPrimaryBlockOffset().getY());
        final BlockPos zero = spawnPos.subtract(structure.getPrimaryBlockOffset());
        final BlockPos anchor = zero.offset(structure.getSizeX() / 2, 0, structure.getSizeZ() / 2);
        final BoundingBox area = bounds(anchor, structure.getSizeX(), structure.getSizeY(), structure.getSizeZ());
        if (backups.containsKey(anchor) || !loaded(world, area)) return false;
        for (final Backup other : backups.values())
        {
            if (other.bounds != null && other.bounds.intersects(area)) return false;
        }

        final Blueprint original = BlueprintUtil.captureTerrain(world, zero, structure.getSizeX(), structure.getSizeY(), structure.getSizeZ(), anchor);
        if (original == null) return false;
        final CreativeRaiderStructureHandler handler = new CreativeRaiderStructureHandler(world, spawnPos, structure,
          new PlacementSettings(Mirror.NONE, Rotation.NONE), true, event, colony.getID());
        if (!handler.hasSpawnerLocations()) return false;

        // Save the reference and the compact terrain together, scoped to this colony and world.
        final Backup backup = new Backup(eventID, anchor, BlueprintUtil.writeBlueprintToNBT(original));
        backups.put(anchor, backup);
        colony.markDirty();
        Manager.addToQueue(new TickedWorldOperation(new StructurePlacer(handler), null)
        {
            @Override
            public boolean apply(final ServerLevel level)
            {
                if (level != world) return false;
                if (backups.get(anchor) != backup || backup.restoring || eventManager.getEventByID(eventID) != event
                      || event.getStatus() == EventStatus.DONE || event.getStatus() == EventStatus.CANCELED) return true;
                if (!loaded(level, area))
                {
                    event.setStatus(EventStatus.CANCELED);
                    return true;
                }
                if (!super.apply(level)) return false;
                if (event instanceof AbstractShipRaidEvent ship) ship.shipPlaced();
                return true;
            }
        });
        return true;
    }

    @Override
    public void loadBackupForEvent(final int eventID)
    {
        for (final Map.Entry<BlockPos, Backup> entry : backups.entrySet())
        {
            if (entry.getValue().eventId == eventID) restore(entry.getKey(), entry.getValue());
        }
    }

    /** During deserialization the colony may not have a world yet. Retry unloaded sites from colony ticks. */
    void restoreOrphans()
    {
        if (!checkOrphans) return;
        checkOrphans = false;
        for (final Map.Entry<BlockPos, Backup> entry : backups.entrySet())
        {
            final Backup backup = entry.getValue();
            if (eventManager.getEventByID(backup.eventId) == null) restore(entry.getKey(), backup);
        }
    }

    private void restore(final BlockPos anchor, final Backup backup)
    {
        if (backup.restoring) return;
        if (!(colony.getWorld() instanceof ServerLevel world) || backup.bounds != null && !loaded(world, backup.bounds))
        {
            checkOrphans = true;
            return;
        }
        backup.restoring = true;
        final Future<Blueprint> pending;
        if (backup.terrain != null)
        {
            pending = IOPool.submit(() -> BlueprintUtil.readBlueprintFromNBT(backup.terrain.copy()));
        }
        else
        {
            // Older versions shared a backup directory across saves. Never delete a file another save may need.
            final Path path = new File(".").toPath().resolve(BLUEPRINT_FOLDER).resolve(STRUCTURE_BACKUP_FOLDER)
              .resolve(Integer.toString(colony.getID())).resolve(colony.getDimension().location().getNamespace() + colony.getDimension().location().getPath())
              .resolve(anchor + ".blueprint");
            pending = StructurePacks.getBlueprintFuture(STRUCTURE_BACKUP_FOLDER, path);
        }
        ServerFutureProcessor.queueBlueprint(new ServerFutureProcessor.BlueprintProcessingData(pending, world, blueprint -> {
            if (backups.get(anchor) != backup || colony.getWorld() != world) return;
            if (blueprint == null)
            {
                Log.getLogger().warn("Keeping unreadable terrain backup for colony {} event {} at {}", colony.getID(), backup.eventId, anchor);
                return;
            }
            // Ship placement only replaces blocks. Replaying pre-existing entities can duplicate them.
            blueprint.setEntities(new CompoundTag[0]);
            final BoundingBox area = bounds(anchor, blueprint.getSizeX(), blueprint.getSizeY(), blueprint.getSizeZ());
            final IStructureHandler handler = new CreativeStructureHandler(world, anchor, blueprint, new PlacementSettings(Mirror.NONE, Rotation.NONE), true);
            Manager.addToQueue(new TickedWorldOperation(new StructurePlacer(handler), null)
            {
                @Override
                public boolean apply(final ServerLevel level)
                {
                    if (level != world) return false;
                    if (backups.get(anchor) != backup) return true;
                    if (!loaded(level, area))
                    {
                        backup.restoring = false;
                        checkOrphans = true;
                        return true;
                    }
                    if (!super.apply(level)) return false;
                    backups.remove(anchor);
                    colony.markDirty();
                    return true;
                }
            });
        }));
    }

    @Override
    public void readFromNBT(@NotNull final CompoundTag compound)
    {
        backups.clear();
        final ListTag tags = compound.getCompound(TAG_EVENT_STRUCTURE_MANAGER).getList(TAG_SCHEMATIC_LIST, Tag.TAG_COMPOUND);
        for (final Tag base : tags)
        {
            final CompoundTag tag = (CompoundTag) base;
            final BlockPos anchor = BlockPosUtil.read(tag, TAG_POS);
            final int eventID = tag.getInt(TAG_EVENT_ID);
            final CompoundTag terrain = tag.contains(TERRAIN, Tag.TAG_COMPOUND) ? tag.getCompound(TERRAIN) : null;
            backups.put(anchor, new Backup(eventID, anchor, terrain));
            if (eventManager.getEventByID(eventID) instanceof AbstractShipRaidEvent ship && ship.getStatus() == EventStatus.PREPARING)
            {
                // The old placement queue did not survive the restart. Restore the partially placed structure.
                ship.setStatus(EventStatus.CANCELED);
            }
        }
        checkOrphans = !backups.isEmpty();
    }

    @Override
    public void writeToNBT(@NotNull final CompoundTag compound)
    {
        final CompoundTag manager = new CompoundTag();
        final ListTag tags = new ListTag();
        for (final Map.Entry<BlockPos, Backup> entry : backups.entrySet())
        {
            final CompoundTag tag = new CompoundTag();
            final Backup backup = entry.getValue();
            tag.putInt(TAG_EVENT_ID, backup.eventId);
            BlockPosUtil.write(tag, TAG_POS, entry.getKey());
            if (backup.terrain != null) tag.put(TERRAIN, backup.terrain);
            tags.add(tag);
        }
        manager.put(TAG_SCHEMATIC_LIST, tags);
        compound.put(TAG_EVENT_STRUCTURE_MANAGER, manager);
    }
}
