package com.minecolonies.coremod.colony.jobs;

import com.minecolonies.api.colony.requestsystem.location.ILocation;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import com.google.common.collect.ImmutableList;
import net.minecraft.resources.ResourceLocation;
import com.minecolonies.api.client.render.modeltype.ModModelTypes;
import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.buildings.workerbuildings.IWareHouse;
import com.minecolonies.api.colony.requestsystem.StandardFactoryController;
import com.minecolonies.api.colony.requestsystem.data.IRequestSystemDeliveryManJobDataStore;
import com.minecolonies.api.colony.requestsystem.manager.IRequestManager;
import com.minecolonies.api.colony.requestsystem.request.IRequest;
import com.minecolonies.api.colony.requestsystem.request.RequestState;
import com.minecolonies.api.colony.requestsystem.requestable.deliveryman.AbstractDeliverymanRequestable;
import com.minecolonies.api.colony.requestsystem.requestable.deliveryman.Delivery;
import com.minecolonies.api.colony.requestsystem.requestable.deliveryman.IDeliverymanRequestable;
import com.minecolonies.api.colony.requestsystem.requestable.deliveryman.Pickup;
import com.minecolonies.api.colony.requestsystem.token.IToken;
import com.minecolonies.api.entity.citizen.AbstractEntityCitizen;
import com.minecolonies.api.util.BlockPosUtil;
import com.minecolonies.api.util.Log;
import com.minecolonies.api.util.MinecoloniesAIMetrics;
import com.minecolonies.api.util.Tuple;
import com.minecolonies.api.util.constant.NbtTagConstants;
import com.minecolonies.api.util.constant.TypeConstants;
import com.minecolonies.coremod.colony.buildings.modules.CourierAssignmentModule;
import com.minecolonies.coremod.colony.buildings.modules.WorkerBuildingModule;
import com.minecolonies.coremod.colony.requestsystem.requests.StandardRequests;
import com.minecolonies.coremod.entity.ai.citizen.deliveryman.EntityAIWorkDeliveryman;
import com.minecolonies.coremod.util.AttributeModifierUtils;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.core.BlockPos;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;

import static com.minecolonies.api.colony.requestsystem.requestable.deliveryman.AbstractDeliverymanRequestable.getPlayerActionPriority;
import static com.minecolonies.api.util.constant.BuildingConstants.TAG_ONGOING;
import static com.minecolonies.api.util.constant.CitizenConstants.SKILL_BONUS_ADD;
import static com.minecolonies.api.util.constant.Suppression.UNCHECKED;
import static com.minecolonies.api.util.constant.TranslationConstants.COM_MINECOLONIES_COREMOD_ENTITY_DELIVERYMAN_FORCEPICKUP;

/**
 * Class of the deliveryman job.
 */
public class JobDeliveryman extends AbstractJob<EntityAIWorkDeliveryman, JobDeliveryman>
{
    private IToken<?> rsDataStoreToken;

    /**
     * Walking speed bonus per level
     */
    public static final double BONUS_SPEED_PER_LEVEL = 0.003;

    /**
     * Old field for backwards compatibility.
     */
    private int ongoingDeliveries;

    /**
     * Instantiates the job for the deliveryman.
     *
     * @param entity the citizen who becomes a deliveryman
     */
    public JobDeliveryman(final ICitizenData entity)
    {
        super(entity);
        if (entity != null)
        {
            setupRsDataStore();
        }
    }

    private void setupRsDataStore()
    {
        rsDataStoreToken = this.getCitizen()
                             .getColony()
                             .getRequestManager()
                             .getDataStoreManager()
                             .get(
                               StandardFactoryController.getInstance().getNewInstance(TypeConstants.ITOKEN),
                               TypeConstants.REQUEST_SYSTEM_DELIVERY_MAN_JOB_DATA_STORE
                             )
                             .getId();
    }

    @Override
    public void onLevelUp()
    {
        if (getCitizen().getEntity().isPresent())
        {
            final AbstractEntityCitizen worker = getCitizen().getEntity().get();
            final AttributeModifier speedModifier = new AttributeModifier(SKILL_BONUS_ADD, getCitizen().getCitizenSkillHandler().getLevel(getCitizen().getWorkBuilding().getModuleMatching(
              WorkerBuildingModule.class, m -> m.getJobEntry() == getJobRegistryEntry()).getPrimarySkill()) * BONUS_SPEED_PER_LEVEL, AttributeModifier.Operation.ADDITION);
            AttributeModifierUtils.addModifier(worker, speedModifier, Attributes.MOVEMENT_SPEED);
        }
    }

    @NotNull
    @Override
    public ResourceLocation getModel()
    {
        return ModModelTypes.COURIER_ID;
    }

    @Override
    public CompoundTag serializeNBT()
    {
        final CompoundTag compound = super.serializeNBT();
        compound.put(NbtTagConstants.TAG_RS_DMANJOB_DATASTORE, StandardFactoryController.getInstance().serialize(rsDataStoreToken));
        return compound;
    }

    @Override
    public void deserializeNBT(final CompoundTag compound)
    {
        super.deserializeNBT(compound);

        if (compound.contains(NbtTagConstants.TAG_RS_DMANJOB_DATASTORE))
        {
            rsDataStoreToken = StandardFactoryController.getInstance().deserialize(compound.getCompound(NbtTagConstants.TAG_RS_DMANJOB_DATASTORE));
        }
        else
        {
            setupRsDataStore();
        }
        this.ongoingDeliveries = compound.getInt(TAG_ONGOING);
    }

    /**
     * Generate your AI class to register.
     *
     * @return your personal AI instance.
     */
    @NotNull
    @Override
    public EntityAIWorkDeliveryman generateAI()
    {
        return new EntityAIWorkDeliveryman(this);
    }

    private IRequestSystemDeliveryManJobDataStore getDataStore()
    {
        return getCitizen().getColony().getRequestManager().getDataStoreManager().get(rsDataStoreToken, TypeConstants.REQUEST_SYSTEM_DELIVERY_MAN_JOB_DATA_STORE);
    }

    @Override
    public void serializeToView(final FriendlyByteBuf buffer)
    {
        super.serializeToView(buffer);
        StandardFactoryController.getInstance().serialize(buffer, rsDataStoreToken);
    }

    private LinkedList<IToken<?>> getTaskQueueFromDataStore()
    {
        return getDataStore().getQueue();
    }

    @Override
    public int getInactivityLimit()
    {
        return 60 * 10;
    }

    @Override
    public void triggerActivityChangeAction(final boolean newState)
    {
        try
        {
            if (newState)
            {
                getColony().getRequestManager().onColonyUpdate(request -> request.getRequest() instanceof Delivery || request.getRequest() instanceof Pickup);
            }
            else
            {
                cancelAssignedRequests();
            }
        }
        catch (final Exception ex)
        {
            Log.getLogger().warn("Active Triggered resulted in exception", ex);
        }
    }

    /**
     * Returns the {@link IRequest} of the current Task.
     *
     * @return {@link IRequest} of the current Task.
     */
    @SuppressWarnings(UNCHECKED)
    public IRequest<IDeliverymanRequestable> getCurrentTask()
    {
        final IRequestSystemDeliveryManJobDataStore store = getDataStore();
        final IRequestManager manager = getColony().getRequestManager();
        while (!store.getQueue().isEmpty())
        {
            final IToken<?> token = store.getQueue().getFirst();
            final IRequest<?> request = manager.getRequestForToken(token);
            if (request != null && request.getState() == RequestState.IN_PROGRESS && request.getRequest() instanceof IDeliverymanRequestable)
            {
                // Older saves stored an integer for the first trip rather than a set of carried tokens.
                if (ongoingDeliveries > 0 && request.getRequest() instanceof Delivery)
                {
                    final int count = ongoingDeliveries;
                    ongoingDeliveries = 0;
                    for (final var task : getTaskListWithSameDestination((IRequest<? extends Delivery>) request, count))
                    {
                        store.getOngoingDeliveries().add(task.getId());
                    }
                    manager.markDirty();
                }
                return (IRequest<IDeliverymanRequestable>) request;
            }

            // A stale head in a saved queue would otherwise make every later delivery wait forever.
            store.getQueue().removeFirst();
            store.getOngoingDeliveries().remove(token);
            manager.markDirty();
        }
        return null;
    }

    /**
     * Method used to add a request to the queue
     *
     * @param token The token of the requests to add.
     */
    public void addRequest(@NotNull final IToken<?> token, final int insertionIndex)
    {
        final IRequestManager manager = getColony().getRequestManager();
        final IRequest<?> incoming = manager.getRequestForToken(token);
        if (incoming == null || incoming.getState() != RequestState.IN_PROGRESS
              || !(incoming.getRequest() instanceof IDeliverymanRequestable task)) return;

        final IRequestSystemDeliveryManJobDataStore store = getDataStore();
        final LinkedList<IToken<?>> queue = store.getQueue();
        if (queue.contains(token)) return;
        // A new delivery must not replace a pickup which is already being worked.
        final int index = queue.isEmpty() ? 0 : Math.max(1, Math.min(insertionIndex, queue.size()));
        for (final var iterator = queue.listIterator(index); iterator.hasNext();)
        {
            final IToken<?> queued = iterator.next();
            final IRequest<?> request = manager.getRequestForToken(queued);
            if (request == null || request.getState() != RequestState.IN_PROGRESS
                  || !(request.getRequest() instanceof IDeliverymanRequestable delayed))
            {
                iterator.remove();
                store.getOngoingDeliveries().remove(queued);
            }
            else
            {
                delayed.incrementPriorityDueToAging();
            }
        }
        queue.add(index, token);
        manager.markDirty();
        if (incoming instanceof StandardRequests.PickupRequest && task.getPriority() == getPlayerActionPriority(true))
        {
            getCitizen().getEntity().ifPresent(e -> e.getCitizenChatHandler().sendLocalizedChat(COM_MINECOLONIES_COREMOD_ENTITY_DELIVERYMAN_FORCEPICKUP));
        }
    }

    /**
     * Method called to mark the current request as finished.
     *
     * @param successful True when the processing was successful, false when not.
     */
    public void finishRequest(final boolean successful)
    {
        final IRequest<?> current = getCurrentTask();
        if (current == null) return;
        if (current.getRequest() instanceof Delivery)
        {
            final List<IRequest<? extends Delivery>> batch = getCarriedDeliveries(current);
            if (!batch.isEmpty())
            {
                for (final var delivery : batch) finishToken(delivery.getId(), successful);
            }
            else
            {
                // The first pickup can fail before any cargo has been marked as carried.
                finishToken(current.getId(), false);
            }
        }
        else
        {
            finishToken(current.getId(), successful);
        }
        finishTrip();
    }

    /** Completing a child request can synchronously cancel siblings. Recheck each token after callbacks. */
    private void finishToken(final IToken<?> token, final boolean success)
    {
        final IRequestSystemDeliveryManJobDataStore store = getDataStore();
        if (!store.getQueue().contains(token)) return;
        final IRequestManager manager = getColony().getRequestManager();
        final IRequest<?> request = manager.getRequestForToken(token);
        if (request != null && request.getState() == RequestState.IN_PROGRESS)
        {
            manager.updateRequestState(token, success ? RequestState.RESOLVED : RequestState.FAILED);
        }
        store.getQueue().remove(token);
        store.getOngoingDeliveries().remove(token);
    }

    /** @return true if the only remaining work is waiting for space at this destination. */
    public boolean finishDeliveries(final List<IRequest<? extends Delivery>> batch, final Set<IToken<?>> delivered, final Set<IToken<?>> blocked)
    {
        // Publish successes before failures, which may cancel an entire parent request.
        for (final var request : batch)
        {
            if (delivered.contains(request.getId())) finishToken(request.getId(), true);
        }
        for (final var request : batch)
        {
            if (!delivered.contains(request.getId()) && !blocked.contains(request.getId())) finishToken(request.getId(), false);
        }
        if (blocked.isEmpty())
        {
            finishTrip();
            return false;
        }

        // A full destination has not received the order. Keep its tokens in progress to avoid creating
        // duplicate deliveries. If other trips are waiting, return this cargo and let those trips go first.
        final IRequestSystemDeliveryManJobDataStore store = getDataStore();
        final LinkedList<IToken<?>> queue = store.getQueue();
        final boolean wait = !queue.isEmpty() && blocked.containsAll(queue);
        if (!wait)
        {
            for (final IToken<?> token : blocked)
            {
                if (queue.remove(token)) queue.addLast(token);
                store.getOngoingDeliveries().remove(token);
            }
        }
        getColony().getRequestManager().markDirty();
        if (getCitizen().getWorkBuilding() != null) getCitizen().getWorkBuilding().markDirty();
        return wait;
    }

    private void finishTrip()
    {
        prioritizeNextTask();
        getColony().getRequestManager().markDirty();
        if (getCitizen().getWorkBuilding() != null) getCitizen().getWorkBuilding().markDirty();
    }

    /**
     * Reorders only the unstarted queue after a request finishes. The active request is never changed while its AI state is running.
     */
    private void prioritizeNextTask()
    {
        final LinkedList<IToken<?>> queue = getTaskQueueFromDataStore();
        if (queue.size() < 2) return;

        final AbstractEntityCitizen worker = getCitizen().getEntity().orElse(null);
        final BlockPos position = worker == null ? getCitizen().getLastPosition() : worker.blockPosition();
        if (position == null) return;
        final boolean carrying = worker != null && !worker.getInventoryCitizen().isEmpty();
        final IWareHouse assigned = carrying ? findWareHouse() : null;
        final int capacity = getMaxDeliveryBatchSize();
        final IRequestManager manager = getColony().getRequestManager();
        final List<IWareHouse> warehouses = getColony().getBuildingManager().getWareHouses();

        // Group once per decision. There used to be a full queue copy and resolver lookup for
        // every candidate. Different racks of the same warehouse share capacity and urgency.
        final Map<Route, Batch> routes = new HashMap<>();
        final Map<ILocation, ILocation> origins = new HashMap<>();
        final List<Candidate> candidates = new ArrayList<>(queue.size());
        int index = 0;
        for (final IToken<?> token : queue)
        {
            final IRequest<?> request = manager.getRequestForToken(token);
            if (request != null && request.getState() == RequestState.IN_PROGRESS
                  && request.getRequest() instanceof AbstractDeliverymanRequestable task)
            {
                final Batch batch;
                if (task instanceof Delivery delivery)
                {
                    final ILocation origin = origins.computeIfAbsent(delivery.getStart(), pos -> routeOrigin(warehouses, pos));
                    batch = routes.computeIfAbsent(new Route(origin, delivery.getTarget()), ignored -> new Batch());
                }
                else
                {
                    batch = new Batch();
                }
                batch.count++;
                batch.priority = Math.max(task.getPriority(), batch.priority);
                candidates.add(new Candidate(index, request, batch));
            }
            ++index;
        }
        double bestScore = Double.POSITIVE_INFINITY;
        int best = 0;
        for (final Candidate candidate : candidates)
        {
            final double distance = getRouteDistance(candidate.request, position, carrying, assigned);
            final double score = getPriorityWeightedRouteScore(distance, candidate.batch.priority, Math.min(capacity, candidate.batch.count));
            if (score < bestScore)
            {
                bestScore = score;
                best = candidate.index;
            }
        }
        if (best == 0) return;
        for (final Candidate delayed : candidates)
        {
            if (delayed.index >= best) break;
            ((IDeliverymanRequestable) delayed.request.getRequest()).incrementPriorityDueToAging();
        }
        queue.addFirst(queue.remove(best));
        MinecoloniesAIMetrics.recordDeliveryRouteReorder();
    }

    private record Route(ILocation origin, ILocation target) {}
    private record Candidate(int index, IRequest<?> request, Batch batch) {}

    private static final class Batch
    {
        private int count;
        private int priority;
    }

    private static ILocation routeOrigin(final List<IWareHouse> warehouses, final ILocation start)
    {
        for (final IWareHouse warehouse : warehouses)
        {
            if (start.getDimension() == warehouse.getLocation().getDimension()
                  && warehouse.hasContainerPosition(start.getInDimensionLocation())) return warehouse.getLocation();
        }
        return start;
    }

    private int getMaxDeliveryBatchSize()
    {
        if (getCitizen().getWorkBuilding() == null)
        {
            return 1;
        }

        final WorkerBuildingModule workerModule = getCitizen().getWorkBuilding().getModuleMatching(
          WorkerBuildingModule.class, module -> module.getJobEntry() == getJobRegistryEntry());
        if (workerModule == null)
        {
            return 1;
        }

        final int secondarySkill = getCitizen().getCitizenSkillHandler().getLevel(workerModule.getSecondarySkill());
        return 1 + Math.max(0, secondarySkill) / 5;
    }

    private double getRouteDistance(final IRequest<?> request,
                                    final BlockPos currentPosition,
                                    final boolean carryingItems,
                                    @Nullable final IWareHouse warehouse)
    {
        if (request.getRequest() instanceof Delivery)
        {
            final Delivery delivery = (Delivery) request.getRequest();
            final BlockPos source = delivery.getStart().getInDimensionLocation();
            final BlockPos target = delivery.getTarget().getInDimensionLocation();
            double distance = 0;
            BlockPos routeStart = currentPosition;
            if (carryingItems && warehouse != null)
            {
                final BlockPos warehousePosition = warehouse.getPosition();
                distance += BlockPosUtil.getDistance(routeStart, warehousePosition);
                routeStart = warehousePosition;
            }
            distance += BlockPosUtil.getDistance(routeStart, source);
            distance += BlockPosUtil.getDistance(source, target);
            return distance;
        }

        if (request.getRequest() instanceof Pickup)
        {
            final BlockPos target = request.getRequester().getLocation().getInDimensionLocation();
            return BlockPosUtil.getDistance(currentPosition, target);
        }

        return Double.POSITIVE_INFINITY;
    }

    /**
     * Scores an immediate route using distance, request urgency, and the number of requests served in the same delivery
     * batch. Lower scores are preferred.
     *
     * @param routeDistance estimated blocks to complete the route
     * @param priority request priority, where higher values are more urgent
     * @param batchCount requests expected to share the same delivery route
     * @return weighted route score
     */
    public static double getPriorityWeightedRouteScore(final double routeDistance, final int priority, final int batchCount)
    {
        if (!Double.isFinite(routeDistance) || routeDistance < 0)
        {
            return Double.POSITIVE_INFINITY;
        }

        final double urgencyWeight = 1.0D + Math.max(0, priority) / 10.0D;
        final double batchWeight = Math.sqrt(Math.max(1, batchCount));
        return routeDistance / (urgencyWeight * batchWeight);
    }

    /**
     * Called when a task that is being scheduled is being canceled.
     *
     * @param token token of the task to be deleted.
     */
    public void onTaskDeletion(@NotNull final IToken<?> token)
    {
        final IRequestSystemDeliveryManJobDataStore store = getDataStore();
        store.getQueue().remove(token);
        store.getOngoingDeliveries().remove(token);
        getColony().getRequestManager().markDirty();

        if (getCitizen().getWorkBuilding() != null)
        {
            getCitizen().getWorkBuilding().markDirty();
        }
    }

    /**
     * Method to get the task queue of this job.
     *
     * @return The task queue.
     */
    public List<IToken<?>> getTaskQueue()
    {
        return ImmutableList.copyOf(getTaskQueueFromDataStore());
    }

    private void cancelAssignedRequests()
    {
        final IRequestSystemDeliveryManJobDataStore store = getDataStore();
        for (final IToken<?> token : getTaskQueue()) finishToken(token, false);
        store.getOngoingDeliveries().clear();
        ongoingDeliveries = 0;
        getColony().getRequestManager().markDirty();
    }

    @Override
    public void onRemoval()
    {
        super.onRemoval();
        getCitizen().setWorking(false);
        try
        {
            cancelAssignedRequests();
        }
        catch (final Exception ex)
        {
            Log.getLogger().warn("Active Triggered resulted in exception", ex);
        }

        getColony().getRequestManager().getDataStoreManager().remove(this.rsDataStoreToken);
    }

    /**
     * Check if the dman has the same destination request.
     *
     * @param request the incoming request.
     * @return 0 if so, and 1 if not.
     */
    public int hasSameDestinationDelivery(@NotNull final IRequest<? extends Delivery> request)
    {
        final IRequestManager manager = getColony().getRequestManager();
        for (final IToken<?> token : getTaskQueueFromDataStore())
        {
            final IRequest<?> queued = manager.getRequestForToken(token);
            if (queued != null && queued.getState() == RequestState.IN_PROGRESS && queued.getRequest() instanceof Delivery delivery
                  && haveTasksSameSourceAndDest(delivery, request.getRequest())) return 0;
        }
        return 1;
    }

    public boolean hasTask(final IToken<?> token)
    {
        return getTaskQueueFromDataStore().contains(token);
    }

    /**
     * Check if two deliveries have the same source and destination.
     *
     * @param requestA the first request.
     * @param requestB the second request.
     * @return true if so.
     */
    private boolean haveTasksSameSourceAndDest(@NotNull final Delivery requestA, @NotNull final Delivery requestB)
    {
        if (!requestA.getTarget().equals(requestB.getTarget())) return false;
        if (requestA.getStart().equals(requestB.getStart())) return true;
        final List<IWareHouse> warehouses = getColony().getBuildingManager().getWareHouses();
        return routeOrigin(warehouses, requestA.getStart()).equals(routeOrigin(warehouses, requestB.getStart()));
    }

    /**
     * Build a list of all requests that have the same source/dest pair.
     *
     * @param request the first request.
     * @return a list.
     */
    public List<IRequest<? extends Delivery>> getTaskListWithSameDestination(final IRequest<? extends Delivery> request)
    {
        return getTaskListWithSameDestination(request, Integer.MAX_VALUE);
    }

    @SuppressWarnings(UNCHECKED)
    public List<IRequest<? extends Delivery>> getTaskListWithSameDestination(final IRequest<? extends Delivery> request, final int limit)
    {
        final List<IRequest<? extends Delivery>> tasks = new ArrayList<>();
        tasks.add(request);
        if (limit <= 1) return tasks;
        final IRequestManager manager = getColony().getRequestManager();
        for (final IToken<?> token : getTaskQueueFromDataStore())
        {
            if (token.equals(request.getId())) continue;
            final IRequest<?> queued = manager.getRequestForToken(token);
            if (queued != null && queued.getState() == RequestState.IN_PROGRESS && queued.getRequest() instanceof Delivery candidate
                  && haveTasksSameSourceAndDest(request.getRequest(), candidate))
            {
                tasks.add((IRequest<? extends Delivery>) queued);
                if (tasks.size() >= limit) break;
            }
        }
        return tasks;
    }

    @SuppressWarnings(UNCHECKED)
    public List<IRequest<? extends Delivery>> getCarriedDeliveries(final IRequest<?> head)
    {
        final IRequestSystemDeliveryManJobDataStore store = getDataStore();
        final Set<IToken<?>> carried = store.getOngoingDeliveries();
        if (!(head.getRequest() instanceof Delivery first) || !carried.contains(head.getId())) return List.of();
        final List<IRequest<? extends Delivery>> tasks = new ArrayList<>(carried.size());
        final IRequestManager manager = getColony().getRequestManager();
        for (final IToken<?> token : store.getQueue())
        {
            if (!carried.contains(token)) continue;
            final IRequest<?> queued = manager.getRequestForToken(token);
            if (queued != null && queued.getState() == RequestState.IN_PROGRESS && queued.getRequest() instanceof Delivery delivery
                  && first.getTarget().equals(delivery.getTarget()))
            {
                tasks.add((IRequest<? extends Delivery>) queued);
                if (tasks.size() == carried.size()) break;
            }
        }
        return tasks;
    }

    /**
     * Calculates a score an position for a delivery, the bigger the score the worse the request fits.
     *
     * @param newRequest to check
     * @return tuple of score and index to place at.
     */
    @NotNull
    public Tuple<Double, Integer> getScoreForDelivery(final IRequest<?> newRequest)
    {
        final LinkedList<IToken<?>> queue = getTaskQueueFromDataStore();
        final BlockPos source = getSource(newRequest);
        final BlockPos target = getTarget(newRequest);
        final int priority = ((AbstractDeliverymanRequestable) newRequest.getRequest()).getPriority();
        if (queue.isEmpty())
        {
            return new Tuple<>(getClosenessFactorTo(source, target, getCitizen().getLastPosition(), target) - priority, 0);
        }
        final IRequestManager manager = getColony().getRequestManager();
        double total = Double.POSITIVE_INFINITY;
        int best = queue.size(), index = 0;
        for (final IToken<?> token : queue)
        {
            final IRequest<?> queued = manager.getRequestForToken(token);
            if (queued != null && queued.getState() == RequestState.IN_PROGRESS
                  && queued.getRequest() instanceof AbstractDeliverymanRequestable task)
            {
                final double score = getClosenessFactorTo(source, target, getSource(queued), getTarget(queued))
                    + (task.getPriority() - priority) * 0.5D + getPickUpRequestScore(newRequest, queued) + (queue.size() - index);
                if (score <= total)
                {
                    best = Math.max(1, index + getPickupOrRequestOffset(newRequest, queued));
                    total = score;
                }
            }
            ++index;
        }
        return Double.isFinite(total) ? new Tuple<>(total + best, best)
          : new Tuple<>(getClosenessFactorTo(source, target, getCitizen().getLastPosition(), target) - priority, 0);
    }

    /**
     * Calculates a score between two requesting making them compareable in many aspects.
     *
     * @param source         source request
     * @param comparing      comparing request
     * @param comparingIndex index of the comparing request in our taskque. Use taskque size when comparing a request not on the que.
     * @return compare score of the two requests, lower is better.
     */
    public double getScoreOfRequestComparedTo(final IRequest<?> source, final IRequest<?> comparing, final int comparingIndex)
    {
        if (!(comparing != null && comparing.getRequest() instanceof AbstractDeliverymanRequestable && source != null
                && source.getRequest() instanceof AbstractDeliverymanRequestable))
        {
            return 100;
        }

        // Closeness compared to the existing request
        double score = getClosenessFactorTo(getSource(source), getTarget(source), getSource(comparing), getTarget(comparing));
        // Priority of the existing request in diff to priority of the newly incomming one
        score += (((AbstractDeliverymanRequestable) comparing.getRequest()).getPriority() - ((AbstractDeliverymanRequestable) source.getRequest()).getPriority()) * 0.5;

        // Additional score for alternating between pickup and delivery
        score += getPickUpRequestScore(source, comparing);

        // Worse score the more requests we have to overtake
        score += getTaskQueueFromDataStore().size() - comparingIndex;

        return score;
    }

    /**
     * Gets the right task insertion order for pickups, if a new request fitting an existing request is added and the existing is a pickup and the new is a delivery it should be
     * infront.
     *
     * @param newRequest the new request to add
     * @param existing   the existing request
     * @return 1 for inserting after existing, 0 for infront
     */
    private static int getPickupOrRequestOffset(final IRequest<?> newRequest, final IRequest<?> existing)
    {
        if (newRequest.getRequest() instanceof Delivery && existing.getRequest() instanceof Pickup)
        {
            return 0;
        }

        return 1;
    }

    /**
     * Score for how nicely pickups and deliveries alternate
     *
     * @param newRequest the new request
     * @param existing   existing request
     * @return better score for when alternating deliveries and pickups nicely
     */
    private static int getPickUpRequestScore(final IRequest<?> newRequest, final IRequest<?> existing)
    {
        if (newRequest.getRequest() instanceof Pickup && existing.getRequest() instanceof Delivery
              || newRequest.getRequest() instanceof Delivery && existing.getRequest() instanceof Pickup)
        {
            return 0;
        }

        return 3;
    }

    /**
     * Calculates the closeness factor for two different delivery vectors
     *
     * @param source1 source of first request
     * @param target1 target of first request
     * @param source2 source of second request
     * @param target2 target of second request
     * @return closeness factor, representing how close these positions are to eachother. The lower the closer they are.
     */
    public static double getClosenessFactorTo(final BlockPos source1, final BlockPos target1, final BlockPos source2, final BlockPos target2)
    {
        if (source1 == null || source2 == null || target1 == null || target2 == null) return 10;
        final double newLength = BlockPosUtil.getDistance(target1, source1);
        if (newLength <= 0)
        {
            // Return a relatively high value(bad) when the distance is bad.
            return 10;
        }

        final double targetCloseness = BlockPosUtil.getDistance(target1, target2) / newLength;
        final double sourceCloseness = BlockPosUtil.getDistance(source1, source2) / newLength;

        return (targetCloseness + sourceCloseness) * 5;
    }

    /**
     * Gets the source position of a request, pickups are reversed
     *
     * @param request
     * @return
     */
    private BlockPos getSource(final IRequest<?> request)
    {
        if (request.getRequest() instanceof Delivery)
        {
            return ((Delivery) request.getRequest()).getStart().getInDimensionLocation();
        }

        if (request.getRequest() instanceof Pickup)
        {
            final IWareHouse wareHouse = findWareHouse();
            if (wareHouse != null)
            {
                return wareHouse.getID();
            }
        }

        return null;
    }

    /**
     * Gets the target position of a request, pickups are reversed
     *
     * @param request
     * @return
     */
    private BlockPos getTarget(final IRequest<?> request)
    {
        if (request.getRequest() instanceof Delivery)
        {
            return ((Delivery) request.getRequest()).getTarget().getInDimensionLocation();
        }

        if (request.getRequest() instanceof Pickup)
        {
            return request.getRequester().getLocation().getInDimensionLocation();
        }

        return null;
    }

    /**
     * Finds the warehouse our dman is assigned to
     *
     * @return warehouse building or null
     */
    public IWareHouse findWareHouse()
    {
        for (final IWareHouse building : getColony().getBuildingManager().getWareHouses())
        {
            if (building.getFirstModuleOccurance(CourierAssignmentModule.class).hasAssignedCitizen(getCitizen()))
            {
                return building;
            }
        }

        return null;
    }

    /**
     * Add a concurrent delivery that is going on.
     * @param requestToken the token of the request.
     */
    public void addConcurrentDelivery(final IToken<?> requestToken)
    {
        if (getDataStore().getOngoingDeliveries().add(requestToken)) getColony().getRequestManager().markDirty();
    }

    /**
     * Remove a concurrent delivery that is going on.
     * @param requestToken the token of the request.
     */
    public boolean isCarrying(final IToken<?> token)
    {
        return getDataStore().getOngoingDeliveries().contains(token);
    }

    public void clearCarriedDeliveries()
    {
        final Set<IToken<?>> carried = getDataStore().getOngoingDeliveries();
        if (!carried.isEmpty())
        {
            carried.clear();
            getColony().getRequestManager().markDirty();
        }
    }

    public void removeConcurrentDelivery(final IToken<?> requestToken)
    {
        if (getDataStore().getOngoingDeliveries().remove(requestToken)) getColony().getRequestManager().markDirty();
    }
}
