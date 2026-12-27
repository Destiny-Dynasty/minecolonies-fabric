package com.minecolonies.coremod.entity.ai.citizen.miner;

import com.minecolonies.api.util.WorldUtil;
import com.minecolonies.coremod.colony.buildings.workerbuildings.BuildingMiner;
import com.minecolonies.coremod.colony.jobs.AbstractJobStructure;
import com.minecolonies.coremod.entity.ai.basic.AbstractEntityAIStructureWithWorkOrder;
import com.minecolonies.coremod.util.WorkerUtil;
import com.minecolonies.fabric.common.ToolActions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import static com.minecolonies.api.entity.ai.statemachine.states.AIWorkerState.*;
import static com.minecolonies.coremod.colony.buildings.workerbuildings.BuildingMiner.FILL_BLOCK;
import static com.minecolonies.coremod.entity.ai.citizen.miner.EntityAIStructureMiner.*;

/** Shared inventory, liquid containment and equipment rendering for both jobs at a mine. */
abstract class AbstractEntityAIExcavation<J extends AbstractJobStructure<?, J>> extends AbstractEntityAIStructureWithWorkOrder<J, BuildingMiner>
{
    protected static final int COBBLE_REQUEST_BATCHES = 32;
    private static final Direction[] SIDES = Direction.values();
    private static final int TORCH = 1, STONE = 2, PICK = 4, SHOVEL = 8, WORKING = 16;
    private static final String[] EQUIPMENT = new String[32];

    static
    {
        for (int mask = 0; mask < EQUIPMENT.length; ++mask)
        {
            EQUIPMENT[mask] = ((mask & WORKING) == 0 ? "" : RENDER_META_WORKING)
                                + ((mask & TORCH) == 0 ? "" : RENDER_META_TORCH)
                                + ((mask & STONE) == 0 ? "" : RENDER_META_STONE)
                                + ((mask & PICK) == 0 ? "" : RENDER_META_PICKAXE)
                                + ((mask & SHOVEL) == 0 ? "" : RENDER_META_SHOVEL);
        }
    }

    AbstractEntityAIExcavation(final J job)
    {
        super(job);
    }

    @Override
    protected void updateRenderMetaData()
    {
        final var inventory = getInventory();
        final var stone = getMainFillBlock().asItem();
        int mask = 0;
        for (int slot = 0; slot < inventory.getSlots() && mask != (TORCH | STONE | PICK | SHOVEL); ++slot)
        {
            final ItemStack stack = inventory.getStackInSlot(slot);
            if (stack.isEmpty()) continue;
            if (stack.is(Items.TORCH)) mask |= TORCH;
            else if (stack.is(stone)) mask |= STONE;
            else if ((mask & PICK) == 0 && ToolActions.canPerformAction(stack, ToolActions.PICKAXE_DIG)) mask |= PICK;
            else if ((mask & SHOVEL) == 0 && ToolActions.canPerformAction(stack, ToolActions.SHOVEL_DIG)) mask |= SHOVEL;
        }
        final var state = getState();
        if (state == MINER_MINING_SHAFT || state == MINE_BLOCK || state == BUILDING_STEP) mask |= WORKING;
        worker.setRenderMetadata(EQUIPMENT[mask]);
    }

    protected final Block getMainFillBlock()
    {
        return building.getSetting(FILL_BLOCK).getValue().getBlock();
    }

    @Override
    public ItemStack getTotalAmount(@Nullable final ItemStack stack)
    {
        if (stack == null || stack.isEmpty()) return null;
        return stack.copyWithCount(Math.max(stack.getCount(), stack.getMaxStackSize() / 2));
    }

    /** Waterlogged blocks have their own contents and must never be replaced as loose fluid. */
    protected final boolean containFluid(final BlockPos pos, final BlockState state)
    {
        if (!state.is(Blocks.WATER) && !state.is(Blocks.LAVA)) return true;
        final Block fill = getMainFillBlock();
        if (WorkerUtil.placeBlockFromInventory(worker, pos, fill.defaultBlockState())) return true;
        checkIfRequestForItemExistOrCreate(new ItemStack(fill), COBBLE_REQUEST_BATCHES, 1);
        return false;
    }

    /** Check the actual target, including any ore selected off the original tunnel. */
    protected final boolean containAdjacentFluids(final BlockPos target)
    {
        final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (final Direction direction : SIDES)
        {
            cursor.setWithOffset(target, direction);
            if (world.isOutsideBuildHeight(cursor)) continue;
            if (!WorldUtil.isBlockLoaded(world, cursor) || !containFluid(cursor, world.getBlockState(cursor))) return false;
        }
        return true;
    }
}
