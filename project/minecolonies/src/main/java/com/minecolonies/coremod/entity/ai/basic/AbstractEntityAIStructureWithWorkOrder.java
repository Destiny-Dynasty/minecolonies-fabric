package com.minecolonies.coremod.entity.ai.basic;

import com.minecolonies.coremod.colony.buildings.modules.BuildingResourcesModule;
import com.ldtteam.structurize.blockentities.interfaces.IBlueprintDataProviderBE;
import com.ldtteam.structurize.placement.BlockPlacementResult;
import com.ldtteam.structurize.placement.StructurePhasePlacementResult;
import com.ldtteam.structurize.placement.StructurePlacer;
import com.ldtteam.structurize.util.PlacementSettings;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.event.BuildingConstructionEvent;
import com.minecolonies.api.colony.workorders.IWorkOrder;
import com.minecolonies.api.colony.workorders.WorkOrderType;
import com.minecolonies.api.entity.ai.statemachine.states.IAIState;
import com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding;
import com.minecolonies.api.util.ItemStackUtils;
import com.minecolonies.api.util.Log;
import com.minecolonies.api.util.Tuple;
import com.minecolonies.api.util.WorldUtil;
import com.minecolonies.api.util.constant.Constants;
import com.minecolonies.coremod.colony.buildings.AbstractBuildingStructureBuilder;
import com.minecolonies.coremod.colony.buildings.modules.settings.BuilderModeSetting;
import com.minecolonies.coremod.colony.buildings.utils.BuildingBuilderResource;
import com.minecolonies.coremod.colony.colonyEvents.buildingEvents.BuildingBuiltEvent;
import com.minecolonies.coremod.colony.colonyEvents.buildingEvents.BuildingDeconstructedEvent;
import com.minecolonies.coremod.colony.colonyEvents.buildingEvents.BuildingRepairedEvent;
import com.minecolonies.coremod.colony.colonyEvents.buildingEvents.BuildingUpgradedEvent;
import com.minecolonies.coremod.colony.jobs.AbstractJobStructure;
import com.minecolonies.coremod.colony.workorders.WorkOrderBuilding;
import com.minecolonies.coremod.colony.workorders.WorkOrderMiner;
import com.minecolonies.coremod.entity.ai.util.BuildingStructureHandler;
import com.minecolonies.coremod.entity.ai.util.WorkerLoadOnlyStructureHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import com.minecolonies.fabric.common.MinecraftForge;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import static com.ldtteam.structurize.placement.AbstractBlueprintIterator.NULL_POS;
import static com.minecolonies.api.entity.ai.statemachine.states.AIWorkerState.*;
import static com.minecolonies.api.util.constant.TranslationConstants.COM_MINECOLONIES_COREMOD_ENTITY_BUILDER_BUILD_START;
import static com.minecolonies.api.util.constant.StatisticsConstants.BUILD_BUILT;
import static com.minecolonies.api.util.constant.StatisticsConstants.BUILD_UPGRADED;
import static com.minecolonies.api.util.constant.StatisticsConstants.BUILD_REPAIRED;
import static com.minecolonies.api.util.constant.StatisticsConstants.BUILD_REMOVED;

/**
 * AI class for the builder. Manages building and repairing buildings.
 */
public abstract class AbstractEntityAIStructureWithWorkOrder<J extends AbstractJobStructure<?, J>, B extends AbstractBuildingStructureBuilder>
  extends AbstractEntityAIStructure<J, B>
{
    /**
     * Possible request stages
     */
    protected enum RequestStage
    {
        SOLID,
        WEAK_SOLID,
        DECO,
        ENTITIES
    }

    /**
     * The current request state (0 is solid
     */
    protected RequestStage requestState = RequestStage.SOLID;

    /**
     * Request progress pos.
     */
    protected BlockPos requestProgress = null;

    /**
     * Variable telling us if we already recalculated the list.
     * We don't want to persist this anywhere on purpose.
     */
    private boolean recalculated = false;

    /** A separate cursor visits the plan without moving the worker's placement cursor. */
    private StructurePlacer materialPlacer;
    private BuildingStructureHandler<J, B> materialSource;
    private IWorkOrder materialOrder;

    protected final StructurePlacer materialPlacer(final IWorkOrder order)
    {
        final BuildingStructureHandler<J, B> source = structurePlacer.getB();
        if (materialPlacer == null || source != materialSource || order != materialOrder)
        {
            if (order.getIteratorType().isEmpty()) order.setIteratorType(BuilderModeSetting.getActualValue(building));
            final var handler = new WorkerLoadOnlyStructureHandler<>(world, source.getWorldPos(), source.getBluePrint(), new PlacementSettings(), true, this);
            materialPlacer = new StructurePlacer(handler, order.getIteratorType());
            materialSource = source;
            materialOrder = order;
            requestProgress = null;
            requestState = RequestStage.SOLID;
        }
        return materialPlacer;
    }

    protected final void clearMaterialPass()
    {
        materialPlacer = null;
        materialSource = null;
        materialOrder = null;
        requestProgress = null;
        requestState = RequestStage.SOLID;
    }

    @Override
    public void resetCurrentStructure()
    {
        clearMaterialPass();
        recalculated = false;
        super.resetCurrentStructure();
    }

    @Override
    public void onRemoval()
    {
        clearMaterialPass();
        super.onRemoval();
    }

    /**
     * Initialize the builder and add all his tasks.
     *
     * @param job the job he has.
     */
    public AbstractEntityAIStructureWithWorkOrder(@NotNull final J job)
    {
        super(job);
        worker.setCanPickUpLoot(true);
    }

    @Override
    public void storeProgressPos(final BlockPos blockPos, final BuildingStructureHandler.Stage stage)
    {
        building.setProgressPos(blockPos, stage);
    }

    @Override
    public Tuple<BlockPos, BuildingStructureHandler.Stage> getProgressPos()
    {
        return building.getProgress();
    }

    /**
     * Takes the existing workorder, loads the structure and tests the worker order if it is valid.
     */
    @Override
    public IAIState loadRequirements()
    {
        if (awaitingCurrentOrder())
        {
            return getState();
        }

        if (!job.hasBlueprint() || structurePlacer == null)
        {
            loadStructure();
            final IWorkOrder wo = job.getWorkOrder();
            if (wo == null)
            {
                Log.getLogger().error(
                  String.format("Worker (%d:%d) ERROR - Starting and missing work order(%d)",
                    worker.getCitizenColonyHandler().getColony().getID(),
                    worker.getCitizenData().getId(), job.getWorkOrderId()), new Exception());
                job.setWorkOrder(null);
                return IDLE;
            }

            if (wo instanceof WorkOrderBuilding)
            {
                final IBuilding building = job.getColony().getBuildingManager().getBuilding(wo.getLocation());
                if (building == null)
                {
                    Log.getLogger().error(
                      String.format("Worker (%d:%d) ERROR - Starting and missing building(%s)",
                        worker.getCitizenColonyHandler().getColony().getID(), worker.getCitizenData().getId(), wo.getLocation()), new Exception());
                    return IDLE;
                }

                worker.getCitizenChatHandler().sendLocalizedChat(COM_MINECOLONIES_COREMOD_ENTITY_BUILDER_BUILD_START, job.getWorkOrder().getDisplayName());

                //Don't go through the CLEAR stage for repairs and upgrades
                if (building.getBuildingLevel() > 0)
                {
                    wo.setCleared(true);
                }
            }
            else if (!(wo instanceof WorkOrderMiner))
            {
                worker.getCitizenChatHandler().sendLocalizedChat(COM_MINECOLONIES_COREMOD_ENTITY_BUILDER_BUILD_START, job.getWorkOrder().getDisplayName());
            }
            return getState();
        }

        if (job.getWorkOrder() == null)
        {
            job.setWorkOrder(null);
            job.setBlueprint(null);
            resetCurrentStructure();
            return IDLE;
        }
        if (job.getWorkOrder().isRequested())
        {
            return afterStructureLoading();
        }

        //We need to deal with materials
        requestMaterialsState();
        return getState();
    }

    /**
     * Load the structure into the AI.
     */
    private void loadStructure()
    {
        final IWorkOrder workOrder = job.getWorkOrder();

        if (workOrder == null)
        {
            return;
        }

        final BlockPos pos = workOrder.getLocation();
        if (workOrder instanceof WorkOrderBuilding && worker.getCitizenColonyHandler().getColony().getBuildingManager().getBuilding(pos) == null)
        {
            Log.getLogger().warn("AbstractBuilding does not exist - removing build request");
            worker.getCitizenColonyHandler().getColony().getWorkManager().removeWorkOrder(workOrder);
            return;
        }

        // Request progress and cached material counts are scoped to this plan.
        clearMaterialPass();
        recalculated = false;
        final int tempRotation = workOrder.getRotation();
        final boolean removal = workOrder.getWorkOrderType() == WorkOrderType.REMOVE;

        loadStructure(workOrder, tempRotation, pos, workOrder.isMirrored(), removal);
        workOrder.setCleared(false);
        workOrder.setRequested(removal || Constants.BUILDER_INF_RESOURECES);
    }

    /**
     * State for material requesting.
     */
    private void requestMaterialsState()
    {
        final IWorkOrder order = job.getWorkOrder();
        if (order == null) return;
        if (Constants.BUILDER_INF_RESOURECES || order.isRequested() || order.getWorkOrderType() == WorkOrderType.REMOVE)
        {
            order.setRequested(true);
            recalculated = true;
            return;
        }

        final AbstractBuildingStructureBuilder buildingWorker = building;
        if (requestMaterials())
        {
            order.setRequested(true);
        }
        final int newQuantity = buildingWorker.getFirstModuleOccurance(BuildingResourcesModule.class).getTotalNeeded();
        if (order.getAmountOfResources() == 0 || newQuantity > order.getAmountOfResources())
        {
            order.setAmountOfResources(newQuantity);
        }
    }

    @Override
    protected IAIState waitForRequests()
    {
        if (job.hasWorkOrder() && building.getFirstModuleOccurance(BuildingResourcesModule.class).getTotalNeeded() == 0 && !recalculated && (structurePlacer == null || !structurePlacer.getB().hasBluePrint()))
        {
            return START_BUILDING;
        }

        return super.waitForRequests();
    }

    @Override
    public boolean requestMaterials()
    {
        final IWorkOrder order = job.getWorkOrder();
        if (order == null || structurePlacer == null || !structurePlacer.getB().hasBluePrint()) return false;
        final StructurePlacer placer = materialPlacer(order);
        if (requestProgress == null)
        {
            building.resetNeededResources();
            requestProgress = NULL_POS;
        }

        final var filter = switch (requestState)
        {
            case SOLID -> skipSolid;
            case WEAK_SOLID -> skipWeakSolid;
            case DECO -> skipDecoration;
            case ENTITIES -> skipEntity;
        };
        final StructurePhasePlacementResult result = placer.executeStructureStep(world, null, requestProgress,
          StructurePlacer.Operation.GET_RES_REQUIREMENTS, () -> placer.getIterator().increment(filter), requestState == RequestStage.ENTITIES);
        requestProgress = result.getIteratorPos();
        for (final ItemStack stack : result.getBlockResult().getRequiredItems())
        {
            building.addNeededResource(stack, stack.getCount());
        }
        if (result.getBlockResult().getResult() != BlockPlacementResult.Result.FINISHED) return false;

        switch (requestState)
        {
            case SOLID -> requestState = RequestStage.WEAK_SOLID;
            case WEAK_SOLID -> requestState = RequestStage.DECO;
            case DECO ->
            {
                if (materialSource.getBluePrint().getEntities().length == 0) return finishMaterialPass();
                requestState = RequestStage.ENTITIES;
            }
            case ENTITIES -> { return finishMaterialPass(); }
        }
        return false;
    }

    private boolean finishMaterialPass()
    {
        clearMaterialPass();
        recalculated = true;
        return true;
    }

    @Override
    public void registerBlockAsNeeded(final ItemStack stack)
    {
        if (!building.requiresResourceForBuilding(stack))
        {
            building.addNeededResource(stack, 1);
        }
    }

    @Override
    public int getTotalRequiredAmount(final ItemStack deliveredItemStack)
    {
        if (ItemStackUtils.isEmpty(deliveredItemStack))
        {
            return 0;
        }
        final BuildingBuilderResource resource = building.getFirstModuleOccurance(BuildingResourcesModule.class).findResource(deliveredItemStack);
        if (resource != null)
        {
            return resource.getAmount();
        }

        return super.getTotalRequiredAmount(deliveredItemStack);
    }

    @Override
    public void executeSpecificCompleteActions()
    {
        clearMaterialPass();
        final IWorkOrder wo = job.getWorkOrder();
        if (wo == null)
        {
            handleSpecificCancelActions();
            return;
        }
        if (job.getBlueprint() == null)
        {
            job.complete();
            return;
        }
        final IBuilding target = wo instanceof WorkOrderBuilding ? job.getColony().getBuildingManager().getBuilding(wo.getLocation()) : null;
        if (wo instanceof WorkOrderBuilding && target == null && wo.getWorkOrderType() != WorkOrderType.REMOVE)
        {
            handleSpecificCancelActions();
            return;
        }
        final String workOrderName = wo.getTranslationKey();
        sendCompletionMessage(wo);

        switch (wo.getWorkOrderType())
        {
            case BUILD:
                job.getColony().getEventDescriptionManager().addEventDescription(new BuildingBuiltEvent(wo.getLocation(), workOrderName));
                worker.getCitizenColonyHandler().getColony().getStatisticsManager().increment(BUILD_BUILT);
                break;
            case UPGRADE:
                job.getColony().getEventDescriptionManager().addEventDescription(new BuildingUpgradedEvent(wo.getLocation(), workOrderName, wo.getTargetLevel()));
                worker.getCitizenColonyHandler().getColony().getStatisticsManager().increment(BUILD_UPGRADED);
                break;
            case REPAIR:
                job.getColony().getEventDescriptionManager().addEventDescription(new BuildingRepairedEvent(wo.getLocation(), workOrderName, wo.getCurrentLevel()));
                worker.getCitizenColonyHandler().getColony().getStatisticsManager().increment(BUILD_REPAIRED);
                break;
            case REMOVE:
                job.getColony().getEventDescriptionManager().addEventDescription(new BuildingDeconstructedEvent(wo.getLocation(), workOrderName, wo.getCurrentLevel()));
                worker.getCitizenColonyHandler().getColony().getStatisticsManager().increment(BUILD_REMOVED);
                break;
        }

        job.complete();
        if (target != null && job.getColony().getBuildingManager().getBuilding(wo.getLocation()) == target)
        {
            if (wo.getWorkOrderType() == WorkOrderType.REMOVE)
            {
                target.setDeconstructed();
            }
            else
            {
                final BlockEntity te = worker.level().getBlockEntity(target.getID());
                if (te instanceof AbstractTileEntityColonyBuilding && ((IBlueprintDataProviderBE) te).getSchematicName().isEmpty())
                {
                    target.onUpgradeComplete(wo.getTargetLevel());
                    target.setBuildingLevel(wo.getTargetLevel());
                }
            }
            MinecraftForge.EVENT_BUS.post(new BuildingConstructionEvent(target, BuildingConstructionEvent.EventType.fromWorkOrderType(wo.getWorkOrderType())));
        }
        building.resetNeededResources();
    }

    /**
     * Send a completion message to the colony if necessary.
     *
     * @param wo the completed workorder.
     */
    protected void sendCompletionMessage(final IWorkOrder wo)
    {
        //noop
    }

    @Override
    public void reduceNeededResources(final ItemStack stack)
    {
        building.reduceNeededResource(stack, stack.getCount());
    }

    @Override
    protected boolean checkIfCanceled()
    {
        final IWorkOrder order = job.getWorkOrder();
        if ((order == null && (job.hasWorkOrder() || job.getBlueprint() != null)) || (structurePlacer != null && !structurePlacer.getB().hasBluePrint()))
        {
            handleSpecificCancelActions();
            building.cancelAllRequestsOfCitizen(worker.getCitizenData());
            building.setProgressPos(null, BuildingStructureHandler.Stage.CLEAR);
            return true;
        }
        return order != null && getState() != PICK_UP_RESIDUALS && !WorldUtil.isBlockLoaded(world, order.getLocation());
    }

    @Override
    protected boolean isAlreadyCleared()
    {
        return job.getWorkOrder() != null && job.getWorkOrder().isCleared();
    }

    /**
     * Check how much of a certain stuck is actually required.
     *
     * @param stack the stack to check.
     * @return the new stack with the correct amount.
     */
    @Override
    @Nullable
    public ItemStack getTotalAmount(@Nullable final ItemStack stack)
    {
        if (ItemStackUtils.isEmpty(stack)) return null;
        final var materials = building.getFirstModuleOccurance(BuildingResourcesModule.class);
        BuildingBuilderResource resource = materials.findResource(stack);
        if (resource == null && !recalculated && job.getWorkOrder() != null && structurePlacer != null && structurePlacer.getB().hasBluePrint())
        {
            requestMaterials();
            resource = materials.findResource(stack);
        }
        if (resource == null) return stack;
        return resource.getItemStack().copyWithCount(Math.min(resource.getItemStack().getMaxStackSize(), resource.getAmount()));
    }

    @Override
    public void handleSpecificCancelActions()
    {
        building.getColony().getWorkManager().removeWorkOrder(job.getWorkOrderId());
        job.setWorkOrder(null);
        job.setBlueprint(null);
        resetCurrentStructure();
    }
}
