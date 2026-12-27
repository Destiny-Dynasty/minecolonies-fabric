package com.minecolonies.coremod.colony.crafting;

import com.google.gson.JsonObject;
import com.minecolonies.api.colony.buildings.modules.ICraftingBuildingModule;
import com.minecolonies.api.colony.buildings.registry.BuildingEntry;
import com.minecolonies.api.colony.requestsystem.StandardFactoryController;
import com.minecolonies.api.crafting.ItemStorage;
import com.minecolonies.api.loot.ModLootTables;
import com.minecolonies.api.util.Log;
import com.minecolonies.coremod.Network;
import com.minecolonies.coremod.colony.buildings.modules.AnimalHerdingModule;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.loot.LootDataManager;
import com.minecolonies.fabric.common.MinecraftForge;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.*;

/**
 * Manager class for tracking Custom recipes during load and use
 * This class is a singleton
 */
public class CustomRecipeManager
{
    /**
     * The internal static instance of the singleton
     */
    private final static CustomRecipeManager instance = new CustomRecipeManager();

    /**
     * The map of loaded recipes by crafter.
     */
    private final Map<String, Map<ResourceLocation, CustomRecipe>> recipeMap = new HashMap<>();

    private final Set<ResourceLocation> removedRecipes = new HashSet<>();
    private volatile RecipeIndex index;

    private record RecipeIndex(Map<String, Map<ResourceLocation, CustomRecipe>> recipes,
                               Map<String, Set<CustomRecipe>> byWorker,
                               Map<Item, List<CustomRecipe>> byItem) {}

    /**
     * The collection of related loot table drops (for informational purposes, not loot gen).
     */
    private final Map<ResourceLocation, List<LootTableAnalyzer.LootDrop>> lootTables = new HashMap<>();

    /**
     * The collection of recipe templates, pending tag loading.
     */
    private final Map<ResourceLocation, JsonObject> recipeTemplates = new HashMap<>();

    @com.google.common.annotations.VisibleForTesting
    public CustomRecipeManager()
    {
    }

    /**
     * Get the singleton instance of this class
     *
     * @return
     */
    public static CustomRecipeManager getInstance()
    {
        return instance;
    }

    /**
     * Add recipe to manager.
     * @param recipe the recipe to add
     */
    public synchronized void addRecipe(@NotNull final CustomRecipe recipe)
    {
        recipeMap.computeIfAbsent(recipe.getCrafter(), key -> new HashMap<>()).put(recipe.getRecipeId(), recipe);
        index = null;
    }

    /**
     * Remove recipe
     * @param toRemove
     */
    public synchronized void removeRecipe(@NotNull final ResourceLocation toRemove)
    {
        removedRecipes.add(toRemove);
        index = null;
    }

    /**
     * Temporarily stores a recipe template while waiting for the tags to finish loading.
     * @param id           the resource id of the template.
     * @param templateJson the template content.
     */
    public void addRecipeTemplate(@NotNull final ResourceLocation id,
                                  @NotNull final JsonObject templateJson)
    {
        recipeTemplates.put(id, templateJson);
    }

    /**
     * Reset the entire recipe map.
     * Should be run on Data Pack Reloads, to avoid transferring settings from another world.
     */
    public synchronized void reset()
    {
        recipeMap.clear();
        lootTables.clear();
        removedRecipes.clear();
        recipeTemplates.clear();
        index = null;
    }

    /**
     * Get all of the custom recipes that apply to a particular crafter
     * @param crafter
     * @return
     */
    public Set<CustomRecipe> getRecipes(@NotNull final String crafter)
    {
        return recipes().byWorker.getOrDefault(crafter, Collections.emptySet());
    }

    /**
     * The complete list of custom recipes, by crafter.
     */
    public Map<String, Map<ResourceLocation, CustomRecipe>> getAllRecipes()
    {
        return recipes().recipes;
    }

    /**
     * Get the custom recipes for an item, or an empty list if no matching recipe exists.
     * @param item     An individual item to search for recipes.
     * @return  A list of custom recipes with that output.
     */
    public List<CustomRecipe> getRecipeByOutput(final Item item)
    {
        return recipes().byItem.getOrDefault(item, List.of());
    }

    /**
     * Gets the custom recipes for an ItemStack, including comparing count and tags, or an empty list if no matching recipe exists.
     * @param itemStack An ItemStack to search for recipes.
     * @return  A list of custom recipes with that output.
     */
    public List<CustomRecipe> getRecipeByOutput(final ItemStack itemStack)
    {
        return matchingOutputs(itemStack.getItem(), output -> ItemStack.matches(output, itemStack));
    }

    /**
     * Gets the custom recipes for an ItemStorage, optionally including comparing count, damage, and NBT, or an empty list if no matching recipe exists.
     * @param itemStorage An ItemStorage to search for recipes.
     * @return  A list of custom recipes with that output.
     */
    public List<CustomRecipe> getRecipeByOutput(final ItemStorage itemStorage)
    {
        return matchingOutputs(itemStorage.getItem(), output -> itemStorage.equals(new ItemStorage(output)));
    }

    /**
     * Gets the loot drops (if any) associated with a particular recipe.  These are just
     * informational and shouldn't be used to actually generate loot.
     * @param lootTableId The loot table id of the recipe.
     * @return The loot drops.
     */
    @NotNull
    public List<LootTableAnalyzer.LootDrop> getLootDrops(@Nullable final ResourceLocation lootTableId)
    {
        if (lootTableId == null) return Collections.emptyList();

        return lootTables.getOrDefault(lootTableId, Collections.emptyList());
    }

    private List<CustomRecipe> matchingOutputs(final Item item, final java.util.function.Predicate<ItemStack> matches)
    {
        final List<CustomRecipe> results = new ArrayList<>();
        for (final CustomRecipe recipe : getRecipeByOutput(item))
        {
            if (matches.test(recipe.getPrimaryOutput()) || recipe.getAltOutputs().stream().anyMatch(matches))
            {
                results.add(recipe);
            }
        }
        return results;
    }

    private RecipeIndex recipes()
    {
        final RecipeIndex current = index;
        return current == null ? buildIndex() : current;
    }

    // Publish one immutable view for tooltips, recipe viewers, worker ticks and the network.
    // A removal can target a template which is expanded only after tags have loaded.
    private synchronized RecipeIndex buildIndex()
    {
        if (index != null) return index;
        final Map<String, Map<ResourceLocation, CustomRecipe>> all = new HashMap<>();
        final Map<String, Set<CustomRecipe>> workers = new HashMap<>();
        final Map<Item, List<CustomRecipe>> items = new IdentityHashMap<>();
        for (final var entry : recipeMap.entrySet())
        {
            final Map<ResourceLocation, CustomRecipe> visible = new HashMap<>(entry.getValue());
            if (!removedRecipes.isEmpty()) visible.keySet().removeAll(removedRecipes);
            all.put(entry.getKey(), Collections.unmodifiableMap(visible));
            workers.put(entry.getKey(), Collections.unmodifiableSet(new LinkedHashSet<>(visible.values())));
            for (final var recipe : visible.values())
            {
                addOutput(items, recipe.getPrimaryOutput(), recipe);
                for (final ItemStack stack : recipe.getAltOutputs()) addOutput(items, stack, recipe);
            }
        }
        items.replaceAll((item, recipes) -> List.copyOf(recipes));
        index = new RecipeIndex(Collections.unmodifiableMap(all), workers, items);
        return index;
    }

    private static void addOutput(final Map<Item, List<CustomRecipe>> items, final ItemStack stack, final CustomRecipe recipe)
    {
        final var recipes = items.computeIfAbsent(stack.getItem(), key -> new ArrayList<>());
        if (recipes.isEmpty() || recipes.get(recipes.size() - 1) != recipe) recipes.add(recipe);
    }

    /**
     * Expand templates after tag binding.
     */
    public synchronized void resolveTemplates()
    {
        for (final Map.Entry<ResourceLocation, JsonObject> templateEntry : recipeTemplates.entrySet())
        {
            try
            {
                for (final CustomRecipe recipe : CustomRecipe.parseTemplate(templateEntry.getKey(), templateEntry.getValue()))
                {
                    addRecipe(recipe);
                }
            }
            catch (final Exception e)
            {
                Log.getLogger().error("Error parsing crafterrecipe template " + templateEntry.getKey().toString(), e);
            }
        }

        recipeTemplates.clear();
        index = null;
    }

    /**
     * Analyses and builds an approximate list of possible loot drops from registered recipes.
     * @param lootTableManager the loot table manager
     */
    public void buildLootData(@NotNull final LootDataManager lootTableManager,
                              @NotNull final Level level)
    {
        final List<Animal> animals = RecipeAnalyzer.createAnimals(level);

        final Set<ResourceLocation> lootIds = new LinkedHashSet<>();
        for (final Map<ResourceLocation, CustomRecipe> recipes : getAllRecipes().values())
        {
            for (final CustomRecipe recipe : recipes.values())
            {
                final ResourceLocation lootTable = recipe.getLootTable();
                if (lootTable != null)
                {
                    lootIds.add(lootTable);
                }
            }
        }

        for (final String producerKey : BuildingEntry.getALlModuleProducers().keySet())
        {
            final var module = BuildingEntry.produceModuleWithoutBuilding(producerKey);

            if (module == null)
            {
                continue;
            }

            if (module instanceof AnimalHerdingModule herding)
            {
                for (final Animal animal : animals)
                {
                    if (herding.isCompatible(animal))
                    {
                        lootIds.addAll(herding.getLootTables(animal));
                    }
                }
            }
            else if (module instanceof ICraftingBuildingModule crafting)
            {
                lootIds.addAll(crafting.getAdditionalLootTables());
            }
        }

        lootIds.add(ModLootTables.FISHING);
        lootIds.addAll(ModLootTables.FISHERMAN_BONUS.values());

        lootTables.clear();
        for (final ResourceLocation id : lootIds)
        {
            if (id != null) lootTables.put(id, LootTableAnalyzer.toDrops(lootTableManager, id));
        }
    }

    /**
     * Sends relevant Custom Recipes loaded from the Custom Recipe Manager to the client.
     * @param player the player to send the new data to.
     */
    public void sendCustomRecipeManagerPackets(final ServerPlayer player)
    {
        sendCustomRecipeManagerPackets(java.util.List.of(player));
    }

    public void sendCustomRecipeManagerPackets(final java.util.Collection<ServerPlayer> recipients)
    {
        if (!recipients.isEmpty()) Network.getNetwork().sendToPlayers(new CustomRecipeManagerMessage(this::serializeNetworkData), recipients);
    }

    /**
     * Serializes a partial assembly of Custom Recipes.
     * This version sends the full Custom Recipe Manager.
     * @param recipeMgrFriendlyByteBuf packet buffer to encode the data into.
     */
    private void serializeNetworkData(final FriendlyByteBuf recipeMgrFriendlyByteBuf)
    {
        // Custom Recipe Manager packets can potentially get very large, and individual CompoundTags can not be parsed if they exceed 2MB.
        // For safety with arbitrary data packs (or sets of data packs), we can not wrap the entire CustomRecipeManager into single ListNBT.
        // Including all recipes in transfer results in total transfer size around ~670KB for just Minecolonies + Structurize recipes.
        // See CustomRecipeFactory.serialize for last tested numbers and more precise breakdown.
        final var available = getAllRecipes();
        recipeMgrFriendlyByteBuf.writeVarInt(available.size());
        for (Map.Entry<String, Map<ResourceLocation, CustomRecipe>> crafter : available.entrySet())
        {
            recipeMgrFriendlyByteBuf.writeVarInt(crafter.getValue().size());
            for (CustomRecipe recipe : crafter.getValue().values())
            {
                StandardFactoryController.getInstance().serialize(recipeMgrFriendlyByteBuf, recipe);
                //// NBT-based serialization for debugging/diagnosis only, as total packet size can be /very/ large.
            }
        }

        recipeMgrFriendlyByteBuf.writeVarInt(lootTables.size());
        for (final Map.Entry<ResourceLocation, List<LootTableAnalyzer.LootDrop>> lootEntry : lootTables.entrySet())
        {
            recipeMgrFriendlyByteBuf.writeResourceLocation(lootEntry.getKey());
            recipeMgrFriendlyByteBuf.writeVarInt(lootEntry.getValue().size());
            for (final LootTableAnalyzer.LootDrop drop : lootEntry.getValue())
            {
                drop.serialize(recipeMgrFriendlyByteBuf);
            }
        }
    }

    /**
     * Ingests the custom recipes packet, and applies it to the recipe manager.
     * @param buff packet buffer containing the received data.
     */
    public void handleCustomRecipeManagerMessage(final FriendlyByteBuf buff)
    {
        reset();

        for (int crafterNum = buff.readVarInt(); crafterNum > 0; crafterNum--)
        {
            for (int recipeNum = buff.readVarInt(); recipeNum > 0; recipeNum--)
            {
                addRecipe(StandardFactoryController.getInstance().deserialize(buff));
                //// NBT-based serialization for debugging/diagnostics only, as total packet size can be very large.
            }
        }

        for (int lootNum = buff.readVarInt(); lootNum > 0; --lootNum)
        {
            final ResourceLocation id = buff.readResourceLocation();
            int count = buff.readVarInt();
            final List<LootTableAnalyzer.LootDrop> drops = new ArrayList<>(count);
            for (; count > 0; --count)
            {
                drops.add(LootTableAnalyzer.LootDrop.deserialize(buff));
            }
            lootTables.put(id, drops);
        }

        MinecraftForge.EVENT_BUS.post(new CustomRecipesReloadedEvent());
    }
}
