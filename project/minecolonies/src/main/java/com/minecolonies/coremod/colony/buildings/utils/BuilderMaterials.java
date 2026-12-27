package com.minecolonies.coremod.colony.buildings.utils;

import com.minecolonies.api.util.ItemStackUtils;
import com.minecolonies.fabric.inventory.IItemHandler;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The ordered material list of one job or client view. Only stacks of the same item need NBT comparisons. */
public final class BuilderMaterials
{
    private final Map<String, BuildingBuilderResource> byId = new LinkedHashMap<>();
    private final Map<String, BuildingBuilderResource> view = Collections.unmodifiableMap(byId);
    private final Map<Item, List<BuildingBuilderResource>> byItem = new IdentityHashMap<>();

    public Map<String, BuildingBuilderResource> view()
    {
        return view;
    }

    @Nullable
    public BuildingBuilderResource find(final ItemStack stack)
    {
        final var matches = byItem.get(stack.getItem());
        if (matches != null)
        {
            for (int i = 0; i < matches.size(); i++)
            {
                final var material = matches.get(i);
                if (ItemStack.isSameItemSameTags(stack, material.getItemStack())) return material;
            }
        }
        return null;
    }

    /** Keep the original keys for scrolls and integrations, resolving hash collisions without merging distinct stacks. */
    public BuildingBuilderResource add(final ItemStack stack, final int amount, final int available)
    {
        final BuildingBuilderResource resource = new BuildingBuilderResource(stack, amount, available);
        final String base = stack.getDescriptionId() + "-" + (stack.hasTag() ? stack.getTag().hashCode() : 0);
        String key = base;
        for (int n = 1; byId.containsKey(key); n++) key = base + "#" + n;
        resource.setIdentifier(key);
        byId.put(key, resource);
        byItem.computeIfAbsent(stack.getItem(), ignored -> new ArrayList<>(1)).add(resource);
        return resource;
    }

    public void remove(final BuildingBuilderResource material)
    {
        if (byId.get(material.getIdentifier()) != material) return;
        byId.remove(material.getIdentifier());
        final var matches = byItem.get(material.getItem());
        for (int i = 0; i < matches.size(); i++)
        {
            if (matches.get(i) == material)
            {
                matches.remove(i);
                break;
            }
        }
        if (matches.isEmpty()) byItem.remove(material.getItem());
    }

    public void clear()
    {
        byId.clear();
        byItem.clear();
    }

    /** Add one inventory to the current availability. Keep the configured partial-NBT matching rules. */
    public void count(@Nullable final IItemHandler inventory, final boolean player)
    {
        if (inventory == null || byItem.isEmpty()) return;
        for (int slot = 0, size = inventory.getSlots(); slot < size; slot++)
        {
            final ItemStack stack = inventory.getStackInSlot(slot);
            if (stack.isEmpty()) continue;
            final var matches = byItem.get(stack.getItem());
            if (matches == null) continue;
            for (int i = 0; i < matches.size(); ++i)
            {
                final var material = matches.get(i);
                if (!ItemStackUtils.compareItemStacksIgnoreStackSize(stack, material.getItemStack(), true, true)) continue;
                if (player) material.setPlayerAmount(material.getPlayerAmount() + stack.getCount());
                else material.addAvailable(stack.getCount());
            }
        }
    }

    public void addDelivery(final ItemStack stack)
    {
        final var matches = byItem.get(stack.getItem());
        if (matches == null) return;
        for (int i = 0; i < matches.size(); ++i)
        {
            final var material = matches.get(i);
            if (ItemStackUtils.compareItemStacksIgnoreStackSize(material.getItemStack(), stack, false, false))
            {
                material.setAmountInDelivery(material.getAmountInDelivery() + stack.getCount());
            }
        }
    }
}
