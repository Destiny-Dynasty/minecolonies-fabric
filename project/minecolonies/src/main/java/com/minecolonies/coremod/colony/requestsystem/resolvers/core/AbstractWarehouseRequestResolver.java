package com.minecolonies.coremod.colony.requestsystem.resolvers.core;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.HashSet;
import java.util.Set;
import java.util.function.BiPredicate;
import com.minecolonies.api.util.WorldUtil;
import com.minecolonies.api.colony.buildings.workerbuildings.IWareHouse;
import com.google.common.reflect.TypeToken;
import com.minecolonies.api.colony.requestsystem.location.ILocation;
import com.minecolonies.api.colony.requestsystem.manager.IRequestManager;
import com.minecolonies.api.colony.requestsystem.request.IRequest;
import com.minecolonies.api.colony.requestsystem.request.RequestState;
import com.minecolonies.api.colony.requestsystem.requestable.IDeliverable;
import com.minecolonies.api.colony.requestsystem.requestable.INonExhaustiveDeliverable;
import com.minecolonies.api.colony.requestsystem.requestable.deliveryman.Delivery;
import com.minecolonies.api.colony.requestsystem.requester.IRequester;
import com.minecolonies.api.colony.requestsystem.token.IToken;
import com.minecolonies.api.crafting.ItemStorage;
import com.minecolonies.api.util.Log;
import com.minecolonies.api.util.Tuple;
import com.minecolonies.api.util.constant.TranslationConstants;
import com.minecolonies.api.util.constant.TypeConstants;
import com.minecolonies.coremod.colony.Colony;
import com.minecolonies.coremod.colony.buildings.workerbuildings.BuildingWareHouse;
import com.minecolonies.coremod.colony.requestsystem.requesters.BuildingBasedRequester;
import com.minecolonies.coremod.tileentities.TileEntityWareHouse;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.*;

import static com.minecolonies.api.colony.requestsystem.requestable.deliveryman.AbstractDeliverymanRequestable.getDefaultDeliveryPriority;
import static com.minecolonies.api.util.constant.RSConstants.CONST_WAREHOUSE_RESOLVER_PRIORITY;

/**
 * ----------------------- Not Documented Object ---------------------
 */
public abstract class AbstractWarehouseRequestResolver extends AbstractRequestResolver<IDeliverable>
{
    public AbstractWarehouseRequestResolver(
      @NotNull final ILocation location,
      @NotNull final IToken<?> token)
    {
        super(location, token);
    }

    /**
     * Check to see if this object type is the same as the request
     */
    protected boolean isRequestFromSelf(final IRequest<?> requestToCheck)
    {
        return requestToCheck.getRequester().getClass().equals(this.getClass());
    }

    @Override
    public TypeToken<? extends IDeliverable> getRequestType()
    {
        return TypeConstants.DELIVERABLE;
    }

    /**
     * Override to implement decendent specific checks during canResolveRequest
     * @param wareHouses
     * @param requestToCheck
     * @return
     */
    protected abstract boolean internalCanResolve(final List<TileEntityWareHouse> wareHouses, final IRequest<? extends IDeliverable> requestToCheck);

    @Override
    public boolean canResolveRequest(@NotNull final IRequestManager manager, final IRequest<? extends IDeliverable> requestToCheck)
    {
        if (requestToCheck.getRequester() instanceof BuildingBasedRequester)
        {
            final BuildingBasedRequester requester = ((BuildingBasedRequester) requestToCheck.getRequester());
            final Optional<IRequester> building = requester.getBuilding(manager, requestToCheck.getRequester().getId());
            if (building.isPresent() && building.get() instanceof BuildingWareHouse)
            {
                return false;
            }
        }

        if (!manager.getColony().getWorld().isClientSide)
        {
            if (!isRequestChainValid(manager, requestToCheck))
            {
                return false;
            }

            final Colony colony = (Colony) manager.getColony();

            try
            {
                return internalCanResolve(getWareHousesInColony(colony, requestToCheck.getRequester().getLocation().getInDimensionLocation()), requestToCheck);
            }
            catch (Exception e)
            {
                Log.getLogger().error(e);
            }
        }
        return false;
    }

    /**
     * Use to verify that a request chain is valid, and doesn't contain recursive cycles.
     * @param manager
     * @param requestToCheck
     * @return
     */
    public boolean isRequestChainValid(@NotNull final IRequestManager manager, final IRequest<?> requestToCheck)
    {
        if (isRequestFromSelf(requestToCheck)) return false;
        if (!requestToCheck.hasParent()) return true;
        final Set<IToken<?>> seen = new HashSet<>();
        IRequest<?> cursor = requestToCheck;
        while (cursor.hasParent())
        {
            if (!seen.add(cursor.getId())) return false;
            cursor = manager.getRequestForToken(cursor.getParent());
            if (cursor == null) return false;
            if (isRequestFromSelf(cursor)) return false;
        }
        return true;
    }

    /*
     * Moving the curly braces really makes the code hard to read.
     */
    @Nullable
    @Override
    @SuppressWarnings("squid:LeftCurlyBraceStartLineCheck")
    public List<IToken<?>> attemptResolveRequest(@NotNull final IRequestManager manager, @NotNull final IRequest<? extends IDeliverable> request)
    {
        if (!(manager.getColony() instanceof Colony colony) || colony.getWorld().isClientSide) return null;
        final List<TileEntityWareHouse> warehouses = getWareHousesInColony(colony, request.getRequester().getLocation().getInDimensionLocation());
        final IDeliverable requested = request.getRequest();
        final int minimum = minimum(requested);
        final int available = countAvailable(warehouses, requested, minimum, null);
        if (available >= minimum) return List.of();
        if (available == 0) return null;
        return List.of(manager.createRequest(this, requested.copyWithCount(requested.getCount() - available)));
    }

    private static int minimum(final IDeliverable request)
    {
        return Math.max(1, Math.min(request.getMinimumCount(), request.getCount()));
    }

    protected static boolean hasStock(final List<TileEntityWareHouse> warehouses, final IDeliverable request)
    {
        final int need = minimum(request);
        return countAvailable(warehouses, request, need, null) >= need;
    }

    /**
     * Use the same reserve rule for resolver selection, assignment and creation of delivery orders.
     * Each distinct item keeps its own reserve, even if it is split across racks or warehouses.
     */
    private static int countAvailable(final List<TileEntityWareHouse> warehouses, final IDeliverable request,
      final int limit, @Nullable final List<Tuple<ItemStack, BlockPos>> orders)
    {
        final int keep = request instanceof INonExhaustiveDeliverable limited ? Math.max(0, limited.getLeftOver()) : 0;
        final StockScan scan = new StockScan(limit, keep, orders);
        final LongOpenHashSet visited = warehouses.size() > 1 ? new LongOpenHashSet() : null;
        for (final TileEntityWareHouse warehouse : warehouses)
        {
            if (scan.remaining <= 0) break;
            warehouse.visitMatching(request::matches, scan, visited);
        }
        return limit - scan.remaining;
    }

    private static final class StockScan implements BiPredicate<ItemStack, BlockPos>
    {
        private final int keep;
        private final Map<ItemStorage, Integer> reserved;
        private final List<Tuple<ItemStack, BlockPos>> orders;
        private int remaining;

        private StockScan(final int limit, final int keep, @Nullable final List<Tuple<ItemStack, BlockPos>> orders)
        {
            remaining = limit;
            this.keep = keep;
            this.orders = orders;
            reserved = keep > 0 ? new HashMap<>() : null;
        }

        @Override
        public boolean test(final ItemStack stack, final BlockPos position)
        {
            int available = stack.getCount();
            if (reserved != null)
            {
                final ItemStorage key = new ItemStorage(stack);
                final int alreadyKept = reserved.getOrDefault(key, 0);
                final int hold = Math.min(available, keep - alreadyKept);
                if (hold > 0)
                {
                    reserved.put(key, alreadyKept + hold);
                    available -= hold;
                }
            }
            final int count = Math.min(remaining, available);
            if (count > 0 && orders != null) orders.add(new Tuple<>(stack.copyWithCount(count), position));
            remaining -= count;
            return remaining > 0;
        }
    }

    @Override
    public void resolveRequest(@NotNull final IRequestManager manager, @NotNull final IRequest<? extends IDeliverable> request)
    {
        manager.updateRequestState(request.getId(), RequestState.RESOLVED);
    }

    @Nullable
    @Override
    public List<IRequest<?>> getFollowupRequestForCompletion(@NotNull final IRequestManager manager, @NotNull final IRequest<? extends IDeliverable> completedRequest)
    {
        if (!(manager.getColony() instanceof Colony colony) || colony.getWorld().isClientSide) return null;
        final ILocation target = completedRequest.getRequester().getLocation();
        final List<TileEntityWareHouse> warehouses = getWareHousesInColony(colony, target.getInDimensionLocation());
        final List<Tuple<ItemStack, BlockPos>> orders = new ArrayList<>();
        final IDeliverable requested = completedRequest.getRequest();
        final int available = countAvailable(warehouses, requested, requested.getCount(), orders);
        if (available < minimum(requested))
        {
            // A child may finish after another courier collected this stock.
            // Returning an empty follow-up alone would report a successful delivery.
            if (completedRequest.getState() == RequestState.RESOLVED
                && manager.getRequestForToken(completedRequest.getId()) == completedRequest)
            {
                completedRequest.resetDeliveries();
                manager.reassignRequest(completedRequest.getId(), List.of(getId()));
            }
            return null;
        }

        final List<IRequest<?>> deliveries = new ArrayList<>(orders.size());
        for (final Tuple<ItemStack, BlockPos> order : orders)
        {
            final ItemStack stack = order.getA();
            completedRequest.addDelivery(stack);
            final ILocation origin = manager.getFactoryController().getNewInstance(TypeConstants.ILOCATION, order.getB(), colony.getDimension());
            final Delivery delivery = new Delivery(origin, target, stack, getDefaultDeliveryPriority(true));
            final IToken<?> token = manager.createRequest(this, delivery);
            deliveries.add(manager.getRequestForToken(token));
        }
        return deliveries;
    }

    @Override
    public void onAssignedRequestBeingCancelled(@NotNull final IRequestManager manager, @NotNull final IRequest<? extends IDeliverable> request)
    {

    }

    @Override
    public void onAssignedRequestCancelled(@NotNull final IRequestManager manager, @NotNull final IRequest<? extends IDeliverable> request)
    {

    }

    /**
     * Use to get the ordered list of all warehouses.
     * @param colony the colony in question.
     * @return the ordered list.
     */
    protected static List<TileEntityWareHouse> getWareHousesInColony(final Colony colony, final BlockPos requesterPosition)
    {
        final List<TileEntityWareHouse> warehouses = new ArrayList<>();
        for (final IWareHouse building : colony.getBuildingManager().getWareHouses())
        {
            if (WorldUtil.isBlockLoaded(colony.getWorld(), building.getPosition())
                  && building.getTileEntity() instanceof TileEntityWareHouse tile && !tile.isRemoved()) warehouses.add(tile);
        }
        if (warehouses.size() > 1)
        {
            warehouses.sort((a, b) -> Double.compare(a.getPosition().distSqr(requesterPosition), b.getPosition().distSqr(requesterPosition)));
        }
        return warehouses;
    }

    @Override
    public void onRequestedRequestComplete(@NotNull final IRequestManager manager, @NotNull final IRequest<?> request)
    {
    }

    @Override
    public void onRequestedRequestCancelled(@NotNull final IRequestManager manager, @NotNull final IRequest<?> request)
    {
    }

    @NotNull
    @Override
    public MutableComponent getRequesterDisplayName(@NotNull final IRequestManager manager, @NotNull final IRequest<?> request)
    {
        return Component.translatable(TranslationConstants.COM_MINECOLONIES_BUILDING_WAREHOUSE_NAME);
    }

    @Override
    public int getPriority()
    {
        return CONST_WAREHOUSE_RESOLVER_PRIORITY;
    }
}
