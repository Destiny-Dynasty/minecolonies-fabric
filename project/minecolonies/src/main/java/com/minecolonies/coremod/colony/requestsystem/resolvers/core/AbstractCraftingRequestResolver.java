package com.minecolonies.coremod.colony.requestsystem.resolvers.core;

import com.minecolonies.api.util.CraftingUtils;
import com.google.common.collect.ImmutableList;
import com.google.common.reflect.TypeToken;
import com.minecolonies.api.colony.buildings.modules.ICraftingBuildingModule;
import com.minecolonies.api.colony.jobs.registry.JobEntry;
import com.minecolonies.api.colony.requestsystem.location.ILocation;
import com.minecolonies.api.colony.requestsystem.manager.IRequestManager;
import com.minecolonies.api.colony.requestsystem.request.IRequest;
import com.minecolonies.api.colony.requestsystem.request.RequestState;
import com.minecolonies.api.colony.requestsystem.requestable.Food;
import com.minecolonies.api.colony.requestsystem.requestable.IDeliverable;
import com.minecolonies.api.colony.requestsystem.requestable.IRequestable;
import com.minecolonies.api.colony.requestsystem.requestable.Stack;
import com.minecolonies.api.colony.requestsystem.requester.IRequester;
import com.minecolonies.api.colony.requestsystem.token.IToken;
import com.minecolonies.api.crafting.IRecipeStorage;
import com.minecolonies.api.crafting.ItemStorage;
import com.minecolonies.api.research.effects.AbstractResearchEffect;
import com.minecolonies.api.util.BlockPosUtil;
import com.minecolonies.coremod.colony.buildings.AbstractBuilding;
import com.minecolonies.coremod.colony.buildings.modules.WorkerBuildingModule;
import com.minecolonies.coremod.colony.requestsystem.requesters.IBuildingBasedRequester;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

import static com.minecolonies.api.research.util.ResearchConstants.CITIZEN_INV_SLOTS;
import static com.minecolonies.api.util.constant.Constants.MAX_CRAFTING_CYCLE_DEPTH;

/**
 * Abstract crafting resolver for all crafting tasks.
 */
public abstract class AbstractCraftingRequestResolver extends AbstractRequestResolver<IDeliverable> implements IBuildingBasedRequester
{
    /**
     * Variable to check if requests can be requested externally.
     */
    public final boolean isPublicCrafter;

    /**
     * The matching job entry.
     */
    private final JobEntry jobEntry;

    /**
     * Constructor to initialize.
     *
     * @param location        the location.
     * @param token           the id.
     * @param isPublicCrafter if public crafter or not.
     */
    public AbstractCraftingRequestResolver(
      @NotNull final ILocation location,
      @NotNull final IToken<?> token,
      @NotNull final JobEntry entry,
      final boolean isPublicCrafter)
    {
        super(location, token);
        this.isPublicCrafter = isPublicCrafter;
        this.jobEntry = entry;
    }

    /**
     * Getter of the job entry.
     * @return the entry.
     */
    public JobEntry getJobEntry()
    {
        return jobEntry;
    }

    @Override
    public TypeToken<? extends IDeliverable> getRequestType()
    {
        return TypeToken.of(IDeliverable.class);
    }

    @Override
    public Optional<IRequester> getBuilding(@NotNull final IRequestManager manager, @NotNull final IToken<?> token)
    {
        if (!manager.getColony().getWorld().isClientSide)
        {
            return Optional.ofNullable(manager.getColony().getRequesterBuildingForPosition(getLocation().getInDimensionLocation()));
        }

        return Optional.empty();
    }

    @Override
    public void onRequestedRequestComplete(@NotNull final IRequestManager manager, @NotNull final IRequest<?> request)
    {
        //Noop
    }

    @Override
    public int getSuitabilityMetric(@NotNull IRequest<? extends IDeliverable> request)
    {
        return (int) BlockPosUtil.getDistance(request.getRequester().getLocation().getInDimensionLocation(), getLocation().getInDimensionLocation());
    }

    @Override
    public boolean canResolveRequest(@NotNull final IRequestManager manager, final IRequest<? extends IDeliverable> requestToCheck)
    {
        if (!manager.getColony().getWorld().isClientSide)
        {
            final ILocation requesterLocation = requestToCheck.getRequester().getLocation();
            if (isPublicCrafter || requesterLocation.equals(getLocation()))
            {
                final Optional<AbstractBuilding> building = getBuilding(manager, requestToCheck.getId()).map(r -> (AbstractBuilding) r);
                return building.map(b -> canResolveForBuilding(manager, requestToCheck, b)).orElse(false);
            }
        }

        return false;
    }

    /**
     * Check if the request can be resolved for this building.
     *
     * @param manager  the manager.
     * @param request  the request to check.
     * @param building the building to check.
     * @return true if so.
     */
    public boolean canResolveForBuilding(@NotNull final IRequestManager manager, @NotNull final IRequest<? extends IDeliverable> request, @NotNull final AbstractBuilding building)
    {
        return findCraftable(manager, request, building) != null;
    }

    @Nullable
    private IRecipeStorage findCraftable(final IRequestManager manager, final IRequest<? extends IDeliverable> request,
      final AbstractBuilding building)
    {
        if (building.getBuildingLevel() <= 0 || request.getRequest().getCount() <= 0) return null;
        final var module = building.getModuleMatching(WorkerBuildingModule.class, m -> m.getJobEntry() == jobEntry);
        if (module == null || module.getAssignmentSnapshot().isEmpty()
              || createsCraftingCycle(manager, request, request.getRequest(), request)) return null;

        final IDeliverable output = request.getRequest();
        final Predicate<ItemStack> predicate = output::matches;
        for (final var workshop : building.getModuleSnapshot(ICraftingBuildingModule.class))
        {
            final var recipe = workshop.getFirstRecipe(predicate);
            if (recipe == null || recipe.getPrimaryOutput().isEmpty() || (output instanceof Food && recipe.getIntermediate() == Blocks.FURNACE)
              || !canBuildingCraftRecipe(building, recipe)) continue;

            final int times = operations(output.getCount(), recipe.getPrimaryOutput().getCount());
            boolean cycle = false;
            for (final ItemStorage ingredient : recipe.getCleanedInput())
            {
                final long amount = (long) ingredient.getAmount() * times;
                if (amount <= 0 || amount > Integer.MAX_VALUE || ingredient.isEmpty()
                  || createsCraftingCycle(manager, request, new Stack(ingredient.getItemStack(), (int) amount, (int) amount), null))
                {
                    cycle = true;
                    break;
                }
            }
            if (!cycle) return recipe;
        }
        return null;
    }

    private static int operations(final int count, final int perRun)
    {
        return count <= 0 ? 0 : 1 + (count - 1) / perRun;
    }

    /**
     * Method to check if a crafting cycle can be created.
     *
     * @param manager the manager.
     * @param request the request.
     * @param target  the target.
     * @return true if so.
     */
    protected boolean createsCraftingCycle(
      @NotNull final IRequestManager manager,
      @NotNull final IRequest<?> request,
      @NotNull final IDeliverable target,
      @Nullable final IRequest<? extends IDeliverable> targetRequest)
    {
        return createsCraftingCycle(manager, request, target, targetRequest, 0);
    }

    /**
     * Method to check if a crafting loop is created.
     *
     * @param manager the manager.
     * @param request the request.
     * @param target  the target to create.
     * @param count   the itemCount.
     * @return true if a loop is detected to abort.
     */
    protected boolean createsCraftingCycle(
      @NotNull final IRequestManager manager,
      @NotNull final IRequest<?> request,
      @NotNull final IDeliverable target,
      @Nullable final IRequest<? extends IDeliverable> targetRequest,
        final int count)
    {
        if (count > MAX_CRAFTING_CYCLE_DEPTH)
        {
            return true;
        }

        if ((targetRequest == null || !targetRequest.equals(request)) && request.getRequest().equals(target))
        {
            if (request.getRequest() instanceof IDeliverable && ((IDeliverable) request.getRequest()).getCount() <= target.getCount())
            {
                return true;
            }
        }

        if (!request.hasParent())
        {
            return false;
        }

        final var parent = manager.getRequestForToken(request.getParent());
        return parent == null || createsCraftingCycle(manager, parent, target, targetRequest, count + 1);
    }

    /**
     * Check if a building can craft a certain recipe.
     *
     * @param building       the building to check in.
     * @param recipe         the recipe to check.
     * @return true if so.
     */
    public abstract boolean canBuildingCraftRecipe(@NotNull final AbstractBuilding building, IRecipeStorage recipe);

    @Nullable
    @Override
    public List<IToken<?>> attemptResolveRequest(@NotNull final IRequestManager manager, @NotNull final IRequest<? extends IDeliverable> request)
    {
        if (!(getBuilding(manager, request.getId()).orElse(null) instanceof AbstractBuilding building)) return null;
        return attemptResolveForBuilding(manager, request, building);
    }

    @Nullable
    public List<IToken<?>> attemptResolveForBuilding(
      @NotNull final IRequestManager manager,
      @NotNull final IRequest<? extends IDeliverable> request,
      @NotNull final AbstractBuilding building)
    {
        final var recipe = findCraftable(manager, request, building);
        return recipe == null ? null : createRequestsForRecipe(manager, recipe, request.getRequest().getCount(), request.getRequest().getMinimumCount());
    }

    @Nullable
    protected List<IToken<?>> attemptResolveForBuildingAndStack(
      @NotNull final IRequestManager manager,
      @NotNull final AbstractBuilding building,
      @NotNull final Predicate<ItemStack> stackPrecicate,
      final int count,
      final int minCount)
    {
        for (final ICraftingBuildingModule module : building.getModuleSnapshot(ICraftingBuildingModule.class))
        {
            final IRecipeStorage craftableCrafting = module.getFirstRecipe(stackPrecicate);
            if (craftableCrafting == null || !canBuildingCraftRecipe(building, craftableCrafting))
            {
                continue;
            }
            return createRequestsForRecipe(manager, craftableCrafting, count, minCount);
        }

        return null;
    }

    /**
     * Create the crafting request entries for the overall request
     * Will produce multiple, if the ingredients don't all fit in the crafters inventory. 
     * @param manager       request manager
     * @param recipeRequest requested recipe instance
     * @param count         count of item requested
     * @param minCount      minimum count required
     * @return List of crafting requests necessary to fulfill the overall requests
     */
    @Nullable
    protected List<IToken<?>> createRequestsForRecipe(
      @NotNull final IRequestManager manager,
      final IRecipeStorage recipeRequest,
      final int count,
      final int minCount)
    {
        final ItemStack result = recipeRequest.getPrimaryOutput();
        if (result.isEmpty() || count <= 0) return null;
        final AbstractResearchEffect<Double> effect = manager.getColony().getResearchManager().getResearchEffects().getEffect(CITIZEN_INV_SLOTS, AbstractResearchEffect.class);
        final int slots = 27 + (effect == null ? 0 : effect.getEffect().intValue());
        int remaining = operations(count, result.getCount());
        int minimum = operations(minCount, result.getCount());
        final int batch = CraftingUtils.fittingBatch(recipeRequest, remaining, slots - slots % 8);
        if (batch <= 0) return null;

        final var requests = ImmutableList.<IToken<?>>builder();
        while (remaining > 0)
        {
            final int size = Math.min(batch, remaining);
            requests.add(manager.createRequest(this, createNewRequestableForStack(result.copy(), size, Math.max(1, Math.min(size, minimum)), recipeRequest.getToken())));
            remaining -= size;
            minimum = Math.max(0, minimum - size);
        }
        return requests.build();
    }

    /**
     * Create a new requestable for a stack.
     *
     * @param stack    the stack to request.
     * @param count    the count needed.
     * @param minCount the min count to fulfill.
     * @return the requestable.
     */
    protected abstract IRequestable createNewRequestableForStack(ItemStack stack, final int count, final int minCount, final IToken<?> recipeId);

    @Override
    public void resolveRequest(@NotNull final IRequestManager manager, @NotNull final IRequest<? extends IDeliverable> request)
    {
        if (getBuilding(manager, request.getId()).orElse(null) instanceof AbstractBuilding building)
        {
            resolveForBuilding(manager, request, building);
        }
        else
        {
            manager.updateRequestState(request.getId(), RequestState.FAILED);
        }
    }

    /**
     * Resolve the request in a building.
     *
     * @param manager  the request manager.
     * @param request  the request.
     * @param building the building.
     */
    public void resolveForBuilding(@NotNull final IRequestManager manager, @NotNull final IRequest<? extends IDeliverable> request, @NotNull final AbstractBuilding building)
    {
        manager.updateRequestState(request.getId(), RequestState.RESOLVED);
    }
}
