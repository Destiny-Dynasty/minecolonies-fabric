package com.minecolonies.api.util;

import net.minecraft.world.item.Item;
import java.util.LinkedHashMap;
import com.minecolonies.api.inventory.InventoryCitizen;
import com.google.common.collect.ImmutableList;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * Disease storage class.
 */
public class Disease
{
    /**
     * The name string.
     */
    private final String name;

    /**
     * The rarity modifier.
     */
    private final int rarity;

    /**
     * The cure.
     */
    private final List<ItemStack> cure;

    /**
     * Create a disease.
     *
     * @param name   the name of it.
     * @param rarity its rarity.
     * @param cure   the cure.
     */
    public Disease(final String name, final int rarity, final List<ItemStack> cure)
    {
        this.name = name;
        this.rarity = rarity;
        // Recipes match by item. Repeated entries must not all count the same slot.
        final var ingredients = new LinkedHashMap<Item, ItemStack>();
        for (final ItemStack ingredient : cure)
        {
            if (ingredient.isEmpty()) continue;
            final ItemStack existing = ingredients.get(ingredient.getItem());
            if (existing == null) ingredients.put(ingredient.getItem(), ingredient.copy());
            else existing.grow(ingredient.getCount());
        }
        this.cure = ImmutableList.copyOf(ingredients.values());
    }

    /**
     * Get the name of the disease.
     *
     * @return the name.
     */
    public String getName()
    {
        return name;
    }

    /**
     * Get the rarity modifier of the disease.
     *
     * @return the rarity.
     */
    public int getRarity()
    {
        return rarity;
    }

    /**
     * Get the cure list.
     *
     * @return the cure.
     */
    public List<ItemStack> getCure()
    {
        return cure;
    }

    public static int missing(final InventoryCitizen inventory, final ItemStack ingredient, final int amount)
    {
        int missing = amount;
        for (int slot = 0; slot < inventory.getSlots() && missing > 0; ++slot)
        {
            final ItemStack stack = inventory.getStackInSlot(slot);
            if (ItemStack.isSameItem(stack, ingredient)) missing -= stack.getCount();
        }
        return Math.max(0, missing);
    }

    public boolean hasCure(final InventoryCitizen inventory)
    {
        for (int i = 0; i < cure.size(); ++i)
        {
            final ItemStack ingredient = cure.get(i);
            if (missing(inventory, ingredient, ingredient.getCount()) > 0) return false;
        }
        return !cure.isEmpty();
    }

    /** Validate the whole recipe before removing any medicine on the server thread. */
    public boolean consumeCure(final InventoryCitizen inventory)
    {
        if (!hasCure(inventory)) return false;
        for (final ItemStack ingredient : cure)
        {
            int remaining = ingredient.getCount();
            for (int slot = 0; slot < inventory.getSlots() && remaining > 0; ++slot)
            {
                if (ItemStack.isSameItem(inventory.getStackInSlot(slot), ingredient))
                {
                    remaining -= inventory.extractItem(slot, remaining, false).getCount();
                }
            }
        }
        return true;
    }

    /**
     * The Cure String.
     *
     * @return the cure string.
     */
    public String getCureString()
    {
        final StringBuilder description = new StringBuilder();
        for (final ItemStack ingredient : cure)
        {
            if (description.length() != 0) description.append('+');
            if (ingredient.getCount() > 1) description.append(ingredient.getCount()).append("x ");
            description.append(ingredient.getHoverName().getString());
        }
        return description.toString();
    }
}
