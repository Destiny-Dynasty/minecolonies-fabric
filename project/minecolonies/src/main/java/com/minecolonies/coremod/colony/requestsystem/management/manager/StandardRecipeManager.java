package com.minecolonies.coremod.colony.requestsystem.management.manager;

import java.util.Map;
import java.util.HashMap;
import java.util.LinkedHashMap;
import com.google.common.collect.ImmutableMap;
import com.minecolonies.api.colony.requestsystem.StandardFactoryController;
import com.minecolonies.api.colony.requestsystem.token.IToken;
import com.minecolonies.api.crafting.IRecipeManager;
import com.minecolonies.api.crafting.IRecipeStorage;
import com.minecolonies.api.util.Log;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;

import net.minecraft.nbt.Tag;
import org.jetbrains.annotations.NotNull;

import java.util.HashSet;
import java.util.Set;

public class StandardRecipeManager implements IRecipeManager
{
    /**
     * The Tag to store the recipes to NBT.
     */
    private static final String TAG_RECIPES = "recipes";

    // Multiple dimensions can contain equivalent recipes with different persisted tokens.
    // Look up either token, but use the first one when adding a new copy of the same recipe.
    private final Map<IToken<?>, IRecipeStorage> recipes = new LinkedHashMap<>();
    private final Map<IRecipeStorage, IToken<?>> ids = new HashMap<>();

    /**
     * Immutable cache.
     */
    private ImmutableMap<IToken<?>, IRecipeStorage> cache = null;

    /**
     * The list of recipes marked as used this session
     */
    private final Set<IToken<?>> usedRecipes = new HashSet<>();

    /**
     * If was written to since the last save.
     */
    private boolean dirty = false;

    /**
     * Nbt cache.
     */
    private ListTag nbtCache = null;

    @Override
    public ImmutableMap<IToken<?>, IRecipeStorage> getRecipes()
    {
        if (cache == null)
        {
            cache = ImmutableMap.copyOf(recipes);
        }
        return cache;
    }

    @Override
    public IRecipeStorage getRecipe(final IToken<?> token)
    {
        return recipes.get(token);
    }

    @Override
    public IToken<?> addRecipe(final IRecipeStorage storage)
    {
        final IToken<?> token = storage.getToken();
        if (recipes.putIfAbsent(token, storage) == null)
        {
            ids.putIfAbsent(storage, token);
            cache = null;
            dirty = true;
        }
        else if (!storage.equals(recipes.get(token)))
        {
            throw new IllegalArgumentException("Different recipes share a token " + token);
        }
        registerUse(token);
        return token;
    }

    @Override
    public IToken<?> checkOrAddRecipe(final IRecipeStorage storage)
    {
        final IToken<?> token = getRecipeId(storage);
        if (token == null)
        {
            return addRecipe(storage);
        }
        registerUse(token);
        return token;
    }

    @Override
    public IToken<?> getRecipeId(final IRecipeStorage storage)
    {
        return ids.get(storage);
    }

    @Override
    public void write(@NotNull final CompoundTag compound)
    {
        if (dirty || nbtCache == null)
        {
            final ListTag saved = new ListTag();
            final var factory = StandardFactoryController.getInstance();
            for (final var entry : recipes.entrySet())
            {
                // A manager-only load can precede the first building registering its recipes.
                if (usedRecipes.isEmpty() || usedRecipes.contains(entry.getKey()))
                {
                    saved.add(factory.serialize(entry.getValue()));
                }
            }
            nbtCache = saved;
            dirty = false;
        }
        compound.put(TAG_RECIPES, nbtCache);
    }

    @Override
    public void read(@NotNull final CompoundTag compound)
    {
        final ListTag list = compound.getList(TAG_RECIPES, Tag.TAG_COMPOUND);
        final var factory = StandardFactoryController.getInstance();
        for (int i = 0; i < list.size(); i++)
        {
            final IRecipeStorage recipe = factory.deserialize(list.getCompound(i));
            if (recipe == null || recipe.getCleanedInput().isEmpty())
            {
                continue;
            }
            final var existing = recipes.putIfAbsent(recipe.getToken(), recipe);
            if (existing == null)
            {
                ids.putIfAbsent(recipe, recipe.getToken());
                cache = null;
                dirty = true;
            }
            else if (!existing.equals(recipe))
            {
                Log.getLogger().warn("Conflicting recipe data for token {}, keeping the first definition", recipe.getToken());
            }
        }
    }

    @Override
    public void reset()
    {
        recipes.clear();
        ids.clear();
        usedRecipes.clear();
        cache = null;
        nbtCache = null;
        dirty = false;
    }

    @Override
    public void registerUse(final IToken<?> token)
    {
        if (token != null && usedRecipes.add(token))
        {
            dirty = true;
        }
    }
}
