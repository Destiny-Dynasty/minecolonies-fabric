package com.minecolonies.coremod.entity.ai.basic;

import com.google.common.collect.ImmutableList;
import com.minecolonies.api.colony.buildings.modules.ICraftingBuildingModule;
import com.minecolonies.api.colony.requestsystem.request.IRequest;
import com.minecolonies.api.colony.requestsystem.request.RequestState;
import com.minecolonies.api.colony.requestsystem.requestable.crafting.PublicCrafting;
import com.minecolonies.api.crafting.IRecipeStorage;
import com.minecolonies.api.crafting.ItemStorage;
import com.minecolonies.api.crafting.RecipeStorage;
import com.minecolonies.api.entity.ai.statemachine.AITarget;
import com.minecolonies.api.entity.ai.statemachine.states.IAIState;
import com.minecolonies.api.entity.citizen.VisibleCitizenStatus;
import com.minecolonies.api.entity.pathfinding.AbstractAdvancedPathNavigate;
import com.minecolonies.api.util.InventoryUtils;
import com.minecolonies.api.util.ItemStackUtils;
import com.minecolonies.api.util.Tuple;
import com.minecolonies.api.util.constant.ToolType;
import com.minecolonies.coremod.Network;
import com.minecolonies.coremod.colony.buildings.AbstractBuilding;
import com.minecolonies.coremod.colony.buildings.modules.CraftingWorkerBuildingModule;
import com.minecolonies.coremod.colony.jobs.AbstractJobCrafter;
import com.minecolonies.coremod.entity.citizen.EntityCitizen;
import com.minecolonies.coremod.network.messages.client.BlockParticleEffectMessage;
import com.minecolonies.coremod.network.messages.client.LocalizedParticleEffectMessage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import com.minecolonies.fabric.network.PacketDistributor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.function.Predicate;

import static com.minecolonies.api.entity.ai.statemachine.states.AIWorkerState.*;
import static com.minecolonies.api.util.constant.CitizenConstants.BLOCK_BREAK_PARTICLE_RANGE;
import static com.minecolonies.api.util.constant.CitizenConstants.FACING_DELTA_YAW;
import static com.minecolonies.api.util.constant.Constants.DEFAULT_SPEED;
import static com.minecolonies.api.util.constant.StatisticsConstants.ITEMS_CRAFTED;
import static com.minecolonies.coremod.util.WorkerUtil.hasTooManyExternalItemsInInv;

/**
 * Abstract class for the principal crafting AIs.
 */
public abstract class AbstractEntityAICrafting<J extends AbstractJobCrafter<?, J>, B extends AbstractBuilding> extends AbstractEntityAIInteract<J, B>
{
    /**
     * Time the worker delays until the next hit.
     */
    protected static final int HIT_DELAY = 10;

    /**
     * Increase this value to make the product creation progress way slower.
     */
    public static final int PROGRESS_MULTIPLIER = 10;

    /**
     * Max level which should have an effect on the speed of the worker.
     */
    protected static final int MAX_LEVEL = 50;

    /**
     * Times the product needs to be hit.
     */
    private static final int HITTING_TIME = 3;

    /**
     * The current request that is being crafted;
     */
    public IRequest<? extends PublicCrafting> currentRequest;

    /**
     * The current recipe that is being crafted.
     */
    protected IRecipeStorage currentRecipeStorage;

    /**
     * Player damage source.
     */
    private DamageSource playerDamageSource;

    /**
     * Already dumped during this iteration.
     */
    private boolean dumped = false;

    /**
     * The number of actions a crafting "success" is worth. By default, that's 1 action for 1 crafting success. Override this in your subclass to make crafting recipes worth more
     * actions :-)
     *
     * @return The number of actions a crafting "success" is worth.
     */
    protected int getActionRewardForCraftingSuccess()
    {
        return 1;
    }

    /**
     * Initialize the crafter job and add all his tasks.
     *
     * @param job the job he has.
     */
    public AbstractEntityAICrafting(@NotNull final J job)
    {
        super(job);
        super.registerTargets(
          /*
           * Check if tasks should be executed.
           */
          new AITarget(IDLE, () -> START_WORKING, 1),
          new AITarget(START_WORKING, this::decide, STANDARD_DELAY),
          new AITarget(QUERY_ITEMS, this::queryItems, STANDARD_DELAY),
          new AITarget(GET_RECIPE, this::getRecipe, STANDARD_DELAY),
          new AITarget(CRAFT, this::craft, HIT_DELAY)
        );
        worker.setCanPickUpLoot(true);
    }

    @Override
    @Nullable
    protected IAIState initSafetyChecks()
    {
        final var state = super.initSafetyChecks();
        if (state != null) return state;
        // A cancellation may arrive during walking, gathering, furnace work or a dump.
        // Never finish the new head with the old recipe, counter or deliveries.
        if (currentRequest != null && !job.isCurrentTask(currentRequest))
        {
            currentRequest = null;
            currentRecipeStorage = null;
            needsCurrently = null;
            resetValues();
            return START_WORKING;
        }
        return null;
    }

    @Override
    protected void updateRenderMetaData()
    {
        worker.setRenderMetadata(getState() == CRAFT ? RENDER_META_WORKING : "");
    }

    /**
     * Main method to decide on what to do.
     *
     * @return the next state to go to.
     */
    protected IAIState decide()
    {
        worker.getCitizenData().setVisibleStatus(VisibleCitizenStatus.WORKING);
        if (!job.hasTask())
        {
            if (worker.getNavigation().isDone())
            {
                if (building.isInBuilding(worker.blockPosition()))
                {
                    worker.getNavigation().moveToRandomPos(10, DEFAULT_SPEED, building.getCorners(), AbstractAdvancedPathNavigate.RestrictionType.XYZ, false);
                }
                else
                {
                    walkToBuilding();
                }
            }
            return IDLE;
        }

        if (job.getCurrentTask() == null)
        {
            return IDLE;
        }

        if (walkToBuilding())
        {
            return START_WORKING;
        }

        if (job.getActionsDone() >= getActionsDoneUntilDumping())
        {
            // Wait to dump before continuing.
            return getState();
        }

        return getNextCraftingState();
    }

    /**
     * Gets the next crafting state required, if a task exists.
     *
     * @return next state
     */
    protected IAIState getNextCraftingState()
    {
        if (job.getCurrentTask() == null)
        {
            return getState();
        }

        if (currentRecipeStorage != null && !dumped && hasTooManyExternalItemsInInv(currentRecipeStorage, worker.getInventoryCitizen()))
        {
            dumped = true;
            return INVENTORY_FULL;
        }

        if (currentRequest != null && currentRecipeStorage != null)
        {
            return QUERY_ITEMS;
        }

        return GET_RECIPE;
    }

    /**
     * Query the IRecipeStorage of the first request in the queue.
     *
     * @return the next state to go to.
     */
    protected IAIState getRecipe()
    {
        final IRequest<? extends PublicCrafting> currentTask = job.getCurrentTask();

        if (currentTask == null)
        {
            return START_WORKING;
        }

        if (currentRequest != currentTask && currentTask.canBeDelivered())
        {
            final ItemStack product = currentTask.getRequest().getStack();
            long remaining = (long) product.getCount() * currentTask.getRequest().getCount();
            for (final ItemStack delivered : currentTask.getDeliveries())
            {
                if (ItemStack.isSameItemSameTags(product, delivered)) remaining -= delivered.getCount();
            }
            if (remaining <= 0)
            {
                // A save between the last craft and unloading must not manufacture the order again.
                currentRequest = currentTask;
                currentRecipeStorage = null;
                resetValues();
                return INVENTORY_FULL;
            }
        }
        final ICraftingBuildingModule module = building.getCraftingModuleForRecipe(
          currentTask.getRequest().getRecipeID(), currentTask.getRequest().getStack());
        if (module == null)
        {
            job.finishRequest(false);
            incrementActionsDone(getActionRewardForCraftingSuccess());
            return START_WORKING;
        }
        final ItemStack product = currentTask.getRequest().getStack();
        currentRecipeStorage = module.getFirstFulfillableRecipe(stack -> ItemStackUtils.compareItemStacksIgnoreStackSize(stack, product), 1, false);
        // A resumed order may already have consumed its last raw ingredient.
        if (currentRecipeStorage == null && getExtendedCount(product) > 0)
        {
            currentRecipeStorage = module.getFirstRecipe(product);
        }
        if (currentRecipeStorage == null)
        {
            job.finishRequest(false);
            incrementActionsDone(getActionRewardForCraftingSuccess());
            return START_WORKING;
        }

        if (!dumped && hasTooManyExternalItemsInInv(currentRecipeStorage, worker.getInventoryCitizen()))
        {
            dumped = true;
            currentRecipeStorage = null;
            return INVENTORY_FULL;
        }

        if (currentRecipeStorage.getRequiredTool() != ToolType.NONE && checkForToolOrWeapon(currentRecipeStorage.getRequiredTool()))
        {
            currentRecipeStorage = null;
            return START_WORKING;
        }

        // The saved task counter belongs to the head of this queue. Unrelated stock in the
        // worker's inventory (including a previous batch of the same product) is not progress.
        currentRequest = currentTask;
        final int operations = currentTask.getRequest().getCount();
        final int doneOpsCount = job.getMaxCraftingCount() == operations ? Math.max(0, job.getCraftCounter()) : 0;
        job.setMaxCraftingCount(operations);
        final int remainingOpsCount = operations - doneOpsCount - operationsInProgress(currentRecipeStorage);
        if (remainingOpsCount > 0)
        {
            for (final ItemStorage input : currentRecipeStorage.getCleanedInput())
            {
                final boolean tool = currentRecipeStorage.isCraftingTool(input);
                final long remaining = requiredItems(currentRecipeStorage, input, remainingOpsCount, tool);
                final Predicate<ItemStack> matches = stack -> IRecipeStorage.matchesIngredient(input, stack, tool);
                long available = InventoryUtils.getItemCountInItemHandler(getInventory(), matches);
                if (available < remaining) available += getExtendedCount(input.getItemStack());
                if (available < remaining) available += InventoryUtils.getCountFromBuilding(building, matches);
                if (available < remaining)
                {
                    currentRequest = null;
                    currentRecipeStorage = null;
                    job.finishRequest(false);
                    incrementActionsDone(getActionRewardForCraftingSuccess());
                    return START_WORKING;
                }
            }
        }

        job.setCraftCounter(doneOpsCount);
        return QUERY_ITEMS;
    }

    /**
     * Get an extended count that can be overriden.
     *
     * @param stack the stack to add.
     * @return the additional quantities (for example in a furnace).
     */
    protected int getExtendedCount(final ItemStack stack)
    {
        return 0;
    }

    @Override
    public IAIState getStateAfterPickUp()
    {
        return GET_RECIPE;
    }

    /**
     * Query the required items to take them in the inventory to craft.
     *
     * @return the next state to go to.
     */
    private IAIState queryItems()
    {
        if (currentRecipeStorage == null)
        {
            return START_WORKING;
        }

        return checkForItems(currentRecipeStorage);
    }

    /**
     * Check for all items of the required recipe.
     *
     * @param storage the recipe storage.
     * @return the next state to go to.
     */
    protected IAIState checkForItems(@NotNull final IRecipeStorage storage)
    {
        final int operations = job.getMaxCraftingCount() <= 0 ? 1
                                 : job.getMaxCraftingCount() - job.getCraftCounter() - operationsInProgress(storage);
        if (operations <= 0) return CRAFT;
        for (final ItemStorage input : storage.getCleanedInput())
        {
            final boolean tool = storage.isCraftingTool(input);
            final Predicate<ItemStack> matches = stack -> IRecipeStorage.matchesIngredient(input, stack, tool);
            final long required = requiredItems(storage, input, operations, tool);
            if (InventoryUtils.getItemCountInItemHandler(getInventory(), matches) >= required) continue;
            if (required <= Integer.MAX_VALUE && InventoryUtils.hasItemInProvider(building, matches))
            {
                needsCurrently = new Tuple<>(matches, (int) required);
                return GATHERING_REQUIRED_MATERIALS;
            }
            currentRecipeStorage = null;
            currentRequest = null;
            return GET_RECIPE;
        }
        return CRAFT;
    }

    private int operationsInProgress(final IRecipeStorage recipe)
    {
        final ItemStack output = recipe.getPrimaryOutput();
        return getExtendedCount(output) / Math.max(1, output.getCount());
    }

    private static long requiredItems(final IRecipeStorage recipe, final ItemStorage input, final int operations, final boolean tool)
    {
        if (tool || operations == 1) return input.getAmount();
        final var returns = recipe.getSecondaryOutputs();
        if (!returns.isEmpty() && ItemStackUtils.compareItemStackListIgnoreStackSize(returns, input.getItemStack(), false, !input.ignoreNBT()))
        {
            return input.getAmount();
        }
        final ItemStack container = ItemStackUtils.getCraftingRemainingItem(input.getItemStack());
        if (!container.isEmpty() && ItemStackUtils.compareItemStacksIgnoreStackSize(input.getItemStack(), container, false, true))
        {
            return input.getAmount();
        }
        return (long) input.getAmount() * operations;
    }

    /**
     * The actual crafting logic.
     *
     * @return the next state to go to.
     */
    protected IAIState craft()
    {
        if (currentRecipeStorage == null || !job.hasTask())
        {
            return START_WORKING;
        }

        if (currentRequest == null)
        {
            return GET_RECIPE;
        }

        if (walkToBuilding())
        {
            return getState();
        }

        job.setProgress(job.getProgress() + 1);

        int toolSlot = -1;
        if (currentRecipeStorage.getRequiredTool() != ToolType.NONE)
        {
            toolSlot = InventoryUtils.findFirstSlotInItemHandlerWith(worker.getInventoryCitizen(), stack -> ItemStackUtils.isTool(stack, currentRecipeStorage.getRequiredTool()));
            if (toolSlot < 0)
            {
                job.setProgress(0);
                return GET_RECIPE;
            }
        }
        final var input = currentRecipeStorage.getCleanedInput();
        final ItemStack held = input.isEmpty() ? ItemStack.EMPTY : input.get(worker.getRandom().nextInt(input.size())).getItemStack().copy();

        if (toolSlot >= 0)
        {
            worker.getInventoryCitizen().setHeldItem(InteractionHand.MAIN_HAND, toolSlot);
            worker.setItemInHand(InteractionHand.MAIN_HAND, worker.getInventoryCitizen().getStackInSlot(toolSlot));
            worker.setItemInHand(InteractionHand.OFF_HAND, held);
        }
        else
        {
            worker.setItemInHand(InteractionHand.MAIN_HAND, held);
            worker.setItemInHand(InteractionHand.OFF_HAND, currentRecipeStorage.getPrimaryOutput().copy());
        }
        hitBlockWithToolInHand(building.getPosition());
        Network.getNetwork().sendToTrackingEntity(new LocalizedParticleEffectMessage(worker.getMainHandItem(), building.getPosition().above()), worker);

        if (currentRequest == null || !job.isCurrentTask(currentRequest))
        {
            currentRequest = null;
            incrementActionsDone(getActionRewardForCraftingSuccess());
            currentRecipeStorage = null;
            return START_WORKING;
        }

        if (job.getProgress() < getRequiredProgressForMakingRawMaterial()) return getState();
        final IAIState check = checkForItems(currentRecipeStorage);
        if (check != CRAFT) return check;
        if (!currentRecipeStorage.fullfillRecipe(getLootContext(), ImmutableList.of(worker.getItemHandlerCitizen())))
        {
            // No ingredients were lost. Free space and re-evaluate the same task after unloading.
            currentRecipeStorage = null;
            job.setProgress(0);
            return INVENTORY_FULL;
        }
        currentRequest.addDelivery(currentRecipeStorage.getPrimaryOutput().copy());
        job.setCraftCounter(job.getCraftCounter() + 1);
        if (toolSlot >= 0) worker.getCitizenItemHandler().damageItemInHand(InteractionHand.MAIN_HAND, 1);
        if (job.getCraftCounter() >= job.getMaxCraftingCount())
        {
            final ICraftingBuildingModule module = building.getCraftingModuleForRecipe(
              currentRecipeStorage.getToken(), currentRecipeStorage.getPrimaryOutput());
            if (module != null) module.improveRecipe(currentRecipeStorage, job.getCraftCounter(), worker.getCitizenData());
            return finishCraftingBatch();
        }
        job.setProgress(0);
        return GET_RECIPE;
    }

    /** Unload first. Only afterDump may resolve the order, count the items and award experience. */
    protected final IAIState finishCraftingBatch()
    {
        incrementActionsDone(getActionRewardForCraftingSuccess());
        currentRecipeStorage = null;
        needsCurrently = null;
        walkTo = null;
        resetValues();
        return INVENTORY_FULL;
    }

    public void hitBlockWithToolInHand(@Nullable final BlockPos blockPos)
    {
        worker.getLookControl().setLookAt(blockPos.getX(), blockPos.getY(), blockPos.getZ(), FACING_DELTA_YAW, worker.getMaxHeadXRot());

        worker.swing(worker.getUsedItemHand());

        final BlockState blockState = worker.level().getBlockState(blockPos);
        final BlockPos vector = blockPos.subtract(worker.blockPosition());
        final Direction facing = Direction.getNearest(vector.getX(), vector.getY(), vector.getZ()).getOpposite();

        Network.getNetwork().sendToPosition(
          new BlockParticleEffectMessage(blockPos, blockState, facing.ordinal()),
          new PacketDistributor.TargetPoint(blockPos.getX(), blockPos.getY(), blockPos.getZ(), BLOCK_BREAK_PARTICLE_RANGE, worker.level().dimension()));

        job.playSound(blockPos, (EntityCitizen) worker);
    }

    /**
     * Reset all the values.
     */
    public void resetValues()
    {
        job.setMaxCraftingCount(0);
        job.setProgress(0);
        job.setCraftCounter(0);
        worker.setItemInHand(InteractionHand.MAIN_HAND, ItemStackUtils.EMPTY);
        worker.setItemInHand(InteractionHand.OFF_HAND, ItemStackUtils.EMPTY);
        dumped = false;
    }

    @Override
    public IAIState afterDump()
    {
        if (job.getMaxCraftingCount() == 0 && job.getProgress() == 0 && job.getCraftCounter() == 0 && currentRequest != null)
        {
            // Fallback security blanket. Normally, the craft() method should have dealt with the request.
            if (currentRequest.getState() == RequestState.IN_PROGRESS && job.isCurrentTask(currentRequest))
            {
                worker.getCitizenColonyHandler().getColony().getStatisticsManager().incrementBy(ITEMS_CRAFTED, currentRequest.getRequest().getCount());
                job.finishRequest(true);
                worker.getCitizenExperienceHandler().addExperience(currentRequest.getRequest().getCount() / 2.0);
            }
            currentRequest = null;
            resetValues();
        }
        
        return super.afterDump();
    }

    @Override
    protected int getActionsDoneUntilDumping()
    {
        return 1;
    }

    /**
     * Get the required progress to execute a recipe.
     *
     * @return the amount of hits required.
     */
    private int getRequiredProgressForMakingRawMaterial()
    {
        final int jobModifier = worker.getCitizenData().getCitizenSkillHandler().getLevel(((CraftingWorkerBuildingModule) getModuleForJob()).getCraftSpeedSkill()) / 2;
        return PROGRESS_MULTIPLIER / Math.min(jobModifier + 1, MAX_LEVEL) * HITTING_TIME;
    }

    @Override
    public boolean isAfterDumpPickupAllowed()
    {
        return currentRequest == null;
    }

    /**
     * get the LootContextBuilder for 
     * @return the LootContext to use for crafting
     */
    protected LootParams getLootContext()
    {
        return getLootContext(false);
    }

    /**
     * get the LootContextBuilder for 
     * @param includeKiller true for killer-based parameters
     * @return the LootContext to use for crafting
     */
    protected LootParams getLootContext(boolean includeKiller)
    {
        if (playerDamageSource == null)
        {
            playerDamageSource = world.damageSources().playerAttack(getFakePlayer());
        }

        LootParams.Builder builder =  (new LootParams.Builder((ServerLevel) this.world))
        .withParameter(LootContextParams.ORIGIN, worker.position())
        .withParameter(LootContextParams.THIS_ENTITY, worker)
        .withParameter(LootContextParams.TOOL, worker.getMainHandItem())
        .withLuck((float) getEffectiveSkillLevel(getPrimarySkillLevel()));

        if (includeKiller)
        {
            builder = builder
                        .withParameter(LootContextParams.DAMAGE_SOURCE, playerDamageSource)
                        .withParameter(LootContextParams.KILLER_ENTITY, playerDamageSource.getEntity())
                        .withParameter(LootContextParams.DIRECT_KILLER_ENTITY, playerDamageSource.getDirectEntity());
        }

        return builder.create(RecipeStorage.recipeLootParameters);
    }
}
