package com.minecolonies.coremod.colony.buildings.modules;

import com.google.common.collect.ImmutableSet;
import com.minecolonies.api.IMinecoloniesAPI;
import com.minecolonies.api.MinecoloniesAPIProxy;
import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.modules.*;
import com.minecolonies.api.colony.buildings.modules.settings.ISettingKey;
import com.minecolonies.api.colony.buildings.workerbuildings.IWareHouse;
import com.minecolonies.api.colony.jobs.IJob;
import com.minecolonies.api.colony.jobs.registry.JobEntry;
import com.minecolonies.api.colony.requestsystem.StandardFactoryController;
import com.minecolonies.api.colony.requestsystem.manager.IRequestManager;
import com.minecolonies.api.colony.requestsystem.request.IRequest;
import com.minecolonies.api.colony.requestsystem.requestable.IDeliverable;
import com.minecolonies.api.colony.requestsystem.requestable.crafting.PublicCrafting;
import com.minecolonies.api.colony.requestsystem.resolver.IRequestResolver;
import com.minecolonies.api.colony.requestsystem.token.IToken;
import com.minecolonies.api.crafting.*;
import com.minecolonies.api.crafting.registry.CraftingType;
import com.minecolonies.api.entity.citizen.AbstractEntityCitizen;
import com.minecolonies.api.items.ModTags;
import com.minecolonies.api.util.*;
import com.minecolonies.api.util.constant.TypeConstants;
import com.minecolonies.coremod.colony.buildings.AbstractBuilding;
import com.minecolonies.coremod.colony.buildings.modules.settings.CrafterRecipeSetting;
import com.minecolonies.coremod.colony.buildings.modules.settings.SettingKey;
import com.minecolonies.coremod.colony.crafting.CustomRecipe;
import com.minecolonies.coremod.colony.crafting.CustomRecipeManager;
import com.minecolonies.coremod.colony.jobs.AbstractJobCrafter;
import com.minecolonies.coremod.colony.requestsystem.resolvers.PublicWorkerCraftingProductionResolver;
import com.minecolonies.coremod.colony.requestsystem.resolvers.PublicWorkerCraftingRequestResolver;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Tuple;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import com.minecolonies.fabric.inventory.IItemHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import static com.minecolonies.api.research.util.ResearchConstants.RECIPES;
import static com.minecolonies.api.util.constant.BuildingConstants.*;
import static com.minecolonies.api.util.constant.NbtTagConstants.TAG_DISABLED_RECIPES;
import static com.minecolonies.api.util.constant.NbtTagConstants.TAG_RECIPES;
import static com.minecolonies.api.util.constant.TagConstants.CRAFTING_REDUCEABLE;
import static com.minecolonies.api.util.constant.TranslationConstants.RECIPE_IMPROVED;

/**
 * Basic implementation of a crafting module.
 *
 * Typically you should not directly extend this module; instead you should extend one of the
 * "policy classes" (inner classes) to specify the type of crafting supported.  The policy
 * classes don't provide any "real" implementation, they just configure this one.
 */
public abstract class AbstractCraftingBuildingModule extends AbstractBuildingModule implements ICraftingBuildingModule, IPersistentModule, ICreatesResolversModule, IHasRequiredItemsModule, ITickingModule
{
    /**
     * The recipemode of the crafter (either priority based, or warehouse stock baseD).
     */
    public static final ISettingKey<CrafterRecipeSetting> RECIPE_MODE = new SettingKey<>(CrafterRecipeSetting.class, new ResourceLocation(com.minecolonies.api.util.constant.Constants.MOD_ID, "recipemode"));

    /**
     * The base chance for a recipe to be improved. This is modified by worker skill and the number of items crafted
     */
    private static final double BASE_CHANCE = 0.0625;

    /**
     * Extra amount of recipes the crafters can learn.
     */
    private static final int EXTRA_RECIPE_MULTIPLIER = 5;

    /**
     * The list of recipes the worker knows, correspond to a subset of the recipes in the colony.
     */
    protected final List<IToken<?>> recipes = new ArrayList<>();

    /**
     * The list of disabled recipes.
     */
    protected final List<IToken<?>> disabledRecipes = new ArrayList<>();

    /**
     * The job entry that works at this module.
     */
    protected final JobEntry jobEntry;

    /**
     * Specific crafting building.
     */
    protected AbstractBuilding building;

    /**
     * Create a new module.
     * @param jobEntry the entry of the job.
     */
    public AbstractCraftingBuildingModule(final JobEntry jobEntry)
    {
        this.jobEntry = jobEntry;
    }

    @Override
    public List<IToken<?>> getRecipes()
    {
        return recipes;
    }

    @Override
    public IBuildingModule setBuilding(final IBuilding building)
    {
        this.building = (AbstractBuilding) building;
        return super.setBuilding(building);
    }

    @Override
    public boolean canRecipeBeAdded(final IToken<?> token)
    {
        return hasSpaceForMoreRecipes() && isRecipeCompatibleWithCraftingModule(token);
    }

    /**
     * Check if the worker has more space for recipes.
     *
     * @return true if so.
     */
    private boolean hasSpaceForMoreRecipes()
    {
        return getMaxRecipes() > recipes.size();
    }

    /**
     * Gets the maximum number of recipes a building may have at the current time.
     */
    protected int getMaxRecipes()
    {
        double increase = 1 + building.getColony().getResearchManager().getResearchEffects().getEffectStrength(RECIPES);
        if (canLearnManyRecipes())
        {
            increase *= EXTRA_RECIPE_MULTIPLIER;
        }
        return (int) (Math.pow(2, building.getBuildingLevel()) * increase);
    }

    /**
     * @param token the recipe token
     * @return whether the recipe can be added according to the crafting module (or false if there's no module)
     */
    protected boolean isRecipeCompatibleWithCraftingModule(final IToken<?> token)
    {
        final IGenericRecipe recipe = GenericRecipe.of(token);
        if (recipe == null) return false;
        return isRecipeCompatible(recipe);
    }

    /**
     * Check if the recipe is a pre-taught recipe through datapack.
     * @param storage the recipe to check.
     * @param crafterRecipes the list of custom recipes.
     * @return true if so.
     */
    protected boolean isPreTaughtRecipe(
      final IRecipeStorage storage,
      final Map<ResourceLocation, CustomRecipe> crafterRecipes)
    {
        final ItemStack one = storage.getPrimaryOutput();
        for (final CustomRecipe rec : crafterRecipes.values())
        {
            final ItemStack two = rec.getPrimaryOutput();
            if (ItemStackUtils.compareItemStacksIgnoreStackSize(one, two) && one.getCount() == two.getCount())
            {
                return true;
            }
        }
        return false;
    }

    @Override
    public void serializeNBT(@NotNull final CompoundTag compound)
    {
        final var factory = StandardFactoryController.getInstance();
        final ListTag entries = new ListTag();
        final ListTag disabled = new ListTag();
        for (final var recipe : recipes) entries.add(factory.serialize(recipe));
        for (final var recipe : disabledRecipes) disabled.add(factory.serialize(recipe));
        compound.put(TAG_RECIPES, entries);
        compound.put(TAG_DISABLED_RECIPES, disabled);
    }

    @Override
    public void deserializeNBT(CompoundTag compound)
    {
        if (compound.contains(getId()))
        {
            compound = compound.getCompound(getId());
        }

        ListTag recipesTags = new ListTag();
        if (compound.contains(TAG_RECIPES))
        {
            recipesTags = compound.getList(TAG_RECIPES, Tag.TAG_COMPOUND);
        }

        for (int i = 0; i < recipesTags.size(); i++)
        {
            final IToken<?> token = StandardFactoryController.getInstance().deserialize(recipesTags.getCompound(i));
            if (token != null && !recipes.contains(token))
            {
                recipes.add(token);
                IColonyManager.getInstance().getRecipeManager().registerUse(token);
            }
        }

        if (compound.contains(TAG_DISABLED_RECIPES))
        {
            final ListTag disabledRecipeTag = compound.getList(TAG_DISABLED_RECIPES, Tag.TAG_COMPOUND);
            for (int i = 0; i < disabledRecipeTag.size(); i++)
            {
                final IToken<?> token = StandardFactoryController.getInstance().deserialize(disabledRecipeTag.getCompound(i));
                if (token != null && recipes.contains(token) && !disabledRecipes.contains(token))
                {
                    disabledRecipes.add(token);
                }
            }
        }
    }

    @Override
    public void serializeToView(@NotNull final FriendlyByteBuf buf)
    {
        if (jobEntry != null)
        {
            buf.writeBoolean(true);
            com.minecolonies.fabric.network.FabricBufUtils.writeRegistryId(buf, IMinecoloniesAPI.getInstance().getJobRegistry(), jobEntry);
        }
        else
        {
            buf.writeBoolean(false);
        }

        final Set<CraftingType> craftingTypes = this.getSupportedCraftingTypes();
        buf.writeVarInt(craftingTypes.size());
        for (final CraftingType type : craftingTypes)
        {
            com.minecolonies.fabric.network.FabricBufUtils.writeRegistryIdUnsafe(buf, MinecoloniesAPIProxy.getInstance().getCraftingTypeRegistry(), type);
        }

        final var manager = IColonyManager.getInstance().getRecipeManager();
        final var crafterRecipes = CustomRecipeManager.getInstance().getAllRecipes().getOrDefault(getCustomRecipeKey(), Collections.emptyMap());
        final var factory = StandardFactoryController.getInstance();
        final List<CompoundTag> disabled = disabledRecipes.isEmpty() ? List.of() : new ArrayList<>(disabledRecipes.size());
        final int countOffset = buf.writerIndex();
        buf.writeInt(0);
        int count = 0;
        for (final Iterator<IToken<?>> it = recipes.iterator(); it.hasNext();)
        {
            final var token = it.next();
            final IRecipeStorage storage = manager.getRecipe(token);
            final boolean fromPack = storage != null && storage.getRecipeSource() != null;
            if (storage == null || (fromPack && !crafterRecipes.containsKey(storage.getRecipeSource()))
              || (!isPreTaughtRecipe(storage, crafterRecipes) && !isRecipeCompatibleWithCraftingModule(token)))
            {
                it.remove();
                disabledRecipes.remove(token);
                markDirty();
                continue;
            }
            final CompoundTag tag = factory.serialize(storage);
            buf.writeNbt(tag);
            ++count;
            if (disabledRecipes.contains(token)) disabled.add(tag);
        }
        buf.setInt(countOffset, count);
        buf.writeInt(disabled.size());
        for (final var tag : disabled) buf.writeNbt(tag);

        buf.writeInt(getMaxRecipes());
        buf.writeUtf(getId());
        buf.writeBoolean(isVisible());
    }

    @Override
    public Map<Predicate<ItemStack>, Tuple<Integer, Boolean>> getRequiredItemsAndAmount()
    {
        final Map<ItemStorage, Integer> required = new HashMap<>();
        for (final var entry : getPendingRequestQueueExcluding(null))
        {
            for (final ItemStorage item : entry.getA().getCleanedInput())
            {
                required.merge(item, item.getAmount() * entry.getB(), Integer::sum);
            }
            final ItemStorage output = new ItemStorage(entry.getA().getPrimaryOutput());
            required.merge(output, output.getAmount() * entry.getB(), Integer::sum);
        }
        final Map<Predicate<ItemStack>, Tuple<Integer, Boolean>> result = new HashMap<>();
        required.forEach((item, count) -> result.put(
          stack -> ItemStackUtils.compareItemStacksIgnoreStackSize(stack, item.getItemStack(), false, true), new Tuple<>(count, false)));
        return result;
    }

    @Override
    public Map<ItemStorage, Integer> reservedStacksExcluding(@Nullable final IRequest<? extends IDeliverable> request)
    {
        final Map<ItemStorage, Integer> reserved = new HashMap<>();
        for (final var entry : getPendingRequestQueueExcluding(request))
        {
            for (final ItemStorage item : entry.getA().getCleanedInput())
            {
                reserved.merge(item, item.getAmount() * entry.getB(), Integer::sum);
            }
        }
        return reserved;
    }

    /**
     * Get a list of all recipeStorages of the pending requests in the crafters queues.
     * @param excluded ignore this request (and its parents).
     * @return the list.
     */
    private List<Tuple<IRecipeStorage, Integer>> getPendingRequestQueueExcluding(@Nullable final IRequest<? extends IDeliverable> excluded)
    {
        final List<Tuple<IRecipeStorage, Integer>> pending = new ArrayList<>();
        final var manager = building.getColony().getRequestManager();
        final var registry = IColonyManager.getInstance().getRecipeManager();
        final Set<IToken<?>> excludedParents = ancestors(manager, excluded);
        for (final ICitizenData citizen : building.getAssignedCitizenSnapshot())
        {
            if (citizen.getJob() instanceof AbstractJobCrafter<?, ?> job)
            {
                for (final IToken<?> token : job.getPendingTasks())
                {
                    if (excludedParents.contains(token)) continue;
                    final var request = manager.getRequestForToken(token);
                    if (request == null || !(request.getRequest() instanceof PublicCrafting task)) continue;
                    final IRecipeStorage storage = registry.getRecipe(task.getRecipeID());
                    if (storage != null && holdsRecipe(task.getRecipeID()))
                    {
                        pending.add(new Tuple<>(storage, task.getCount()));
                    }
                }
            }
        }
        return pending;
    }

    /** Walk the excluded request's parent chain once, even if several workers share a workshop. */
    private static Set<IToken<?>> ancestors(final IRequestManager manager, @Nullable IRequest<?> request)
    {
        if (request == null || !request.hasParent()) return Collections.emptySet();
        final Set<IToken<?>> parents = new HashSet<>();
        while (request != null && request.hasParent() && parents.add(request.getParent()))
        {
            request = manager.getRequestForToken(request.getParent());
        }
        return parents;
    }

    @Override
    public boolean isVisible()
    {
        return !getSupportedCraftingTypes().isEmpty() || !recipes.isEmpty();
    }

    @Override
    public boolean addRecipe(final IToken<?> token)
    {
        if (token == null || recipes.contains(token) || !canRecipeBeAdded(token)) return false;
        addRecipeToList(token, false);
        markDirty();
        if (!building.getAssignedCitizenSnapshot().isEmpty())
        {
            notifyAvailable(IColonyManager.getInstance().getRecipeManager().getRecipe(token));
        }
        return true;
    }

    private void notifyAvailable(@Nullable final IRecipeStorage storage)
    {
        if (storage != null)
        {
            // A single colony update may evaluate this predicate against many requests.
            building.getColony().getRequestManager().onColonyUpdate(request ->
              request.getRequest() instanceof IDeliverable delivery && matchesOutput(storage, delivery::matches) != null);
        }
    }

    @Nullable
    private static ItemStack matchesOutput(final IRecipeStorage storage, final Predicate<ItemStack> matches)
    {
        final ItemStack primary = storage.getPrimaryOutput();
        if ((!primary.isEmpty() || !(storage.getRecipeType() instanceof MultiOutputRecipe)) && matches.test(primary)) return primary;
        final var alternates = storage.getAlternateOutputs();
        for (int i = 0; i < alternates.size(); ++i)
        {
            final var output = alternates.get(i);
            if (matches.test(output)) return output;
        }
        return null;
    }

    @Override
    public void onColonyTick(@NotNull final IColony colony)
    {
        checkForWorkerSpecificRecipes();
    }

    @Override
    public void checkForWorkerSpecificRecipes()
    {
        final var customRecipes = CustomRecipeManager.getInstance().getRecipes(getCustomRecipeKey());
        if (customRecipes.isEmpty()) return;
        final IRecipeManager manager = IColonyManager.getInstance().getRecipeManager();
        for (final CustomRecipe custom : customRecipes)
        {
            final var candidate = custom.getRecipeStorage();
            final var registered = manager.getRecipeId(candidate);
            if (!custom.isValidForBuilding(building))
            {
                if (registered != null) removeRecipe(registered);
                continue;
            }

            if (registered != null && recipes.contains(registered)) continue;
            final IToken<?> token = manager.checkOrAddRecipe(candidate);
            final var duplicate = findEquivalentRecipe(manager, candidate);
            if (duplicate == null)
            {
                addRecipeToList(token, true);
                markDirty();
            }
            else
            {
                final boolean upgrade = duplicate.getRecipeType() instanceof ClassicRecipe && candidate.getRecipeType() instanceof MultiOutputRecipe;
                if (!upgrade && !custom.getMustExist() && !Objects.equals(duplicate.getRecipeSource(), candidate.getRecipeSource())) continue;
                replaceRecipe(duplicate.getToken(), token);
                // Replacing one multi-output recipe can subsume several independent entries.
                final var alternates = candidate.getAlternateOutputs();
                if (!alternates.isEmpty())
                {
                    for (int i = recipes.size() - 1; i >= 0; --i)
                    {
                        final var other = manager.getRecipe(recipes.get(i));
                        if (other != null && other.getRecipeType() instanceof ClassicRecipe
                          && ItemStackUtils.compareItemStackListIgnoreStackSize(alternates, other.getPrimaryOutput(), false, true))
                        {
                            removeRecipe(recipes.get(i));
                        }
                    }
                }
            }
            if (!isDisabled(token)) notifyAvailable(candidate);
        }
    }

    @Nullable
    private IRecipeStorage findEquivalentRecipe(final IRecipeManager manager, final IRecipeStorage candidate)
    {
        for (final var existing : recipes)
        {
            final var storage = manager.getRecipe(existing);
            if (storage == null) continue;
            if (candidate.getRecipeSource() != null && candidate.getRecipeSource().equals(storage.getRecipeSource())) return storage;
            if (!ItemStack.isSameItemSameTags(storage.getPrimaryOutput(), candidate.getPrimaryOutput())) continue;
            final var left = storage.getCleanedInput();
            final var right = candidate.getCleanedInput();
            if (left.size() != right.size()) continue;
            // Do not reorder the input of a recipe already used as a map key. A taught
            // recipe may use fewer ingredients after skill improvements, so match kinds.
            boolean same = true;
            for (int i = 0; i < left.size(); ++i)
            {
                final var kind = left.get(i);
                int balance = 0;
                for (int j = 0; j < left.size(); ++j)
                {
                    if (kind.equals(left.get(j))) ++balance;
                    if (kind.equals(right.get(j))) --balance;
                }
                if (balance != 0)
                {
                    same = false;
                    break;
                }
            }
            if (same) return storage;
        }
        return null;
    }

    @Override
    public void clearRecipes()
    {
        if (!recipes.isEmpty() || !disabledRecipes.isEmpty())
        {
            recipes.clear();
            disabledRecipes.clear();
            if (building != null) markDirty();
        }
    }

    @Override
    public void improveRecipe(IRecipeStorage recipe, int count, ICitizenData citizen)
    {
        final List<ItemStorage> inputs = recipe.getCleanedInput().stream().sorted(Comparator.comparingInt(ItemStorage::getAmount).reversed()).collect(Collectors.toList());


        final double actualChance = Math.min(5.0, (BASE_CHANCE * count) + (BASE_CHANCE * citizen.getCitizenSkillHandler().getLevel(building.getModuleMatching(CraftingWorkerBuildingModule.class, m -> m.getJobEntry() == jobEntry).getRecipeImprovementSkill())));
        final double roll = citizen.getRandom().nextDouble() * 100;

        ItemStorage reducedItem = null;

        if(roll <= actualChance && ModTags.crafterProductExclusions.containsKey(CRAFTING_REDUCEABLE) && !recipe.getPrimaryOutput().is(ModTags.crafterProductExclusions.get(CRAFTING_REDUCEABLE)))
        {
            final ArrayList<ItemStorage> newRecipe = new ArrayList<>();
            boolean didReduction = false;
            for(ItemStorage input : inputs)
            {
                // Check against excluded products
                if (input.getAmount() > 1 && ModTags.crafterIngredient.containsKey(CRAFTING_REDUCEABLE) && input.getItemStack().is(ModTags.crafterIngredient.get(CRAFTING_REDUCEABLE)))
                {
                    reducedItem = input.copy();
                    reducedItem.setAmount(input.getAmount() - 1);
                    newRecipe.add(reducedItem.toImmutable());
                    didReduction = true;
                }
                else
                {
                    newRecipe.add(input.copy().toImmutable());
                }
            }

            if (didReduction)
            {
                final IRecipeStorage storage = StandardFactoryController.getInstance().getNewInstance(
                  TypeConstants.RECIPE,
                  StandardFactoryController.getInstance().getNewInstance(TypeConstants.ITOKEN),
                  newRecipe,
                  1,
                  recipe.getPrimaryOutput(),
                  Blocks.AIR);

                final IToken<?> token = IColonyManager.getInstance().getRecipeManager().checkOrAddRecipe(storage);
                if (isRecipeCompatibleWithCraftingModule(token))
                {
                    replaceRecipe(recipe.getToken(), token);

                    // Expected parameters for RECIPE_IMPROVED are Job, Result, Ingredient, Citizen
                    Component jobComponent = MessageUtils.format(citizen.getJob().getJobRegistryEntry().getTranslationKey()).create();
                    MessageUtils.format(RECIPE_IMPROVED + citizen.getRandom().nextInt(3),
                      jobComponent,
                      recipe.getPrimaryOutput().getHoverName(),
                      reducedItem.getItemStack().getHoverName(),
                      citizen.getName()
                    ).sendTo(building.getColony()).forAllPlayers();
                }
            }
        }
    }

    @Override
    @Nullable
    public IRecipeStorage getFirstRecipe(final ItemStack stack)
    {
        return getFirstRecipe(itemStack -> !itemStack.isEmpty() && ItemStackUtils.compareItemStacksIgnoreStackSize(itemStack, stack, true, true));
    }

    @Override
    @Nullable
    public IRecipeStorage getFirstRecipe(final Predicate<ItemStack> stackPredicate)
    {
        final var registry = IColonyManager.getInstance().getRecipeManager();
        IRecipeStorage selected = null;
        ItemStack result = null;
        int best = -1;
        for (final IToken<?> token : recipes)
        {
            if (isDisabled(token)) continue;
            final var storage = registry.getRecipe(token);
            if (storage == null) continue;
            final ItemStack output = matchesOutput(storage, stackPredicate);
            if (output == null) continue;
            if (selected == null)
            {
                selected = storage;
                result = output;
                continue;
            }
            // Consult warehouses only once there are two real candidates. Preserve the
            // configured recipe order on equal stock instead of relying on hash order.
            if (best == -1)
            {
                if (!building.hasModule(ISettingsModule.class)
                  || !CrafterRecipeSetting.MAX_STOCK.equals(building.getSetting(RECIPE_MODE).getValue())) break;
                best = stockForRecipe(selected);
            }
            final int stock = stockForRecipe(storage);
            if (stock > best)
            {
                selected = storage;
                result = output;
                best = stock;
            }
        }
        if (selected != null && selected.getRecipeType() instanceof MultiOutputRecipe)
        {
            final var classic = selected.getClassicForMultiOutput(result);
            return registry.getRecipe(registry.checkOrAddRecipe(classic));
        }
        return selected;
    }

    private int stockForRecipe(final IRecipeStorage storage)
    {
        ItemStorage largest = null;
        for (final var item : storage.getCleanedInput())
        {
            if (largest == null || largest.getAmount() < item.getAmount()) largest = item;
        }
        return largest == null ? 0 : getWarehouseCount(largest);
    }

    @Override
    public boolean holdsRecipe(final IToken<?> token)
    {
        if (token == null || isDisabled(token)) return false;
        if (recipes.contains(token)) return true;
        final var registry = IColonyManager.getInstance().getRecipeManager();
        final var wanted = registry.getRecipe(token);
        if (wanted == null) return false;
        for (final var localToken : recipes)
        {
            if (isDisabled(localToken)) continue;
            final var storage = registry.getRecipe(localToken);
            if (storage != null && storage.getRecipeType() instanceof MultiOutputRecipe)
            {
                final var match = matchesOutput(storage, output -> ItemStack.matches(wanted.getPrimaryOutput(), output));
                if (match != null && wanted.equals(storage.getClassicForMultiOutput(match))) return true;
            }
        }
        return false;
    }

    /**
     * Get the count of items in all the warehouses
     */
    protected int getWarehouseCount(ItemStorage item)
    {
        int count = 0;
        final List<IWareHouse> wareHouses = building.getColony().getBuildingManager().getWareHouses();

        for(IWareHouse wareHouse: wareHouses)
        {
            count += InventoryUtils.getCountFromBuilding(wareHouse, item);
        }
        return count;
    }

    @Override
    public IRecipeStorage getFirstFulfillableRecipe(final Predicate<ItemStack> stackPredicate, final int count, final boolean considerReservation)
    {
        final var registry = IColonyManager.getInstance().getRecipeManager();
        List<IItemHandler> handlers = null;
        Map<ItemStorage, Integer> reserved = Collections.emptyMap();
        for (final var token : recipes)
        {
            if (isDisabled(token)) continue;
            final var storage = registry.getRecipe(token);
            if (storage == null) continue;
            final ItemStack output = matchesOutput(storage, stackPredicate);
            if (output == null) continue;
            if (handlers == null)
            {
                final var workers = building.getAssignedCitizenSnapshot();
                handlers = new ArrayList<>(workers.size());
                for (final var worker : workers) handlers.add(worker.getInventory());
                if (considerReservation) reserved = reservedStacks();
            }
            final var candidate = storage.getRecipeType() instanceof MultiOutputRecipe
              ? storage.getClassicForMultiOutput(output) : storage;
            if (candidate.canFullFillRecipe(count, reserved, handlers, building)) return candidate;
        }
        return null;
    }

    @Override
    public boolean fullFillRecipe(final IRecipeStorage storage)
    {
        final List<IItemHandler> handlers = building.getHandlers();
        final var workerModule = building.getModuleMatching(WorkerBuildingModule.class, m -> m.getJobEntry() == jobEntry);
        final ICitizenData data = workerModule == null ? null : workerModule.getFirstCitizen();

        if (data == null || !data.getEntity().isPresent())
        {
            // we shouldn't hit this case, but just in case...
            return storage.fullfillRecipe(building.getColony().getWorld(), handlers);
        }
        final AbstractEntityCitizen worker = data.getEntity().get();

        LootParams.Builder builder =  (new LootParams.Builder((ServerLevel) building.getColony().getWorld())
                                          .withParameter(LootContextParams.ORIGIN, worker.position())
                                          .withParameter(LootContextParams.THIS_ENTITY, worker)
                                          .withParameter(LootContextParams.TOOL, getCraftingTool(worker))
                                          .withLuck(getCraftingLuck(worker)));

        return storage.fullfillRecipe(builder.create(RecipeStorage.recipeLootParameters), handlers);
    }

    @Override 
    public ItemStack getCraftingTool(final AbstractEntityCitizen worker)
    {
        return worker != null ? worker.getMainHandItem() : ItemStack.EMPTY;
    }

    @Override
    public float getCraftingLuck(final AbstractEntityCitizen worker)
    {
        if (worker != null)
        {
            WorkerBuildingModule workerModule = building.getModuleMatching(WorkerBuildingModule.class, m -> m.getJobEntry() == jobEntry);
            final int primarySkill =worker.getCitizenData().getCitizenSkillHandler().getLevel(workerModule.getPrimarySkill());
            return (int)(((primarySkill + 1) * 2) - Math.pow((primarySkill + 1 ) / 10.0, 2));
        }
        return 0;
    }


    @Nullable
    @Override
    public IJob<?> getCraftingJob()
    {
        if (jobEntry == null)
        {
            return null;
        }
        return jobEntry.produceJob(null);
    }

    @Override
    public void updateWorkerAvailableForRecipes()
    {
        final var registry = IColonyManager.getInstance().getRecipeManager();
        final List<IRecipeStorage> active = new ArrayList<>(recipes.size());
        for (final var token : recipes)
        {
            if (isDisabled(token)) continue;
            final var storage = registry.getRecipe(token);
            if (storage != null) active.add(storage);
        }
        if (active.isEmpty()) return;
        building.getColony().getRequestManager().onColonyUpdate(request ->
        {
            if (request.getRequest() instanceof IDeliverable delivery)
            {
                final Predicate<ItemStack> test = delivery::matches;
                for (int i = 0; i < active.size(); ++i)
                {
                    if (matchesOutput(active.get(i), test) != null) return true;
                }
            }
            return false;
        });
    }

    @Override
    public void replaceRecipe(final IToken<?> oldRecipe, final IToken<?> newRecipe)
    {
        final int index = recipes.indexOf(oldRecipe);
        if (index < 0 || newRecipe == null || newRecipe.equals(oldRecipe)) return;
        final boolean disabled = disabledRecipes.remove(oldRecipe);
        if (recipes.contains(newRecipe)) recipes.remove(index);
        else
        {
            recipes.set(index, newRecipe);
            if (disabled) disabledRecipes.add(newRecipe);
        }
        markDirty();
    }

    @Override
    public void removeRecipe(final IToken<?> token)
    {
        if (recipes.remove(token))
        {
            disabledRecipes.remove(token);
            markDirty();
        }
    }

    @Override
    public void addRecipeToList(final IToken<?> token, boolean atTop)
    {
        if (!recipes.contains(token))
        {
            if(atTop)
            {
                recipes.add(0, token);
            }
            else
            {
                recipes.add(token);
            }
        }
    }

    @Override
    public void switchOrder(final int i, final int j, final boolean fullMove)
    {
        if (i < 0 || i >= recipes.size() || j < 0 || j >= recipes.size() || i == j) return;
        if (fullMove)
        {
            final var recipe = recipes.remove(i);
            if (i > j) recipes.add(0, recipe);
            else recipes.add(recipe);
        }
        else
        {
            java.util.Collections.swap(recipes, i, j);
        }
        markDirty();
    }

    @Override
    public void toggle(int recipeLocation)
    {
        if (recipeLocation < 0 || recipeLocation >= recipes.size()) return;
        final IToken<?> key = recipes.get(recipeLocation);
        if (disabledRecipes.remove(key))
        {
            notifyAvailable(IColonyManager.getInstance().getRecipeManager().getRecipe(key));
        }
        else
        {
            disabledRecipes.add(key);
        }
        markDirty();
    }

    @NotNull
    @Override
    public List<IGenericRecipe> getAdditionalRecipesForDisplayPurposesOnly(@NotNull final Level world)
    {
        return Collections.emptyList();
    }

    @Override
    public List<IRequestResolver<?>> createResolvers()
    {
        final List<IRequestResolver<?>> resolvers = new ArrayList<>();
        resolvers.add(new PublicWorkerCraftingRequestResolver(building.getRequester().getLocation(),
          building.getColony().getRequestManager().getFactoryController().getNewInstance(TypeConstants.ITOKEN), jobEntry));
        resolvers.add(new PublicWorkerCraftingProductionResolver(building.getRequester().getLocation(),
          building.getColony().getRequestManager().getFactoryController().getNewInstance(TypeConstants.ITOKEN), jobEntry));

        return resolvers;
    }

    @NotNull
    @Deprecated
    public abstract String getId();

    @NotNull
    @Override
    public String getCustomRecipeKey()
    {
        if (jobEntry == null)
        {
            return "";
        }
        return jobEntry.getKey().getPath() + "_" + getId();
    }

    @NotNull
    @Override
    public OptionalPredicate<ItemStack> getIngredientValidator()
    {
        return stack -> Optional.empty();
    }

    @Override
    public boolean canLearnManyRecipes()
    {
        return true;
    }

    @Override
    public boolean isDisabled(final IToken<?> token)
    {
        return disabledRecipes.contains(token);
    }

    /** This module is for standard crafters (3x3 by default) */
    public abstract static class Crafting extends AbstractCraftingBuildingModule
    {
        /**
         * Create a new module.
         *
         * @param jobEntry the entry of the job.
         */
        public Crafting(final JobEntry jobEntry)
        {
            super(jobEntry);
        }

        @Override
        public Set<CraftingType> getSupportedCraftingTypes()
        {
            return Set.of(ModCraftingTypes.SMALL_CRAFTING.get(), ModCraftingTypes.LARGE_CRAFTING.get());
        }

        @Override
        public boolean isRecipeCompatible(@NotNull final IGenericRecipe recipe)
        {
            return canLearn(ModCraftingTypes.SMALL_CRAFTING.get()) &&
                    recipe.getIntermediate() == Blocks.AIR;
        }

        /**
         * Get a string identifier to this.
         * @return the id.
         */
        @NotNull
        public String getId()
        {
            return MODULE_CRAFTING;
        }
    }

    /** this module is for furnace-only users */
    public abstract static class Smelting extends AbstractCraftingBuildingModule
    {
        /**
         * Create a new module.
         *
         * @param jobEntry the entry of the job.
         */
        public Smelting(final JobEntry jobEntry)
        {
            super(jobEntry);
        }

        @Override
        public Set<CraftingType> getSupportedCraftingTypes()
        {
            return Set.of(ModCraftingTypes.SMELTING.get());
        }

        @Override
        public boolean isRecipeCompatible(@NotNull final IGenericRecipe recipe)
        {
            return canLearn(ModCraftingTypes.SMELTING.get()) &&
                     recipe.getIntermediate() == Blocks.FURNACE;
        }

        /**
         * Get a string identifier to this.
         * @return the id.
         */
        @NotNull
        public String getId()
        {
            return MODULE_SMELTING;
        }
    }

    /** this module is for brewing-only users */
    public abstract static class Brewing extends AbstractCraftingBuildingModule
    {
        /**
         * Create a new module.
         *
         * @param jobEntry the entry of the job.
         */
        public Brewing(final JobEntry jobEntry)
        {
            super(jobEntry);
        }

        @Override
        public Set<CraftingType> getSupportedCraftingTypes()
        {
            return ImmutableSet.of(ModCraftingTypes.BREWING.get());
        }

        @Override
        public boolean isRecipeCompatible(@NotNull final IGenericRecipe recipe)
        {
            return canLearn(ModCraftingTypes.BREWING.get()) &&
                     recipe.getIntermediate() == Blocks.BREWING_STAND;
        }

        /**
         * Get a string identifier to this.
         * @return the id.
         */
        @NotNull
        public String getId()
        {
            return MODULE_BREWING;
        }
    }

    /** this module is for those who can't be taught recipes but can still use custom recipes */
    public abstract static class Custom extends AbstractCraftingBuildingModule
    {
        /**
         * Create a new module.
         *
         * @param jobEntry the entry of the job.
         */
        public Custom(final JobEntry jobEntry)
        {
            super(jobEntry);
        }

        @Override
        public Set<CraftingType> getSupportedCraftingTypes()
        {
            return Set.of();
        }

        @Override
        public boolean isRecipeCompatible(@NotNull final IGenericRecipe recipe) { return false; }

        /**
         * Get a string identifier to this.
         * @return the id.
         */
        @NotNull
        public String getId()
        {
            return MODULE_CUSTOM;
        }
    }
}
