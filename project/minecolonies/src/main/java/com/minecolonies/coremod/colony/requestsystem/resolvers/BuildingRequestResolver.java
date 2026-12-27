package com.minecolonies.coremod.colony.requestsystem.resolvers;

import net.minecraft.world.Container;
import com.minecolonies.api.tileentities.TileEntityRack;
import com.google.common.collect.ImmutableList;
import com.google.common.reflect.TypeToken;
import com.minecolonies.api.colony.requestsystem.location.ILocation;
import com.minecolonies.api.colony.requestsystem.manager.IRequestManager;
import com.minecolonies.api.colony.requestsystem.request.IRequest;
import com.minecolonies.api.colony.requestsystem.request.RequestState;
import com.minecolonies.api.colony.requestsystem.requestable.IDeliverable;
import com.minecolonies.api.colony.requestsystem.requester.IRequester;
import com.minecolonies.api.colony.requestsystem.token.IToken;
import com.minecolonies.api.crafting.ItemStorage;
import com.minecolonies.api.util.InventoryUtils;
import com.minecolonies.api.util.WorldUtil;
import com.minecolonies.api.util.constant.TypeConstants;
import com.minecolonies.coremod.colony.buildings.AbstractBuilding;
import com.minecolonies.coremod.colony.buildings.workerbuildings.BuildingWareHouse;
import com.minecolonies.coremod.colony.requestsystem.resolvers.core.AbstractBuildingDependentRequestResolver;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.function.Predicate;

import static com.minecolonies.api.util.constant.RSConstants.CONST_BUILDING_RESOLVER_PRIORITY;

/**
 * Resolver that checks if a deliverable request is already in the building it is being requested from.
 */
public class BuildingRequestResolver extends AbstractBuildingDependentRequestResolver<IDeliverable>
{
    public BuildingRequestResolver(@NotNull final ILocation location, @NotNull final IToken<?> token)
    {
        super(location, token);
    }

    @Override
    public int getPriority()
    {
        return CONST_BUILDING_RESOLVER_PRIORITY;
    }

    @Override
    public TypeToken<? extends IDeliverable> getRequestType()
    {
        return TypeConstants.DELIVERABLE;
    }

    @Override
    public void onAssignedRequestBeingCancelled(@NotNull final IRequestManager manager, @NotNull final IRequest<? extends IDeliverable> request)
    {

    }

    @Override
    public void onAssignedRequestCancelled(@NotNull final IRequestManager manager, @NotNull final IRequest<? extends IDeliverable> request)
    {

    }

    @Override
    public boolean canResolveForBuilding(@NotNull final IRequestManager manager, @NotNull final IRequest<? extends IDeliverable> request, @NotNull final AbstractBuilding building)
    {
        if (building instanceof BuildingWareHouse)
        {
            return false;
        }

        if (!request.getRequest().canBeResolvedByBuilding())
        {
            return false;
        }

        return hasEligibleStock(manager, request, building, request.getRequest().getMinimumCount());
    }

    protected static boolean hasEligibleStock(final IRequestManager manager, final IRequest<? extends IDeliverable> request,
      final AbstractBuilding building, final int minimum)
    {
        final IDeliverable demand = request.getRequest();
        final IRequest<?> parent = request.hasParent() ? manager.getRequestForToken(request.getParent()) : null;
        if (request.hasParent() && parent == null) return false;
        final Predicate<ItemStack> eligible = parent != null && parent.getRequest() instanceof IDeliverable other
          ? stack -> demand.matches(stack) && !other.matches(stack) : demand::matches;
        final int needed = Math.max(1, minimum);
        return InventoryUtils.hasBuildingEnoughElseCount(building, eligible, needed - 1) >= needed;
    }

    @Nullable
    @Override
    public List<IToken<?>> attemptResolveForBuilding(
      @NotNull final IRequestManager manager,
      @NotNull final IRequest<? extends IDeliverable> request,
      @NotNull final AbstractBuilding building)
    {
        final IDeliverable demand = request.getRequest();
        final int available = select(building, request, null);
        if (available <= 0) return null;
        if (available >= demand.getMinimumCount()) return List.of();
        final int missing = demand.getCount() - available;
        return missing <= 0 ? List.of() : List.of(manager.createRequest(this, demand.copyWithCount(missing)));
    }

    @Override
    public void resolveForBuilding(@NotNull final IRequestManager manager, @NotNull final IRequest<? extends IDeliverable> request, @NotNull final AbstractBuilding building)
    {
        final ImmutableList<ItemStack> stock = selectDeliveries(building, request);
        if (stock.isEmpty())
        {
            // A player or another worker may have taken the stock while a child was in flight.
            request.resetDeliveries();
            manager.reassignRequest(request.getId(), List.of(getId()));
            return;
        }
        request.overrideCurrentDeliveries(stock);
        manager.updateRequestState(request.getId(), RequestState.RESOLVED);
    }

    @Nullable
    @Override
    public List<IRequest<?>> getFollowupRequestForCompletion(@NotNull final IRequestManager manager, @NotNull final IRequest<? extends IDeliverable> completedRequest)
    {
        return null;
    }

    @Override
    public void onRequestedRequestComplete(@NotNull final IRequestManager manager, @NotNull final IRequest<?> request)
    {

    }

    @Override
    public void onRequestedRequestCancelled(@NotNull final IRequestManager manager, @NotNull final IRequest<?> request)
    {

    }

    @Override
    public Optional<IRequester> getBuilding(@NotNull final IRequestManager manager, @NotNull final IToken<?> token)
    {
        if (!manager.getColony().getWorld().isClientSide)
        {
            return Optional.ofNullable(manager.getColony().getRequesterBuildingForPosition(getLocation().getInDimensionLocation()));
        }

        return Optional.empty();
    }

    /** Return only physical stacks, capped to the order and detached from storage. */
    public static ImmutableList<ItemStack> selectDeliveries(final AbstractBuilding building, final IRequest<? extends IDeliverable> request)
    {
        final ImmutableList.Builder<ItemStack> result = ImmutableList.builder();
        return select(building, request, result) >= Math.max(1, request.getRequest().getMinimumCount()) ? result.build() : ImmutableList.of();
    }

    private static int select(final AbstractBuilding building, final IRequest<? extends IDeliverable> request,
      @Nullable final ImmutableList.Builder<ItemStack> deliveries)
    {
        final var world = building.getColony().getWorld();
        final IDeliverable demand = request.getRequest();
        final int wanted = demand.getCount();
        if (world == null || wanted <= 0) return 0;
        final IRequest<?> parent = request.hasParent() ? building.getColony().getRequestManager().getRequestForToken(request.getParent()) : null;
        if (request.hasParent() && parent == null) return 0;
        final IDeliverable excluded = parent != null && parent.getRequest() instanceof IDeliverable other ? other : null;
        // The building returns a fresh aggregate. Consume each reservation once across split stacks.
        final Map<ItemStorage, Integer> reserved = building.reservedStacksExcluding(request);
        int total = 0;
        for (final BlockPos pos : building.getContainerSnapshot())
        {
            if (!WorldUtil.isBlockLoaded(world, pos)) continue;
            final BlockEntity entity = world.getBlockEntity(pos);
            // A hut's capability includes its racks, and each half of a double rack exposes
            // the pair. Use the physical inventories once, in registered order.
            final var rack = entity instanceof TileEntityRack storage ? storage.getInventory() : null;
            final Container container = InventoryUtils.isStorageContainer(entity) ? (Container) entity : null;
            if (rack == null && container == null) continue;
            final int slots = rack == null ? container.getContainerSize() : rack.getSlots();
            for (int slot = 0; slot < slots; ++slot)
            {
                final ItemStack actual = rack == null ? container.getItem(slot) : rack.getStackInSlot(slot);
                if (actual.isEmpty() || !demand.matches(actual) || excluded != null && excluded.matches(actual)) continue;

                int available = actual.getCount();
                if (!reserved.isEmpty())
                {
                    final ItemStorage key = new ItemStorage(actual);
                    final int held = reserved.getOrDefault(key, 0);
                    if (held > 0)
                    {
                        if (held > available) reserved.put(key, held - available);
                        else reserved.remove(key);
                        available -= held;
                    }
                }
                if (available <= 0) continue;
                final int take = Math.min(wanted - total, available);
                if (deliveries != null) deliveries.add(actual.copyWithCount(take));
                total += take;
                if (total == wanted) return total;
            }
        }
        return total;
    }
}
