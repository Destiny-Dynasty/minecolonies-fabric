package com.minecolonies.api.util;

import com.minecolonies.api.colony.IColonyTagCapability;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import org.jetbrains.annotations.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import static com.minecolonies.api.util.constant.ColonyManagerConstants.NO_COLONY_ID;
import static com.minecolonies.api.util.constant.NbtTagConstants.*;

/**
 * The chunkload storage used to load chunks with colony information.
 */
public class ChunkLoadStorage
{
    /**
     * NBT tag for claims to add
     */
    public static final String TAG_CLAIM_LIST = "claimsToAdd";

    /**
     * NBT tag for colonies to add.
     */
    private static final String TAG_COLONIES_TO_ADD = "coloniesToAdd";

    /**
     * NBT tag for colonies to remove.
     */
    private static final String TAG_COLONIES_TO_REMOVE = "coloniesToRemove";

    /**
     * The legacy format has separate lists for static claims, building removals
     * and building additions. Retain those fields and record the order when mixed.
     */
    private static final String TAG_ORDER = "minecolonies:claim_order";
    private static final byte STATIC = 0;
    private static final byte REMOVE_BUILDING = 1;
    private static final byte ADD_BUILDING = 2;

    private final long xz;
    private final ResourceLocation dimension;
    private final List<Change> changes = new ArrayList<>(1);

    private record Change(int owner, int add, int remove, @Nullable BlockPos building)
    {
        byte kind()
        {
            return building == null ? STATIC : add > NO_COLONY_ID ? ADD_BUILDING : REMOVE_BUILDING;
        }
    }

    public ChunkLoadStorage(final int colonyId, final long xz, final boolean add, final ResourceLocation dimension, final boolean forceOwnership)
    {
        this.xz = xz;
        this.dimension = dimension;
        changes.add(new Change(forceOwnership && add ? colonyId : NO_COLONY_ID, add ? colonyId : NO_COLONY_ID,
          add ? NO_COLONY_ID : colonyId, null));
    }

    public ChunkLoadStorage(final int colonyId, final long xz, final ResourceLocation dimension, final BlockPos building, final boolean add)
    {
        this.xz = xz;
        this.dimension = dimension;
        changes.add(buildingChange(colonyId, building, add));
    }

    private static Change buildingChange(final int id, final BlockPos pos, final boolean add)
    {
        return new Change(NO_COLONY_ID, add ? id : NO_COLONY_ID, add ? NO_COLONY_ID : id, pos.immutable());
    }

    public ChunkLoadStorage(final CompoundTag tag)
    {
        xz = tag.getLong(TAG_POS);
        dimension = new ResourceLocation(tag.getString(TAG_DIMENSION));
        final ListTag owners = tag.getList(TAG_CLAIM_LIST, Tag.TAG_COMPOUND);
        final ListTag adds = tag.getList(TAG_COLONIES_TO_ADD, Tag.TAG_COMPOUND);
        final ListTag removes = tag.getList(TAG_COLONIES_TO_REMOVE, Tag.TAG_COMPOUND);
        final ListTag buildingAdds = tag.getList(TAG_BUILDINGS_CLAIM, Tag.TAG_COMPOUND);
        final ListTag buildingRemoves = tag.getList(TAG_BUILDINGS_UNCLAIM, Tag.TAG_COMPOUND);
        final int legacy = tag.contains(TAG_ID) ? 1 : 0;
        final int count = Math.max(legacy + owners.size(), Math.max(adds.size(), removes.size()));
        final byte[] order = tag.getByteArray(TAG_ORDER);
        int next = 0;
        int removed = 0;
        int added = 0;
        // Older saves apply changes by static index, then building removals, then building additions.
        for (int i = 0; i < count + buildingRemoves.size() + buildingAdds.size(); ++i)
        {
            final byte kind = i < order.length ? order[i] : STATIC;
            if (kind == REMOVE_BUILDING && removed < buildingRemoves.size())
            {
                readBuilding(buildingRemoves.getCompound(removed++), false);
            }
            else if (kind == ADD_BUILDING && added < buildingAdds.size())
            {
                readBuilding(buildingAdds.getCompound(added++), true);
            }
            else if (next < count)
            {
                final int owner = next < legacy ? tag.getInt(TAG_ID) : readId(owners, next - legacy);
                changes.add(new Change(owner, readId(adds, next), readId(removes, next), null));
                ++next;
            }
            else if (removed < buildingRemoves.size()) readBuilding(buildingRemoves.getCompound(removed++), false);
            else readBuilding(buildingAdds.getCompound(added++), true);
        }
    }

    private void readBuilding(final CompoundTag entry, final boolean add)
    {
        changes.add(buildingChange(entry.getInt(TAG_COLONY_ID), BlockPosUtil.read(entry, TAG_BUILDING), add));
    }

    private static int readId(final ListTag list, final int index)
    {
        return index < list.size() ? list.getCompound(index).getInt(TAG_COLONY_ID) : NO_COLONY_ID;
    }

    private static void writeId(final ListTag list, final int index, final int id)
    {
        if (id <= NO_COLONY_ID) return;
        // Keep interior gaps. A removal followed by a new claim must not become a claim followed by a removal.
        while (list.size() < index) list.add(new CompoundTag());
        final CompoundTag value = new CompoundTag();
        value.putInt(TAG_COLONY_ID, id);
        list.add(value);
    }

    public CompoundTag toNBT()
    {
        final CompoundTag tag = new CompoundTag();
        tag.putLong(TAG_POS, xz);
        tag.putString(TAG_DIMENSION, dimension.toString());
        final ListTag owners = new ListTag();
        final ListTag adds = new ListTag();
        final ListTag removes = new ListTag();
        final ListTag buildingAdds = new ListTag();
        final ListTag buildingRemoves = new ListTag();
        int index = 0;
        byte previous = STATIC;
        boolean needsOrder = false;
        for (final Change change : changes)
        {
            final byte kind = change.kind();
            needsOrder |= kind < previous;
            previous = kind;
            if (kind == STATIC)
            {
                writeId(owners, index, change.owner);
                writeId(adds, index, change.add);
                writeId(removes, index, change.remove);
                ++index;
            }
            else
            {
                final CompoundTag entry = new CompoundTag();
                entry.putInt(TAG_COLONY_ID, kind == ADD_BUILDING ? change.add : change.remove);
                BlockPosUtil.write(entry, TAG_BUILDING, change.building);
                (kind == ADD_BUILDING ? buildingAdds : buildingRemoves).add(entry);
            }
        }
        if (needsOrder)
        {
            final byte[] order = new byte[changes.size()];
            for (int i = 0; i < order.length; ++i) order[i] = changes.get(i).kind();
            tag.putByteArray(TAG_ORDER, order);
        }
        if (!owners.isEmpty()) tag.put(TAG_CLAIM_LIST, owners);
        if (!adds.isEmpty()) tag.put(TAG_COLONIES_TO_ADD, adds);
        if (!removes.isEmpty()) tag.put(TAG_COLONIES_TO_REMOVE, removes);
        if (!buildingAdds.isEmpty()) tag.put(TAG_BUILDINGS_CLAIM, buildingAdds);
        if (!buildingRemoves.isEmpty()) tag.put(TAG_BUILDINGS_UNCLAIM, buildingRemoves);
        return tag;
    }

    public ResourceLocation getDimension()
    {
        return dimension;
    }

    public long getXz()
    {
        return xz;
    }

    @Override
    public boolean equals(final Object other)
    {
        return this == other || other instanceof ChunkLoadStorage storage && xz == storage.xz
          && dimension.equals(storage.dimension) && changes.equals(storage.changes);
    }

    @Override
    public int hashCode()
    {
        return Objects.hash(xz, dimension, changes);
    }

    public void applyToCap(final IColonyTagCapability cap, final LevelChunk chunk)
    {
        for (final Change change : changes)
        {
            if (change.building == null)
            {
                if (change.owner > NO_COLONY_ID) cap.setOwningColony(change.owner, chunk);
                if (change.add > NO_COLONY_ID) cap.addColony(change.add, chunk);
                if (change.remove > NO_COLONY_ID) cap.removeColony(change.remove, chunk);
            }
            else if (change.add > NO_COLONY_ID) cap.addBuildingClaim(change.add, change.building, chunk);
            else if (change.remove > NO_COLONY_ID) cap.removeBuildingClaim(change.remove, change.building, chunk);
        }
    }

    public boolean isEmpty()
    {
        return changes.isEmpty();
    }

    public void merge(final ChunkLoadStorage incoming)
    {
        if (incoming == this) return;
        for (final Change change : incoming.changes)
        {
            if (!changes.isEmpty() && changes.get(changes.size() - 1).equals(change)) continue;
            changes.add(change);
        }
    }
}
