package com.minecolonies.coremod.colony.requestsystem.resolvers;

import com.minecolonies.api.colony.requestsystem.request.RequestState;
import com.google.common.collect.Lists;
import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.views.IBuildingView;
import com.minecolonies.api.colony.jobs.registry.JobEntry;
import com.minecolonies.api.colony.requestsystem.location.ILocation;
import com.minecolonies.api.colony.requestsystem.manager.IRequestManager;
import com.minecolonies.api.colony.requestsystem.request.IRequest;
import com.minecolonies.api.colony.requestsystem.requestable.crafting.PublicCrafting;
import com.minecolonies.api.colony.requestsystem.requestable.deliveryman.Delivery;
import com.minecolonies.api.colony.requestsystem.requester.IRequester;
import com.minecolonies.api.colony.requestsystem.token.IToken;
import com.minecolonies.coremod.colony.buildings.AbstractBuilding;
import com.minecolonies.coremod.colony.buildings.modules.CraftingWorkerBuildingModule;
import com.minecolonies.coremod.colony.buildings.modules.WorkerBuildingModule;
import com.minecolonies.coremod.colony.buildings.moduleviews.WorkerBuildingModuleView;
import com.minecolonies.coremod.colony.jobs.AbstractJobCrafter;
import com.minecolonies.coremod.colony.requestsystem.resolvers.core.AbstractCraftingProductionResolver;
import net.minecraft.world.item.ItemStack;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

import static com.minecolonies.api.colony.requestsystem.requestable.deliveryman.AbstractDeliverymanRequestable.getDefaultDeliveryPriority;

public class PublicWorkerCraftingProductionResolver extends AbstractCraftingProductionResolver<PublicCrafting>
{
    /**
     * Constructor to initialize.
     *
     * @param location the location.
     * @param token    the id.
     */
    public PublicWorkerCraftingProductionResolver(
      @NotNull final ILocation location,
      @NotNull final IToken<?> token,
      @NotNull final JobEntry jobEntry)
    {
        super(location, token, jobEntry, PublicCrafting.class);
    }

    @Override
    public void onAssignedRequestBeingCancelled(@NotNull final IRequestManager manager, @NotNull final IRequest<? extends PublicCrafting> request)
    {

    }

    @Override
    public void onAssignedRequestCancelled(@NotNull final IRequestManager manager, @NotNull final IRequest<? extends PublicCrafting> request)
    {
        if (!manager.getColony().getWorld().isClientSide)
        {
            removeRequestFromTaskList(request, manager.getColony());
        }
    }

    @Nullable
    @Override
    public List<IRequest<?>> getFollowupRequestForCompletion(@NotNull final IRequestManager manager, @NotNull final IRequest<? extends PublicCrafting> completedRequest)
    {
        final IColony colony = manager.getColony();
        if (colony.getWorld().isClientSide) return null;
        removeRequestFromTaskList(completedRequest, colony);
        if (!completedRequest.hasParent()) return null;
        final IRequest<?> parentRequest = manager.getRequestForToken(completedRequest.getParent());
        if (parentRequest == null) return null;

        final IRequester requester = parentRequest.getRequester();
        if (requester.getLocation().equals(getLocation())) return null;
        final List<IRequest<?>> deliveries = Lists.newArrayList();
        parentRequest.addDelivery(completedRequest.getDeliveries());
        for (final ItemStack stack : completedRequest.getDeliveries())
        {
            final Delivery delivery = new Delivery(getLocation(), requester.getLocation(), stack, getDefaultDeliveryPriority(true));
            deliveries.add(manager.getRequestForToken(manager.createRequest(this, delivery)));
        }
        return deliveries;
    }

    private void removeRequestFromTaskList(@NotNull final IRequest<? extends PublicCrafting> completedRequest, final IColony colony)
    {
        final var building = colony.getRequesterBuildingForPosition(getLocation().getInDimensionLocation());
        if (building instanceof AbstractBuilding workshop && release(workshop.getAssignedCitizenSnapshot(), completedRequest.getId())) return;
        // The workplace may already have been removed during cancellation.
        release(colony.getCitizenManager().getCitizenSnapshot(), completedRequest.getId());
    }

    private static boolean release(final Iterable<ICitizenData> workers, final IToken<?> id)
    {
        for (final ICitizenData citizen : workers)
        {
            if (citizen.getJob() instanceof AbstractJobCrafter<?, ?> job && job.ownsTask(id))
            {
                job.onTaskDeletion(id);
                return true;
            }
        }
        return false;
    }

    private List<ICitizenData> workers(final AbstractBuilding building)
    {
        final var module = building.getModuleMatching(CraftingWorkerBuildingModule.class, m -> m.getJobEntry() == getJobEntry());
        return module == null ? List.of() : module.getAssignmentSnapshot();
    }

    @Override
    public void onRequestedRequestComplete(@NotNull final IRequestManager manager, @NotNull final IRequest<?> request)
    {
        //Nice!
    }

    @Override
    public void onRequestedRequestCancelled(@NotNull final IRequestManager manager, @NotNull final IRequest<?> request)
    {

    }

    @NotNull
    @Override
    public MutableComponent getRequesterDisplayName(@NotNull final IRequestManager manager, @NotNull final IRequest<?> request)
    {
        final IRequester requester = manager.getColony().getRequesterBuildingForPosition(getLocation().getInDimensionLocation());
        if (requester instanceof IBuildingView)
        {
            final IBuildingView bwv = (IBuildingView) requester;
            return Component.translatable(bwv.getModuleViewMatching(WorkerBuildingModuleView.class, m -> m.getJobEntry() == getJobEntry()).getJobDisplayName());
        }
        if (requester instanceof IBuilding)
        {
            final IBuilding building = (IBuilding) requester;
            return Component.translatable(building.getModuleMatching(WorkerBuildingModule.class, m -> m.getJobEntry() == getJobEntry()).getJobDisplayName());
        }
        return super.getRequesterDisplayName(manager, request);
    }

    @Override
    protected boolean canBuildingCraftStack(@NotNull final IRequestManager manager, @NotNull final AbstractBuilding building, @NotNull final ItemStack stack)
    {
        if (manager.getColony().getWorld().isClientSide) return false;
        for (final var citizen : workers(building))
        {
            if (citizen.getJob() instanceof AbstractJobCrafter<?, ?>) return true;
        }
        return false;
    }

    @Override
    protected void onAssignedToThisResolverForBuilding(
      @NotNull final IRequestManager manager,
      @NotNull final IRequest<? extends PublicCrafting> request,
      final boolean simulation,
      @NotNull final AbstractBuilding building)
    {
        if (simulation || manager.getColony().getWorld().isClientSide) return;
        AbstractJobCrafter<?, ?> best = null;
        int fewest = Integer.MAX_VALUE;
        for (final var citizen : workers(building))
        {
            if (citizen.getJob() instanceof AbstractJobCrafter<?, ?> job)
            {
                if (job.ownsTask(request.getId())) return;
                final int pending = job.getPendingTaskCount();
                if (pending < fewest)
                {
                    fewest = pending;
                    best = job;
                }
            }
        }
        if (best != null) best.onTaskBeingScheduled(request.getId());
    }

    @Override
    public void resolveForBuilding(@NotNull final IRequestManager manager, @NotNull final IRequest<? extends PublicCrafting> request, @NotNull final AbstractBuilding building)
    {
        if (manager.getColony().getWorld().isClientSide) return;
        for (final var citizen : workers(building))
        {
            if (citizen.getJob() instanceof AbstractJobCrafter<?, ?> job && job.ownsTask(request.getId()))
            {
                job.onTaskBeingResolved(request.getId());
                return;
            }
        }
        // Losing the last worker while waiting for ingredients used to leave the parent in progress forever.
        manager.updateRequestState(request.getId(), RequestState.FAILED);
    }
}
