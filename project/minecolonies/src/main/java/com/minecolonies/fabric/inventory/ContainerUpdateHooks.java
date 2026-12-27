package com.minecolonies.fabric.inventory;

import org.jetbrains.annotations.Nullable;
import com.minecolonies.api.tileentities.TileEntityColonyBuilding;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerBlockEntityEvents;
import com.minecolonies.coremod.colony.buildings.modules.WarehouseModule;
import com.minecolonies.coremod.colony.buildings.workerbuildings.BuildingWareHouse;
import com.minecolonies.api.tileentities.TileEntityRack;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.requestsystem.request.IRequest;
import com.minecolonies.api.colony.requestsystem.request.RequestState;
import com.minecolonies.api.colony.requestsystem.requestable.IDeliverable;
import com.minecolonies.api.colony.requestsystem.token.IToken;
import com.minecolonies.api.util.WorldUtil;
import com.minecolonies.coremod.colony.requestsystem.management.IStandardRequestManager;
import com.minecolonies.coremod.colony.requestsystem.resolvers.StandardRetryingRequestResolver;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/** Bridges changes to explicitly registered vanilla inventories to the request system. */
public final class ContainerUpdateHooks
{
    public interface Holder
    {
        ContainerUpdateHooks minecolonies$containers();
    }

    private record Owner(int colonyId, BlockPos building) {}

    // Owned by one ServerLevel. This index has no references to chunks, block
    // entities, buildings or worlds and can never keep any of them alive.
    private final Long2ObjectOpenHashMap<List<Owner>> owners = new Long2ObjectOpenHashMap<>();
    private final LongLinkedOpenHashSet pending = new LongLinkedOpenHashSet();

    public static ContainerUpdateHooks of(final ServerLevel level)
    {
        return ((Holder) level).minecolonies$containers();
    }

    public static void registerServerTick()
    {
        ServerBlockEntityEvents.BLOCK_ENTITY_LOAD.register(ContainerUpdateHooks::onInventoryLifecycle);
        ServerBlockEntityEvents.BLOCK_ENTITY_UNLOAD.register(ContainerUpdateHooks::onInventoryLifecycle);
        ServerTickEvents.END_SERVER_TICK.register(server ->
        {
            for (final ServerLevel level : server.getAllLevels()) of(level).flush(level);
        });
    }

    /** A slot change keeps its handler. A replacement, unload or resize retires it immediately. */
    public static void onInventoryLifecycle(final BlockEntity entity, final ServerLevel level)
    {
        if (!(entity instanceof Container || entity instanceof TileEntityRack)) return;
        final long position = entity.getBlockPos().asLong();
        if (level.getServer().isSameThread()) of(level).invalidate(level, position);
        else level.getServer().execute(() -> of(level).invalidate(level, position));
    }

    private void invalidate(final ServerLevel level, final long position)
    {
        final List<Owner> registered = owners.get(position);
        if (registered == null) return;
        for (final Owner owner : registered)
        {
            // Never load a chunk or unpack the hut while another block entity is being installed.
            final BlockPos pos = owner.building();
            final var chunk = WorldUtil.getLoadedChunk(level.getChunkSource(), pos.getX() >> 4, pos.getZ() >> 4);
            if (chunk != null && chunk.getBlockEntities().get(pos) instanceof TileEntityColonyBuilding hut)
                hut.invalidateContainers();
        }
    }

    public static void track(final IBuilding building, final boolean add)
    {
        if (building.getColony().getWorld() instanceof ServerLevel level)
        {
            final ContainerUpdateHooks index = of(level);
            for (final BlockPos pos : building.getContainerSnapshot()) index.update(building, pos, add);
        }
    }

    public void update(final IBuilding building, final BlockPos pos, final boolean add)
    {
        if (pos.equals(building.getPosition())) return;
        final long key = pos.asLong();
        final Owner owner = new Owner(building.getColony().getID(), building.getID().immutable());
        final List<Owner> previous = owners.get(key);
        if (previous == null)
        {
            if (add) owners.put(key, List.of(owner));
            return;
        }
        if (previous.contains(owner) == add) return;
        final List<Owner> next = new ArrayList<>(previous);
        if (add) next.add(owner);
        else next.remove(owner);
        if (next.isEmpty()) owners.remove(key);
        else owners.put(key, List.copyOf(next));
    }

    /** Unrelated chests and hoppers do not even read a slot or look up a colony. */
    public static void notifyRegisteredContainerChanged(final BlockEntity entity)
    {
        if (entity instanceof Container && entity.getLevel() instanceof ServerLevel level && !entity.isRemoved())
        {
            final long pos = entity.getBlockPos().asLong();
            if (level.getServer().isSameThread()) of(level).queue(pos);
            else level.getServer().execute(() -> of(level).queue(pos));
        }
    }

    /** A warehouse upgrade may have occurred while this rack was unloaded. Runs on its block tick. */
    /** Registered huts get load/unload and replacement notifications even for a currently missing inventory. */
    public boolean tracks(final IBuilding building, final BlockPos pos)
    {
        final List<Owner> registered = owners.get(pos.asLong());
        if (registered == null) return false;
        for (final Owner owner : registered)
        {
            if (owner.colonyId() == building.getColony().getID() && owner.building().equals(building.getID())) return true;
        }
        return false;
    }

    /** Also covers a registered rack at the edge of the claimed area or with an old saved position. */
    @Nullable
    public IBuilding ownerOfRack(final ServerLevel level, final BlockPos pos, final BlockPos preferred)
    {
        final List<Owner> registered = owners.get(pos.asLong());
        if (registered == null) return null;
        IBuilding fallback = null;
        for (final Owner owner : registered)
        {
            final IColony colony = IColonyManager.getInstance().getColonyByWorld(owner.colonyId(), level);
            final IBuilding building = colony == null ? null : colony.getBuildingManager().getBuilding(owner.building());
            if (building == null || !building.hasContainer(pos)) continue;
            if (owner.building().equals(preferred)) return building;
            if (fallback == null) fallback = building;
        }
        return fallback;
    }

    public boolean isRegistered(final BlockPos pos)
    {
        return owners.containsKey(pos.asLong());
    }

    public void applyRackUpgrade(final ServerLevel level, final TileEntityRack rack)
    {
        final BlockPos pos = rack.getBlockPos();
        final List<Owner> registered = owners.get(pos.asLong());
        if (registered == null) return;
        for (final Owner owner : registered)
        {
            final IColony colony = IColonyManager.getInstance().getColonyByWorld(owner.colonyId(), level);
            if (colony != null && colony.getBuildingManager().getBuilding(owner.building()) instanceof BuildingWareHouse warehouse
              && warehouse.hasContainer(pos))
            {
                rack.setBuildingPos(warehouse.getID());
                rack.setInWarehouse(true);
                rack.expandTo(warehouse.getFirstModuleOccurance(WarehouseModule.class).getStorageUpgrade());
            }
        }
    }

    private void queue(final long pos)
    {
        if (owners.containsKey(pos)) pending.add(pos);
    }

    /**
     * Resolve against final contents after all writes, including a worker creating
     * its request during the same tick. Mutations caused by callbacks wait for
     * the following tick and cannot re-enter the transfer currently in progress.
     */
    public void flush(final ServerLevel level)
    {
        for (int remaining = pending.size(); remaining > 0; --remaining)
        {
            final long key = pending.removeFirstLong();
            final List<Owner> registered = owners.get(key);
            if (registered == null) continue;
            final BlockPos pos = BlockPos.of(key);
            if (!WorldUtil.isBlockLoaded(level, pos) || !(level.getBlockEntity(pos) instanceof Container inventory)) continue;
            for (final Owner owner : registered)
            {
                final IColony colony = IColonyManager.getInstance().getColonyByWorld(owner.colonyId(), level);
                if (colony == null) continue;
                final IBuilding building = colony.getBuildingManager().getBuilding(owner.building());
                if (building == null || !building.hasContainer(pos)) continue;
                notifyBuilding(colony, building, inventory);
            }
        }
    }

    private static boolean matches(final IRequest<?> request, final Container inventory)
    {
        if (!(request.getRequest() instanceof IDeliverable deliverable)) return false;
        for (int slot = 0, slots = inventory.getContainerSize(); slot < slots; ++slot)
        {
            final ItemStack stack = inventory.getItem(slot);
            if (!stack.isEmpty() && deliverable.matches(stack)) return true;
        }
        return false;
    }

    private static void notifyBuilding(final IColony colony, final IBuilding building, final Container inventory)
    {
        final var manager = colony.getRequestManager();
        manager.onColonyUpdate(request -> matches(request, inventory));

        // A save can contain a retry assignment without its timer. Inspect only
        // that resolver's actual assignments, never every citizen or request.
        if (!(manager instanceof IStandardRequestManager standard)
              || !(manager.getRetryingRequestResolver() instanceof StandardRetryingRequestResolver retry)) return;
        final Collection<IToken<?>> assigned = standard.getRequestResolverRequestAssignmentDataStore()
          .getAssignments().get(retry.getId());
        if (assigned == null || assigned.isEmpty()) return;
        List<IToken<?>> missing = null;
        for (final IToken<?> token : assigned)
        {
            if (retry.getAssignedRequests().containsKey(token)) continue;
            final IRequest<?> request = manager.getRequestForToken(token);
            if (request == null || request.hasChildren() || request.getState() != RequestState.IN_PROGRESS
                  || !building.getRequester().getId().equals(request.getRequester().getId()) || !matches(request, inventory)) continue;
            if (missing == null) missing = new ArrayList<>();
            missing.add(token);
        }
        if (missing == null) return;
        for (final IToken<?> token : missing)
        {
            if (assigned.contains(token) && manager.getRequestForToken(token) != null) manager.reassignRequest(token, List.of());
        }
    }
}
