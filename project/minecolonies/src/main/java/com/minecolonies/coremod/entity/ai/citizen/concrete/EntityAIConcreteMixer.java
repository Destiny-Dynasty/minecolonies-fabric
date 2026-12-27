package com.minecolonies.coremod.entity.ai.citizen.concrete;

import org.jetbrains.annotations.Nullable;
import com.minecolonies.api.items.ModTags;
import com.minecolonies.api.crafting.IRecipeStorage;
import com.minecolonies.coremod.util.WorkerUtil;
import com.minecolonies.api.entity.ai.statemachine.states.IAIState;
import com.minecolonies.api.util.InventoryUtils;
import com.minecolonies.api.util.Tuple;
import com.minecolonies.coremod.colony.buildings.workerbuildings.BuildingConcreteMixer;
import com.minecolonies.coremod.colony.jobs.JobConcreteMixer;
import com.minecolonies.coremod.entity.ai.basic.AbstractEntityAICrafting;
import net.minecraft.world.level.block.ConcretePowderBlock;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.BlockPos;
import org.jetbrains.annotations.NotNull;

import java.util.function.Predicate;

import static com.minecolonies.api.entity.ai.statemachine.states.AIWorkerState.*;
import static com.minecolonies.api.util.constant.Constants.STACKSIZE;

/**
 * Concrete mason AI class.
 */
public class EntityAIConcreteMixer extends AbstractEntityAICrafting<JobConcreteMixer, BuildingConcreteMixer>
{
    /**
     * Predicate to check if concrete powder is in inv.
     */
    private static final Predicate<ItemStack> CONCRETE =
      stack -> !stack.isEmpty() && stack.getItem() instanceof BlockItem item && item.getBlock() instanceof ConcretePowderBlock;

    /**
     * Constructor for the Concrete mason. Defines the tasks the Concrete mason executes.
     *
     * @param job a Concrete mason job to use.
     */
    public EntityAIConcreteMixer(@NotNull final JobConcreteMixer job)
    {
        super(job);
    }

    @Override
    public Class<BuildingConcreteMixer> getExpectedBuildingClass()
    {
        return BuildingConcreteMixer.class;
    }

    @Override
    protected IAIState decide()
    {
        if (job.getCurrentTask() == null)
        {
            final IAIState next = mixConcrete(null);
            return next == CRAFT ? START_WORKING : next;
        }
        if (walkTo == null && walkToBuilding()) return START_WORKING;
        if (job.getActionsDone() > 0) return getState();
        return getNextCraftingState();
    }

    @Override
    protected int getExtendedCount(final ItemStack primaryOutput)
    {
        return building.outputBlockCountInWorld(primaryOutput);
    }

    /**
     * Mix the concrete and mine it.
     *
     * @return next state.
     */
    private IAIState mixConcrete(@Nullable final ItemStack expected)
    {
        // Recover a matching batch first, even if the last powder was spent before a restart.
        final BlockPos ready = building.getBlockToMine(expected);
        if (ready != null) return collectConcrete(ready, expected);

        final Predicate<ItemStack> powder;
        if (expected != null)
        {
            if (currentRecipeStorage == null || currentRecipeStorage.getCleanedInput().size() != 1) return GET_RECIPE;
            final var input = currentRecipeStorage.getCleanedInput().get(0);
            if (!CONCRETE.test(input.getItemStack())) return GET_RECIPE;
            powder = stack -> IRecipeStorage.matchesIngredient(input, stack, false);
        }
        else
        {
            powder = CONCRETE;
        }
        final int slot = InventoryUtils.findFirstSlotInItemHandlerWith(getInventory(), powder);
        if (slot >= 0)
        {
            final BlockPos pos = building.getBlockToPlace();
            if (pos != null)
            {
                if (walkToBlock(pos))
                {
                    walkTo = pos;
                    return START_WORKING;
                }
                walkTo = null;
                WorkerUtil.placeConcretePowder(worker, pos, slot);
                return START_WORKING;
            }
            // An earlier color may occupy the whole basin. Empty one spot without crediting the new order.
            final BlockPos other = expected == null ? null : building.getBlockToMine();
            if (other != null)
            {
                final IAIState state = collectConcrete(other, null);
                return state == CRAFT ? START_WORKING : state;
            }
            walkTo = null;
            return START_WORKING;
        }
        walkTo = null;
        if (expected != null) return QUERY_ITEMS;
        if (InventoryUtils.hasItemInProvider(building, CONCRETE))
        {
            needsCurrently = new Tuple<>(CONCRETE, STACKSIZE);
            return GATHERING_REQUIRED_MATERIALS;
        }
        incrementActionsDone();
        return START_WORKING;
    }

    private IAIState collectConcrete(final BlockPos pos, @Nullable final ItemStack expected)
    {
        if (walkToBlock(pos))
        {
            walkTo = pos;
            return START_WORKING;
        }
        walkTo = null;
        final ItemStack item = new ItemStack(world.getBlockState(pos).getBlock());
        if (expected != null && !ItemStack.isSameItemSameTags(item, expected)) return START_WORKING;
        if (!InventoryUtils.canInsertAll(getInventory(), item)) return INVENTORY_FULL;
        final int before = InventoryUtils.getItemCountInItemHandler(getInventory(), item.getItem());
        if (!mineBlock(pos) || InventoryUtils.getItemCountInItemHandler(getInventory(), item.getItem()) <= before) return START_WORKING;
        resetActionsDone();
        return CRAFT;
    }

    @Override
    protected IAIState craft()
    {
        if (currentRecipeStorage == null) return START_WORKING;
        if (currentRequest == null || !job.isCurrentTask(currentRequest)) return GET_RECIPE;
        final ItemStack concrete = currentRecipeStorage.getPrimaryOutput();
        if (!(concrete.getItem() instanceof BlockItem item) || !item.getBlock().defaultBlockState().is(ModTags.concreteBlock)
              || currentRecipeStorage.getCleanedInput().size() != 1 || !CONCRETE.test(currentRecipeStorage.getCleanedInput().get(0).getItemStack()))
        {
            return super.craft();
        }
        final IAIState next = mixConcrete(concrete);
        if (next != CRAFT) return next;
        if (!job.isCurrentTask(currentRequest)) return START_WORKING;
        currentRequest.addDelivery(concrete.copyWithCount(1));
        job.setCraftCounter(job.getCraftCounter() + 1);
        if (job.getCraftCounter() >= job.getMaxCraftingCount()) return finishCraftingBatch();
        return QUERY_ITEMS;
    }
}
