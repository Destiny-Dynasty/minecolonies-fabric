package com.minecolonies.coremod.colony;

import net.minecraft.nbt.ListTag;
import com.google.common.collect.ArrayListMultimap;
import com.google.common.collect.Multimap;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.util.Log;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import com.minecolonies.fabric.capability.Capability;
import org.jetbrains.annotations.NotNull;

import org.jetbrains.annotations.Nullable;
import java.util.List;

import static com.minecolonies.api.util.constant.NbtTagConstants.TAG_COLONIES;
import static com.minecolonies.api.util.constant.NbtTagConstants.TAG_COLONY_MANAGER;

/**
 * Capability for the colony tag for chunks
 */
public interface IColonyManagerCapability
{
    /**
     * Create a colony and return it.
     *
     * @param w   the world the colony is in.
     * @param pos the position of the colony.
     * @return the created colony.
     */
    IColony createColony(@NotNull final Level w, @NotNull final BlockPos pos);

    /**
     * Delete a colony with a certain id.
     *
     * @param id the id of the colony.
     */
    void deleteColony(final int id);

    /**
     * Get a colony with a certain id.
     *
     * @param id the id of the colony.
     * @return the colony or null.
     */
    @Nullable
    IColony getColony(final int id);

    /**
     * Get a list of all colonies.
     *
     * @return a complete list.
     */
    List<IColony> getColonies();

    /** Read-only tick/save view. Call getColonies when a mutable copy is needed. */
    default List<IColony> getColonySnapshot()
    {
        return getColonies();
    }

    /**
     * add a new colony to the capability.
     *
     * @param colony the colony to add.
     */
    void addColony(IColony colony);

    /**
     * Get the top most id of all colonies.
     *
     * @return the top most id.
     */
    int getTopID();

    /**
     * The implementation of the colonyTagCapability.
     */
    class Impl implements IColonyManagerCapability
    {
        /**
         * The list of all colonies.
         */
        @NotNull
        private final ColonyList<IColony> colonies = new ColonyList<>();

        @Override
        public IColony createColony(@NotNull final Level w, @NotNull final BlockPos pos)
        {
            return colonies.create(w, pos);
        }

        @Override
        public void deleteColony(final int id)
        {
            colonies.remove(id);
        }

        @Override
        public IColony getColony(final int id)
        {
            return colonies.get(id);
        }

        @Override
        public List<IColony> getColonies()
        {
            return colonies.getCopyAsList();
        }

        @Override
        public List<IColony> getColonySnapshot()
        {
            return colonies.getSnapshot();
        }

        @Override
        public void addColony(final IColony colony)
        {
            colonies.add(colony);
        }

        @Override
        public int getTopID()
        {
            return colonies.getTopID();
        }
    }

    /**
     * The storage class of the capability.
     */
    class Storage
    {

        public static Tag writeNBT(@NotNull final Capability<IColonyManagerCapability> capability, @NotNull final IColonyManagerCapability instance, @Nullable final Direction side)
        {
            final CompoundTag compound = new CompoundTag();
            final ListTag colonies = new ListTag();
            for (final var colony : instance.getColonySnapshot())
            {
                final var data = colony.getColonyTag();
                if (data == null)
                {
                    throw new IllegalStateException("Refusing to omit colony " + colony.getID() + " from the world save");
                }
                colonies.add(data);
            }
            compound.put(TAG_COLONIES, colonies);
            final CompoundTag managerCompound = new CompoundTag();
            IColonyManager.getInstance().write(managerCompound);
            compound.put(TAG_COLONY_MANAGER, managerCompound);
            return compound;
        }

        public static void readNBT(
          @NotNull final Capability<IColonyManagerCapability> capability, @NotNull final IColonyManagerCapability instance,
          @Nullable final Direction side, @NotNull final Tag nbt)
        {
            // Notify that we did load the cap for this world
            IColonyManager.getInstance().setCapLoaded();
            if (nbt instanceof CompoundTag)
            {
                final CompoundTag compound = (CompoundTag) nbt;

                if (!compound.contains(TAG_COLONIES) || !compound.contains(TAG_COLONY_MANAGER))
                {
                    throw new IllegalArgumentException("Invalid MineColonies SavedData payload: missing colonies/manager");
                }

                // Load all colonies from Nbt
                Multimap<BlockPos, IColony> tempColonies = ArrayListMultimap.create();
                for (final Tag tag : compound.getList(TAG_COLONIES, Tag.TAG_COMPOUND))
                {
                    final IColony colony = Colony.loadColony((CompoundTag) tag, null);
                    if (colony != null)
                    {
                        tempColonies.put(colony.getCenter(), colony);
                        instance.addColony(colony);
                    }
                    else
                    {
                        throw new IllegalArgumentException("Failed to deserialize a colony from MineColonies SavedData");
                    }
                }

                // Check colonies for duplicates causing issues.
                for (final BlockPos pos : tempColonies.keySet())
                {
                    // Check if any position has more than one colony
                    if (tempColonies.get(pos).size() > 1)
                    {
                        Log.getLogger().warn("Detected duplicate colonies which are at the same position:");
                        for (final IColony colony : tempColonies.get(pos))
                        {
                            Log.getLogger()
                              .warn(
                                "ID: " + colony.getID() + " name:" + colony.getName() + " citizens:" + colony.getCitizenManager().getCitizenSnapshot().size() + " building count:" + colony
                                                                                                                                                                                .getBuildingManager()
                                                                                                                                                                                .getBuildings()
                                                                                                                                                                                .size());
                        }
                        Log.getLogger().warn("Check and remove all except one of the duplicated colonies above!");
                    }
                }

                if (compound.contains(TAG_COLONY_MANAGER))
                {
                    IColonyManager.getInstance().read(compound.getCompound(TAG_COLONY_MANAGER));
                }
            }
            // A valid SavedData payload is authoritative. Legacy file recovery is
            // performed only once when no native payload exists, by onWorldLoad.
        }
    }
}
