package com.minecolonies.coremod.entity.ai.citizen.deliveryman;

import com.minecolonies.coremod.tileentities.TileEntityWareHouse;
import java.util.LinkedHashSet;
import java.util.function.Predicate;
import java.util.Set;
import java.util.HashSet;
import com.minecolonies.api.colony.requestsystem.token.IToken;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.workerbuildings.IWareHouse;
import com.minecolonies.api.colony.interactionhandling.ChatPriority;
import com.minecolonies.api.colony.requestsystem.location.ILocation;
import com.minecolonies.api.colony.requestsystem.request.IRequest;
import com.minecolonies.api.colony.requestsystem.requestable.deliveryman.Delivery;
import com.minecolonies.api.colony.requestsystem.requestable.deliveryman.IDeliverymanRequestable;
import com.minecolonies.api.crafting.ItemStorage;
import com.minecolonies.api.entity.ai.statemachine.AITarget;
import com.minecolonies.api.entity.ai.statemachine.states.IAIState;
import com.minecolonies.api.entity.citizen.VisibleCitizenStatus;
import com.minecolonies.api.tileentities.TileEntityColonyBuilding;
import com.minecolonies.api.tileentities.TileEntityRack;
import com.minecolonies.api.util.InventoryUtils;
import com.minecolonies.api.util.MinecoloniesAIMetrics;
import com.minecolonies.api.util.constant.Constants;
import com.minecolonies.coremod.colony.buildings.AbstractBuilding;
import com.minecolonies.coremod.colony.buildings.modules.WorkerBuildingModule;
import com.minecolonies.coremod.colony.buildings.workerbuildings.BuildingDeliveryman;
import com.minecolonies.coremod.colony.interactionhandling.PosBasedInteraction;
import com.minecolonies.coremod.colony.interactionhandling.StandardInteraction;
import com.minecolonies.coremod.colony.jobs.JobDeliveryman;
import com.minecolonies.coremod.colony.requestsystem.requests.StandardRequests.DeliveryRequest;
import com.minecolonies.coremod.colony.requestsystem.requests.StandardRequests.PickupRequest;
import com.minecolonies.coremod.entity.ai.basic.AbstractEntityAIInteract;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import com.minecolonies.fabric.capability.ForgeCapabilities;
import com.minecolonies.fabric.inventory.IItemHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

import static com.minecolonies.api.entity.ai.statemachine.states.AIWorkerState.*;
import static com.minecolonies.api.util.constant.Constants.TICKS_SECOND;
import static com.minecolonies.api.util.constant.StatisticsConstants.ITEMS_DELIVERED;
import static com.minecolonies.api.util.constant.TranslationConstants.*;

/**
 * Delivers item at needs.
 */
public class EntityAIWorkDeliveryman extends AbstractEntityAIInteract<JobDeliveryman, BuildingDeliveryman>
{
    /**
     * Min distance the worker should have to the warehouse to make any decisions.
     */
    private static final int MIN_DISTANCE_TO_WAREHOUSE = 5;

    /**
     * Wait 5 seconds for the worker to decide what to do.
     */
    private static final int DECISION_DELAY = TICKS_SECOND * 5;

    /**
     * Wait a few ticks for the worker to decide what to pick up.
     */
    private static final int PICKUP_DELAY = 5;

    /**
     * The inventory's slot which is held in hand.
     */
    private static final int SLOT_HAND = 0;

    /**
     * Completing a request with a priority of at least PRIORITY_FORCING_DUMP will force a dump.
     */
    private static final int PRIORITY_FORCING_DUMP = 10;

    /**
     * Delivery icon
     */
    private final static VisibleCitizenStatus DELIVERING           =
      new VisibleCitizenStatus(new ResourceLocation(Constants.MOD_ID, "textures/icons/work/delivery.png"), "com.minecolonies.gui.visiblestatus.delivery");

    /**
     * Render meta backpack.
     */
    public static final String RENDER_META_BACKPACK = "backpack";

    /**
     * Amount of stacks left to gather from the inventory at the gathering step.
     */
    private int currentSlot = 0;

    /**
     * Amount of stacks the worker already kept in the current gathering process.
     */
    private final List<ItemStorage> alreadyKept = new ArrayList<>();
    @Nullable
    private IToken<?> pickupToken;

    /**
     * Initialize the deliveryman and add all his tasks.
     *
     * @param deliveryman the job he has.
     */
    public EntityAIWorkDeliveryman(@NotNull final JobDeliveryman deliveryman)
    {
        super(deliveryman);
        super.registerTargets(
          /*
           * Check if tasks should be executed.
           */
          new AITarget(IDLE, () -> START_WORKING, 1),
          new AITarget(START_WORKING, this::checkIfExecute, this::decide, DECISION_DELAY),
          new AITarget(PREPARE_DELIVERY, this::prepareDelivery, STANDARD_DELAY),
          new AITarget(DELIVERY, this::deliver, STANDARD_DELAY),
          new AITarget(PICKUP, this::pickup, PICKUP_DELAY),
          new AITarget(DUMPING, this::dump, TICKS_SECOND)

        );
        worker.setCanPickUpLoot(true);
    }

    @Override
    protected void updateRenderMetaData()
    {
        worker.setRenderMetadata(worker.getInventoryCitizen().isEmpty() ? "" : RENDER_META_BACKPACK);
    }

    @Override
    public Class<BuildingDeliveryman> getExpectedBuildingClass()
    {
        return BuildingDeliveryman.class;
    }

    /**
     * Pickup items from a hut that has requested a pickup.
     *
     * @return the next state to go to.
     */
    private IAIState pickup()
    {
        setDelay(WALK_DELAY);
        final IRequest<? extends IDeliverymanRequestable> currentTask = job.getCurrentTask();
        if (!(currentTask instanceof PickupRequest))
        {
            resetPickup();
            return START_WORKING;
        }
        if (!currentTask.getId().equals(pickupToken))
        {
            resetPickup();
            pickupToken = currentTask.getId();
        }
        if (cannotHoldMoreItems() || worker.getInventoryCitizen().isFull())
        {
            resetPickup();
            return DUMPING;
        }
        worker.getCitizenData().setVisibleStatus(DELIVERING);
        final ILocation location = currentTask.getRequester().getLocation();
        final BlockPos target = location.getInDimensionLocation();
        final IBuilding pickupBuilding = building.getColony().getBuildingManager().getBuilding(target);
        if (pickupBuilding == null || !location.isReachableFromLocation(worker.getLocation()))
        {
            resetPickup();
            job.finishRequest(false);
            return START_WORKING;
        }
        if (!BlockPos.ZERO.equals(target) && !worker.isWorkerAtSiteWithMove(target, MIN_DISTANCE_TO_WAREHOUSE)) return PICKUP;
        final IItemHandler handler = pickupBuilding.getCapability(ForgeCapabilities.ITEM_HANDLER, null).orElse(null);
        if (handler == null)
        {
            resetPickup();
            job.finishRequest(false);
            return START_WORKING;
        }
        if (pickupFromBuilding(pickupBuilding, handler))
        {
            resetPickup();
            job.finishRequest(true);
            return currentTask.getRequest().getPriority() >= PRIORITY_FORCING_DUMP ? DUMPING : START_WORKING;
        }
        if (worker.getInventoryCitizen().isFull())
        {
            resetPickup();
            return DUMPING;
        }
        setDelay(5);
        ++currentSlot;
        return PICKUP;
    }

    private void resetPickup()
    {
        pickupToken = null;
        currentSlot = 0;
        alreadyKept.clear();
    }

    /**
     * Gather not needed Items from building.
     *
     * @param building building to gather it from.
     * @return true when finished.
     */
    private boolean pickupFromBuilding(@NotNull final IBuilding building, final IItemHandler handler)
    {
        final int slots = handler.getSlots();
        while (currentSlot < slots && handler.getStackInSlot(currentSlot).isEmpty()) ++currentSlot;
        if (currentSlot >= slots) return true;
        final ItemStack stack = handler.getStackInSlot(currentSlot);
        final int amount = Math.min(stack.getCount(), workerRequiresItem(building, stack, alreadyKept));
        if (amount <= 0 || !InventoryUtils.transferXOfItemStackIntoNextFreeSlotInItemHandler(
              handler, currentSlot, amount, worker.getInventoryCitizen())) return false;

        building.markDirty();
        worker.decreaseSaturationForContinuousAction();
        worker.getCitizenExperienceHandler().addExperience(0.01D);
        worker.getCitizenItemHandler().setHeldItem(InteractionHand.MAIN_HAND, SLOT_HAND);
        return false;
    }

    /**
     * Check if the worker can hold that much items. It depends on his building level. Level 1: 1 stack Level 2: 2 stacks, 4 stacks, 8, unlimited. That's 2^buildingLevel-1.
     *
     * @return whether this deliveryman can hold more items
     */
    private boolean cannotHoldMoreItems()
    {
        if (building.getBuildingLevel() >= building.getMaxBuildingLevel())
        {
            return false;
        }
        return InventoryUtils.getAmountOfStacksInItemHandler(worker.getInventoryCitizen()) >= Math.pow(2, building.getBuildingLevel() - 1.0D) + 1;
    }

    /**
     * Check if worker of a certain building requires the item now. Or the builder for the current task.
     *
     * @param building         the building to check for.
     * @param stack            the stack to stack with.
     * @param localAlreadyKept already kept resources.
     * @return the amount which can get dumped.
     */
    public static int workerRequiresItem(final IBuilding building, final ItemStack stack, final List<ItemStorage> localAlreadyKept)
    {
        return building.buildingRequiresCertainAmountOfItem(stack, localAlreadyKept, false);
    }

    /**
     * Dump the inventory into the warehouse.
     *
     * @return the next state to go to.
     */
    private IAIState dump()
    {
        final @Nullable IWareHouse warehouse = getAndCheckWareHouse();
        if (warehouse == null || warehouse.getTileEntity() == null)
        {
            return START_WORKING;
        }

        if (!worker.isWorkerAtSiteWithMove(warehouse.getPosition(), MIN_DISTANCE_TO_WAREHOUSE))
        {
            setDelay(WALK_DELAY);
            return DUMPING;
        }

        if (!worker.getInventoryCitizen().isEmpty())
        {
            MinecoloniesAIMetrics.recordWarehouseReturn();
        }
        warehouse.getTileEntity().dumpInventoryIntoWareHouse(worker.getInventoryCitizen());
        job.clearCarriedDeliveries();
        worker.getCitizenItemHandler().setHeldItem(InteractionHand.MAIN_HAND, SLOT_HAND);

        return START_WORKING;
    }

    /**
     * Gets the colony's warehouse for the Deliveryman.
     *
     * @return the warehouse. null if no warehouse registered.
     */
    @Nullable
    private IWareHouse getAndCheckWareHouse()
    {
        return job.findWareHouse();
    }

    /**
     * Deliver only cargo assigned to this trip, keeping unrelated items in the courier inventory.
     *
     * @return the next state.
     */
    private IAIState deliver()
    {
        final IRequest<? extends IDeliverymanRequestable> current = job.getCurrentTask();
        if (!(current instanceof DeliveryRequest)) return DUMPING;

        worker.getCitizenData().setVisibleStatus(DELIVERING);
        final ILocation destination = ((Delivery) current.getRequest()).getTarget();
        final BlockPos target = destination.getInDimensionLocation();
        if (!destination.isReachableFromLocation(worker.getLocation()))
        {
            job.finishRequest(false);
            return DUMPING;
        }
        if (!worker.isWorkerAtSiteWithMove(target, MIN_DISTANCE_TO_WAREHOUSE))
        {
            setDelay(WALK_DELAY);
            return DELIVERY;
        }

        // A delivery can be cancelled while walking. Never use the new queue head to redirect unrelated cargo.
        final List<IRequest<? extends Delivery>> batch = job.getCarriedDeliveries(current);
        if (batch.isEmpty()) return DUMPING;
        MinecoloniesAIMetrics.recordDeliveryDestination();
        if (!(world.getBlockEntity(target) instanceof TileEntityColonyBuilding tile) || tile.getBuilding() == null)
        {
            job.finishRequest(false);
            return DUMPING;
        }
        final IBuilding hut = tile.getBuilding();
        final IItemHandler inventory = hut.getCapability(ForgeCapabilities.ITEM_HANDLER, null).orElse(null);
        if (inventory == null)
        {
            job.finishRequest(false);
            return DUMPING;
        }

        final Predicate<ItemStack> keep = hut instanceof AbstractBuilding ? hut::isItemStackInRequest : stack -> true;
        final Set<IToken<?>> delivered = new HashSet<>();
        int items = 0;
        final Set<IToken<?>> blocked = new LinkedHashSet<>();
        for (final IRequest<? extends Delivery> task : batch)
        {
            if (!job.hasTask(task.getId()) || delivered.contains(task.getId())) continue;
            final ItemStack requested = task.getRequest().getStack();
            if (InventoryUtils.transferExactStack(worker.getInventoryCitizen(), inventory, requested, keep))
            {
                items += requested.getCount();
                delivered.add(task.getId());
            }
            else if (InventoryUtils.getItemCountInItemHandler(worker.getInventoryCitizen(),
              item -> ItemStack.isSameItemSameTags(requested, item)) >= requested.getCount())
            {
                if (blocked.isEmpty()) reportFullHut(hut);
                blocked.add(task.getId());
            }
        }

        worker.getCitizenItemHandler().setHeldItem(InteractionHand.MAIN_HAND, SLOT_HAND);
        final boolean wait = job.finishDeliveries(batch, delivered, blocked);
        if (items > 0)
        {
            worker.decreaseSaturationForContinuousAction();
            worker.getCitizenExperienceHandler().addExperience(1.5D);
            worker.getCitizenColonyHandler().getColony().getStatisticsManager().incrementBy(ITEMS_DELIVERED, items);
            MinecoloniesAIMetrics.recordDelivery(items, delivered.size() > 1);
        }
        if (wait)
        {
            setDelay(TICKS_SECOND * 5);
            return DELIVERY;
        }
        return blocked.isEmpty() ? START_WORKING : DUMPING;
    }

    private void reportFullHut(final IBuilding hut)
    {
        final WorkerBuildingModule module = hut.getModuleIfPresent(WorkerBuildingModule.class);
        final var recipient = module == null ? null : module.getFirstCitizen();
        worker.getCitizenData().triggerInteraction(new PosBasedInteraction(
          recipient == null ? Component.translatable(COM_MINECOLONIES_COREMOD_JOB_DELIVERYMAN_CHESTFULL, Component.literal(hut.getSchematicName()))
            : Component.translatable(COM_MINECOLONIES_COREMOD_JOB_DELIVERYMAN_NAMEDCHESTFULL, recipient.getName()),
          ChatPriority.IMPORTANT, Component.translatable(COM_MINECOLONIES_COREMOD_JOB_DELIVERYMAN_CHESTFULL), hut.getID()));
    }

    /**
     * Prepare deliveryman for delivery. Check if the building still needs the item and if the required items are still in the warehouse.
     *
     * @return the next state to go to.
     */
    private IAIState prepareDelivery()
    {
        final IRequest<?> current = job.getCurrentTask();
        if (!(current instanceof DeliveryRequest)) return START_WORKING;
        final int limit = 1 + Math.max(0, getSecondarySkillLevel()) / 5;
        final List<IRequest<? extends Delivery>> tasks = job.getTaskListWithSameDestination((IRequest<? extends Delivery>) current, limit);
        final List<ItemStack> reserved = new ArrayList<>(tasks.size());
        for (final IRequest<? extends Delivery> task : tasks)
        {
            final ItemStack requested = task.getRequest().getStack();
            int available = InventoryUtils.getItemCountInItemHandler(worker.getInventoryCitizen(),
              stack -> ItemStack.isSameItemSameTags(stack, requested));
            for (final ItemStack previous : reserved)
            {
                if (ItemStack.isSameItemSameTags(previous, requested)) available -= previous.getCount();
            }
            if (!requested.isEmpty() && available >= requested.getCount())
            {
                reserved.add(requested);
                job.addConcurrentDelivery(task.getId());
                continue;
            }
            final ILocation from = task.getRequest().getStart();
            if (!requested.isEmpty() && from.isReachableFromLocation(worker.getLocation()))
            {
                final BlockPos source = from.getInDimensionLocation();
                if (walkToBlock(source)) return PREPARE_DELIVERY;
                final int missing = requested.getCount() - Math.max(0, available);
                if (gatherIfInTileEntity(world.getBlockEntity(source), requested.copyWithCount(missing)))
                {
                    job.addConcurrentDelivery(task.getId());
                    return PREPARE_DELIVERY;
                }
            }
            // The optional stop failed. Preserve the goods already collected for this destination.
            job.removeConcurrentDelivery(task.getId());
            if (!reserved.isEmpty()) return DELIVERY;
            job.finishRequest(false);
            return START_WORKING;
        }
        return DELIVERY;
    }

    /**
     * Finds the first @see ItemStack the type of {@code is}. It will be taken from the chest and placed in the worker inventory. Make sure that the worker stands next the chest to
     * not break immersion. Also make sure to have inventory space for the stack.
     *
     * @param entity the tileEntity chest or building or rack.
     * @param is     the itemStack.
     * @return true if found the stack.
     */
    public boolean gatherIfInTileEntity(final BlockEntity entity, final ItemStack is)
    {
        if (is.isEmpty() || entity == null || entity.isRemoved() || entity.getLevel() != world) return false;
        if (InventoryUtils.isStorageContainer(entity))
        {
            boolean registered = false;
            for (final IWareHouse warehouse : building.getColony().getBuildingManager().getWareHouses())
            {
                if (warehouse.hasContainerPosition(entity.getBlockPos()))
                {
                    registered = true;
                    break;
                }
            }
            if (!registered) return false;
        }
        else if (!(entity instanceof TileEntityRack)) return false;
        // Warehouse orders refer to a physical inventory. The combined hut capability
        // can otherwise consume the stock reserved for a later rack order.
        final IItemHandler handler = entity instanceof TileEntityWareHouse warehouse ? warehouse.getInventory()
            : com.minecolonies.fabric.capability.CapabilityHooks.getCapability(entity, ForgeCapabilities.ITEM_HANDLER, null).orElse(null);
        // Use the actual accessible slots for availability and extraction, including the hut's own inventory.
        return handler != null && InventoryUtils.transferExactStack(handler, worker.getInventoryCitizen(), is, null);
    }

    /**
     * Check the wareHouse for the next task.
     *
     * @return the next AiState to go to.
     */
    private IAIState decide()
    {
        worker.getCitizenData().setVisibleStatus(VisibleCitizenStatus.WORKING);
        final IRequest<? extends IDeliverymanRequestable> currentTask = job.getCurrentTask();
        if (currentTask == null)
        {
            // If there are no deliveries/pickups pending, just loiter around the warehouse.
            if (!worker.isWorkerAtSiteWithMove(getAndCheckWareHouse().getPosition(), MIN_DISTANCE_TO_WAREHOUSE))
            {
                setDelay(WALK_DELAY);
                return START_WORKING;
            }
            else
            {
                if (!worker.getInventoryCitizen().isEmpty())
                {
                    return DUMPING;
                }
                else
                {
                    return START_WORKING;
                }
            }
        }
        if (currentTask instanceof DeliveryRequest)
        {
            // A saved trip can resume with cargo, without returning it to the warehouse first.
            if (!worker.getInventoryCitizen().isEmpty() && !job.isCarrying(currentTask.getId()))
            {
                return DUMPING;
            }
            else
            {
                return PREPARE_DELIVERY;
            }
        }
        else
        {
            return PICKUP;
        }
    }

    /**
     * Check if the deliveryman code should be executed. More concretely if he has a warehouse to work at.
     *
     * @return false if should continue as planned.
     */
    private boolean checkIfExecute()
    {
        final IWareHouse wareHouse = getAndCheckWareHouse();
        if (wareHouse != null)
        {
            worker.getCitizenData().setWorking(true);
            if (wareHouse.getTileEntity() == null)
            {
                return false;
            }
            {
                return true;
            }
        }

        worker.getCitizenData().setWorking(false);
        if (worker.getCitizenData() != null)
        {
            worker.getCitizenData()
              .triggerInteraction(new StandardInteraction(Component.translatable(COM_MINECOLONIES_COREMOD_JOB_DELIVERYMAN_NOWAREHOUSE),
                ChatPriority.BLOCKING));
        }
        return false;
    }
}
