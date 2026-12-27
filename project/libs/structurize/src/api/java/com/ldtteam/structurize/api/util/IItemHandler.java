package com.ldtteam.structurize.api.util;

import net.minecraft.world.item.ItemStack;

/**
 * Small platform-neutral inventory contract used by Structurize placement.
 *
 * <p>Forge's IItemHandler is deliberately not exposed by the Fabric port.
 * Implementations should return a remainder from {@link #insertItem} and a
 * newly extracted stack from {@link #extractItem}.</p>
 */
public interface IItemHandler
{
    int getSlots();

    ItemStack getStackInSlot(int slot);

    ItemStack insertItem(int slot, ItemStack stack, boolean simulate);

    ItemStack extractItem(int slot, int amount, boolean simulate);

    /** Items available for placement, excluding slots which reject extraction. */
    default int getExtractableCount(final int slot)
    {
        final ItemStack stack = getStackInSlot(slot);
        return stack.isEmpty() ? 0 : extractItem(slot, stack.getCount(), true).getCount();
    }

    int getSlotLimit(int slot);

    boolean isItemValid(int slot, ItemStack stack);
}
