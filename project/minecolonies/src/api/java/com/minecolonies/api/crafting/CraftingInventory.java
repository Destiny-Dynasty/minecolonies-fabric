package com.minecolonies.api.crafting;

import com.minecolonies.api.util.ItemStackUtils;
import com.minecolonies.api.util.Log;
import com.minecolonies.fabric.inventory.IItemHandler;
import com.minecolonies.fabric.inventory.IItemHandlerModifiable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootParams;

import java.util.ArrayList;
import java.util.List;

/**
 * A single craft on the server thread. Plan only the slots touched, accounting for space freed
 * by ingredients and shared by the product, returned containers, tools and loot.
 */
final class CraftingInventory
{
    private final List<IItemHandler> inventories;
    private final List<Slot> changes = new ArrayList<>();
    private boolean brokenTool;

    CraftingInventory(final List<IItemHandler> inventories)
    {
        this.inventories = inventories;
    }

    boolean take(final ItemStorage input, final boolean tool)
    {
        int needed = input.getAmount();
        if (needed <= 0) return false;
        for (final IItemHandler handler : inventories)
        {
            final int end = handler.getSlots();
            for (int i = 0; i < end; ++i)
            {
                final ItemStack stack = handler.getStackInSlot(i);
                if (stack.isEmpty() || !ItemStackUtils.compareItemStacksIgnoreStackSize(stack, input.getItemStack(), false, !input.ignoreNBT())) continue;
                final Slot existing = lookup(handler, i);
                final int reserved = existing == null ? 0 : existing.take;
                if (reserved >= stack.getCount()) continue;
                final int requested = reserved + Math.min(stack.getCount() - reserved, needed);
                final ItemStack offered = handler.extractItem(i, requested, true);
                if (offered.getCount() <= reserved || !ItemStack.isSameItemSameTags(offered, stack)) continue;
                final Slot slot = existing == null ? track(handler, i, stack) : existing;
                slot.take = Math.min(requested, offered.getCount());
                slot.tool |= tool;
                needed -= slot.take - reserved;
                if (needed == 0) return true;
            }
        }
        return false;
    }

    boolean prepareTools(final LootParams context)
    {
        final int size = changes.size();
        for (int i = 0; i < size; ++i)
        {
            final Slot slot = changes.get(i);
            if (!slot.tool) continue;
            final var tool = slot.before.copyWithCount(slot.take);
            if (tool.hurt(1, context.getLevel().random, null))
            {
                brokenTool = true;
                continue;
            }
            // Keep a reusable tool in its original slot when possible.
            final int accepted = offer(slot.handler, slot.index, tool, tool.getCount());
            if (accepted < tool.getCount() && !put(tool.copyWithCount(tool.getCount() - accepted))) return false;
        }
        return true;
    }

    boolean brokeTool()
    {
        return brokenTool;
    }

    boolean put(final ItemStack stack)
    {
        int remaining = stack.getCount();
        if (remaining == 0) return true;
        for (int pass = 0; pass < 2; ++pass)
        {
            for (final IItemHandler handler : inventories)
            {
                final int end = handler.getSlots();
                for (int i = 0; i < end; ++i)
                {
                    final var current = handler.getStackInSlot(i);
                    if (pass == 0 && (current.isEmpty() || !ItemStack.isSameItemSameTags(current, stack))) continue;
                    remaining -= offer(handler, i, stack, remaining);
                    if (remaining == 0) return true;
                }
            }
        }
        return false;
    }

    private int offer(final IItemHandler handler, final int i, final ItemStack output, final int remaining)
    {
        final Slot slot = lookup(handler, i);
        final ItemStack before = slot == null ? handler.getStackInSlot(i) : slot.before;
        final int taken = slot == null ? 0 : slot.take;
        final int reserved = slot == null ? 0 : slot.put.getCount();
        final int left = before.getCount() - taken;
        if (left > 0 && !ItemStack.isSameItemSameTags(before, output)) return 0;
        if (reserved > 0 && !ItemStack.isSameItemSameTags(slot.put, output)) return 0;
        final int capacity = Math.min(handler.getSlotLimit(i), output.getMaxStackSize()) - left;
        if (capacity <= reserved || !handler.isItemValid(i, output)) return 0;
        int total = reserved + Math.min(remaining, capacity - reserved);
        if (taken == 0)
        {
            // A still-occupied slot cannot simulate insertion until its input is removed.
            final ItemStack rest = handler.insertItem(i, output.copyWithCount(total), true);
            total -= rest.getCount();
            if (total <= reserved) return 0;
        }
        final Slot target = slot == null ? track(handler, i, before) : slot;
        target.put = output.copyWithCount(total);
        return total - reserved;
    }

    private Slot lookup(final IItemHandler handler, final int index)
    {
        for (int i = 0; i < changes.size(); ++i)
        {
            final var slot = changes.get(i);
            if (slot.index == index && slot.handler == handler) return slot;
        }
        return null;
    }

    private Slot track(final IItemHandler handler, final int index, final ItemStack stack)
    {
        final var slot = new Slot(handler, index, stack.copy());
        changes.add(slot);
        return slot;
    }

    boolean commit()
    {
        int attempted = 0;
        boolean committed = false;
        try
        {
            for (final Slot slot : changes)
            {
                if (!ItemStack.matches(slot.before, slot.handler.getStackInSlot(slot.index))) return false;
                ++attempted;
                if (slot.take > 0)
                {
                    final var extracted = slot.handler.extractItem(slot.index, slot.take, false);
                    if (extracted.getCount() != slot.take || !ItemStack.isSameItemSameTags(extracted, slot.before)) return false;
                }
            }
            for (final Slot slot : changes)
            {
                if (!slot.put.isEmpty() && !slot.handler.insertItem(slot.index, slot.put, false).isEmpty()) return false;
            }
            committed = true;
            return true;
        }
        finally
        {
            if (!committed)
            {
                while (attempted > 0) changes.get(--attempted).restore();
            }
        }
    }

    private static final class Slot
    {
        private final IItemHandler handler;
        private final int index;
        private final ItemStack before;
        private int take;
        private boolean tool;
        private ItemStack put = ItemStack.EMPTY;

        private Slot(final IItemHandler handler, final int index, final ItemStack before)
        {
            this.handler = handler;
            this.index = index;
            this.before = before;
        }

        private void restore()
        {
            ItemStack current = handler.getStackInSlot(index);
            if (ItemStack.matches(current, before)) return;
            if (handler instanceof IItemHandlerModifiable modifiable)
            {
                modifiable.setStackInSlot(index, before);
                current = handler.getStackInSlot(index);
                if (ItemStack.matches(current, before)) return;
            }
            if (!current.isEmpty())
            {
                final int extra = current.getCount() - (ItemStack.isSameItemSameTags(current, before) ? before.getCount() : 0);
                if (extra > 0) handler.extractItem(index, extra, false);
            }
            final int missing = before.getCount() - handler.getStackInSlot(index).getCount();
            if (missing > 0) handler.insertItem(index, before.copyWithCount(missing), false);
            if (!ItemStack.matches(handler.getStackInSlot(index), before))
            {
                Log.getLogger().error("Inventory {} rejected rollback of crafting slot {}", handler.getClass().getName(), index);
            }
        }
    }
}
