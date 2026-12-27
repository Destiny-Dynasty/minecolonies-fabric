package com.minecolonies.coremod.entity.ai.citizen.miner;

import com.minecolonies.api.entity.ai.citizen.builder.IBuilderUndestroyable;
import com.minecolonies.api.util.WorldUtil;
import com.minecolonies.api.advancements.AdvancementTriggers;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.interactionhandling.ChatPriority;
import com.minecolonies.api.entity.ai.statemachine.AITarget;
import com.minecolonies.api.entity.ai.statemachine.states.AIWorkerState;
import com.minecolonies.api.entity.ai.statemachine.states.IAIState;
import com.minecolonies.api.entity.citizen.VisibleCitizenStatus;
import com.minecolonies.api.util.*;
import com.minecolonies.api.util.constant.Constants;
import com.minecolonies.coremod.colony.buildings.modules.MinerLevelManagementModule;
import com.minecolonies.coremod.colony.buildings.workerbuildings.BuildingMiner;
import com.minecolonies.coremod.colony.interactionhandling.StandardInteraction;
import com.minecolonies.coremod.colony.jobs.JobMiner;
import com.minecolonies.coremod.util.AdvancementUtils;
import com.minecolonies.coremod.util.WorkerUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;


import static com.minecolonies.api.entity.ai.statemachine.states.AIWorkerState.*;
import static com.minecolonies.api.research.util.ResearchConstants.MORE_ORES;
import static com.minecolonies.api.util.constant.Constants.TICKS_SECOND;
import static com.minecolonies.api.util.constant.StatisticsConstants.BLOCKS_MINED;
import static com.minecolonies.api.util.constant.StatisticsConstants.ORES_MINED;
import static com.minecolonies.api.util.constant.TranslationConstants.INVALID_MINESHAFT;
import static com.minecolonies.api.util.constant.TranslationConstants.NEEDS_BETTER_HUT;
import static com.minecolonies.coremod.colony.buildings.workerbuildings.BuildingMiner.initStructure;
import static com.minecolonies.coremod.util.WorkerUtil.getLastLadder;

/**
 * Class which handles the miner behaviour.
 */
public class EntityAIStructureMiner extends AbstractEntityAIExcavation<JobMiner>
{
    /**
     * Lead the miner to the other side of the shaft.
     */
    private static final int OTHER_SIDE_OF_SHAFT = 6;

    private static final Direction[] ORE_SIDES = Direction.values();

    /**
     * Batch sizes of ladders to request.
     */
    private static final int LADDER_REQUEST_BATCHES = 10;

    public static final String RENDER_META_TORCH = "torch";
    public static final String RENDER_META_STONE = "stone";
    public static final String RENDER_META_SHOVEL = "shovel";
    public static final String RENDER_META_PICKAXE = "pickaxe";

    /**
     * Return to chest after building level stacks.
     */
    private static final int MAX_BLOCKS_MINED = 64;
    public static final  int SHAFT_RADIUS     = 3;
    private static final int SAFE_CHECK_RANGE = 5;

    /**
     * Considered the base of the shaft
     */
    private static final int SHAFT_BASE_DEPTH = 8;

    /**
     * Possible rotations.
     */
    private static final int ROTATE_ONCE        = 1;
    private static final int ROTATE_TWICE       = 2;
    private static final int ROTATE_THREE_TIMES = 3;

    /**
     * Mining icon
     */
    private final static VisibleCitizenStatus MINING =
      new VisibleCitizenStatus(new ResourceLocation(Constants.MOD_ID, "textures/icons/work/miner.png"), "com.minecolonies.gui.visiblestatus.miner");

    //The current block to mine
    @Nullable
    private BlockPos minerWorkingLocation;

    //the last safe location now being air
    @Nullable
    private BlockPos currentStandingPosition;

    @Nullable
    private Node workingNode = null;

    /**
     * Constructor for the Miner. Defines the tasks the miner executes.
     *
     * @param job a fisherman job to use.
     */
    public EntityAIStructureMiner(@NotNull final JobMiner job)
    {
        super(job);
        super.registerTargets(
          /*
           * If IDLE - switch to start working.
           */
          new AITarget(IDLE, START_WORKING, 1),
          new AITarget(START_WORKING, this::startWorkingAtOwnBuilding, TICKS_SECOND),
          new AITarget(PREPARING, MINER_CHECK_MINESHAFT, 1),
          new AITarget(MINER_WALKING_TO_LADDER, this::goToLadder, TICKS_SECOND),
          new AITarget(MINER_REPAIRING_LADDER, this::repairLadder, STANDARD_DELAY),
          new AITarget(MINER_CHECK_MINESHAFT, this::checkMineShaft, TICKS_SECOND),
          new AITarget(MINER_MINING_SHAFT, this::doShaftMining, STANDARD_DELAY),
          new AITarget(MINER_BUILDING_SHAFT, this::doShaftBuilding, STANDARD_DELAY),
          new AITarget(MINER_MINING_NODE, this::executeNodeMining, STANDARD_DELAY)
        );
        worker.setCanPickUpLoot(true);
    }

    @Override
    public Class<BuildingMiner> getExpectedBuildingClass()
    {
        return BuildingMiner.class;
    }

    //Miner wants to work but is not at building
    @NotNull
    private IAIState startWorkingAtOwnBuilding()
    {
        worker.getCitizenData().setVisibleStatus(VisibleCitizenStatus.WORKING);
        if ((building.getLadderLocation() == null || worker.getY() >= building.getPosition().getY()) && walkToBuilding())
        {
            return START_WORKING;
        }

        if (building.getLadderLocation() == null || building.getCobbleLocation() == null)
        {
            worker.getCitizenData().triggerInteraction(new StandardInteraction(Component.translatable(INVALID_MINESHAFT), ChatPriority.BLOCKING));
            return START_WORKING;
        }

        if (!job.hasWorkOrder())
        {
            building.searchWorkOrder();
            if (job.hasWorkOrder()) return LOAD_STRUCTURE;
        }
        return PREPARING;
    }

    @Override
    public int getBreakSpeedLevel()
    {
        return getPrimarySkillLevel();
    }

    @Override
    public int getPlaceSpeedLevel()
    {
        return getSecondarySkillLevel();
    }

    @Override
    protected int getActionsDoneUntilDumping()
    {
        return building.getBuildingLevel() * MAX_BLOCKS_MINED;
    }

    @Override
    public IAIState doMining()
    {
        if (blockToMine == null)
        {
            return BUILDING_STEP;
        }

        if (!WorldUtil.isBlockLoaded(world, blockToMine)) return getState();
        final BlockState blockState = world.getBlockState(blockToMine);
        if (!IColonyManager.getInstance().getCompatibilityManager().isOre(blockState))
        {
            blockToMine = getSurroundingOreOrDefault(blockToMine);
        }

        if (world.getBlockState(blockToMine).isAir())
        {
            return BUILDING_STEP;
        }

        if (!containAdjacentFluids(blockToMine)) return getState();
        if (!mineBlock(blockToMine, getCurrentWorkingPosition()))
        {
            worker.swing(InteractionHand.MAIN_HAND);
            return getState();
        }

        blockToMine = getSurroundingOreOrDefault(blockToMine);
        if (IColonyManager.getInstance().getCompatibilityManager().isOre(world.getBlockState(blockToMine)))
        {
            return getState();
        }

        worker.decreaseSaturationForContinuousAction();
        return BUILDING_STEP;
    }

    @Override
    public boolean shouldSilkTouchBlock(final BlockState curBlockState)
    {
        return IColonyManager.getInstance().getCompatibilityManager().isOre(curBlockState);
    }

    private BlockPos getSurroundingOreOrDefault(final BlockPos pos)
    {
        final var compatibility = IColonyManager.getInstance().getCompatibilityManager();
        final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (final Direction direction : ORE_SIDES)
        {
            cursor.setWithOffset(pos, direction);
            if (WorldUtil.isBlockLoaded(world, cursor) && compatibility.isOre(world.getBlockState(cursor))) return cursor.immutable();
        }
        return pos;
    }

    /**
     * Walking to the ladder to check out the mine.
     *
     * @return next IAIState.
     */
    @NotNull
    private IAIState goToLadder()
    {
        if (walkToLadder())
        {
            return MINER_WALKING_TO_LADDER;
        }
        return MINER_REPAIRING_LADDER;
    }

    private boolean walkToLadder()
    {
        return walkToBlock(building.getLadderLocation());
    }

    @NotNull
    private IAIState repairLadder()
    {
        final BlockPos ladder = building.getLadderLocation();
        final BlockPos backing = building.getCobbleLocation();
        if (ladder == null || backing == null) return START_WORKING;
        if (!WorldUtil.isBlockLoaded(world, ladder) || !WorldUtil.isBlockLoaded(world, backing)) return getState();
        final int bottom = getLastLadder(ladder, world);
        if (bottom <= world.getMinBuildHeight()) return MINER_CHECK_MINESHAFT;
        final BlockPos next = ladder.atY(bottom - 1);
        if (world.getBlockState(next).canOcclude()) return MINER_CHECK_MINESHAFT;
        return placeLadderStep(next, backing.atY(bottom - 1), ladder.atY(bottom), true) ? MINER_CHECK_MINESHAFT : getState();
    }

    /** Cover the support and ladder separately so interruptions can resume either half exactly once. */
    private boolean placeLadderStep(final BlockPos ladder, final BlockPos support, final BlockPos stand, final boolean repair)
    {
        final Direction direction = Direction.getNearest(ladder.getX() - support.getX(), 0, ladder.getZ() - support.getZ());
        if (direction.getAxis().isVertical() || !ladder.relative(direction.getOpposite()).equals(support)) return false;
        final BlockState ladderState = Blocks.LADDER.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, direction);
        final BlockState back = getLadderBackFillBlock().defaultBlockState();
        final BlockState previous = world.getBlockState(support);
        if (previous != back && !(repair && ladderState.canSurvive(world, ladder)))
        {
            if (!checkIfRequestForItemExistOrCreate(new ItemStack(back.getBlock()), COBBLE_REQUEST_BATCHES, 1)
                  || (!previous.canBeReplaced() && !mineBlock(support, stand))
                  || !WorkerUtil.placeBlockFromInventory(worker, support, back)) return false;
        }
        final BlockState current = world.getBlockState(ladder);
        if (current == ladderState) return true;
        return checkIfRequestForItemExistOrCreate(new ItemStack(Blocks.LADDER), LADDER_REQUEST_BATCHES, 1)
                 && (current.canBeReplaced() || mineBlock(ladder, stand))
                 && WorkerUtil.placeBlockFromInventory(worker, ladder, ladderState);
    }

    /**
     * Get the ladderback fill block. Cobble for overworld, netherrack for nether.
     *
     * @return the ladderback fill block.
     */
    private Block getLadderBackFillBlock()
    {
        if (WorldUtil.isNetherType(world))
        {
            return Blocks.NETHERRACK;
        }
        return Blocks.COBBLESTONE;
    }

    @NotNull
    private IAIState checkMineShaft()
    {
        final BuildingMiner buildingMiner = building;
        // Check if we reached the bottom of the shaft
        final BlockPos top = buildingMiner.getLadderLocation();
        if (top == null || buildingMiner.getCobbleLocation() == null) return START_WORKING;
        if (!WorldUtil.isBlockLoaded(world, top)) return getState();
        final int lastLadder = getLastLadder(top, world);
        if (lastLadder < world.getMinBuildHeight() + SHAFT_BASE_DEPTH)
        {
            AdvancementUtils.TriggerAdvancementPlayersForColony(job.getColony(), AdvancementTriggers.DEEP_MINE::trigger);
        }

        // Check if we reached the mineshaft depth limit
        if (lastLadder < buildingMiner.getDepthLimit(world))
        {
            //If the miner hut has been placed too deep.
            if (buildingMiner.getFirstModuleOccurance(MinerLevelManagementModule.class).getNumberOfLevels() == 0)
            {
                worker.getCitizenData().triggerInteraction(new StandardInteraction(Component.translatable(NEEDS_BETTER_HUT), ChatPriority.BLOCKING));
                return IDLE;
            }
            worker.getCitizenData().setVisibleStatus(MINING);
            return MINER_MINING_NODE;
        }
        worker.getCitizenData().setVisibleStatus(MINING);
        return MINER_MINING_SHAFT;
    }

    private IAIState doShaftMining()
    {
        final BlockPos top = building.getLadderLocation();
        final BlockPos backing = building.getCobbleLocation();
        if (top == null || backing == null) return START_WORKING;
        final int dx = top.getX() - backing.getX();
        final int dz = top.getZ() - backing.getZ();
        if (Math.abs(dx) + Math.abs(dz) != 1)
        {
            worker.getCitizenData().triggerInteraction(new StandardInteraction(Component.translatable(INVALID_MINESHAFT), ChatPriority.BLOCKING));
            return IDLE;
        }

        final int centerX = top.getX() + SHAFT_RADIUS * dx;
        final int centerZ = top.getZ() + SHAFT_RADIUS * dz;
        if (!WorldUtil.areChunksLoaded(world, centerX - SAFE_CHECK_RANGE, centerZ - SAFE_CHECK_RANGE, centerX + SAFE_CHECK_RANGE, centerZ + SAFE_CHECK_RANGE))
        {
            walkToBlock(top);
            return MINER_MINING_SHAFT;
        }
        final int bottom = getLastLadder(top, world);
        if (bottom < building.getDepthLimit(world)) return MINER_CHECK_MINESHAFT;
        if (!selectShaftBlock(top, bottom, centerX, centerZ)) return MINER_MINING_SHAFT;
        if (minerWorkingLocation == null) return advanceLadder(top, backing, bottom, centerX, centerZ);
        if (mineBlock(minerWorkingLocation, currentStandingPosition)) worker.decreaseSaturationForContinuousAction();
        return MINER_MINING_SHAFT;
    }

    private IAIState advanceLadder(final BlockPos top, final BlockPos backing, final int bottom, final int centerX, final int centerZ)
    {
        final BlockPos nextLadder = top.atY(bottom - 1);
        final BlockPos nextCobble = backing.atY(bottom - 1);
        final MinerLevelManagementModule module = building.getFirstModuleOccurance(MinerLevelManagementModule.class);
        if (!module.hasStartingLevelShaft()) module.setStartingLevelShaft(nextCobble.getY() - 4);
        if (nextCobble.getY() < module.getStartingLevelShaft()) return MINER_BUILDING_SHAFT;
        if (!world.getBlockState(nextLadder).canOcclude()) return MINER_REPAIRING_LADDER;
        final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int x = centerX - SAFE_CHECK_RANGE; x <= centerX + SAFE_CHECK_RANGE; ++x)
        {
            for (int z = centerZ - SAFE_CHECK_RANGE; z <= centerZ + SAFE_CHECK_RANGE; ++z)
            {
                if (!secureBlock(cursor.set(x, bottom - 2, z), currentStandingPosition)) return MINER_MINING_SHAFT;
            }
        }

        if (!placeLadderStep(nextLadder, nextCobble, top.atY(bottom), false)) return MINER_MINING_SHAFT;
        incrementActionsDoneAndDecSaturation();
        return MINER_CHECK_MINESHAFT;
    }

    /**
     * Scan the safety perimeter and interior in one pass, retaining the original search order and scoring.
     * False means a fluid still needs material, while a null target on success means a cleared layer.
     */
    private boolean selectShaftBlock(final BlockPos top, final int bottom, final int centerX, final int centerZ)
    {
        final BlockPos origin = minerWorkingLocation == null ? top.atY(bottom + 1) : minerWorkingLocation;
        if (minerWorkingLocation == null || origin.getY() == bottom || origin.getY() == bottom + 1)
        {
            final BlockState target = world.getBlockState(origin);
            if (!target.isAir() && !target.is(Blocks.LADDER) && !target.liquid()
                  && !(target.getBlock() instanceof IBuilderUndestroyable) && target.getDestroySpeed(world, origin) >= 0)
            {
                if (minerWorkingLocation == null || currentStandingPosition == null) currentStandingPosition = origin;
                minerWorkingLocation = origin;
                return true;
            }
        }
        currentStandingPosition = origin;
        final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        int bestX = 0, bestZ = 0;
        double best = Double.POSITIVE_INFINITY;
        for (int x = centerX + SAFE_CHECK_RANGE; x >= centerX - SAFE_CHECK_RANGE; --x)
        {
            for (int z = centerZ - SAFE_CHECK_RANGE; z <= centerZ + SAFE_CHECK_RANGE; ++z)
            {
                if (x == top.getX() && z == top.getZ()) continue;
                cursor.set(x, bottom, z);
                BlockState state = world.getBlockState(cursor);
                if (state.isAir()) continue;
                if (state.is(Blocks.WATER) || state.is(Blocks.LAVA))
                {
                    if (!containFluid(cursor, state)) return false;
                    state = world.getBlockState(cursor);
                }
                if (Math.abs(x - centerX) > SHAFT_RADIUS || Math.abs(z - centerZ) > SHAFT_RADIUS
                      || state.isAir() || state.getDestroySpeed(world, cursor) < 0 || state.getBlock() instanceof IBuilderUndestroyable) continue;
                final double local = cursor.distSqr(origin);
                final double distance = cursor.distSqr(top) + local * local;
                if (distance < best)
                {
                    bestX = x;
                    bestZ = z;
                    best = distance;
                }
            }
        }
        if (best == Double.POSITIVE_INFINITY)
        {
            minerWorkingLocation = null;
            return true;
        }

        minerWorkingLocation = new BlockPos(bestX, bottom, bestZ);
        best = Double.POSITIVE_INFINITY;
        for (int x = bestX + 1; x >= bestX - 1; --x)
        {
            for (int z = bestZ - 1; z <= bestZ + 1; ++z)
            {
                if (x == bestX && z == bestZ) continue;
                cursor.set(x, bottom, z);
                final double distance = cursor.distSqr(top);
                if (distance < best && world.isEmptyBlock(cursor))
                {
                    currentStandingPosition = cursor.immutable();
                    best = distance;
                }
            }
        }
        return true;
    }

    @NotNull
    private IAIState doShaftBuilding()
    {
        if (walkToBuilding())
        {
            return MINER_BUILDING_SHAFT;
        }

        final BlockPos ladderPos = building.getLadderLocation();
        final int lastLadder = getLastLadder(ladderPos, world) + 1;

        final BlockPos vector = ladderPos.subtract(building.getCobbleLocation());
        final int xOffset = SHAFT_RADIUS * vector.getX();
        final int zOffset = SHAFT_RADIUS * vector.getZ();

        initStructure(null, 0, new BlockPos(ladderPos.getX() + xOffset, lastLadder + 1, ladderPos.getZ() + zOffset), building, world, job);
        return LOAD_STRUCTURE;
    }

    @NotNull
    private IAIState executeNodeMining()
    {
        final MinerLevelManagementModule module = building.getFirstModuleOccurance(MinerLevelManagementModule.class);
        final MinerLevel level = module.getCurrentLevel();
        if (level == null)
        {
            workingNode = null;
            return MINER_CHECK_MINESHAFT;
        }
        return searchANodeToMine(level);
    }

    private IAIState searchANodeToMine(@NotNull final MinerLevel currentLevel)
    {
        final BuildingMiner buildingMiner = building;
        if (buildingMiner == null)
        {
            return IDLE;
        }

        final MinerLevelManagementModule module = building.getFirstModuleOccurance(MinerLevelManagementModule.class);
        // A level selection can change while the worker walks. Coordinates alone are shared by all depths.
        if (workingNode == null || workingNode.getStatus() == Node.NodeStatus.COMPLETED || currentLevel.resolve(workingNode) != workingNode)
        {
            workingNode = module.getActiveNode();

            if (workingNode == null)
            {
                final int levelId = module.getLevelId(currentLevel);
                if (levelId > 0)
                {
                    module.setCurrentLevel(levelId - 1);
                }
            }
            return MINER_CHECK_MINESHAFT;
        }

        //normal facing +x
        int rotation = 0;

        if (workingNode.getParent() == null || currentLevel.getNode(workingNode.getParent()) == null)
        {
            module.setActiveNode(null);
            workingNode = null;
            return MINER_CHECK_MINESHAFT;
        }
        final int workingNodeX = workingNode.getX() > workingNode.getParent().getX() ? 1 : 0;
        final int workingNodeZ = workingNode.getZ() > workingNode.getParent().getZ() ? 1 : 0;
        final int vectorX = workingNode.getX() < workingNode.getParent().getX() ? -1 : workingNodeX;
        final int vectorZ = workingNode.getZ() < workingNode.getParent().getZ() ? -1 : workingNodeZ;

        if (vectorX == -1)
        {
            rotation = ROTATE_TWICE;
        }
        else if (vectorZ == -1)
        {
            rotation = ROTATE_THREE_TIMES;
        }
        else if (vectorZ == 1)
        {
            rotation = ROTATE_ONCE;
        }


        if (workingNode.getRot().isPresent() && workingNode.getRot().get() != rotation)
        {
            Log.getLogger().warn("Calculated rotation doesn't match recorded: x:" + workingNodeX + " z:" + workingNodeZ);
        }

        final Node parentNode = currentLevel.getNode(workingNode.getParent());

        if (parentNode != null && parentNode.getStyle() != Node.NodeType.SHAFT && parentNode.getStatus() != Node.NodeStatus.COMPLETED)
        {
            workingNode = parentNode;
            workingNode.setStatus(Node.NodeStatus.AVAILABLE);
            module.setActiveNode(parentNode);
            buildingMiner.markDirty();
            //We need to make sure to walk back to the last valid parent
            return MINER_CHECK_MINESHAFT;
        }
        @NotNull final BlockPos standingPosition = new BlockPos(workingNode.getParent().getX(), currentLevel.getDepth(), workingNode.getParent().getZ());
        currentStandingPosition = standingPosition;
        if ((workingNode.getStatus() == Node.NodeStatus.AVAILABLE || workingNode.getStatus() == Node.NodeStatus.IN_PROGRESS) && !walkToBlock(standingPosition))
        {
            workingNode.setRot(rotation);
            return executeStructurePlacement(workingNode, standingPosition, rotation);
        }
        return MINER_CHECK_MINESHAFT;
    }

    private boolean secureBlock(@NotNull final BlockPos curBlock, @NotNull final BlockPos safeStand)
    {
        final BlockState state = world.getBlockState(curBlock);
        if ((state.blocksMotion() || state.is(Blocks.TORCH)) && !IColonyManager.getInstance().getCompatibilityManager().isOre(state))
        {
            return true;
        }
        final Block fill = getMainFillBlock();
        if (!checkIfRequestForItemExistOrCreate(new ItemStack(fill), COBBLE_REQUEST_BATCHES, 1)) return false;
        final BlockPos site = curBlock.immutable();
        if (!state.canBeReplaced() && !mineBlock(site, safeStand))
        {
            setDelay(1);
            return false;
        }
        // Keep the original limit of a single repaired floor block per action.
        WorkerUtil.placeBlockFromInventory(worker, site, fill.defaultBlockState());
        return false;
    }

    private IAIState executeStructurePlacement(@NotNull final Node mineNode, @NotNull final BlockPos standingPosition, final int rotation)
    {
        if (mineNode.getStatus() != Node.NodeStatus.IN_PROGRESS)
        {
            mineNode.setStatus(Node.NodeStatus.IN_PROGRESS);
            building.markDirty();
        }
        if (!job.hasWorkOrder())
        {
            initStructure(mineNode, rotation, new BlockPos(mineNode.getX(), standingPosition.getY(), mineNode.getZ()), building, world, job);
        }
        // Contain water and lava beside each actual target in doMining, also for resumed orders.
        workingNode = null;
        return LOAD_STRUCTURE;
    }

    @Override
    public IAIState afterStructureLoading()
    {
        return BUILDING_STEP;
    }

    @Override
    public void executeSpecificCompleteActions()
    {
        final MinerLevelManagementModule module = building.getFirstModuleOccurance(MinerLevelManagementModule.class);
        final var order = job.getWorkOrder();
        if (order == null || !order.canBeMadeBy(job))
        {
            checkIfCanceled();
            return;
        }
        final var plan = job.getBlueprint();
        if (plan != null)
        {
            // The player may have selected another depth in the UI during construction.
            final BlockPos site = order.getLocation();
            MinerLevel level = null;
            for (final MinerLevel candidate : module.getLevels())
            {
                if (candidate.getDepth() == site.getY())
                {
                    level = candidate;
                    break;
                }
            }
            if (plan.getName().contains("minermainshaft"))
            {
                if (level == null)
                {
                    level = new MinerLevel(building, site.getY(), WorkerUtil.findFirstLevelSign(plan, site));
                    module.addLevel(level);
                    module.setCurrentLevel(module.getNumberOfLevels() - 1);
                }
            }
            else if (level != null)
            {
                final Node siteNode = level.getOpenNode(new Vec2i(site.getX(), site.getZ()));
                if (siteNode != null)
                {
                    level.closeNextNode(order.getRotation(), siteNode, world);
                    if (module.getCurrentLevel() == level)
                    {
                        module.setActiveNode(null);
                        module.setOldNode(siteNode);
                    }
                }
            }
            if (level != null) WorkerUtil.updateLevelSign(world, level, module.getLevelId(level));
        }
        workingNode = null;
        super.executeSpecificCompleteActions();
        building.markDirty();
    }

    /**
     * Calculates the working position.
     * <p>
     * Takes a min distance from width and length.
     * <p>
     * Then finds the floor level at that distance and then check if it does contain two air levels.
     *
     * @param targetPosition the position to work at.
     * @return BlockPos position to work from.
     */
    @Override
    public BlockPos getWorkingPosition(final BlockPos targetPosition)
    {
        return getNodeMiningPosition(targetPosition);
    }

    /**
     * Create a save mining position for the miner.
     *
     * @param blockToMine block which should be mined or placed.
     * @return the save position.
     */
    private BlockPos getNodeMiningPosition(final BlockPos blockToMine)
    {
        final MinerLevelManagementModule module = building.getFirstModuleOccurance(MinerLevelManagementModule.class);
        final var order = job.getWorkOrder();
        final MinerLevel level = module.getCurrentLevel();
        if (order == null || level == null || order.getLocation().getY() != level.getDepth()) return blockToMine;
        final BlockPos site = order.getLocation();
        final Node node = level.getNode(new Vec2i(site.getX(), site.getZ()));
        if (node == null || node.getParent() == null) return blockToMine;
        final Vec2i parentPos = node.getParent();
        final Node parent = level.getNode(parentPos);
        if (parent == null) return blockToMine;
        if (parent.getStyle() != Node.NodeType.SHAFT) return new BlockPos(parentPos.getX(), level.getDepth(), parentPos.getZ());

        final BlockPos ladder = building.getLadderLocation();
        if (ladder == null || building.getCobbleLocation() == null) return blockToMine;
        final BlockPos vector = ladder.subtract(building.getCobbleLocation());
        return new BlockPos(ladder.getX() + vector.getX() * OTHER_SIDE_OF_SHAFT, level.getDepth(), ladder.getZ() + vector.getZ() * OTHER_SIDE_OF_SHAFT);
    }

    @Override
    public boolean shallReplaceSolidSubstitutionBlock(final Block worldBlock, final BlockState worldMetadata)
    {
        return IColonyManager.getInstance().getCompatibilityManager().isOre(worldMetadata);
    }

    @Override
    protected void triggerMinedBlock(@NotNull final BlockState blockToMine)
    {
        super.triggerMinedBlock(blockToMine);

        if (IColonyManager.getInstance().getCompatibilityManager().isLuckyBlock(blockToMine.getBlock()))
        {
            final double chance = 1 + job.getColony().getResearchManager().getResearchEffects().getEffectStrength(MORE_ORES);
            collectDrop(IColonyManager.getInstance().getCompatibilityManager().getRandomLuckyOre(chance, building.getBuildingLevel()));
        }

        if (IColonyManager.getInstance().getCompatibilityManager().isOre(blockToMine))
        {
            building.getColony().getStatisticsManager().increment(ORES_MINED);
        }
        building.getColony().getStatisticsManager().increment(BLOCKS_MINED);
    }

    @Override
    protected boolean checkIfCanceled()
    {
        final var order = job.getWorkOrder();
        if (order != null && !order.canBeMadeBy(job))
        {
            // A stale job id can point at a different mine. Detach without deleting its real owner's order.
            job.setBlueprint(null);
            job.setWorkOrder(null);
            resetCurrentStructure();
            building.cancelAllRequestsOfCitizen(worker.getCitizenData());
            return true;
        }
        if (order == null && job.hasWorkOrder() || structurePlacer != null && !structurePlacer.getB().hasBluePrint())
        {
            handleSpecificCancelActions();
            building.cancelAllRequestsOfCitizen(worker.getCitizenData());
            return true;
        }
        if (!isThereAStructureToBuild()) return getState() == BUILDING_STEP;
        return order != null && getState() != PICK_UP_RESIDUALS && !WorldUtil.isBlockLoaded(world, order.getLocation());
    }
}
