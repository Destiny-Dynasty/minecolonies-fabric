package com.minecolonies.coremod.tileentities;

import com.minecolonies.fabric.capability.CapabilityHooks;
import com.minecolonies.fabric.inventory.IItemHandler;
import java.util.function.BiPredicate;
import com.minecolonies.api.inventory.InventoryCitizen;
import com.minecolonies.api.tileentities.AbstractTileEntityWareHouse;
import com.minecolonies.api.tileentities.MinecoloniesTileEntities;
import com.minecolonies.api.tileentities.TileEntityRack;
import com.minecolonies.api.util.*;
import com.minecolonies.coremod.colony.buildings.modules.BuildingModules;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import static com.minecolonies.api.util.constant.Constants.TICKS_FIVE_MIN;
import static com.minecolonies.api.util.constant.TranslationConstants.*;
import static com.minecolonies.coremod.colony.buildings.workerbuildings.BuildingWareHouse.MAX_STORAGE_UPGRADE;
import com.minecolonies.fabric.capability.ForgeCapabilities;

/**
 * Class which handles the tileEntity of our colony warehouse.
 */
public class TileEntityWareHouse extends AbstractTileEntityWareHouse
{
    /**
     * Time of last sent notifications.
     */
    private long lastNotification                   = 0;

    public TileEntityWareHouse(final BlockPos pos, final BlockState state)
    {
        super(MinecoloniesTileEntities.WAREHOUSE.get(), pos, state);
        inWarehouse = true;
    }

    @Override
    public boolean hasMatchingItemStackInWarehouse(@NotNull final Predicate<ItemStack> itemStackSelectionPredicate, int count)
    {
        if (count <= 0) return true;
        final var hut = getBuilding();
        if (hut == null || level == null) return false;
        for (final BlockPos pos : hut.getContainerSnapshot())
        {
            if (!WorldUtil.isBlockLoaded(level, pos)) continue;
            final BlockEntity entity = level.getBlockEntity(pos);
            if (entity instanceof TileEntityRack rack)
            {
                count -= rack.getItemCount(itemStackSelectionPredicate);
            }
            else if (entity instanceof ChestBlockEntity)
            {
                final IItemHandler handler = CapabilityHooks.getCapability(entity, ForgeCapabilities.ITEM_HANDLER, null).orElse(null);
                if (handler != null) count -= InventoryUtils.getItemCountInItemHandler(handler, itemStackSelectionPredicate);
            }
            if (count <= 0) return true;
        }
        return false;
    }

    @Override
    public boolean hasMatchingItemStackInWarehouse(@NotNull final ItemStack itemStack, final int count, final boolean ignoreNBT)
    {
        return hasMatchingItemStackInWarehouse(itemStack, count, ignoreNBT, 0);
    }

    @Override
    public boolean hasMatchingItemStackInWarehouse(@NotNull final ItemStack itemStack, final int count, final boolean ignoreNBT, final boolean ignoreDamage, final int leftOver)
    {
        return hasMatchingItemStackInWarehouse(stack ->
          ItemStackUtils.compareItemStacksIgnoreStackSize(stack, itemStack, !ignoreDamage, !ignoreNBT), count + leftOver);
    }

    @Override
    public boolean hasMatchingItemStackInWarehouse(@NotNull final ItemStack itemStack, final int count, final boolean ignoreNBT, final int leftOver)
    {
        return hasMatchingItemStackInWarehouse(itemStack, count, ignoreNBT, true, leftOver);
    }

    @Override
    @NotNull
    public List<Tuple<ItemStack, BlockPos>> getMatchingItemStacksInWarehouse(@NotNull final Predicate<ItemStack> itemStackSelectionPredicate)
    {
        final List<Tuple<ItemStack, BlockPos>> found = new ArrayList<>();
        visitMatching(itemStackSelectionPredicate, (stack, pos) -> found.add(new Tuple<>(stack, pos)));
        return found;
    }

    /** Visit real slots in storage order until the requested amount is reached. Do not load missing terrain. */
    public void visitMatching(final Predicate<ItemStack> matches, final BiPredicate<ItemStack, BlockPos> keepScanning)
    {
        final var hut = getBuilding();
        if (hut == null || level == null) return;
        for (final BlockPos pos : hut.getContainerSnapshot())
        {
            if (!WorldUtil.isBlockLoaded(level, pos)) continue;
            final BlockEntity entity = level.getBlockEntity(pos);
            final IItemHandler handler;
            if (entity instanceof TileEntityRack rack)
            {
                if (rack.isEmpty() || !rack.hasItemStack(matches)) continue;
                handler = rack.getInventory();
            }
            else if (entity instanceof ChestBlockEntity)
            {
                handler = CapabilityHooks.getCapability(entity, ForgeCapabilities.ITEM_HANDLER, null).orElse(null);
                if (handler == null) continue;
            }
            else continue;
            for (int slot = 0, size = handler.getSlots(); slot < size; ++slot)
            {
                final ItemStack stack = handler.getStackInSlot(slot);
                if (!stack.isEmpty() && matches.test(stack) && !keepScanning.test(stack, pos)) return;
            }
        }
    }

    @Override
    public void dumpInventoryIntoWareHouse(@NotNull final InventoryCitizen inventoryCitizen)
    {
        for (int i = 0; i < inventoryCitizen.getSlots(); i++)
        {
            final ItemStack stack = inventoryCitizen.getStackInSlot(i);
            if (ItemStackUtils.isEmpty(stack))
            {
                continue;
            }

            @Nullable final BlockEntity chest = getRackForStack(stack);
            if (chest == null)
            {
                if(level.getGameTime() - lastNotification > TICKS_FIVE_MIN)
                {
                    lastNotification = level.getGameTime();
                    if (getBuilding().getBuildingLevel() == getBuilding().getMaxBuildingLevel())
                    {
                        if (getBuilding().getModule(BuildingModules.WAREHOUSE_OPTIONS).getStorageUpgrade() < MAX_STORAGE_UPGRADE)
                        {
                            MessageUtils.format(COM_MINECOLONIES_COREMOD_WAREHOUSE_FULL_LEVEL5_UPGRADE).sendTo(getColony()).forAllPlayers();
                        }
                        else
                        {
                            MessageUtils.format(COM_MINECOLONIES_COREMOD_WAREHOUSE_FULL_MAX_UPGRADE).sendTo(getColony()).forAllPlayers();
                        }
                    }
                    else
                    {
                        MessageUtils.format(COM_MINECOLONIES_COREMOD_WAREHOUSE_FULL).sendTo(getColony()).forAllPlayers();
                    }
                }
                // Other stacks may still fit existing partial stacks in a warehouse without an empty slot.
                continue;
            }

            final IItemHandler target = chest instanceof TileEntityRack rack ? rack.getInventory()
              : CapabilityHooks.getCapability(chest, ForgeCapabilities.ITEM_HANDLER, null).orElse(null);
            if (target != null) InventoryUtils.transferXOfItemStackIntoNextFreeSlotInItemHandler(inventoryCitizen, i, stack.getCount(), target);
        }
    }

    /**
     * Get a rack for a stack.
     * @param stack the stack to insert.
     * @return the matching rack.
     */
    @Nullable
    public BlockEntity getRackForStack(final ItemStack stack)
    {
        final var hut = getBuilding();
        if (hut == null || level == null || stack.isEmpty()) return null;
        TileEntityRack similar = null;
        TileEntityRack emptiest = null;
        int free = 0;
        for (final BlockPos pos : hut.getContainerSnapshot())
        {
            if (!WorldUtil.isBlockLoaded(level, pos) || !(level.getBlockEntity(pos) instanceof TileEntityRack rack)) continue;
            final int slots = rack.getFreeSlots();
            if (rack.hasItemStack(stack, 1, true)
                  && (slots > 0 || InventoryUtils.canInsertAll(rack.getInventory(), stack))) return rack;
            if (slots <= 0) continue;
            if (similar == null && !rack.isEmpty() && rack.hasSimilarStack(stack)) similar = rack;
            if (slots > free)
            {
                free = slots;
                emptiest = rack;
            }
        }
        return similar != null ? similar : emptiest;
    }
}
