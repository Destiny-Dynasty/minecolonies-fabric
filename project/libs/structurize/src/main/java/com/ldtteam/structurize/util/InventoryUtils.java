package com.ldtteam.structurize.util;

import org.jetbrains.annotations.Nullable;
import com.ldtteam.structurize.api.util.IItemHandler;
import com.ldtteam.structurize.api.util.ItemStackUtils;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;
import java.util.function.Consumer;

/** Inventory operations used by placement handlers. */
public class InventoryUtils
{
    public static boolean hasRequiredItems(final IItemHandler inventory, final List<ItemStack> requiredItems)
    {
        return firstMissing(inventory, requiredItems, ItemStackUtils::compareItemStacksIgnoreStackSize) == null;
    }

    /** Reserve each unit at most once, including when several requirements match the same slot. */
    @Nullable
    public static ItemStack firstMissing(final IItemHandler inventory, final List<ItemStack> items, final BiPredicate<ItemStack, ItemStack> matches)
    {
        final int size = items.size();
        if (size == 0) return null;
        final int slots = inventory == null ? 0 : inventory.getSlots();
        if (size == 1)
        {
            final var required = items.get(0);
            if (required.isEmpty()) return null;
            int remaining = required.getCount();
            for (int slot = 0; slot < slots; slot++)
            {
                final ItemStack stack = inventory.getStackInSlot(slot);
                if (stack.isEmpty() || !matches.test(required, stack)) continue;
                remaining -= inventory.getExtractableCount(slot);
                if (remaining <= 0) return null;
            }
            return required;
        }

        final int[] reserved = new int[slots];
        for (int i = 0; i < size; ++i)
        {
            final ItemStack required = items.get(i);
            if (required.isEmpty()) continue;
            int remaining = required.getCount();
            for (int slot = 0; slot < slots; ++slot)
            {
                final ItemStack stack = inventory.getStackInSlot(slot);
                if (stack.getCount() <= reserved[slot] || !matches.test(required, stack)) continue;
                final int available = inventory.getExtractableCount(slot) - reserved[slot];
                if (available <= 0) continue;
                final int take = Math.min(remaining, available);
                reserved[slot] += take;
                remaining -= take;
                if (remaining == 0) break;
            }
            if (remaining != 0) return required;
        }
        return null;
    }

    public static void transferIntoNextBestSlot(final ItemStack stack, final IItemHandler targetHandler)
    {
        insert(stack, targetHandler);
    }

    /** Return whatever could not be inserted, so the caller can drop it in the world. */
    public static ItemStack insert(final ItemStack stack, final IItemHandler inventory)
    {
        if (stack.isEmpty() || inventory == null) return stack;
        ItemStack remaining = stack.copy();
        for (int slot = 0, size = inventory.getSlots(); slot < size && !remaining.isEmpty(); slot++)
        {
            remaining = inventory.insertItem(slot, remaining, false);
        }
        return remaining;
    }

    public static void consumeStack(final ItemStack stack, final IItemHandler inventory)
    {
        if (!stack.isEmpty()) consume(List.of(stack), inventory, ItemStackUtils::compareItemStacksIgnoreStackSize, null);
    }

    /** Return the actual crafting remainders after all extractions. A new bucket cannot pay for a later requirement. */
    public static void consume(final List<ItemStack> items, final IItemHandler inventory,
      final BiPredicate<ItemStack, ItemStack> matches, @Nullable final Consumer<ItemStack> overflow)
    {
        if (items.isEmpty() || inventory == null) return;
        List<ItemStack> returns = null;
        final int slots = inventory.getSlots();
        for (int index = 0; index < items.size(); ++index)
        {
            final ItemStack required = items.get(index);
            if (required.isEmpty()) continue;
            int remaining = required.getCount();
            for (int slot = 0; slot < slots && remaining > 0; ++slot)
            {
                final ItemStack contents = inventory.getStackInSlot(slot);
                if (contents.isEmpty() || !matches.test(required, contents)) continue;
                final ItemStack taken = inventory.extractItem(slot, remaining, false);
                if (taken.isEmpty()) continue;
                remaining -= taken.getCount();
                final ItemStack container = taken.getRecipeRemainder();
                if (!container.isEmpty())
                {
                    if (returns == null) returns = new ArrayList<>();
                    returns.add(taken.getCount() == 1 ? container : container.copyWithCount(container.getCount() * taken.getCount()));
                }
            }
        }
        if (returns != null)
        {
            for (final var stack : returns)
            {
                final var extra = insert(stack, inventory);
                if (!extra.isEmpty() && overflow != null) overflow.accept(extra);
            }
        }
    }
}
