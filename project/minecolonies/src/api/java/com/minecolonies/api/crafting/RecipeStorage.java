package com.minecolonies.api.crafting;

import com.ldtteam.structurize.items.ModItems;
import com.minecolonies.api.MinecoloniesAPIProxy;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.requestsystem.StandardFactoryController;
import com.minecolonies.api.colony.requestsystem.token.IToken;
import com.minecolonies.api.crafting.registry.RecipeTypeEntry;
import com.minecolonies.api.entity.citizen.AbstractEntityCitizen;
import com.minecolonies.api.util.InventoryUtils;
import com.minecolonies.api.util.ItemStackUtils;
import com.minecolonies.api.util.constant.IToolType;
import com.minecolonies.api.util.constant.TypeConstants;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSet;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.InteractionHand;
import net.minecraft.resources.ResourceLocation;
import com.minecolonies.fabric.inventory.IItemHandler;
import com.minecolonies.fabric.registry.FabricRegistry;
import org.jetbrains.annotations.NotNull;

import java.util.*;
import java.util.function.Predicate;

/**
 * Class used to represent a recipe in minecolonies.
 */
public class RecipeStorage implements IRecipeStorage
{

    /**
     * Type of storage this recipe represents
     */
    private final AbstractRecipeType<IRecipeStorage> recipeType;

    /**
     * Where this recipe came from
     * For custom recipes, it's the id of the recipe
     */
    private final ResourceLocation recipeSource;

    /**
     * Input required for the recipe.
     */
    @NotNull
    private final List<ItemStorage> input;

    @NotNull
    private final List<ItemStorage> cleanedInput;

    /**
     * Primary output generated for the recipe.
     */
    @NotNull
    private final ItemStack primaryOutput;
    private RecipeStorage[] classicVariants;

    /**
     * Alternate output generated for the recipe.
     */
    @NotNull
    private final List<ItemStack> alternateOutputs;

    /**
     * Secondary outputs generated for the recipe.
     */
    @NotNull
    private final List<ItemStack> secondaryOutputs;

    /**
     * Tools damaged by the recipe.
     */
    @NotNull
    private final List<ItemStack> tools;
    private final List<ItemStack> toolsAndSecondaryOutputs;

    /**
     * The intermediate required for the recipe (e.g furnace).
     */
    private final Block intermediate;

    /**
     * Grid size required for the recipe.
     */
    private final int gridSize;

    /**
     * The token of the RecipeStorage.
     */
    private final IToken<?> token;

    /**
     * The Resource location of the Loot Table to use for possible outputs
     */
    private final ResourceLocation lootTable;

    /**
     * The tool required to craft this recipe (in addition to any in the recipe itself)
     */
    private final IToolType requiredTool;

    /**
     * The hash cache
     */
    private int hash = 0;

    /**
     * The loot parameter set definition
     */
    public static final LootContextParamSet recipeLootParameters = (new LootContextParamSet.Builder())
                .required(LootContextParams.ORIGIN)
                .required(LootContextParams.THIS_ENTITY)
                .required(LootContextParams.TOOL)
                .optional(LootContextParams.DAMAGE_SOURCE)
                .optional(LootContextParams.KILLER_ENTITY)
                .optional(LootContextParams.DIRECT_KILLER_ENTITY)
                .build();

    /**
     * Create an instance of the recipe storage.
     *
     * @param token         the token of the storage.
     * @param input         the list of input items (required for the recipe).
     * @param gridSize      the required grid size to make it.
     * @param primaryOutput the primary output of the recipe.
     * @param intermediate  the intermediate to use (e.g furnace).
     * @param source        the source of this recipe (ie: minecolonies:crafter/recipename, "player name", "improvement", etc)
     * @param type          What type of recipe this is. (ie: minecolonies:classic)
     * @param altOutputs    List of alternate outputs for a multi-output recipe
     * @param secOutputs    List of secondary outputs for a recipe. this includes containers, etc. 
     * @param lootTable     Loot table to use for possible alternate outputs
     * @param requiredTool  the tool needed to craft (in addition to anything in the recipe itself)
     */
    public RecipeStorage(final IToken<?> token, final List<ItemStorage> input, final int gridSize, @NotNull final ItemStack primaryOutput, final Block intermediate, final ResourceLocation source, final ResourceLocation type, final List<ItemStack> altOutputs, final List<ItemStack> secOutputs, final ResourceLocation lootTable, final IToolType requiredTool)
    {
        this.input = List.copyOf(input);
        this.cleanedInput = List.copyOf(calculateCleanedInput());
        this.primaryOutput = primaryOutput;
        this.alternateOutputs = altOutputs != null ? List.copyOf(altOutputs) : List.of();
        final List<ItemStack> returns;
        if (secOutputs == null || secOutputs.isEmpty())
        {
            returns = calculateSecondaryOutputs();
        }
        else
        {
            returns = new ArrayList<>(secOutputs.size());
            for (final ItemStack stack : secOutputs)
            {
                if (!stack.isEmpty() && !stack.is(ModItems.buildTool.get())) returns.add(stack);
            }
        }
        final List<ItemStack> reusable = new ArrayList<>();
        if (!returns.isEmpty()) extractTools(returns, reusable);
        this.tools = List.copyOf(reusable);
        this.secondaryOutputs = List.copyOf(returns);
        if (tools.isEmpty()) toolsAndSecondaryOutputs = secondaryOutputs;
        else if (secondaryOutputs.isEmpty()) toolsAndSecondaryOutputs = tools;
        else
        {
            reusable.addAll(returns);
            toolsAndSecondaryOutputs = List.copyOf(reusable);
        }
        this.gridSize = gridSize;
        this.intermediate = intermediate == null ? Blocks.AIR : intermediate;
        this.token = token;
        this.recipeSource = source;
        FabricRegistry<RecipeTypeEntry> recipeTypes = MinecoloniesAPIProxy.getInstance().getRecipeTypeRegistry();
        if(type != null && recipeTypes.containsKey(type))
        {
            this.recipeType = recipeTypes.getValue(type).getHandlerProducer().apply(this);
        }
        else
        {
            this.recipeType = recipeTypes.getValue(recipeTypes.getDefaultKey()).getHandlerProducer().apply(this);
        }

        this.lootTable = lootTable;
        this.requiredTool = requiredTool;
    }

    @Override
    public List<ItemStorage> getInput()
    {
        return new ArrayList<>(input);
    }

    @NotNull
    @Override
    public List<ItemStorage> getCleanedInput()
    {
        return this.cleanedInput;
    }

    /**
     * Calculate a compressed input list from the ingredients.
     * @return a compressed and immutable list.
     */
    private List<ImmutableItemStorage> calculateCleanedInput()
    {
        final List<ItemStorage> items = new ArrayList<>();

        for (final ItemStorage inputItem : input)
        {
            if (inputItem.isEmpty() || inputItem.getItem() == ModItems.buildTool.get())
            {
                continue;
            }

            ItemStorage storage = inputItem.copy();
            final int index = items.indexOf(storage);
            if (index >= 0)
            {
                ItemStorage tempStorage = items.remove(index);
                tempStorage.setAmount(tempStorage.getAmount() + storage.getAmount());
                if(!tempStorage.matchDefinitionEquals(storage))
                {
                    int amount = tempStorage.getAmount();
                    tempStorage = new ItemStorage(tempStorage.getItemStack(), tempStorage.ignoreDamageValue() || storage.ignoreDamageValue(), tempStorage.ignoreNBT() || storage.ignoreNBT());
                    tempStorage.setAmount(amount);
                }
                storage = tempStorage;
            }
            items.add(storage);
        }

        final List<ImmutableItemStorage> immutableItems = new ArrayList<>();
        for (final ItemStorage storage : items)
        {
            immutableItems.add(new ImmutableItemStorage(storage));
        }
        return immutableItems;
    }

    /**
     * Calculate secondary stacks if they aren't provided. 
     * @return the list of secondary outputs
     */
    private List<ItemStack> calculateSecondaryOutputs()
    {
        final List<ItemStack> secondaryStacks = new ArrayList<>();
        for (final ItemStorage inputItem : input)
        {
            if (inputItem.getItem() == ModItems.buildTool.get())
            {
                continue;
            }

            final ItemStack container = ItemStackUtils.getCraftingRemainingItem(inputItem.getItemStack());
            if (!ItemStackUtils.isEmpty(container))
            {
                container.setCount(inputItem.getAmount());
                secondaryStacks.add(container);
            }
        }
        return secondaryStacks;
    }

    /**
     * Calculate tools from comparing inputs and outputs. 
     */
    private void extractTools(final List<ItemStack> returns, final List<ItemStack> reusable)
    {
        for (final ItemStorage item : cleanedInput)
        {
            if (!item.getItemStack().isDamageableItem()) continue;
            for (int index = 0; index < returns.size(); ++index)
            {
                final ItemStack result = returns.get(index);
                if (result.isDamageableItem() && IRecipeStorage.matchesIngredient(item, result, true))
                {
                    reusable.add(returns.remove(index));
                    break;
                }
            }
        }
    }

    @NotNull
    @Override
    public ItemStack getPrimaryOutput()
    {
        return primaryOutput;
    }

    @Override
    public int getGridSize()
    {
        return gridSize;
    }

    @Override
    public Block getIntermediate()
    {
        return this.intermediate;
    }

    @Override
    public boolean canFullFillRecipe(final int qty, final Map<ItemStorage, Integer> existingRequirements, @NotNull final IItemHandler... inventories)
    {
        final List<IItemHandler> handlers = Arrays.asList(inventories);
        for (final ItemStorage storage : cleanedInput)
        {
            final boolean tool = isCraftingTool(storage);
            final Predicate<ItemStack> matches = stack -> IRecipeStorage.matchesIngredient(storage, stack, tool);
            final int availableCount = InventoryUtils.getItemCountInItemHandlers(handlers, matches);
            if (!canFulfillItemStorage(qty, existingRequirements, availableCount, storage))
            {
                return false;
            }
        }
        return true;
    }

    @Override
    public boolean canFullFillRecipe(final int qty, final Map<ItemStorage, Integer> existingRequirements, @NotNull final List<IItemHandler> citizen, @NotNull final IBuilding building)
    {
        final List<ItemStorage> items = getCleanedInput();

        for (final ItemStorage storage : items)
        {
            final boolean tool = isCraftingTool(storage);
            final Predicate<ItemStack> matches = stack -> IRecipeStorage.matchesIngredient(storage, stack, tool);
            final int availableCount = InventoryUtils.getItemCountInItemHandlers(citizen, matches)
              + (tool ? InventoryUtils.getCountFromBuilding(building, matches) : InventoryUtils.getCountFromBuilding(building, storage));
            if (!canFulfillItemStorage(qty, existingRequirements, availableCount, storage))
            {
                return false;
            }
        }
        return true;
    }

    /**
     * Check if the available qty matches the quantity we need.
     * @param qty the number of recipe iterations.
     * @param existingRequirements the existing requirements to skip.
     * @param availableCount the available count.
     * @param storage the storage to check.
     * @return true if can fulfill, else false.
     */
    private boolean canFulfillItemStorage(final int qty, final Map<ItemStorage, Integer> existingRequirements, int availableCount, final ItemStorage storage)
    {
        final ItemStack stack = storage.getItemStack();
        final boolean reused = ItemStackUtils.compareItemStackListIgnoreStackSize(secondaryOutputs, stack, false, !storage.ignoreNBT())
          || isCraftingTool(storage);
        final long needed = (long) storage.getAmount() * (reused ? 1 : qty);
        return availableCount >= needed + existingRequirements.getOrDefault(storage, 0);
    }

    @Override
    public boolean equals(final Object o)
    {
        if (this == o)
        {
            return true;
        }
        if (!(o instanceof RecipeStorage))
        {
            return false;
        }

        final RecipeStorage that = (RecipeStorage) o;

        if (gridSize != that.gridSize
              || primaryOutput.getCount() != that.primaryOutput.getCount()
              || cleanedInput.size() != that.cleanedInput.size()
              || alternateOutputs.size() != that.alternateOutputs.size()
              || secondaryOutputs.size() != that.secondaryOutputs.size()
              || requiredTool != that.requiredTool
              || tools.size() != that.tools.size()
              || !Objects.equals(this.recipeSource, that.recipeSource)
              || !Objects.equals(this.lootTable, that.lootTable)
              || !this.recipeType.getId().equals(that.recipeType.getId())
              || !ItemStackUtils.compareItemStacksIgnoreStackSize(primaryOutput, that.primaryOutput, false, true))
        {
            return false;
        }

        for (int i = 0; i < cleanedInput.size(); i++)
        {
            if(!cleanedInput.get(i).equals(that.cleanedInput.get(i)) || !cleanedInput.get(i).matchDefinitionEquals(that.cleanedInput.get(i)) || cleanedInput.get(i).getAmount() != that.cleanedInput.get(i).getAmount())
            {
                return false;
            }
        }

        for(int i = 0; i< alternateOutputs.size(); i++)
        {
            final ItemStack left = alternateOutputs.get(i);
            final ItemStack right = that.alternateOutputs.get(i);
            if(!ItemStackUtils.compareItemStacksIgnoreStackSize(left, right, false, true) || left.getCount() != right.getCount())
            {
                return false;
            }
        }

        for (int i = 0; i < secondaryOutputs.size(); i++)
        {
            final ItemStack left = secondaryOutputs.get(i);
            final ItemStack right = that.secondaryOutputs.get(i);
            if (!ItemStackUtils.compareItemStacksIgnoreStackSize(left, right, false, true) || left.getCount() != right.getCount())
            {
                return false;
            }
        }

        for (int i = 0; i < tools.size(); i++)
        {
            final ItemStack left = tools.get(i);
            final ItemStack right = that.tools.get(i);
            if (!ItemStackUtils.compareItemStacksIgnoreStackSize(left, right, false, true) || left.getCount() != right.getCount())
            {
                return false;
            }
        }

        return Objects.equals(intermediate, that.intermediate);
    }

    @Override
    public int hashCode()
    {
        if (hash == 0)
        {
            int value = cleanedInput.hashCode();
            value = 31 * value + primaryOutput.getItem().hashCode();
            value = 31 * value + primaryOutput.getCount();
            value = 31 * value + intermediate.hashCode();
            value = 31 * value + gridSize;
            value = 31 * value + Objects.hashCode(requiredTool);
            value = 31 * value + Objects.hashCode(recipeSource);
            value = 31 * value + Objects.hashCode(lootTable);
            value = 31 * value + recipeType.getId().hashCode();
            value = hashStacks(value, alternateOutputs);
            value = hashStacks(value, secondaryOutputs);
            hash = hashStacks(value, tools);
        }
        return hash;
    }

    private static int hashStacks(int value, final List<ItemStack> items)
    {
        for (int i = 0; i < items.size(); ++i)
        {
            final var item = items.get(i);
            value = 31 * value + item.getItem().hashCode();
            value = 31 * value + item.getCount();
        }
        return value;
    }


    @Override
    public List<ItemStack> fullfillRecipeAndCopy(final LootParams context, final List<IItemHandler> handlers, final boolean doInsert)
    {
        final CraftingInventory inventory = new CraftingInventory(handlers);
        for (final ItemStorage input : cleanedInput)
        {
            if (!inventory.take(input, isCraftingTool(input))) return null;
        }
        if (!tools.isEmpty() && !inventory.prepareTools(context)) return null;

        final List<ItemStack> results = new ArrayList<>(secondaryOutputs.size() + 1);
        if (!primaryOutput.isEmpty()) results.add(primaryOutput.copy());
        for (final var secondary : secondaryOutputs) results.add(secondary.copy());
        if (lootTable != null)
        {
            // Respect datapack reloads. The level's loot manager already indexes tables by id.
            final var loot = context.getLevel().getServer().getLootData().getLootTable(lootTable);
            results.addAll(loot.getRandomItems(context));
        }
        if (doInsert)
        {
            for (final ItemStack stack : results)
            {
                if (!inventory.put(stack)) return null;
            }
        }
        if (!inventory.commit()) return null;
        if (inventory.brokeTool() && context.getParamOrNull(LootContextParams.THIS_ENTITY) instanceof AbstractEntityCitizen worker)
        {
            worker.broadcastBreakEvent(InteractionHand.MAIN_HAND);
        }
        return Collections.unmodifiableList(results);
    }

    @Override
    public IToken<?> getToken()
    {
        return token;
    }

    @Override
    public RecipeStorage getClassicForMultiOutput(final ItemStack requiredOutput)
    {
        if (requiredOutput == primaryOutput) return classic(0, primaryOutput);
        for (int i = 0; i < alternateOutputs.size(); ++i)
        {
            if (requiredOutput == alternateOutputs.get(i)) return classic(i + 1, requiredOutput);
        }
        // External callers may pass a custom output. Do not retain it in the shared recipe.
        return newClassic(requiredOutput);
    }

    private synchronized RecipeStorage classic(final int index, final ItemStack output)
    {
        if (classicVariants == null) classicVariants = new RecipeStorage[alternateOutputs.size() + 1];
        if (classicVariants[index] == null) classicVariants[index] = newClassic(output);
        return classicVariants[index];
    }

    private RecipeStorage newClassic(final ItemStack output)
    {
        return new RecipeStorage(StandardFactoryController.getInstance().getNewInstance(TypeConstants.ITOKEN),
          input, gridSize, output, intermediate, recipeSource, ModRecipeTypes.CLASSIC_ID, null,
          getCraftingToolsAndSecondaryOutputs(), lootTable, requiredTool);
    }

    @Override
    public RecipeStorage getClassicForMultiOutput(final Predicate<ItemStack> stackPredicate)
    {
        if(!getPrimaryOutput().isEmpty() && stackPredicate.test(getPrimaryOutput()))
        {
            return getClassicForMultiOutput(getPrimaryOutput());
        }

        for(final ItemStack item : alternateOutputs)
        {
            if(stackPredicate.test(item))
            {
                return getClassicForMultiOutput(item);
            }
        }

        return null; 
    }

    @Override
    public AbstractRecipeType<IRecipeStorage> getRecipeType()
    {
        return recipeType;
    }

    @Override
    public ResourceLocation getRecipeSource()
    {
        return recipeSource; 
    }

    @NotNull
    @Override
    public List<ItemStack> getAlternateOutputs()
    {
        return alternateOutputs;
    }

    @NotNull
    @Override
    public List<ItemStack> getCraftingToolsAndSecondaryOutputs()
    {
        return toolsAndSecondaryOutputs;
    }

    @Override
    public ResourceLocation getLootTable()
    {
        return lootTable;
    }

    @NotNull
    @Override
    public IToolType getRequiredTool()
    {
        return this.requiredTool;
    }

    @NotNull
    @Override
    public List<ItemStack> getCraftingTools()
    {
        return tools;
    }

    @NotNull
    @Override
    public List<ItemStack> getSecondaryOutputs()
    {
        return secondaryOutputs;
    }
}
