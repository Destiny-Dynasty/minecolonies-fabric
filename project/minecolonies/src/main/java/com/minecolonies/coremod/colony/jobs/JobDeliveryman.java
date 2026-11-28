package com.minecolonies.coremod.colony.jobs;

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
            if (request != null && request.getState() != RequestState.COMPLETED)
            {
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
        final IRequestManager requestManager = getColony().getRequestManager();
        IRequest<? extends IDeliverymanRequestable> newRequest = (IRequest<? extends IDeliverymanRequestable>) (requestManager.getRequestForToken(token));

        final IRequestSystemDeliveryManJobDataStore store = getDataStore();
        final LinkedList<IToken<?>> taskQueue = store.getQueue();

        for (final var iterator = taskQueue.listIterator(insertionIndex); iterator.hasNext();)
        {
            final IToken<?> queuedToken = iterator.next();
            final IRequest<? extends IDeliverymanRequestable> request = (IRequest<? extends IDeliverymanRequestable>) requestManager.getRequestForToken(queuedToken);
            if (request == null || request.getState() == RequestState.COMPLETED)
            {
                iterator.remove();
                store.getOngoingDeliveries().remove(queuedToken);
            }
            else
            {
                request.getRequest().incrementPriorityDueToAging();
            }
        }

        taskQueue.add(insertionIndex, token);

        if (newRequest instanceof StandardRequests.PickupRequest && newRequest.getRequest().getPriority() == getPlayerActionPriority(true))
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
        if (getTaskQueueFromDataStore().isEmpty())
        {
            return;
        }

        final IToken<?> current = getTaskQueueFromDataStore().getFirst();

        final IRequest<?> request = getColony().getRequestManager().getRequestForToken(current);

        if (request == null)
        {
            if (!getTaskQueueFromDataStore().isEmpty() && current == getTaskQueueFromDataStore().getFirst())
            {
                getTaskQueueFromDataStore().removeFirst();
            }
            prioritizeNextTask();
            return;
        }
        else if (request.getRequest() instanceof Delivery)
        {
            final List<IRequest<? extends Delivery>> taskList = getTaskListWithSameDestination((IRequest<? extends Delivery>) request);
            if (ongoingDeliveries != 0)
            {
                for (int i = 0; i < Math.max(1, Math.min(ongoingDeliveries, taskList.size())); i++)
                {
                    final IRequest<? extends Delivery> req = taskList.get(i);
                    if (req.getState() == RequestState.IN_PROGRESS)
                    {
                        getColony().getRequestManager().updateRequestState(req.getId(), successful ? RequestState.RESOLVED : RequestState.FAILED);
                    }
                    getTaskQueueFromDataStore().remove(req.getId());
                }
            }
            else
            {
                for (final IToken<?> token : new ArrayList<>(getDataStore().getOngoingDeliveries()))
                {
                    final IRequest<?> req = getColony().getRequestManager().getRequestForToken(token);
                    if (req != null && req.getState() == RequestState.IN_PROGRESS)
                    {
                        getColony().getRequestManager().updateRequestState(req.getId(), successful ? RequestState.RESOLVED : RequestState.FAILED);
                    }
                    getTaskQueueFromDataStore().remove(token);
                    getDataStore().getOngoingDeliveries().remove(token);
                }
            }
        }
        else if (request.getRequest() instanceof Pickup)
        {
            getTaskQueueFromDataStore().remove(request.getId());
            getColony().getRequestManager().updateRequestState(current, successful ? RequestState.RESOLVED : RequestState.FAILED);
        }
        else
        {
            getColony().getRequestManager().updateRequestState(current, successful ? RequestState.RESOLVED : RequestState.FAILED);

            //Just to be sure lets delete them!
            if (!getTaskQueueFromDataStore().isEmpty() && current == getTaskQueueFromDataStore().getFirst())
            {
                getTaskQueueFromDataStore().removeFirst();
            }
        }

        prioritizeNextTask();
        getCitizen().getWorkBuilding().markDirty();
    }

    /**
     * Reorders only the unstarted queue after a request finishes. The active request is never changed while its AI state is running.
     */
    private void prioritizeNextTask()
    {
        final LinkedList<IToken<?>> taskQueue = getTaskQueueFromDataStore();
        if (taskQueue.size() < 2)
        {
            return;
        }

        final AbstractEntityCitizen worker = getCitizen().getEntity().orElse(null);
        final BlockPos currentPosition = worker == null ? getCitizen().getLastPosition() : worker.blockPosition();
        if (currentPosition == null)
        {
            return;
        }

        final boolean carryingItems = worker != null && !worker.getInventoryCitizen().isEmpty();
        final IWareHouse warehouse = findWareHouse();
        final int maxDeliveryBatch = getMaxDeliveryBatchSize();
        final IRequestManager requestManager = getColony().getRequestManager();

        int bestIndex = 0;
        double bestScore = Double.POSITIVE_INFINITY;
        for (int i = 0; i < taskQueue.size(); i++)
        {
            final IRequest<?> request = requestManager.getRequestForToken(taskQueue.get(i));
            if (request == null || request.getState() != RequestState.IN_PROGRESS
                  || !(request.getRequest() instanceof AbstractDeliverymanRequestable))
            {
                continue;
            }

            final AbstractDeliverymanRequestable deliveryRequest = (AbstractDeliverymanRequestable) request.getRequest();
            int batchCount = 1;
            int batchPriority = deliveryRequest.getPriority();
            if (request.getRequest() instanceof Delivery)
            {
                final List<IRequest<? extends Delivery>> sameRoute = getTaskListWithSameDestination(
                  (IRequest<? extends Delivery>) request);
                int availableBatchCount = 0;
                for (final IRequest<? extends Delivery> groupedRequest : sameRoute)
                {
                    if (groupedRequest.getState() == RequestState.IN_PROGRESS)
                    {
                        availableBatchCount++;
                        batchPriority = Math.max(batchPriority, groupedRequest.getRequest().getPriority());
                    }
                }
                batchCount = Math.max(1, Math.min(maxDeliveryBatch, availableBatchCount));
            }

            final double routeDistance = getRouteDistance(request, currentPosition, carryingItems, warehouse);
            final double score = getPriorityWeightedRouteScore(routeDistance, batchPriority, batchCount);
            if (score < bestScore)
            {
                bestScore = score;
                bestIndex = i;
            }
        }

        if (bestIndex == 0)
        {
            return;
        }

        for (int i = 0; i < bestIndex; i++)
        {
            final IRequest<?> delayedRequest = requestManager.getRequestForToken(taskQueue.get(i));
            if (delayedRequest != null && delayedRequest.getRequest() instanceof IDeliverymanRequestable)
            {
                ((IDeliverymanRequestable) delayedRequest.getRequest()).incrementPriorityDueToAging();
            }
        }

        taskQueue.addFirst(taskQueue.remove(bestIndex));
        MinecoloniesAIMetrics.recordDeliveryRouteReorder();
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
        for (final IToken<?> t : getTaskQueue())
        {
            final IRequest<?> r = getColony().getRequestManager().getRequestForToken(t);
            if (r != null)
            {
                getColony().getRequestManager().updateRequestState(t, RequestState.FAILED);
            }
            else
            {
                Log.getLogger().warn("Oops, the request with ID: " + t.toString() + " couldn't be cancelled by the deliveryman because it doesn't exist");
            }
            getTaskQueueFromDataStore().remove(t);
        }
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
        for (final IToken<?> requestToken : getTaskQueue())
        {
            final IRequest<?> compareRequest = getColony().getRequestManager().getRequestForToken(requestToken);
            if (compareRequest != null && compareRequest.getRequest() instanceof Delivery)
            {
                final Delivery current = (Delivery) compareRequest.getRequest();
                final Delivery newDev = request.getRequest();
                if (haveTasksSameSourceAndDest(current, newDev))
                {
                    return 0;
                }
            }
        }

        return 1;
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
        if (requestA.getTarget().equals(requestB.getTarget()))
        {
            if (requestA.getStart().equals(requestB.getStart()))
            {
                return true;
            }
            for (final IWareHouse wareHouse : getColony().getBuildingManager().getWareHouses())
            {
                if (wareHouse.hasContainerPosition(requestA.getStart().getInDimensionLocation()) && wareHouse.hasContainerPosition(requestB.getStart().getInDimensionLocation()))
                {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Build a list of all requests that have the same source/dest pair.
     *
     * @param request the first request.
     * @return a list.
     */
    public List<IRequest<? extends Delivery>> getTaskListWithSameDestination(final IRequest<? extends Delivery> request)
    {
        final List<IRequest<? extends Delivery>> deliveryList = new ArrayList<>();
        deliveryList.add(request);
        for (final IToken<?> requestToken : getTaskQueue())
        {
            if (!requestToken.equals(request.getId()))
            {
                final IRequest<?> compareRequest = getColony().getRequestManager().getRequestForToken(requestToken);
                if (compareRequest != null && compareRequest.getRequest() instanceof Delivery)
                {
                    final Delivery current = (Delivery) compareRequest.getRequest();
                    final Delivery newDev = request.getRequest();
                    if (haveTasksSameSourceAndDest(current, newDev))
                    {
                        deliveryList.add((IRequest<? extends Delivery>) compareRequest);
                    }
                }
            }
        }
        return deliveryList;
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
        final List<IToken<?>> requestTokens = getTaskQueueFromDataStore();

        double totalScore = 10000;
        int bestRequestIndex = Math.max(0, requestTokens.size());

        if (requestTokens.isEmpty())
        {
            // No task, compare with dman pos
            totalScore = getClosenessFactorTo(getSource(newRequest),
              getTarget(newRequest),
              getCitizen().getLastPosition(),
              getTarget(newRequest));

            totalScore -= ((AbstractDeliverymanRequestable) newRequest.getRequest()).getPriority();
        }

        for (int i = 0; i < requestTokens.size(); i++)
        {
            final IRequest<?> compareRequest = getColony().getRequestManager().getRequestForToken(requestTokens.get(i));
            if (compareRequest == null)
            {
                continue;
            }

            if (compareRequest.getRequest() instanceof AbstractDeliverymanRequestable)
            {
                double score = getScoreOfRequestComparedTo(newRequest, compareRequest, i);

                if (score <= totalScore)
                {
                    bestRequestIndex = i + getPickupOrRequestOffset(newRequest, compareRequest);
                    totalScore = score;
                }
            }
        }

        totalScore += bestRequestIndex;

        return new Tuple<>(totalScore, bestRequestIndex);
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
        score += getTaskQueue().size() - comparingIndex;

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
        getDataStore().getOngoingDeliveries().add(requestToken);
    }

    /**
     * Remove a concurrent delivery that is going on.
     * @param requestToken the token of the request.
     */
    public void removeConcurrentDelivery(final IToken<?> requestToken)
    {
        getDataStore().getOngoingDeliveries().remove(requestToken);
    }
}
