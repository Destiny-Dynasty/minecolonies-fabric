package com.minecolonies.coremod.tileentities;

import net.minecraft.world.Container;
import it.unimi.dsi.fastutil.longs.LongSet;
import com.minecolonies.api.crafting.ItemStorage;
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
    public boolean hasMatchingItemStackInWarehouse(@NotNull final Predicate<ItemStack> itemStackSelectionPredicate, final int count)
    {
        if (count <= 0) return true;
        final var hut = getBuilding();
        return hut != null && level != null && InventoryUtils.hasBuildingEnoughElseCount(hut, itemStackSelectionPredicate, count - 1) >= count;
    }

    @Override
    public boolean hasMatchingItemStackInWarehouse(@NotNull final ItemStack itemStack, final int count, final boolean ignoreNBT)
    {
        return hasMatchingItemStackInWarehouse(itemStack, count, ignoreNBT, 0);
    }

    @Override
    public boolean hasMatchingItemStackInWarehouse(@NotNull final ItemStack itemStack, final int count, final boolean ignoreNBT, final boolean ignoreDamage, final int leftOver)
    {
        final long needed = (long) count + leftOver;
        if (needed <= 0) return true;
        final var hut = getBuilding();
        return hut != null && level != null && needed <= Integer.MAX_VALUE && !itemStack.isEmpty()
          && InventoryUtils.hasBuildingEnoughElseCount(hut, new ItemStorage(itemStack, ignoreDamage, ignoreNBT), (int) needed - 1) >= needed;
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
        visitMatching(matches, keepScanning, null);
    }

    public void visitMatching(final Predicate<ItemStack> matches, final BiPredicate<ItemStack, BlockPos> keepScanning,
      @Nullable final LongSet visited)
    {
        final var hut = getBuilding();
        if (hut == null || level == null) return;
        for (final BlockPos pos : hut.getContainerSnapshot())
        {
            if ((visited != null && !visited.add(pos.asLong())) || !WorldUtil.isBlockLoaded(level, pos)) continue;
            final BlockEntity entity = level.getBlockEntity(pos);
            if (entity instanceof TileEntityRack rack)
            {
                if (rack.isEmpty()) continue;
                final var handler = rack.getInventory();
                for (int slot = 0, size = handler.getSlots(); slot < size; ++slot)
                {
                    final ItemStack stack = handler.getStackInSlot(slot);
                    if (!stack.isEmpty() && matches.test(stack) && !keepScanning.test(stack, pos)) return;
                }
            }
            else if (InventoryUtils.isStorageContainer(entity))
            {
                final Container storage = (Container) entity;
                for (int slot = 0, size = storage.getContainerSize(); slot < size; ++slot)
                {
                    final ItemStack stack = storage.getItem(slot);
                    if (!stack.isEmpty() && matches.test(stack) && !keepScanning.test(stack, pos)) return;
                }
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
        final ItemStorage exact = new ItemStorage(stack, true);
        BlockEntity fallback = null;
        TileEntityRack similar = null;
        TileEntityRack emptiest = null;
        int free = 0;
        for (final BlockPos pos : hut.getContainerSnapshot())
        {
            if (!WorldUtil.isBlockLoaded(level, pos)) continue;
            final BlockEntity entity = level.getBlockEntity(pos);
            if (!(entity instanceof TileEntityRack rack))
            {
                if (fallback == null && emptiest == null && InventoryUtils.isStorageContainer(entity))
                {
                    final var handler = CapabilityHooks.getCapability(entity, ForgeCapabilities.ITEM_HANDLER, null).orElse(null);
                    if (handler != null && InventoryUtils.canInsertAll(handler, stack)) fallback = entity;
                }
                continue;
            }
            final int slots = rack.getFreeSlots();
            if (rack.getAllContent().containsKey(exact)
                  && (slots > 0 || InventoryUtils.canInsertAll(rack.getInventory(), stack))) return rack;
            if (slots <= 0) continue;
            if (similar == null && !rack.isEmpty() && rack.hasSimilarStack(stack)) similar = rack;
            if (slots > free)
            {
                free = slots;
                emptiest = rack;
            }
        }
        return similar != null ? similar : emptiest != null ? emptiest : fallback;
    }
}
