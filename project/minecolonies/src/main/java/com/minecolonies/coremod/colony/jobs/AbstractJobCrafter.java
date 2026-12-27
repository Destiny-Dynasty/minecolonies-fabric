package com.minecolonies.coremod.colony.jobs;

import org.jetbrains.annotations.Nullable;
import com.google.common.collect.ImmutableList;
import com.minecolonies.coremod.entity.citizen.EntityCitizen;
import net.minecraft.core.BlockPos;
import com.minecolonies.api.client.render.modeltype.ModModelTypes;
import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.requestsystem.StandardFactoryController;
import com.minecolonies.api.colony.requestsystem.data.IRequestSystemCrafterJobDataStore;
import com.minecolonies.api.colony.requestsystem.request.IRequest;
import com.minecolonies.api.colony.requestsystem.request.RequestState;
import com.minecolonies.api.colony.requestsystem.requestable.crafting.PublicCrafting;
import com.minecolonies.api.colony.requestsystem.token.IToken;
import com.minecolonies.api.util.constant.NbtTagConstants;
import com.minecolonies.api.util.constant.TypeConstants;
import com.minecolonies.coremod.colony.buildings.AbstractBuilding;
import com.minecolonies.coremod.entity.ai.basic.AbstractEntityAIBasic;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;

import java.util.LinkedList;
import java.util.List;

import static com.minecolonies.api.util.constant.Suppression.UNCHECKED;

/**
 * Class of the crafter job.
 */
public abstract class AbstractJobCrafter<AI extends AbstractEntityAIBasic<J, ? extends AbstractBuilding>, J extends AbstractJobCrafter<AI, J>>
  extends AbstractJob<AI, J>
{
    /**
     * The Token of the data store which belongs to this job.
     */
    private IToken<?> rsDataStoreToken;

    /**
     * Max crafting count for current recipe.
     */
    private int maxCraftingCount = 0;

    /**
     * Count of already executed recipes.
     */
    private int craftCounter = 0;

    /**
     * Progress of hitting the block.
     */
    private int progress = 0;

    /**
     * Instantiates the job for the crafter.
     *
     * @param entity the citizen who becomes a Sawmill
     */
    public AbstractJobCrafter(final ICitizenData entity)
    {
        super(entity);
        if (entity != null)
        {
            setupRsDataStore();
        }
    }

    /**
     * Data store setup.
     */
    private void setupRsDataStore()
    {
        // Only the identity is needed before deserialization. The request manager creates the store on first access.
        rsDataStoreToken = StandardFactoryController.getInstance().getNewInstance(TypeConstants.ITOKEN);
    }

    @NotNull
    @Override
    public ResourceLocation getModel()
    {
        return ModModelTypes.CRAFTER_ID;
    }

    @Override
    public void serializeToView(final FriendlyByteBuf buffer)
    {
        super.serializeToView(buffer);
        StandardFactoryController.getInstance().serialize(buffer, rsDataStoreToken);
    }

    @Override
    public CompoundTag serializeNBT()
    {
        final CompoundTag compound = super.serializeNBT();
        compound.put(NbtTagConstants.TAG_RS_DMANJOB_DATASTORE, StandardFactoryController.getInstance().serialize(rsDataStoreToken));
        compound.putInt(NbtTagConstants.TAG_PROGRESS, progress);
        compound.putInt(NbtTagConstants.TAG_MAX_COUNTER, maxCraftingCount);
        compound.putInt(NbtTagConstants.TAG_CRAFT_COUNTER, craftCounter);
        return compound;
    }

    @Override
    public void deserializeNBT(final CompoundTag compound)
    {
        super.deserializeNBT(compound);

        if (compound.contains(NbtTagConstants.TAG_RS_DMANJOB_DATASTORE))
        {
            rsDataStoreToken = StandardFactoryController.getInstance()
                                 .deserialize(compound.getCompound(NbtTagConstants.TAG_RS_DMANJOB_DATASTORE));
        }
        else
        {
            setupRsDataStore();
        }

        progress = compound.getInt(NbtTagConstants.TAG_PROGRESS);
        maxCraftingCount = compound.getInt(NbtTagConstants.TAG_MAX_COUNTER);
        craftCounter = compound.getInt(NbtTagConstants.TAG_CRAFT_COUNTER);
    }

    /**
     * Getter for the data store which belongs to this job.
     *
     * @return the crafter data store.
     */
    private IRequestSystemCrafterJobDataStore getDataStore()
    {
        return getCitizen().getColony()
                 .getRequestManager()
                 .getDataStoreManager()
                 .get(rsDataStoreToken, TypeConstants.REQUEST_SYSTEM_CRAFTER_JOB_DATA_STORE);
    }

    /**
     * Retrieve the task queue from the data store.
     *
     * @return the linked queue.
     */
    private LinkedList<IToken<?>> getTaskQueueFromDataStore()
    {
        return getDataStore().getQueue();
    }

    public List<IToken<?>> getAssignedTasksFromDataStore()
    {
        return getDataStore().getAssignedTasks();
    }

    /**
     * Returns whether or not the job has a currentTask.
     *
     * @return true if has currentTask, otherwise false.
     */
    public boolean isCurrentTask(final IRequest<?> request)
    {
        return isPendingCraft(request) && request.getId().equals(getTaskQueueFromDataStore().peekFirst())
          && getColony().getRequestManager().getRequestForToken(request.getId()) == request;
    }

    public boolean hasTask()
    {
        return !getTaskQueueFromDataStore().isEmpty();
    }

    /**
     * Returns the {@link IRequest} of the current Task.
     *
     * @param <R> the request type.
     * @return {@link IRequest} of the current Task.
     */
    @SuppressWarnings(UNCHECKED)
    @Nullable
    public <R extends PublicCrafting> IRequest<R> getCurrentTask()
    {
        final LinkedList<IToken<?>> queue = getTaskQueueFromDataStore();
        while (!queue.isEmpty())
        {
            final IToken<?> token = queue.getFirst();
            final IRequest<?> request = token == null ? null : getColony().getRequestManager().getRequestForToken(token);
            if (isPendingCraft(request))
            {
                return (IRequest<R>) request;
            }
            queue.removeFirst();
            resetCraftingProgress();
        }
        return null;
    }

    /**
     * Method used to add a request to the queue
     *
     * @param token The token of the requests to add.
     */
    public void addRequest(@NotNull final IToken<?> token)
    {
        onTaskBeingResolved(token);
    }

    /**
     * Method called to mark the current request as finished.
     *
     * @param successful True when the processing was successful, false when not.
     */
    public void finishRequest(final boolean successful)
    {
        final IToken<?> token = getTaskQueueFromDataStore().peekFirst();
        if (token == null)
        {
            return;
        }
        final var manager = getColony().getRequestManager();
        if (isPendingCraft(manager.getRequestForToken(token)))
        {
            manager.updateRequestState(token, successful ? RequestState.RESOLVED : RequestState.FAILED);
        }
        else
        {
            onTaskDeletion(token);
        }
    }

    /**
     * Called when a task that is being scheduled is being canceled.
     *
     * @param token token of the task to be deleted.
     */
    public void onTaskDeletion(@NotNull final IToken<?> token)
    {
        final var data = getDataStore();
        if (token.equals(data.getQueue().peekFirst())) resetCraftingProgress();
        // Older saves can contain the same token more than once or in both lists.
        data.getQueue().removeIf(token::equals);
        data.getAssignedTasks().removeIf(token::equals);
    }

    public void onTaskBeingScheduled(@NotNull final IToken<?> token)
    {
        final var data = getDataStore();
        if (!data.getQueue().contains(token) && !data.getAssignedTasks().contains(token))
        {
            data.getAssignedTasks().add(token);
        }
    }

    public void onTaskBeingResolved(@NotNull final IToken<?> token)
    {
        final var data = getDataStore();
        data.getAssignedTasks().removeIf(token::equals);
        if (!data.getQueue().contains(token)) data.getQueue().addLast(token);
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

    public List<IToken<?>> getAssignedTasks()
    {
        return ImmutableList.copyOf(getAssignedTasksFromDataStore());
    }

    /**
     * Get the max crafting count for the current recipe.
     *
     * @return the count.
     */
    public int getMaxCraftingCount()
    {
        return maxCraftingCount;
    }

    /**
     * Set the max crafting count for the current recipe.
     *
     * @param maxCraftingCount the count to set.
     */
    public void setMaxCraftingCount(final int maxCraftingCount)
    {
        this.maxCraftingCount = maxCraftingCount;
    }

    /**
     * Get the current craft counter.
     *
     * @return the counter.
     */
    public int getCraftCounter()
    {
        return craftCounter;
    }

    /**
     * Set the current craft counter.
     *
     * @param craftCounter the counter to set.
     */
    public void setCraftCounter(final int craftCounter)
    {
        this.craftCounter = craftCounter;
    }

    /**
     * Get the crafting progress.
     *
     * @return the current progress.
     */
    public int getProgress()
    {
        return progress;
    }

    /**
     * Set the crafting progress.
     *
     * @param progress the current progress.
     */
    public void setProgress(final int progress)
    {
        this.progress = progress;
    }

    @Override
    protected void releaseJobData()
    {
        cancelAssignedRequests();
        getColony().getRequestManager().getDataStoreManager().remove(this.rsDataStoreToken);
    }

    private static boolean isPendingCraft(@Nullable final IRequest<?> request)
    {
        return request != null && request.getRequest() instanceof PublicCrafting && switch (request.getState())
        {
            case CREATED, REPORTED, ASSIGNING, ASSIGNED, IN_PROGRESS -> true;
            default -> false;
        };
    }

    private void resetCraftingProgress()
    {
        maxCraftingCount = 0;
        craftCounter = 0;
        progress = 0;
    }

    public int getPendingTaskCount()
    {
        final var data = getDataStore();
        return data.getAssignedTasks().size() + data.getQueue().size();
    }

    public boolean ownsTask(final IToken<?> token)
    {
        final var data = getDataStore();
        return data.getAssignedTasks().contains(token) || data.getQueue().contains(token);
    }

    public List<IToken<?>> getPendingTasks()
    {
        final var data = getDataStore();
        if (data.getAssignedTasks().isEmpty()) return ImmutableList.copyOf(data.getQueue());
        if (data.getQueue().isEmpty()) return ImmutableList.copyOf(data.getAssignedTasks());
        return ImmutableList.<IToken<?>>builderWithExpectedSize(data.getAssignedTasks().size() + data.getQueue().size())
          .addAll(data.getAssignedTasks()).addAll(data.getQueue()).build();
    }

    private void cancelAssignedRequests()
    {
        final var manager = getColony().getRequestManager();
        for (final IToken<?> token : getPendingTasks())
        {
            if (isPendingCraft(manager.getRequestForToken(token))) manager.updateRequestState(token, RequestState.FAILED);
        }
    }

    /**
     * Play a job specific work sound at a pos.
     * @param blockPos the pos to play it at.
     * @param worker the worker to play it for.
     */
    public void playSound(final BlockPos blockPos, final EntityCitizen worker)
    {
        // Child override if necessary
    }
}
