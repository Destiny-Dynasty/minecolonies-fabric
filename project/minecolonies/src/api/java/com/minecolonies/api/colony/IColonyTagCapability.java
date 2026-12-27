package com.minecolonies.api.colony;

import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import com.minecolonies.api.util.BlockPosUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.chunk.LevelChunk;
import com.minecolonies.fabric.capability.Capability;
import org.jetbrains.annotations.NotNull;

import org.jetbrains.annotations.Nullable;
import java.util.*;

import static com.minecolonies.api.util.constant.ColonyManagerConstants.NO_COLONY_ID;
import static com.minecolonies.api.util.constant.NbtTagConstants.*;

/**
 * Capability for the colony tag for chunks
 */
public interface IColonyTagCapability
{
    /**
     * Remove a colony from the list. Only relevant in non dynamic claiming.
     *
     * @param chunk the chunk to remove it from.
     * @param id    the id to remove.
     */
    void removeColony(final int id, final LevelChunk chunk);

    /**
     * Add a new colony to the chunk. Only relevant in non dynamic claiming.
     *
     * @param chunk the chunk to add it to.
     * @param id    the id to add.
     */
    void addColony(final int id, final LevelChunk chunk);

    /**
     * Get a list of colonies with a static claim.
     *
     * @return a list of their ids.
     */
    @NotNull
    List<Integer> getStaticClaimColonies();

    /**
     * Set the owning colony.
     *
     * @param chunk the chunk to set it for.
     * @param id    the id to set.
     */
    void setOwningColony(final int id, final LevelChunk chunk);

    /**
     * Get the owning colony.
     *
     * @return the id of it.
     */
    int getOwningColony();

    /**
     * Reset the capability.
     *
     * @param chunk the chunk to reset.
     */
    void reset(final LevelChunk chunk);

    /**
     * Add the building claim of a certain building.
     *
     * @param colonyId the colony id.
     * @param pos      the position of the building.
     * @param chunk    the chunk to add the claim for.
     */
    void addBuildingClaim(final int colonyId, final BlockPos pos, final LevelChunk chunk);

    /**
     * Remove the building claim of a certain building.
     *
     * @param colonyId the colony id.
     * @param pos      the position of the building.
     * @param chunk    the chunk to remove it from.
     */
    void removeBuildingClaim(final int colonyId, final BlockPos pos, final LevelChunk chunk);

    /**
     * Sets all close colonies.
     *
     * @param colonies the set of colonies.
     */
    void setCloseColonies(final List<Integer> colonies);

    default boolean isEmpty()
    {
        return getOwningColony() == NO_COLONY_ID && getStaticClaimColonies().isEmpty() && getAllClaimingBuildings().isEmpty();
    }

    /**
     * Get the claiming buildings map.
     *
     * @return the entire map.
     */
    @NotNull
    Map<Integer, Set<BlockPos>> getAllClaimingBuildings();

    void readFromNBT(CompoundTag compound);

    /**
     * The implementation of the colonyTagCapability.
     */
    class Impl implements IColonyTagCapability
    {
        /**
         * The set of all close colonies. Only relevant in non dynamic claiming.
         */
        private final Set<Integer> colonies = new HashSet<>();

        /**
         * The colony owning the chunk. NO_COLONY_ID If none.
         */
        private int owningColony = NO_COLONY_ID;

        /**
         * List of buildings claiming this chunk for a certain colony.
         */
        private final Map<Integer, Set<BlockPos>> claimingBuildings = new HashMap<>();

        @Override
        public void addColony(final int id, final LevelChunk chunk)
        {
            final IColonyManager manager = IColonyManager.getInstance();
            if (manager.getColonyByWorld(id, chunk.getLevel()) == null) return;
            if (colonies.add(id)) chunk.setUnsaved(true);
            if (owningColony == NO_COLONY_ID || manager.getColonyByWorld(owningColony, chunk.getLevel()) == null)
            {
                setOwningColony(id, chunk);
            }
        }

        @Override
        public void removeColony(final int id, final LevelChunk chunk)
        {
            final boolean changed = colonies.remove(id);
            if (claimingBuildings.remove(id) != null || changed) chunk.setUnsaved(true);
            if (owningColony == id) setOwningColony(nextOwner(chunk), chunk);
        }

        private int nextOwner(final LevelChunk chunk)
        {
            for (final Map.Entry<Integer, Set<BlockPos>> entry : claimingBuildings.entrySet())
            {
                final IColony colony = IColonyManager.getInstance().getColonyByWorld(entry.getKey(), chunk.getLevel());
                if (colony == null) continue;
                for (final BlockPos pos : entry.getValue())
                {
                    if (colony.getBuildingManager().getBuilding(pos) != null) return entry.getKey();
                }
            }
            return colonies.isEmpty() ? NO_COLONY_ID : colonies.iterator().next();
        }

        @Override
        public void setCloseColonies(final List<Integer> colonies)
        {
            if (this.colonies.size() != colonies.size() || !this.colonies.containsAll(colonies))
            {
                this.colonies.clear();
                this.colonies.addAll(colonies);
            }
        }

        @Override
        public void reset(final LevelChunk chunk)
        {
            if (isEmpty()) return;
            colonies.clear();
            claimingBuildings.clear();
            setOwningColony(NO_COLONY_ID, chunk);
            chunk.setUnsaved(true);
        }

        @Override
        public void addBuildingClaim(final int colonyId, final BlockPos pos, final LevelChunk chunk)
        {
            final boolean changed = claimingBuildings.computeIfAbsent(colonyId, ignored -> new HashSet<>()).add(pos.immutable());
            if (changed) chunk.setUnsaved(true);
            if (owningColony == NO_COLONY_ID) setOwningColony(colonyId, chunk);
            else if (changed && owningColony == colonyId) refreshOwner(chunk);
        }

        @Override
        public void removeBuildingClaim(final int colonyId, final BlockPos pos, final LevelChunk chunk)
        {
            final Set<BlockPos> buildings = claimingBuildings.get(colonyId);
            if (buildings == null || !buildings.remove(pos)) return;
            chunk.setUnsaved(true);
            if (buildings.isEmpty()) claimingBuildings.remove(colonyId);
            if (owningColony != colonyId) return;
            if (buildings.isEmpty() && !colonies.contains(colonyId)) setOwningColony(nextOwner(chunk), chunk);
            else refreshOwner(chunk);
        }

        /** Re-evaluate the ticket threshold when a hut changes, even if ownership did not. */
        private void refreshOwner(final LevelChunk chunk)
        {
            if (owningColony != NO_COLONY_ID && chunk.getLevel() instanceof ServerLevel level)
            {
                final IColony colony = IColonyManager.getInstance().getColonyByWorld(owningColony, level);
                if (colony != null) colony.addLoadedChunk(chunk.getPos().toLong(), chunk);
            }
        }

        @Override
        public void setOwningColony(final int id, final LevelChunk chunk)
        {
            if (id == owningColony) return;
            if (owningColony != NO_COLONY_ID && chunk.getLevel() instanceof ServerLevel level)
            {
                final IColony previous = IColonyManager.getInstance().getColonyByWorld(owningColony, level);
                if (previous != null) previous.removeLoadedChunk(chunk.getPos().toLong());
            }
            owningColony = id;
            chunk.setUnsaved(true);
            refreshOwner(chunk);
        }

        @Override
        public boolean isEmpty()
        {
            return owningColony == NO_COLONY_ID && colonies.isEmpty() && claimingBuildings.isEmpty();
        }

        @Override
        public int getOwningColony()
        {
            return owningColony;
        }

        @NotNull
        @Override
        public List<Integer> getStaticClaimColonies()
        {
            return colonies.isEmpty() ? List.of() : new ArrayList<>(colonies);
        }

        @NotNull
        @Override
        public Map<Integer, Set<BlockPos>> getAllClaimingBuildings()
        {
            return claimingBuildings;
        }

        @Override
        public void readFromNBT(final CompoundTag compound)
        {
            colonies.clear();
            claimingBuildings.clear();
            // Set owning
            owningColony = compound.getInt(TAG_ID);

            final ListTag staticClaims = compound.getList(TAG_COLONIES, Tag.TAG_COMPOUND);
            for (int i = 0; i < staticClaims.size(); ++i) colonies.add(staticClaims.getCompound(i).getInt(TAG_ID));
            final ListTag groups = compound.getList(TAG_BUILDINGS_CLAIM, Tag.TAG_COMPOUND);
            for (int i = 0; i < groups.size(); ++i)
            {
                final CompoundTag group = groups.getCompound(i);
                final ListTag buildings = group.getList(TAG_BUILDINGS, Tag.TAG_COMPOUND);
                if (buildings.isEmpty()) continue;
                final Set<BlockPos> target = claimingBuildings.computeIfAbsent(group.getInt(TAG_ID), ignored -> new HashSet<>());
                for (int j = 0; j < buildings.size(); ++j) target.add(BlockPosUtil.read(buildings.getCompound(j), TAG_BUILDING));
            }
        }
    }

    /**
     * The storage class of the capability.
     */
    class Storage
    {
        /** An owner alone is not sufficient to distinguish a cleared claim from a live one. */
        public static boolean isEmpty(final CompoundTag tag)
        {
            return tag.getInt(TAG_ID) == NO_COLONY_ID
              && tag.getList(TAG_COLONIES, Tag.TAG_COMPOUND).isEmpty()
              && tag.getList(TAG_BUILDINGS_CLAIM, Tag.TAG_COMPOUND).isEmpty();
        }

        public static Tag writeNBT(@NotNull final Capability<IColonyTagCapability> capability, @NotNull final IColonyTagCapability instance, @Nullable final Direction side)
        {
            final CompoundTag compound = new CompoundTag();
            compound.putInt(TAG_ID, instance.getOwningColony());
            final Collection<Integer> ids = instance instanceof Impl claims ? claims.colonies : instance.getStaticClaimColonies();
            if (!ids.isEmpty())
            {
                final ListTag list = new ListTag();
                for (final int id : ids) list.add(write(id));
                compound.put(TAG_COLONIES, list);
            }
            if (!instance.getAllClaimingBuildings().isEmpty())
            {
                final ListTag groups = new ListTag();
                for (final Map.Entry<Integer, Set<BlockPos>> entry : instance.getAllClaimingBuildings().entrySet())
                {
                    groups.add(writeClaims(entry));
                }
                compound.put(TAG_BUILDINGS_CLAIM, groups);
            }
            return compound;
        }

        public static void readNBT(
          @NotNull final Capability<IColonyTagCapability> capability, @NotNull final IColonyTagCapability instance,
          @Nullable final Direction side, @NotNull final Tag nbt)
        {
            if (nbt instanceof CompoundTag && ((CompoundTag) nbt).contains(TAG_ID))
            {
                instance.readFromNBT((CompoundTag) nbt);
            }
        }

        /**
         * Write one colony id to nbt.
         *
         * @param id the id.
         * @return the compound of it.
         */
        private static CompoundTag write(final int id)
        {
            final CompoundTag compound = new CompoundTag();
            compound.putInt(TAG_ID, id);
            return compound;
        }

        /**
         * Write the claims map entry to NBT.
         *
         * @param entry the entry.
         * @return the resulting compound.
         */
        private static CompoundTag writeClaims(@NotNull final Map.Entry<Integer, Set<BlockPos>> entry)
        {
            final CompoundTag compound = new CompoundTag();
            compound.putInt(TAG_ID, entry.getKey());
            final ListTag buildings = new ListTag();
            for (final BlockPos pos : entry.getValue()) buildings.add(BlockPosUtil.write(new CompoundTag(), TAG_BUILDING, pos));
            compound.put(TAG_BUILDINGS, buildings);
            return compound;
        }
    }
}
