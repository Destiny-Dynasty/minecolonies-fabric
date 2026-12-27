package com.minecolonies.coremod.colony.requestsystem.resolvers;

import com.minecolonies.api.colony.requestsystem.request.RequestState;
import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.buildings.workerbuildings.IWareHouse;
import com.minecolonies.api.colony.requestsystem.location.ILocation;
import com.minecolonies.api.colony.requestsystem.manager.IRequestManager;
import com.minecolonies.api.colony.requestsystem.request.IRequest;
import com.minecolonies.api.colony.requestsystem.requestable.IRequestable;
import com.minecolonies.api.colony.requestsystem.token.IToken;
import com.minecolonies.api.util.BlockPosUtil;
import com.minecolonies.api.util.Tuple;
import com.minecolonies.api.util.constant.TranslationConstants;
import com.minecolonies.coremod.colony.Colony;
import com.minecolonies.coremod.colony.buildings.modules.CourierAssignmentModule;
import com.minecolonies.coremod.colony.jobs.JobDeliveryman;
import com.minecolonies.coremod.colony.requestsystem.resolvers.core.AbstractRequestResolver;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Resolver which resolves requests to it given deliverymen. Resolving is based on how well a request fits a dman, evaluated through request scores.
 */
public abstract class DeliverymenRequestResolver<R extends IRequestable> extends AbstractRequestResolver<R>
{
    public DeliverymenRequestResolver(
      @NotNull final ILocation location,
      @NotNull final IToken<?> token)
    {
        super(location, token);
    }

    @Override
    public boolean canResolveRequest(@NotNull final IRequestManager manager, final IRequest<? extends R> requestToCheck)
    {
        if (manager.getColony().getWorld().isClientSide)
        {
            return false;
        }

        return !getResolveAbleDeliverymen(manager).isEmpty();
    }

    /**
     * Get the deliverymen we can resolve requests for
     *
     * @param manager request manager
     * @return list of citizens
     */
    public List<ICitizenData> getResolveAbleDeliverymen(@NotNull final IRequestManager manager)
    {
        final List<ICitizenData> citizenList = new ArrayList<>();
        final Colony colony = (Colony) manager.getColony();
        final IWareHouse wareHouse = colony.getBuildingManager().getBuilding(getLocation().getInDimensionLocation(), IWareHouse.class);
        if (wareHouse == null)
        {
            return citizenList;
        }

        final CourierAssignmentModule assignment = wareHouse.getFirstModuleOccurance(CourierAssignmentModule.class);
        if (assignment == null) return citizenList;
        for (final ICitizenData data : assignment.getAssignedCitizen())
        {
            if (data.isWorking() && data.getJob() instanceof JobDeliveryman)
            {
                citizenList.add(data);
            }
        }

        return citizenList;
    }

    @Override
    public int getSuitabilityMetric(@NotNull final IRequest<? extends R> request)
    {
        return (int) BlockPosUtil.getDistance(request.getRequester().getLocation().getInDimensionLocation(), getLocation().getInDimensionLocation());
    }

    @Nullable
    @Override
    public List<IToken<?>> attemptResolveRequest(@NotNull final IRequestManager manager, @NotNull final IRequest<? extends R> request)
    {
        // No child requests are required. Score the queues only in resolveRequest, when we can assign work.
        return canResolveRequest(manager, request) ? List.of() : null;
    }

    @Override
    public void resolveRequest(@NotNull final IRequestManager manager, @NotNull final IRequest<? extends R> request) throws RuntimeException
    {
        JobDeliveryman chosen = null;
        Tuple<Double, Integer> best = null;
        for (final ICitizenData citizen : getResolveAbleDeliverymen(manager))
        {
            final JobDeliveryman job = (JobDeliveryman) citizen.getJob();
            if (job.hasTask(request.getId())) return;
            final Tuple<Double, Integer> score = job.getScoreForDelivery(request);
            if (best == null || score.getA() < best.getA())
            {
                best = score;
                chosen = job;
            }
        }
        if (chosen != null)
        {
            chosen.addRequest(request.getId(), best.getB());
        }
        else if (request.getState() == RequestState.IN_PROGRESS)
        {
            manager.updateRequestState(request.getId(), RequestState.FAILED);
        }
    }

    @Nullable
    @Override
    public List<IRequest<?>> getFollowupRequestForCompletion(@NotNull final IRequestManager manager, @NotNull final IRequest<? extends R> completedRequest)
    {
        return null;
    }

    @Override
    public void onAssignedRequestBeingCancelled(@NotNull final IRequestManager manager, @NotNull final IRequest<? extends R> request)
    {

    }

    @Override
    public void onAssignedRequestCancelled(
      @NotNull final IRequestManager manager, @NotNull final IRequest<? extends R> request)
    {
        if (manager.getColony().getWorld().isClientSide) return;
        // Cancellation is also possible before assignment, or during removal of the courier.
        for (final ICitizenData citizen : manager.getColony().getCitizenManager().getCitizenSnapshot())
        {
            if (citizen.getJob() instanceof JobDeliveryman job && job.hasTask(request.getId()))
            {
                job.onTaskDeletion(request.getId());
            }
        }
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
    public MutableComponent getRequesterDisplayName(
      @NotNull final IRequestManager manager, @NotNull final IRequest<?> request)
    {
        return Component.translatable(TranslationConstants.COM_MINECOLONIES_COREMOD_JOB_DELIVERYMAN);
    }
}
