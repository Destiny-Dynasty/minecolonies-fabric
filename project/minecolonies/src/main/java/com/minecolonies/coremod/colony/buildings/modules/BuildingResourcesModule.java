package com.minecolonies.coremod.colony.buildings.modules;

import com.minecolonies.coremod.colony.buildings.utils.BuilderMaterials;
import com.google.common.collect.ImmutableList;
import com.google.common.reflect.TypeToken;
import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.modules.AbstractBuildingModule;
import com.minecolonies.api.colony.buildings.modules.IPersistentModule;
import com.minecolonies.api.colony.jobs.IJobWithExternalWorkStations;
import com.minecolonies.api.colony.requestsystem.request.IRequest;
import com.minecolonies.api.colony.requestsystem.requestable.Stack;
import com.minecolonies.api.colony.workorders.IWorkOrder;
import com.minecolonies.api.crafting.ItemStorage;
import com.minecolonies.api.inventory.InventoryCitizen;
import com.minecolonies.api.util.InventoryUtils;
import com.minecolonies.api.util.ItemStackUtils;
import com.minecolonies.coremod.colony.buildings.AbstractBuildingStructureBuilder;
import com.minecolonies.coremod.colony.buildings.utils.BuilderBucket;
import com.minecolonies.coremod.colony.buildings.utils.BuildingBuilderResource;
import com.minecolonies.coremod.colony.jobs.AbstractJobStructure;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.*;

import static com.minecolonies.api.util.constant.NbtTagConstants.TAG_CURR_STAGE;
import static com.minecolonies.api.util.constant.NbtTagConstants.TAG_TOTAL_STAGES;
import com.minecolonies.fabric.capability.ForgeCapabilities;

/**
 * The structureBuilder building.
 */
public class BuildingResourcesModule extends AbstractBuildingModule implements IPersistentModule
{
    /**
     * Contains all resources needed for a certain build.
     */
    private final BuilderMaterials materials = new BuilderMaterials();
    private final Map<String, BuildingBuilderResource> neededResources = materials.view();
    private final Map<String, Deque<BuilderBucket>> uses = new HashMap<>();
    private int totalNeeded;

    public int getTotalNeeded()
    {
        return totalNeeded;
    }

    public Collection<BuildingBuilderResource> getResourceView()
    {
        return neededResources.values();
    }

    @Nullable
    public BuildingBuilderResource findResource(final ItemStack stack)
    {
        return materials.find(stack);
    }

    public int getRequiredInBucket(final ItemStack stack)
    {
        final var bucket = getRequiredResources();
        if (bucket == null) return 0;
        final var material = materials.find(stack);
        return material == null ? 0 : bucket.getResourceMap().getOrDefault(material.getIdentifier(), 0);
    }

    /**
     * The different possible buckets.
     */
    private final Deque<BuilderBucket> buckets = new ArrayDeque<>();

    /**
     * Total amount of stages.
     */
    private int totalStages  = 0;
    private int currentStage = 0;

    @Override
    public void deserializeNBT(final CompoundTag compound)
    {
        currentStage = compound.getInt(TAG_CURR_STAGE);
        totalStages = compound.getInt(TAG_TOTAL_STAGES);
    }

    @Override
    public void serializeNBT(final CompoundTag compound)
    {
        compound.putInt(TAG_TOTAL_STAGES, totalStages);
        compound.putInt(TAG_CURR_STAGE, currentStage);
    }

    /**
     * Method to serialize data to send it to the view.
     *
     * @param buf the used ByteBuffer.
     */
    @Override
    public void serializeToView(@NotNull final FriendlyByteBuf buf)
    {
        final Set<ICitizenData> set = building.getAssignedCitizenSnapshot();
        final ICitizenData data = set.isEmpty() ? null : set.iterator().next();
        updateAvailableResources(data);
        buf.writeInt(neededResources.size());
        for (@NotNull final BuildingBuilderResource resource : neededResources.values())
        {
            buf.writeItem(resource.getItemStack());
            buf.writeInt(resource.getAvailable());
            buf.writeInt(resource.getAmount());
        }

        if (data != null && data.getJob() instanceof AbstractJobStructure)
        {
            final AbstractJobStructure<?, ?> structureBuilderJob = (AbstractJobStructure<?, ?>) data.getJob();
            final IWorkOrder workOrder = structureBuilderJob.getWorkOrder();
            if (workOrder != null)
            {
                buf.writeComponent(workOrder.getDisplayName());
                buf.writeDouble(workOrder.getAmountOfResources() == 0 ? 0 : (double) totalNeeded / workOrder.getAmountOfResources());
                buf.writeInt(totalStages);
                buf.writeInt(currentStage);
                return;
            }
        }

        buf.writeComponent(Component.literal(""));
        buf.writeDouble(0.0);
        buf.writeInt(0);
        buf.writeInt(0);
    }

    /**
     * Update the available resources.
     * <p>
     * which are needed for the build and in the structureBuilder's chest or inventory
     */
    private void updateAvailableResources(@Nullable final ICitizenData data)
    {
        if (neededResources.isEmpty()) return;
        for (final var resource : neededResources.values()) resource.setAvailable(0);
        if (data != null) materials.count(data.getInventory(), false);
        materials.count(building.getCapability(ForgeCapabilities.ITEM_HANDLER, null).orElse(null), false);
        if (data != null && data.getJob() instanceof IJobWithExternalWorkStations stations)
        {
            for (final IBuilding station : stations.getWorkStations())
            {
                if (station != null && station != building)
                {
                    materials.count(station.getCapability(ForgeCapabilities.ITEM_HANDLER, null).orElse(null), false);
                }
            }
        }
    }

    /**
     * Get the needed resources for the current build.
     *
     * @return a new Hashmap.
     */
    public Map<String, BuildingBuilderResource> getNeededResources()
    {
        return new HashMap<>(neededResources);
    }

    /**
     * Get the needed resources for the current build.
     *
     * @return the bucket.
     */
    @Nullable
    public BuilderBucket getRequiredResources()
    {
        return !buckets.isEmpty() && ((AbstractBuildingStructureBuilder) building).isCollectingMaterials() ? buckets.getFirst() : null;
    }

    /**
     * Get the resource from the identifier.
     *
     * @param res the resource to get.
     * @return the resource.
     */
    public BuildingBuilderResource getResourceFromIdentifier(final String res)
    {
        return neededResources.get(res);
    }

    /**
     * Add a new resource to the needed list.
     *
     * @param res    the resource.
     * @param amount the amount.
     */
    public void addNeededResource(@Nullable final ItemStack res, final int amount)
    {
        if (ItemStackUtils.isEmpty(res) || amount <= 0) return;

        var resource = materials.find(res);
        if (resource == null)
        {
            resource = materials.add(res.copy(), amount, 0);
            uses.put(resource.getIdentifier(), new ArrayDeque<>(1));
        }
        else
        {
            resource.setAmount(resource.getAmount() + amount);
        }
        totalNeeded += amount;

        final var workers = building.getAssignedCitizenSnapshot();
        final var inventory = workers.isEmpty() ? null : workers.iterator().next().getInventory();
        final int max = Math.max(1, (inventory == null ? InventoryCitizen.DEFAULT_INV_SIZE : inventory.getSlots()) - 9);
        final String key = resource.getIdentifier();
        final int stackSize = Math.max(1, res.getMaxStackSize());
        int remaining = amount;
        while (remaining > 0)
        {
            // An existing partial stack can still be filled when every slot is occupied.
            BuilderBucket bucket = buckets.peekLast();
            int current = bucket == null ? 0 : bucket.getResourceMap().getOrDefault(key, 0);
            int used = stackCount(current, stackSize);
            int capacity = bucket == null ? 0 : (max - bucket.getTotalStacks() + used) * stackSize - current;
            if (capacity <= 0)
            {
                bucket = new BuilderBucket();
                buckets.addLast(bucket);
                current = 0;
                used = 0;
                capacity = max * stackSize;
            }
            final int add = Math.min(remaining, capacity);
            if (current == 0) uses.get(key).addLast(bucket);
            bucket.setTotalStacks(bucket.getTotalStacks() + stackCount(current + add, stackSize) - used);
            bucket.addOrAdjustResource(key, current + add);
            remaining -= add;
        }
        markDirty();
    }

    private static int stackCount(final int count, final int stackSize)
    {
        return count <= 0 ? 0 : 1 + (count - 1) / stackSize;
    }

    /**
     * Reduce a resource of the needed list.
     *
     * @param res    the resource.
     * @param amount the amount.
     */
    public void reduceNeededResource(final ItemStack res, final int amount)
    {
        if (ItemStackUtils.isEmpty(res) || amount <= 0) return;
        final var resource = materials.find(res);
        if (resource == null) return;

        final String key = resource.getIdentifier();
        final var occupied = uses.get(key);
        final int consumed = Math.min(resource.getAmount(), amount);
        final int stackSize = Math.max(1, res.getMaxStackSize());
        // Substitutions and out-of-order placements can consume a later bucket first.
        int remaining = consumed;
        while (remaining > 0 && !occupied.isEmpty())
        {
            final BuilderBucket bucket = occupied.getFirst();
            final int current = bucket.getResourceMap().getOrDefault(key, 0);
            final int next = Math.max(0, current - remaining);
            bucket.setTotalStacks(bucket.getTotalStacks() + stackCount(next, stackSize) - stackCount(current, stackSize));
            if (next > 0) bucket.addOrAdjustResource(key, next);
            else
            {
                bucket.removeResources(key);
                occupied.removeFirst();
                if (bucket.getResourceMap().isEmpty()) buckets.remove(bucket);
            }
            remaining -= current - next;
        }
        totalNeeded -= consumed;
        resource.setAmount(resource.getAmount() - consumed);
        if (resource.getAmount() == 0)
        {
            uses.remove(key);
            materials.remove(resource);
        }
        markDirty();
    }

    /**
     * Resets the needed resources completely.
     */
    public void resetNeededResources()
    {
        totalNeeded = 0;
        materials.clear();
        uses.clear();
        buckets.clear();
        this.markDirty();
    }

    /**
     * Check if the structureBuilder requires a certain ItemStack for the current construction.
     *
     * @param stack the stack to test.
     * @return true if so.
     */
    public boolean requiresResourceForBuilding(final ItemStack stack)
    {
        return materials.find(stack) != null;
    }

    /**
     * Check or request if the contents of a specific batch are in the inventory of the building. This ignores the worker inventory (that is remaining stuff from previous rounds,
     * or already belongs to another bucket)
     *
     * @param requiredResources the bucket to check and request.
     * @param worker            the worker.
     * @param workerInv         if the worker inv should be checked too.
     */
    public void checkOrRequestBucket(@Nullable final BuilderBucket requiredResources, final ICitizenData worker, final boolean workerInv)
    {
        if (requiredResources == null)
        {
            return;
        }

        resourceloop:
        for (final Map.Entry<String, Integer> entry : requiredResources.getResourceMap().entrySet())
        {
            final ItemStorage itemStack = neededResources.get(entry.getKey());
            if (itemStack == null)
            {
                continue;
            }

            int count = InventoryUtils.hasBuildingEnoughElseCount(building,
              stack -> ItemStackUtils.compareItemStacksIgnoreStackSize(stack, itemStack.getItemStack()), entry.getValue());

            if (count >= entry.getValue())
            {
                continue;
            }

            if (workerInv)
            {
                count += InventoryUtils.getItemCountInItemHandler(worker.getInventory(), stack -> ItemStackUtils.compareItemStacksIgnoreStackSize(stack, itemStack.getItemStack()));
                if (count >= entry.getValue())
                {
                    continue;
                }
            }

            int requestCount = entry.getValue() - count;
            final ImmutableList<IRequest<? extends Stack>> list = building.getOpenRequestsOfType(worker.getId(), TypeToken.of(Stack.class));
            for (final IRequest<? extends Stack> request : list)
            {
                if (ItemStackUtils.compareItemStacksIgnoreStackSize(request.getRequest().getStack(), itemStack.getItemStack()))
                {
                    continue resourceloop;
                }
            }

            worker.createRequestAsync(new Stack(itemStack.getItemStack(), requestCount * ((AbstractBuildingStructureBuilder) building).getResourceBatchMultiplier(), 1));
        }
    }

    /**
     * Go to the next stage.
     */
    public void nextStage()
    {
        if (this.currentStage + 1 > totalStages)
        {
            totalStages++;
        }
        this.currentStage++;
    }

    /**
     * Set the total number of stages.
     *
     * @param total the total.
     */
    public void setTotalStages(final int total)
    {
        this.totalStages = total;
        this.currentStage = 0;
    }

    /**
     * Return the next bucket to work on.
     *
     * @return the next bucket or a tuple with null inside if non available.
     */
    @Nullable
    public BuilderBucket getNextBucket()
    {
        final Iterator<BuilderBucket> iterator = buckets.iterator();
        if (iterator.hasNext())
        {
            iterator.next();
        }

        if (iterator.hasNext())
        {
            return iterator.next();
        }
        return null;
    }
}
