package com.minecolonies.coremod.entity.ai.citizen.builder;

import com.ldtteam.structurize.blocks.ModBlocks;
import com.ldtteam.structurize.placement.AbstractBlueprintIterator;
import com.ldtteam.structurize.placement.StructurePlacer;
import com.ldtteam.structurize.util.BlueprintPositionInfo;
import com.ldtteam.structurize.util.BlockUtils;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.workorders.IWorkOrder;
import com.minecolonies.api.colony.workorders.WorkOrderType;
import com.minecolonies.api.entity.ai.citizen.builder.IBuilderUndestroyable;
import com.minecolonies.api.entity.ai.statemachine.AITarget;
import com.minecolonies.api.entity.ai.statemachine.states.IAIState;
import com.minecolonies.api.entity.pathfinding.PathingOptions;
import com.minecolonies.api.entity.pathfinding.PathResult;
import com.minecolonies.api.entity.pathfinding.SurfaceType;
import com.minecolonies.api.util.BlockPosUtil;
import com.minecolonies.api.util.Log;
import com.minecolonies.api.util.MinecoloniesAIMetrics;
import com.minecolonies.api.util.Tuple;
import com.minecolonies.api.util.WorldUtil;
import com.minecolonies.coremod.MineColonies;
import com.minecolonies.fabric.config.CitizenWorkSpeedConfig;
import com.minecolonies.coremod.colony.buildings.modules.settings.BuilderModeSetting;
import com.minecolonies.coremod.colony.buildings.workerbuildings.BuildingBuilder;
import com.minecolonies.coremod.colony.jobs.JobBuilder;
import com.minecolonies.coremod.colony.workorders.WorkOrderBuilding;
import com.minecolonies.coremod.entity.ai.basic.AbstractEntityAIStructureWithWorkOrder;
import com.minecolonies.coremod.entity.ai.util.BuildingStructureHandler;
import com.minecolonies.coremod.entity.pathfinding.MinecoloniesAdvancedPathNavigate;
import com.minecolonies.coremod.entity.pathfinding.pathjobs.AbstractPathJob;
import com.minecolonies.coremod.entity.pathfinding.pathjobs.PathJobMoveCloseToXNearY;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.AirBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

import static com.minecolonies.api.entity.ai.statemachine.states.AIWorkerState.*;
import static com.minecolonies.api.util.constant.CitizenConstants.STANDARD_WORKING_RANGE;
import static com.minecolonies.api.util.constant.TranslationConstants.*;

/**
 * AI class for the builder. Manages building and repairing buildings.
 */
public class EntityAIStructureBuilder extends AbstractEntityAIStructureWithWorkOrder<JobBuilder, BuildingBuilder>
{
    /**
     * Speed buff at 0 depth level.
     */
    private static final double SPEED_BUFF_0 = 0.5;

    /**
     * After how many actions should the builder dump his inventory.
     */
    private static final int ACTIONS_UNTIL_DUMP = 4096;

    /**
     * Building level to purge mobs at the build site.
     */
    private static final int LEVEL_TO_PURGE_MOBS = 4;

    /** Maximum future work operations retained by the local planner. */
    private static final int WORK_LOOKAHEAD_TARGET_LIMIT = 32;

    /** Maximum raw blueprint positions inspected to fill the bounded work window. */
    private static final int WORK_LOOKAHEAD_SCAN_LIMIT = 512;

    private static final int WORK_PATH_RETRY_TICKS = 100;

    private BlockPos blockedWorkTarget;
    private BlockPos blockedWorkOrigin;
    private long workPathRetryAt;

    private BlockPos workAlignmentTarget;
    private BlockPos workAlignmentCell;
    private long workAlignmentUntil;
    private long workAlignmentRetryAt;

    /**
     * Path used to select the next safe work position.
     */
    private PathResult<AbstractPathJob> workPositionPath;

    /** Cached world positions of upcoming operations in the current Structurize stage. */
    private final List<BlockPos> plannedWorkTargets = new ArrayList<>();

    /** Stage and progress cursor that produced the cached target window. */
    private BuildingStructureHandler.Stage plannedWorkStage;
    private BlockPos plannedProgressCursor;
    private BlockPos plannedWorkOrderPosition;

    /** Best future operation cluster used as a secondary pathing preference. */
    private BlockPos plannedRouteTarget;

    /** Last planner invalidation cause, kept for local diagnostics and profiling. */
    private String plannerInvalidationReason = "uninitialized";

    private boolean workPlanValid;

    /** Whether the preview iterator reached the end of the active stage. */
    private boolean workPlanStageExhausted;

    /**
     * Initialize the builder and add all his tasks.
     *
     * @param job the job he has.
     */
    public EntityAIStructureBuilder(@NotNull final JobBuilder job)
    {
        super(job);
        super.registerTargets(
          new AITarget(IDLE, START_WORKING, 100),
          new AITarget(START_WORKING, this::checkForWorkOrder, this::startWorkingAtOwnBuilding, 100)
        );
        worker.setCanPickUpLoot(true);
    }

    @Override
    public int getBreakSpeedLevel()
    {
        return getSecondarySkillLevel();
    }

    @Override
    public int getPlaceSpeedLevel()
    {
        return getPrimarySkillLevel();
    }

    @Override
    public Class<BuildingBuilder> getExpectedBuildingClass()
    {
        return BuildingBuilder.class;
    }

    /**
     * Checks if we got a valid workorder.
     *
     * @return true if we got a workorder to work with
     */
    private boolean checkForWorkOrder()
    {
        if (!job.hasWorkOrder())
        {
            building.searchWorkOrder();
            building.setProgressPos(null, BuildingStructureHandler.Stage.CLEAR);
            return false;
        }

        final IWorkOrder wo = job.getWorkOrder();

        if (wo == null)
        {
            job.setWorkOrder(null);
            building.setProgressPos(null, null);
            return false;
        }

        final IBuilding building = job.getColony().getBuildingManager().getBuilding(wo.getLocation());
        if (building == null && wo instanceof WorkOrderBuilding && wo.getWorkOrderType() != WorkOrderType.REMOVE)
        {
            handleSpecificCancelActions();
            return false;
        }

        return true;
    }

    @Override
    public void setStructurePlacer(final BuildingStructureHandler<JobBuilder, BuildingBuilder> structure)
    {
        if (job.getWorkOrder().getIteratorType().isEmpty())
        {
            final String configuredMode = BuilderModeSetting.getActualValue(building);
            final Tuple<BlockPos, BuildingStructureHandler.Stage> savedProgress = getProgressPos();
            final boolean hasSavedCursor = savedProgress != null
                                             && savedProgress.getA() != null
                                             && !savedProgress.getA().equals(AbstractBlueprintIterator.NULL_POS);
            // A row-major sweep repeatedly crosses the whole footprint on layered structures.
            // Prefer Structurize's existing locality-preserving iterator for fresh default-mode orders.
            // Never change an order once it has a saved cursor: its progress belongs to its iterator.
            final String mode = "default".equalsIgnoreCase(configuredMode) && !hasSavedCursor ? "hilbert" : configuredMode;
            job.getWorkOrder().setIteratorType(mode);
            if (com.minecolonies.api.util.CitizenAIDiagnostics.shouldLog(worker))
            {
                Log.getLogger().info("[AI-BUILDER] iterator-selected entity={} workOrder={} configured={} selected={} savedCursor={}",
                  worker.getCitizenData().getName(),
                  job.getWorkOrder().getID(),
                  configuredMode,
                  mode,
                  hasSavedCursor);
            }
        }

        final StructurePlacer placer = new StructurePlacer(structure, job.getWorkOrder().getIteratorType());
        placer.setTrackBlockChanges(MinecoloniesAIMetrics.isEnabled());
        structurePlacer = new Tuple<>(placer, structure);
        resetWorkPlanner("structure_changed", true);
    }

    @Override
    public boolean isAfterDumpPickupAllowed()
    {
        return !checkForWorkOrder();
    }

    private IAIState startWorkingAtOwnBuilding()
    {
        if (walkToBuilding())
        {
            return getState();
        }
        return LOAD_STRUCTURE;
    }

    /**
     * Kill all mobs at the building site.
     */
    private void killMobs()
    {
        if (building.getBuildingLevel() >= LEVEL_TO_PURGE_MOBS && job.getWorkOrder().getWorkOrderType() == WorkOrderType.BUILD)
        {
            final BlockPos buildingPos = job.getWorkOrder().getLocation();
            final IBuilding building = worker.getCitizenColonyHandler().getColony().getBuildingManager().getBuilding(buildingPos);
            if (building != null)
            {
                WorldUtil.getEntitiesWithinBuilding(world, Monster.class, building, null).forEach(e -> e.remove(Entity.RemovalReason.DISCARDED));
            }
        }
    }

    @Override
    public void checkForExtraBuildingActions()
    {
        if (!building.hasPurgedMobsToday())
        {
            killMobs();
            building.setPurgedMobsToday(true);
        }
    }

    @Override
    protected boolean mineBlock(@NotNull final BlockPos blockToMine, @NotNull final BlockPos safeStand)
    {
        return mineBlock(blockToMine, safeStand, true, !IColonyManager.getInstance().getCompatibilityManager().isOre(world.getBlockState(blockToMine)), null);
    }

    @Override
    public IAIState afterRequestPickUp()
    {
        return INVENTORY_FULL;
    }

    @Override
    public IAIState afterDump()
    {
        return PICK_UP;
    }

    @Override
    public boolean walkToConstructionSite(final BlockPos currentBlock)
    {
        final IWorkOrder workOrder = job.getWorkOrder();
        final BlockPos nearbyPosition = workOrder == null ? building.getPosition() : workOrder.getLocation();

        final boolean miningObstruction = blockToMine != null;
        if (miningObstruction)
        {
            if (workPlanValid || !plannedWorkTargets.isEmpty())
            {
                resetWorkPlanner("required_mining", true);
            }
        }
        else
        {
            updateWorkPlan(nearbyPosition);
        }

        final BlockPos nextTarget = !miningObstruction && !plannedWorkTargets.isEmpty()
                                      ? plannedWorkTargets.get(0)
                                      : currentBlock;

        if (!miningObstruction && plannedWorkTargets.isEmpty() && workPlanStageExhausted)
        {
            if (workPositionPath != null)
            {
                workPositionPath.cancel();
                workPositionPath = null;
            }
            if (worker.getNavigation().isInProgress())
            {
                worker.getNavigation().stop();
            }
            return true;
        }

        if (workFrom != null
              && workFrom.getX() == nextTarget.getX()
              && workFrom.getZ() == nextTarget.getZ()
              && workFrom.getY() >= nextTarget.getY())
        {
            updateWorkFrom(null);
        }

        if (!plannedWorkTargets.isEmpty()
              && isWorkTargetReachableFrom(worker.blockPosition(), nextTarget)
              && isWorkPositionSafe(worker.blockPosition()))
        {
            clearWorkAlignment();
            if (workPositionPath != null)
            {
                workPositionPath.cancel();
                workPositionPath = null;
            }
            if (worker.getNavigation().isInProgress())
            {
                worker.getNavigation().stop();
            }
            if (workFrom == null || !isWorkTargetReachableFrom(workFrom, nextTarget) || !isWorkPositionSafe(workFrom))
            {
                updateWorkFrom(worker.blockPosition());
            }
            plannedRouteTarget = choosePlannerAnchor(worker.blockPosition(), nearbyPosition);
            blockedWorkTarget = null;
            MinecoloniesAIMetrics.recordBuilderPlannerInPlace(countCoveredTargets(worker.blockPosition()));
            return true;
        }

        if (!plannedWorkTargets.isEmpty() && tryAlignCurrentWorkPosition(nextTarget))
        {
            return false;
        }

        if (!plannedWorkTargets.isEmpty() && workFrom != null && !isWorkTargetReachableFrom(workFrom, nextTarget))
        {
            updateWorkFrom(null);
        }

        if (workFrom == null)
        {
            // A completed one-node route may already have been cancelled by
            // navigation. Inspect its result before submitting the same job again.
            if (workPositionPath != null && workPositionPath.isDone())
            {
                final Path path = workPositionPath.getPath();
                final BlockPos endpoint = path == null || path.getEndNode() == null ? null : path.getEndNode().asBlockPos();
                if (endpoint != null && (plannedWorkTargets.isEmpty() || isWorkTargetReachableFrom(endpoint, nextTarget)))
                {
                    updateWorkFrom(endpoint);
                    blockedWorkTarget = null;
                }
                else if (path != null && path.getNodeCount() > 1 && !workPositionPath.isCancelled()
                           && worker.getNavigation().isInProgress()
                           && !((MinecoloniesAdvancedPathNavigate) worker.getNavigation()).isPathingStuck())
                {
                    // Let a useful partial route finish instead of cancelling it
                    // every time the worker state machine checks its endpoint.
                    return false;
                }
                else
                {
                    blockedWorkTarget = nextTarget.immutable();
                    blockedWorkOrigin = worker.blockPosition().immutable();
                    workPathRetryAt = world.getGameTime() + WORK_PATH_RETRY_TICKS;
                    plannerInvalidationReason = "work_target_unreachable";
                    plannedRouteTarget = null;
                    worker.getNavigation().stop();
                    if (com.minecolonies.api.util.CitizenAIDiagnostics.shouldLog(worker))
                    {
                        Log.getLogger().info("[AI-BUILDER] work-target-unreachable entity={} target={} origin={} endpoint={} nodes={} retryTicks={} feet={} eyeHeight={} currentSafe={} centeredReach={} actualReach={}",
                          worker.getCitizenData().getName(), nextTarget, blockedWorkOrigin, endpoint,
                          path == null ? 0 : path.getNodeCount(), WORK_PATH_RETRY_TICKS,
                          worker.position(), worker.getEyeHeight(), isWorkPositionSafe(worker.blockPosition()),
                          PathJobMoveCloseToXNearY.isWithinWorkRange(worker.blockPosition(), nextTarget, worker.getEyeHeight(), STANDARD_WORKING_RANGE),
                          isWorkTargetReachableFrom(worker.blockPosition(), nextTarget));
                    }
                }
                workPositionPath = null;
                return false;
            }

            if (workPositionPath == null)
            {
                if (nextTarget.equals(blockedWorkTarget) && worker.blockPosition().equals(blockedWorkOrigin)
                      && world.getGameTime() < workPathRetryAt)
                {
                    return false;
                }
                blockedWorkTarget = null;
                final BlockPos routePreference = !plannedWorkTargets.isEmpty()
                                                   ? choosePlannerAnchor(worker.blockPosition(), nearbyPosition)
                                                   : nearbyPosition;
                plannedRouteTarget = routePreference;
                final PathJobMoveCloseToXNearY pathJob = new PathJobMoveCloseToXNearY(
                  world,
                  AbstractPathJob.prepareStart(worker),
                  nextTarget,
                  routePreference,
                  STANDARD_WORKING_RANGE,
                  (int) worker.getAttribute(Attributes.FOLLOW_RANGE).getValue(),
                  worker,
                  canUseVerticalConstructionReach(nextTarget));
                workPositionPath = ((MinecoloniesAdvancedPathNavigate) worker.getNavigation()).setPathJob(
                  pathJob,
                  nextTarget,
                  1.0D,
                  false,
                  options -> options.setCanDrop(true));
            }

            return false;
        }

        if (!plannedWorkTargets.isEmpty()
              && !isWorkTargetReachableFrom(worker.blockPosition(), nextTarget)
              && worker.getNavigation().isInProgress())
        {
            return false;
        }

        if (!worker.isWorkerAtSiteWithMove(workFrom, STANDARD_WORKING_RANGE))
        {
            if (worker.getNavigation() instanceof MinecoloniesAdvancedPathNavigate pathNavigate && pathNavigate.isPathingStuck())
            {
                resetWorkPlanner("stuck", true);
            }
            return false;
        }

        if (!isWorkPositionSafe(workFrom))
        {
            resetWorkPlanner("work_position_unsafe", true);
            return false;
        }

        if (!plannedWorkTargets.isEmpty() && !isWorkTargetReachableFrom(worker.blockPosition(), nextTarget))
        {
            updateWorkFrom(null);
            return false;
        }

        if (plannedWorkTargets.isEmpty() && BlockPosUtil.getDistance2D(worker.blockPosition(), currentBlock) > STANDARD_WORKING_RANGE)
        {
            updateWorkFrom(null);
            return false;
        }

        if (!plannedWorkTargets.isEmpty())
        {
            MinecoloniesAIMetrics.recordBuilderPlannerInPlace(countCoveredTargets(worker.blockPosition()));
        }
        return true;
    }

    /**
     * Rebuilds the bounded operation window only when the structure stage or progress cursor changes.
     */
    private void updateWorkPlan(final BlockPos workOrderPosition)
    {
        if (structurePlacer == null || !structurePlacer.getB().hasBluePrint())
        {
            return;
        }

        final BuildingStructureHandler.Stage stage = structurePlacer.getB().getStage();
        final Tuple<BlockPos, BuildingStructureHandler.Stage> progress = getProgressPos();
        final BlockPos cursor = progress == null ? AbstractBlueprintIterator.NULL_POS : progress.getA();
        final boolean siteChanged = plannedWorkOrderPosition != null && plannedWorkOrderPosition.distSqr(workOrderPosition) > 25;

        if (!workPlanValid || plannedWorkStage != stage || siteChanged)
        {
            resetWorkPlanner(plannedWorkStage != stage ? "stage_changed" : siteChanged ? "work_area_changed" : "new_plan", siteChanged);
            plannedWorkStage = stage;
            plannedWorkOrderPosition = workOrderPosition;
            plannedProgressCursor = cursor;
            collectUpcomingWorkTargets(stage, cursor);
            workPlanValid = true;
            MinecoloniesAIMetrics.recordBuilderPlannerWindow(plannedWorkTargets.size());
            logWorkPlan("new_plan", cursor);
            return;
        }

        if (cursor.equals(plannedProgressCursor))
        {
            if (!plannedWorkTargets.isEmpty() && !isCurrentPlanTargetStillRelevant(stage))
            {
                resetWorkPlanner("next_target_changed", true);
                plannedWorkStage = stage;
                plannedWorkOrderPosition = workOrderPosition;
                plannedProgressCursor = cursor;
                collectUpcomingWorkTargets(stage, cursor);
                workPlanValid = true;
                MinecoloniesAIMetrics.recordBuilderPlannerWindow(plannedWorkTargets.size());
                logWorkPlan("target_changed", cursor);
            }
            return;
        }

        final BlockPos worldCursor = structurePlacer.getB().getProgressPosInWorld(cursor);
        final int completedTargetIndex = plannedWorkTargets.indexOf(worldCursor);
        if (completedTargetIndex < 0)
        {
            resetWorkPlanner("cursor_outside_window", true);
            plannedWorkStage = stage;
            plannedWorkOrderPosition = workOrderPosition;
            plannedProgressCursor = cursor;
            collectUpcomingWorkTargets(stage, cursor);
            workPlanValid = true;
            MinecoloniesAIMetrics.recordBuilderPlannerWindow(plannedWorkTargets.size());
            logWorkPlan("cursor_outside_window", cursor);
            return;
        }

        if (com.minecolonies.api.util.CitizenAIDiagnostics.shouldLog(worker))
        {
            Log.getLogger().info("[AI-BUILDER] action-progress entity={} workOrder={} stage={} completed={} remainingBeforeTrim={} next={}",
              worker.getCitizenData().getName(),
              job.getWorkOrder().getID(),
              stage,
              worldCursor,
              plannedWorkTargets.size(),
              completedTargetIndex + 1 < plannedWorkTargets.size() ? plannedWorkTargets.get(completedTargetIndex + 1) : "window_end");
        }
        plannedWorkTargets.subList(0, completedTargetIndex + 1).clear();
        plannedProgressCursor = cursor;
        if (plannedWorkTargets.isEmpty())
        {
            collectUpcomingWorkTargets(stage, cursor);
            MinecoloniesAIMetrics.recordBuilderPlannerWindow(plannedWorkTargets.size());
            logWorkPlan("window_refilled", cursor);
        }
    }

    private void logWorkPlan(final String reason, final BlockPos cursor)
    {
        if (com.minecolonies.api.util.CitizenAIDiagnostics.shouldLog(worker))
        {
            Log.getLogger().info("[AI-BUILDER] plan-window entity={} workOrder={} reason={} stage={} cursor={} targets={}",
              worker.getCitizenData().getName(),
              job.getWorkOrder().getID(),
              reason,
              plannedWorkStage,
              cursor,
              plannedWorkTargets);
        }
    }

    /**
     * Samples the real iterator order without advancing the live StructurePlacer iterator.
     */
    private void collectUpcomingWorkTargets(final BuildingStructureHandler.Stage stage, final BlockPos cursor)
    {
        plannedWorkTargets.clear();
        workPlanStageExhausted = false;
        if (stage == null)
        {
            return;
        }

        final boolean includeEntities = stage == BuildingStructureHandler.Stage.SPAWN || stage == BuildingStructureHandler.Stage.REMOVE;
        final boolean removing = stage == BuildingStructureHandler.Stage.REMOVE;
        final AbstractBlueprintIterator preview = structurePlacer.getA().createIteratorPreview(cursor, includeEntities, removing);
        final boolean forward = stage == BuildingStructureHandler.Stage.BUILD_SOLID
                                  || stage == BuildingStructureHandler.Stage.WEAK_SOLID
                                  || stage == BuildingStructureHandler.Stage.DECORATE
                                  || stage == BuildingStructureHandler.Stage.SPAWN;

        for (int scanned = 0; scanned < WORK_LOOKAHEAD_SCAN_LIMIT && plannedWorkTargets.size() < WORK_LOOKAHEAD_TARGET_LIMIT; scanned++)
        {
            final AbstractBlueprintIterator.Result result = forward ? preview.increment() : preview.decrement();
            if (result == AbstractBlueprintIterator.Result.AT_END)
            {
                workPlanStageExhausted = true;
                break;
            }
            if (result != AbstractBlueprintIterator.Result.NEW_BLOCK)
            {
                break;
            }

            final BlockPos localPos = preview.getProgressPos();
            final BlueprintPositionInfo info = preview.getBluePrintPositionInfo(localPos);
            if (info == null || info.getBlockInfo() == null)
            {
                continue;
            }

            final BlockPos worldPos = structurePlacer.getB().getProgressPosInWorld(localPos);
            if (world.isOutsideBuildHeight(worldPos))
            {
                continue;
            }
            if (!isUpcomingWorkOperation(stage, info, worldPos, includeEntities, removing))
            {
                continue;
            }
            plannedWorkTargets.add(worldPos.immutable());
        }
    }

    /**
     * Mirrors the Builder's stage filters for planning, without executing a placement or success callback.
     */
    private boolean isUpcomingWorkOperation(final BuildingStructureHandler.Stage stage,
                                            final BlueprintPositionInfo info,
                                            final BlockPos worldPos,
                                            final boolean includeEntities,
                                            final boolean removing)
    {
        final com.ldtteam.structurize.placement.structure.IStructureHandler handler = structurePlacer.getB();
        final BlockState blueprintState = info.getBlockInfo().getState();
        final BlockState worldState = world.getBlockState(worldPos);
        final Block blueprintBlock = blueprintState.getBlock();

        switch (stage)
        {
            case BUILD_SOLID:
                if (DONT_TOUCH_PREDICATE.test(info, worldPos, handler)
                      || !BlockUtils.canBlockFloatInAir(blueprintState)
                      || isDecoItem(blueprintBlock))
                {
                    return false;
                }
                break;
            case WEAK_SOLID:
                if (DONT_TOUCH_PREDICATE.test(info, worldPos, handler) || !BlockUtils.isWeakSolidBlock(blueprintState))
                {
                    return false;
                }
                break;
            case CLEAR_WATER:
                if (worldState.getFluidState().isEmpty())
                {
                    return false;
                }
                break;
            case CLEAR_NON_SOLIDS:
                if (DONT_TOUCH_PREDICATE.test(info, worldPos, handler) || !(blueprintBlock instanceof AirBlock) || world.isEmptyBlock(worldPos))
                {
                    return false;
                }
                break;
            case DECORATE:
                if (DONT_TOUCH_PREDICATE.test(info, worldPos, handler)
                      || (BlockUtils.isAnySolid(blueprintState) && !isDecoItem(blueprintBlock)))
                {
                    return false;
                }
                break;
            case SPAWN:
                if (DONT_TOUCH_PREDICATE.test(info, worldPos, handler) || info.getEntities().length == 0)
                {
                    return false;
                }
                break;
            case REMOVE_WATER:
                if (blueprintState.getFluidState().isEmpty())
                {
                    return false;
                }
                break;
            case REMOVE:
                if (worldState.getBlock() instanceof AirBlock
                      || blueprintBlock instanceof AirBlock
                      || !worldState.getFluidState().isEmpty()
                      || blueprintBlock == ModBlocks.blockSolidSubstitution.get()
                      || blueprintBlock == ModBlocks.blockSubstitution.get()
                      || worldState.getBlock() instanceof IBuilderUndestroyable)
                {
                    return false;
                }
                break;
            case CLEAR:
            default:
                if (worldState.getBlock() instanceof IBuilderUndestroyable
                      || worldState.getBlock() == Blocks.BEDROCK
                      || worldState.getBlock() instanceof AirBlock
                      || blueprintBlock == ModBlocks.blockFluidSubstitution.get()
                      || !worldState.getFluidState().isEmpty())
                {
                    return false;
                }
                break;
        }

        if (!removing
              && BlockUtils.areBlockStatesEqual(blueprintState,
                   worldState,
                   handler::replaceWithSolidBlock,
                   handler.fancyPlacement(),
                   handler::shouldBlocksBeConsideredEqual,
                   info.getBlockInfo().getTileEntityData(),
                   info.getBlockInfo().getTileEntityData() == null ? null : world.getBlockEntity(worldPos))
              && (!includeEntities || info.getEntities().length == 0))
        {
            return false;
        }
        return true;
    }

    /**
     * Selects the most useful future work cluster while preferring a short route from the Builder.
     */
    private BlockPos choosePlannerAnchor(final BlockPos currentPosition, final BlockPos workOrderPosition)
    {
        if (plannedWorkTargets.size() < 2)
        {
            return workOrderPosition;
        }

        BlockPos bestAnchor = plannedWorkTargets.get(0);
        double bestScore = Double.NEGATIVE_INFINITY;
        for (final BlockPos candidate : plannedWorkTargets)
        {
            final int covered = countCoveredTargets(candidate);
            final double score = covered * 100.0D
                                   - BlockPosUtil.getDistance2D(currentPosition, candidate) * 2.0D
                                   - BlockPosUtil.getDistance2D(workOrderPosition, candidate) * 0.25D
                                   + (candidate.equals(plannedRouteTarget) ? 1.0D : 0.0D);
            if (score > bestScore)
            {
                bestScore = score;
                bestAnchor = candidate;
            }
        }
        return bestAnchor;
    }

    private int countCoveredTargets(final BlockPos workPosition)
    {
        int covered = 0;
        for (final BlockPos target : plannedWorkTargets)
        {
            if (isWorkTargetReachableFrom(workPosition, target))
            {
                covered++;
            }
        }
        return covered;
    }

    private boolean isCurrentPlanTargetStillRelevant(final BuildingStructureHandler.Stage stage)
    {
        final BlockPos target = plannedWorkTargets.get(0);
        final boolean includeEntities = stage == BuildingStructureHandler.Stage.SPAWN || stage == BuildingStructureHandler.Stage.REMOVE;
        final boolean removing = stage == BuildingStructureHandler.Stage.REMOVE;
        final BlockPos localPos = structurePlacer.getB().getStructurePosFromWorld(target);
        final BlueprintPositionInfo info = structurePlacer.getB().getBluePrint().getBluePrintPositionInfo(localPos, includeEntities);
        return info != null
                 && info.getBlockInfo() != null
                 && !world.isOutsideBuildHeight(target)
                 && isUpcomingWorkOperation(stage, info, target, includeEntities, removing);
    }

    private boolean isWorkTargetReachableFrom(final BlockPos workPosition, final BlockPos target)
    {
        if (canUseVerticalConstructionReach(target))
        {
            final Vec3 feet = workPosition.equals(worker.blockPosition()) ? worker.position() : Vec3.atBottomCenterOf(workPosition);
            return PathJobMoveCloseToXNearY.isWithinHorizontalWorkRange(feet, target, STANDARD_WORKING_RANGE);
        }
        if (workPosition.equals(worker.blockPosition()))
        {
            return PathJobMoveCloseToXNearY.isWithinWorkRange(worker.position(), target, worker.getEyeHeight(), STANDARD_WORKING_RANGE);
        }
        return PathJobMoveCloseToXNearY.isWithinWorkRange(workPosition, target, worker.getEyeHeight(), STANDARD_WORKING_RANGE);
    }

    /** Restore the original Builder's vertical reach only inside its loaded work blueprint. */
    private boolean canUseVerticalConstructionReach(final BlockPos target)
    {
        if (!CitizenWorkSpeedConfig.builderVerticalReachCompatibility()
              || structurePlacer == null || !structurePlacer.getB().hasBluePrint()
              || world.isOutsideBuildHeight(target))
        {
            return false;
        }
        final BlockPos local = structurePlacer.getB().getStructurePosFromWorld(target);
        final var blueprint = structurePlacer.getB().getBluePrint();
        return local.getX() >= 0 && local.getX() < blueprint.getSizeX()
                 && local.getY() >= 0 && local.getY() < blueprint.getSizeY()
                 && local.getZ() >= 0 && local.getZ() < blueprint.getSizeZ();
    }

    /**
     * Finish the short approach which normal waypoint tolerance may omit. The
     * worker walks within its current cell; it is never snapped or teleported.
     */
    private boolean tryAlignCurrentWorkPosition(final BlockPos target)
    {
        if (!worker.onGround() || !world.getFluidState(worker.blockPosition()).isEmpty())
        {
            return false;
        }
        final BlockPos cell = worker.blockPosition();
        final Vec3 alignedFeet = new Vec3(cell.getX() + 0.5D, worker.getY(), cell.getZ() + 0.5D);
        final double dx = alignedFeet.x - worker.getX();
        final double dz = alignedFeet.z - worker.getZ();
        if (dx * dx + dz * dz < 0.000001D || dx * dx + dz * dz > 0.500001D
              || !PathJobMoveCloseToXNearY.isWithinWorkRange(alignedFeet, target, worker.getEyeHeight(), STANDARD_WORKING_RANGE))
        {
            return false;
        }
        final BlockPos support = BlockPos.containing(alignedFeet.x, alignedFeet.y - 0.01D, alignedFeet.z);
        if (SurfaceType.getSurfaceType(world, world.getBlockState(support), support, new PathingOptions()) != SurfaceType.WALKABLE
              || !world.noCollision(worker, worker.getBoundingBox().expandTowards(dx, 0.0D, dz)))
        {
            return false;
        }

        final long now = world.getGameTime();
        if (!target.equals(workAlignmentTarget) || !cell.equals(workAlignmentCell))
        {
            clearWorkAlignment();
            workAlignmentTarget = target.immutable();
            workAlignmentCell = cell.immutable();
        }
        if (now < workAlignmentRetryAt)
        {
            return false;
        }
        if (workAlignmentUntil > 0 && now >= workAlignmentUntil)
        {
            // Yield to ordinary route search if normal movement failed to align.
            workAlignmentUntil = 0;
            workAlignmentRetryAt = now + 40;
            return false;
        }
        if (workAlignmentUntil == 0)
        {
            workAlignmentUntil = now + 20;
            if (com.minecolonies.api.util.CitizenAIDiagnostics.shouldLog(worker))
            {
                Log.getLogger().info("[AI-BUILDER] work-position-align entity={} target={} feet={} desired={} attemptTicks=20",
                  worker.getCitizenData().getName(), target, worker.position(), alignedFeet);
            }
        }
        if (workPositionPath != null)
        {
            workPositionPath.cancel();
            workPositionPath = null;
        }
        worker.getNavigation().stop();
        updateWorkFrom(null);
        blockedWorkTarget = null;
        workPathRetryAt = 0;
        worker.getMoveControl().setWantedPosition(alignedFeet.x, alignedFeet.y, alignedFeet.z, 0.5D);
        return true;
    }

    private void clearWorkAlignment()
    {
        workAlignmentTarget = null;
        workAlignmentCell = null;
        workAlignmentUntil = 0;
        workAlignmentRetryAt = 0;
    }

    private boolean isWorkPositionSafe(final BlockPos workPosition)
    {
        if (workPosition == null || !world.getFluidState(workPosition).isEmpty())
        {
            return false;
        }

        final boolean alreadyStandingAtPosition = worker.blockPosition().equals(workPosition);
        if (alreadyStandingAtPosition)
        {
            // Do not reject a valid live position because centering its block
            // would move the worker's body into an adjacent partial obstacle.
            return world.noCollision(worker, worker.getBoundingBox());
        }
        final BlockPos support = workPosition.below();
        if (SurfaceType.getSurfaceType(world, world.getBlockState(support), support, new PathingOptions()) != SurfaceType.WALKABLE)
        {
            return false;
        }

        final double dx = workPosition.getX() + 0.5D - worker.getX();
        final double dy = workPosition.getY() - worker.getY();
        final double dz = workPosition.getZ() + 0.5D - worker.getZ();
        final AABB candidateBox = worker.getBoundingBox().move(dx, dy, dz);
        return world.noCollision(worker, candidateBox);
    }

    private void resetWorkPlanner(final String reason, final boolean clearWorkPosition)
    {
        clearWorkAlignment();
        blockedWorkTarget = null;
        blockedWorkOrigin = null;
        workPathRetryAt = 0;
        final boolean hadPlan = workPlanValid || plannedWorkStage != null || plannedProgressCursor != null || !plannedWorkTargets.isEmpty();
        if (workPositionPath != null)
        {
            workPositionPath.cancel();
            workPositionPath = null;
        }
        if (clearWorkPosition)
        {
            updateWorkFrom(null);
        }
        plannedWorkTargets.clear();
        plannedWorkStage = null;
        plannedProgressCursor = null;
        plannedWorkOrderPosition = null;
        plannedRouteTarget = null;
        workPlanValid = false;
        workPlanStageExhausted = false;
        plannerInvalidationReason = reason;
        if (hadPlan)
        {
            MinecoloniesAIMetrics.recordBuilderPlannerInvalidation(reason);
        }
    }

    /**
     * Describes the current cached planner state for focused GameTest diagnostics.
     *
     * @return concise planner state.
     */
    protected final String getWorkPlannerDebugSummary()
    {
        final String pathState = workPositionPath == null
                                   ? "none"
                                   : "done=" + workPositionPath.isDone()
                                       + ",cancelled=" + workPositionPath.isCancelled()
                                       + ",path=" + workPositionPath.getPath();
        return "valid=" + workPlanValid
                 + ",stage=" + plannedWorkStage
                 + ",progress=" + plannedProgressCursor
                 + ",targets=" + plannedWorkTargets
                 + ",stageExhausted=" + workPlanStageExhausted
                 + ",route=" + plannedRouteTarget
                 + ",workFrom=" + workFrom
                 + ",invalidation=" + plannerInvalidationReason
                 + ",blockedTarget=" + blockedWorkTarget
                 + ",pathResult=" + pathState;
    }

    @Override
    public void resetCurrentStructure()
    {
        super.resetCurrentStructure();
        resetWorkPlanner("structure_reset", true);
    }

    @Override
    public boolean shallReplaceSolidSubstitutionBlock(final Block worldBlock, final BlockState worldMetadata)
    {
        return false;
    }

    @Override
    public int getBlockMiningDelay(@NotNull final BlockState state, @NotNull final BlockPos pos)
    {
        return (int) (super.getBlockMiningDelay(state, pos) * SPEED_BUFF_0);
    }

    /**
     * Calculates after how many actions the AI should dump its inventory.
     *
     * @return the number of actions done before item dump.
     */
    @Override
    protected int getActionsDoneUntilDumping()
    {
        return ACTIONS_UNTIL_DUMP;
    }

    @Override
    protected void sendCompletionMessage(final IWorkOrder wo)
    {
        super.sendCompletionMessage(wo);

        final BlockPos position = wo.getLocation();
        boolean showManualSuffix = false;
        if (building.getManualMode())
        {
            showManualSuffix = true;
            for (final IWorkOrder workorder : building.getColony().getWorkManager().getWorkOrders().values())
            {
                if (workorder.getID() != wo.getID() && workorder.isClaimedBy(worker.getCitizenData()))
                {
                    showManualSuffix = false;
                }
            }
        }

        MutableComponent message;
        switch (wo.getWorkOrderType())
        {
            case REPAIR:
                message = Component.translatable(
                  COM_MINECOLONIES_COREMOD_ENTITY_BUILDER_REPAIRING_COMPLETE,
                  wo.getDisplayName(),
                  position.getX(),
                  position.getY(),
                  position.getZ());
                break;
            case REMOVE:
                message = Component.translatable(
                  COM_MINECOLONIES_COREMOD_ENTITY_BUILDER_DECONSTRUCTION_COMPLETE,
                  wo.getDisplayName(),
                  position.getX(),
                  position.getY(),
                  position.getZ());
                break;
            default:
                message = Component.translatable(
                  COM_MINECOLONIES_COREMOD_ENTITY_BUILDER_BUILD_COMPLETE,
                  wo.getDisplayName(),
                  position.getX(),
                  position.getY(),
                  position.getZ());
                break;
        }

        if (showManualSuffix)
        {
            message.append(Component.translatable(COM_MINECOLONIES_COREMOD_ENTITY_BUILDER_MANUAL_SUFFIX));
        }

        worker.getCitizenChatHandler().sendLocalizedChat(message);
    }
}
