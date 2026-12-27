package com.minecolonies.coremod.entity.ai.citizen.farmer;

import com.google.common.reflect.TypeToken;
import com.minecolonies.api.advancements.AdvancementTriggers;
import com.minecolonies.api.colony.fields.IField;
import com.minecolonies.api.colony.interactionhandling.ChatPriority;
import com.minecolonies.api.colony.requestsystem.requestable.StackList;
import com.minecolonies.api.compatibility.Compatibility;
import com.minecolonies.api.entity.ai.statemachine.AITarget;
import com.minecolonies.api.entity.ai.statemachine.states.AIWorkerState;
import com.minecolonies.api.entity.ai.statemachine.states.IAIState;
import com.minecolonies.api.entity.citizen.AbstractEntityCitizen;
import com.minecolonies.api.entity.citizen.VisibleCitizenStatus;
import com.minecolonies.api.items.ModItems;
import com.minecolonies.api.util.InventoryUtils;
import com.minecolonies.api.util.ItemStackUtils;
import com.minecolonies.api.util.Tuple;
import com.minecolonies.api.util.WorldUtil;
import com.minecolonies.api.util.constant.Constants;
import com.minecolonies.api.util.constant.ToolType;
import com.minecolonies.api.util.constant.translation.RequestSystemTranslationConstants;
import com.minecolonies.coremod.Network;
import com.minecolonies.coremod.blocks.BlockScarecrow;
import com.minecolonies.coremod.colony.buildings.modules.FieldsModule;
import com.minecolonies.coremod.colony.buildings.workerbuildings.BuildingFarmer;
import com.minecolonies.coremod.colony.fields.FarmField;
import com.minecolonies.coremod.colony.interactionhandling.StandardInteraction;
import com.minecolonies.coremod.colony.jobs.JobFarmer;
import com.minecolonies.coremod.entity.ai.basic.AbstractEntityAICrafting;
import com.minecolonies.coremod.network.messages.client.CompostParticleMessage;
import com.minecolonies.coremod.util.AdvancementUtils;
import com.minecolonies.fabric.network.PacketDistributor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

import static com.minecolonies.api.entity.ai.statemachine.states.AIWorkerState.*;
import static com.minecolonies.api.research.util.ResearchConstants.FARMING;
import static com.minecolonies.api.util.constant.CitizenConstants.BLOCK_BREAK_SOUND_RANGE;
import static com.minecolonies.api.util.constant.Constants.STACKSIZE;
import static com.minecolonies.api.util.constant.Constants.TICKS_SECOND;
import static com.minecolonies.api.util.constant.StatisticsConstants.CROPS_HARVESTED;
import static com.minecolonies.api.util.constant.StatisticsConstants.LAND_TILLED;
import static com.minecolonies.api.util.constant.ToolLevelConstants.TOOL_LEVEL_WOOD_OR_GOLD;
import static com.minecolonies.api.util.constant.TranslationConstants.NO_FREE_FIELDS;

/**
 * Farmer AI class. Created: December 20, 2014
 */
public class EntityAIWorkFarmer extends AbstractEntityAICrafting<JobFarmer, BuildingFarmer>
{
    /**
     * Return to chest after this amount of stacks.
     */
    private static final int MAX_BLOCKS_MINED = 64;

    /**
     * The standard delay the farmer should have.
     */
    private static final int STANDARD_DELAY = 40;

    /**
     * The smallest delay the farmer should have.
     */
    private static final int SMALLEST_DELAY = 1;

    /**
     * The bonus the farmer gains each update is level/divider.
     */
    private static final double DELAY_DIVIDER = 1;

    /**
     * The EXP Earned per harvest.
     */
    private static final double XP_PER_HARVEST = 0.5;

    /**
     * The maximum depth to search for a surface
     */
    private static final int MAX_DEPTH = 5;

    /**
     * Farming icon
     */
    private static final VisibleCitizenStatus FARMING_ICON =
      new VisibleCitizenStatus(new ResourceLocation(Constants.MOD_ID, "textures/icons/work/farmer.png"), "com.minecolonies.gui.visiblestatus.farmer");

    /**
     * Changed after finished harvesting in order to dump the inventory.
     */
    private boolean shouldDumpInventory = false;

    /**
     * The offset to work at relative to the scarecrow.
     */
    @Nullable
    private BlockPos workingOffset;

    /** Destination of this step. Verify its height and eligibility again on arrival. */
    private BlockPos workSurface;

    /**
     * The previous position which has been worked at.
     */
    @Nullable
    private BlockPos prevPos;

    /**
     * Field, stage and dimensions associated with the cached spiral parcel cursor.
     */
    @Nullable
    private FarmField traversalField;

    @Nullable
    private FarmField.Stage traversalStage;

    private int traversalNorthRadius = -1;
    private int traversalEastRadius = -1;
    private int traversalSouthRadius = -1;
    private int traversalWestRadius = -1;

    /**
     * The current index within the current field
     */
    private int cell = -1;

    /**
     * Constructor for the Farmer. Defines the tasks the Farmer executes.
     *
     * @param job a farmer job to use.
     */
    public EntityAIWorkFarmer(@NotNull final JobFarmer job)
    {
        super(job);
        super.registerTargets(
          new AITarget(PREPARING, this::prepareForFarming, TICKS_SECOND),
          new AITarget(FARMER_HOE, this::workAtField, 5),
          new AITarget(FARMER_PLANT, this::workAtField, 5),
          new AITarget(FARMER_HARVEST, this::workAtField, 5)
        );
        worker.setCanPickUpLoot(true);
    }

    @Override
    public Class<BuildingFarmer> getExpectedBuildingClass()
    {
        return BuildingFarmer.class;
    }

    /**
     * Called to check when the InventoryShouldBeDumped.
     *
     * @return true if the conditions are met
     */
    @Override
    protected boolean wantInventoryDumped()
    {
        if (shouldDumpInventory || job.getActionsDone() >= getActionRewardForCraftingSuccess())
        {
            shouldDumpInventory = false;
            return true;
        }
        return super.wantInventoryDumped();
    }

    @Override
    protected int getActionRewardForCraftingSuccess()
    {
        return MAX_BLOCKS_MINED;
    }

    @Override
    protected void updateRenderMetaData()
    {
        worker.setRenderMetadata((getState() == FARMER_PLANT || getState() == FARMER_HARVEST) ? RENDER_META_WORKING : "");
    }

    @Override
    protected IAIState decide()
    {
        IAIState state = super.decide();

        if (state == IDLE)
        {
            return PREPARING;
        }
        return state;
    }

    @Override
    protected int getActionsDoneUntilDumping()
    {
        return MAX_BLOCKS_MINED;
    }

    /**
     * Prepares the farmer for farming. Also requests the tools and checks if the farmer has sufficient fields.
     *
     * @return the next IAIState
     */
    @NotNull
    private IAIState prepareForFarming()
    {
        worker.getCitizenData().setIdleAtJob(true);

        if (building == null || building.getBuildingLevel() < 1)
        {
            return PREPARING;
        }

        final FieldsModule module = building.getFirstModuleOccurance(FieldsModule.class);
        final List<IField> owned = module.claimAndGetOwnedFields();

        if (owned.size() == building.getMaxBuildingLevel())
        {
            AdvancementUtils.TriggerAdvancementPlayersForColony(building.getColony(), AdvancementTriggers.MAX_FIELDS::trigger);
        }

        if (owned.isEmpty())
        {
            if (worker.getCitizenData() != null)
            {
                worker.getCitizenData().triggerInteraction(new StandardInteraction(Component.translatable(NO_FREE_FIELDS), ChatPriority.BLOCKING));
            }
            return IDLE;
        }

        final boolean hasCompost = InventoryUtils.hasItemInItemHandler(getInventory(), this::isCompost);
        if (!hasCompost && InventoryUtils.hasBuildingEnoughElseCount(building, this::isCompost, 1) == 0)
        {
            if (building.requestFertilizer() && !building.hasWorkerOpenRequestsOfType(worker.getCitizenData().getId(), TypeToken.of(StackList.class)))
            {
                final List<ItemStack> compostAbleItems = new ArrayList<>();
                compostAbleItems.add(new ItemStack(ModItems.compost, 1));
                compostAbleItems.add(new ItemStack(Items.BONE_MEAL, 1));
                worker.getCitizenData().createRequestAsync(new StackList(compostAbleItems, RequestSystemTranslationConstants.REQUEST_TYPE_FERTILIZER, STACKSIZE, 1));
            }
        }
        else if (!hasCompost)
        {
            needsCurrently = new Tuple<>(this::isCompost, STACKSIZE);
            return GATHERING_REQUIRED_MATERIALS;
        }

        module.resetCurrentField();
        final IField fieldToWork = module.getFieldToWorkOnNearestTo(worker.blockPosition(), owned);
        if (fieldToWork instanceof FarmField farmField)
        {
            worker.getCitizenData().setIdleAtJob(false);
            worker.getCitizenData().setVisibleStatus(FARMING_ICON);

            if (farmField.getFieldStage() == FarmField.Stage.PLANTED && seekWork(farmField))
            {
                return FARMER_HARVEST;
            }
            else if (farmField.getFieldStage() == FarmField.Stage.HOED)
            {
                return canGoPlanting(farmField);
            }
            else if (farmField.getFieldStage() == FarmField.Stage.EMPTY && seekWork(farmField))
            {
                return FARMER_HOE;
            }
            farmField.nextState();
        }
        return PREPARING;
    }

    /**
     * Check if itemStack can be used as compost.
     *
     * @param itemStack the stack to check.
     * @return true if so.
     */
    private boolean isCompost(final ItemStack itemStack)
    {
        if (itemStack.getItem() == ModItems.compost)
        {
            return true;
        }
        return itemStack.getItem() == Items.BONE_MEAL;
    }

    /**
     * Keeps the incremental parcel walk scoped to the current field geometry and work stage.
     * Block states are still checked immediately before each action, so world changes do not
     * leave stale crop or soil decisions in the cursor.
     *
     * @param farmField the field being traversed
     */
    private void updateFieldTraversalCache(@NotNull final FarmField farmField)
    {
        final int northRadius = farmField.getRadius(Direction.NORTH);
        final int eastRadius = farmField.getRadius(Direction.EAST);
        final int southRadius = farmField.getRadius(Direction.SOUTH);
        final int westRadius = farmField.getRadius(Direction.WEST);
        final FarmField.Stage stage = farmField.getFieldStage();
        if (traversalField != farmField
              || traversalStage != stage
              || traversalNorthRadius != northRadius
              || traversalEastRadius != eastRadius
              || traversalSouthRadius != southRadius
              || traversalWestRadius != westRadius)
        {
            traversalField = farmField;
            traversalStage = stage;
            traversalNorthRadius = northRadius;
            traversalEastRadius = eastRadius;
            traversalSouthRadius = southRadius;
            traversalWestRadius = westRadius;
            workingOffset = null;
            workSurface = null;
            prevPos = null;
            cell = -1;
        }
    }

    /**
     * Find useful work without consuming fertilizer or changing the world. Recheck
     * the selected cell on arrival. Even on a sparse field we visit each cell at
     * most once per pass and do not walk to every empty patch.
     */
    private boolean seekWork(final FarmField field)
    {
        updateFieldTraversalCache(field);
        final boolean fertilize = traversalStage == FarmField.Stage.PLANTED && InventoryUtils.hasItemInItemHandler(getInventory(), this::isCompost);
        while ((workingOffset = nextValidCell(field)) != null)
        {
            final BlockPos pos = field.getPosition().offset(workingOffset.getX(), -1, workingOffset.getZ());
            workSurface = switch (traversalStage)
            {
                case EMPTY -> findHoeableSurface(pos, field);
                case HOED -> findPlantableSurface(pos);
                case PLANTED -> findHarvestableSurface(pos, fertilize);
            };
            if (workSurface != null) return true;
            prevPos = pos;
        }
        return false;
    }

    /**
     * Checks if the farmer is ready to plant.
     *
     * @param farmField the field to plant.
     * @return the next AI state.
     */
    private IAIState canGoPlanting(@NotNull final FarmField farmField)
    {
        if (!FarmField.canPlant(farmField.getSeed()))
        {
            return PREPARING;
        }

        final ItemStack seeds = farmField.getSeed();
        final int slot = worker.getCitizenInventoryHandler().findFirstSlotInInventoryWith(seeds.getItem());
        if (slot != -1)
        {
            return FARMER_PLANT;
        }

        if (walkToBuilding())
        {
            return PREPARING;
        }

        checkIfRequestForItemExistOrCreateAsync(seeds.copyWithCount(seeds.getMaxStackSize()), seeds.getMaxStackSize(), 1);
        farmField.nextState();
        return PREPARING;
    }

    /**
     * Checks if the ground should be hoed and the block above removed.
     *
     * @param position  the position to check.
     * @param farmField the field close to this position.
     * @return position of hoeable surface or null if there is not one
     */
    private BlockPos findHoeableSurface(@NotNull BlockPos position, @NotNull final FarmField farmField)
    {
        position = getSurfacePos(position);
        if (position == null || !world.getBlockState(position).is(BlockTags.DIRT) || farmField.isNoPartOfField(world, position)) return null;
        final BlockState above = world.getBlockState(position.above());
        if (above.hasBlockEntity() || !above.getFluidState().isEmpty()
              || (!above.isAir() && !above.canBeReplaced()) || above.getBlock() instanceof CropBlock || above.getBlock() instanceof BlockScarecrow)
        {
            return null;
        }
        return position;
    }

    /**
     * Finds the position of the surface near the specified position
     *
     * @param position the location to begin the search
     * @return the position of the surface block or null if it can't be found
     */
    @Nullable
    private BlockPos getSurfacePos(final BlockPos position)
    {
        if (!WorldUtil.isBlockLoaded(world, position)) return null;
        final BlockPos.MutableBlockPos cursor = position.mutable();
        final boolean upward = isSurface(world.getBlockState(cursor));
        for (int depth = 1; depth <= MAX_DEPTH; depth++)
        {
            cursor.move(upward ? Direction.UP : Direction.DOWN);
            if (isSurface(world.getBlockState(cursor)) != upward)
            {
                return upward ? cursor.below() : cursor.immutable();
            }
        }
        return null;
    }

    private static boolean isSurface(final BlockState state)
    {
        final Block block = state.getBlock();
        return state.liquid() || (state.isSolid() && !(block instanceof PumpkinBlock) && !(block instanceof MelonBlock) && !(block instanceof WebBlock));
    }

    // Same south-west-north-east spiral for every farmer. The scarecrow itself is excluded.
    private static final BlockPos[] CELLS = createSpiral();

    private static BlockPos[] createSpiral()
    {
        final int width = FarmField.MAX_RANGE * 2 + 1;
        final BlockPos[] offsets = new BlockPos[width * width - 1];
        int i = 0;
        for (int r = 1; r <= FarmField.MAX_RANGE; ++r)
        {
            for (int x = r; x > -r; --x) offsets[i++] = new BlockPos(x, 0, r);
            for (int z = r; z > -r; --z) offsets[i++] = new BlockPos(-r, 0, z);
            for (int x = -r; x < r; ++x) offsets[i++] = new BlockPos(x, 0, -r);
            for (int z = -r; z < r; ++z) offsets[i++] = new BlockPos(r, 0, z);
        }
        return offsets;
    }

    @Nullable
    protected BlockPos nextValidCell(final FarmField field)
    {
        if (workingOffset == null) cell = -1;
        final int limit = getLargestCell(field);
        while (++cell < limit)
        {
            final BlockPos offset = CELLS[cell];
            if (-offset.getZ() <= field.getRadius(Direction.NORTH) && offset.getX() <= field.getRadius(Direction.EAST)
                  && offset.getZ() <= field.getRadius(Direction.SOUTH) && -offset.getX() <= field.getRadius(Direction.WEST))
            {
                return offset;
            }
        }
        return null;
    }

    protected int getLargestCell(final FarmField field)
    {
        final int width = field.getMaxRadius() * 2 + 1;
        return width * width - 1;
    }

    /**
     * This (re)initializes a field. Checks the block above to see if it is a plant, if so, breaks it. Then tills.
     *
     * @return the next state to go into.
     */
    private IAIState workAtField()
    {
        final FieldsModule module = building.getFirstModuleOccurance(FieldsModule.class);
        if (module.getCurrentField() == null || checkForToolOrWeapon(ToolType.HOE))
        {
            return PREPARING;
        }

        worker.getCitizenData().setVisibleStatus(FARMING_ICON);

        final IField field = module.getCurrentField();
        if (field instanceof FarmField farmField)
        {
            updateFieldTraversalCache(farmField);
            if (workingOffset != null)
            {
                final BlockPos position = farmField.getPosition().offset(workingOffset.getX(), -1, workingOffset.getZ());

                // While walking, avoid re-scanning the column on every AI step.
                if (workSurface != null && WorldUtil.isBlockLoaded(world, workSurface) && walkToBlock(workSurface.above()))
                {
                    return getState();
                }

                switch ((AIWorkerState) getState())
                {
                    case FARMER_HOE ->
                    {
                        if (!hoeIfAble(position, farmField))
                        {
                            return getState();
                        }
                    }
                    case FARMER_PLANT ->
                    {
                        if (!tryToPlant(farmField, position))
                        {
                            return PREPARING;
                        }
                    }
                    case FARMER_HARVEST ->
                    {
                        if (!harvestIfAble(position))
                        {
                            return getState();
                        }
                    }
                    default ->
                    {
                        return PREPARING;
                    }
                }
                prevPos = position;
                setDelay(getLevelDelay());
            }

            if (!seekWork(farmField))
            {
                shouldDumpInventory = true;
                farmField.nextState();
                prevPos = null;
                return IDLE;
            }
        }
        else
        {
            return IDLE;
        }
        return getState();
    }

    /**
     * Checks if we can hoe, and does so if we can.
     *
     * @param position  the position to check.
     * @param farmField the field close to this position.
     * @return true if the farmer should move on.
     */
    private boolean hoeIfAble(BlockPos position, final FarmField farmField)
    {
        position = findHoeableSurface(position, farmField);
        if (position != null && position.equals(workSurface))
        {
            if (mineBlock(position.above()))
            {
                equipHoe();
                worker.swing(worker.getUsedItemHand());
                if (!world.setBlockAndUpdate(position, Blocks.FARMLAND.defaultBlockState())) return true;
                worker.getCitizenItemHandler().damageItemInHand(InteractionHand.MAIN_HAND, 1);
                worker.decreaseSaturationForContinuousAction();
                worker.getCitizenColonyHandler().getColony().getStatisticsManager().increment(LAND_TILLED);

                return true;
            }
            return false;
        }
        return true;
    }

    /**
     * Checks if we can harvest, and does so if we can.
     *
     * @param position the block to harvest.
     * @return true if we harvested or not supposed to.
     */
    private boolean harvestIfAble(BlockPos position)
    {
        final BlockPos surface = findHarvestableSurface(position, true);
        if (surface == null || !surface.equals(workSurface)) return true;
        final BlockPos target = surface.above();
        final BlockState state = world.getBlockState(target);
        if (state.getBlock() instanceof CropBlock crop && !crop.isMaxAge(state))
        {
            if (!InventoryUtils.shrinkItemCountInItemHandler(getInventory(), this::isCompost)) return true;
            crop.growCrops(world, target, state);
            Network.getNetwork().sendToPosition(new CompostParticleMessage(target),
              new PacketDistributor.TargetPoint(surface.getX(), surface.getY(), surface.getZ(), BLOCK_BREAK_SOUND_RANGE, world.dimension()));
            final BlockState grown = world.getBlockState(target);
            if (!(grown.getBlock() instanceof CropBlock result) || !result.isMaxAge(grown)) return true;
        }
        // Replantable crops can reset their age. Whole melons and pumpkins must be removed.
        if (state.getBlock() instanceof CropBlock && Compatibility.isPamsInstalled())
        {
            if (!harvestCrop(target)) return false;
        }
        else if (!mineBlock(target))
        {
            return false;
        }
        worker.getCitizenColonyHandler().getColony().getStatisticsManager().increment(CROPS_HARVESTED);
        worker.getCitizenExperienceHandler().addExperience(XP_PER_HARVEST);
        return true;
    }

    protected int getLevelDelay()
    {
        return (int) Math.max(SMALLEST_DELAY, STANDARD_DELAY - ((getPrimarySkillLevel() / 2.0) * DELAY_DIVIDER));
    }

    /**
     * Try to plant the field at a certain position.
     *
     * @param farmField the field to try to plant.
     * @param position  the position to try.
     * @return the next state to go to.
     */
    private boolean tryToPlant(final FarmField farmField, BlockPos position)
    {
        position = findPlantableSurface(position);
        return position == null || !position.equals(workSurface) || plantCrop(farmField.getSeed(), position);
    }

    /**
     * Sets the hoe as held item.
     */
    private void equipHoe()
    {
        worker.getCitizenItemHandler().setHeldItem(InteractionHand.MAIN_HAND, getHoeSlot());
    }

    /**
     * Checks if the ground should be planted.
     *
     * @param position  the position to check.
     * @return position of plantable surface or null
     */
    private BlockPos findPlantableSurface(@NotNull BlockPos position)
    {
        position = getSurfacePos(position);
        if (position == null || !(world.getBlockState(position).getBlock() instanceof FarmBlock)
              || !world.isEmptyBlock(position.above())) return null;
        return position;
    }

    /**
     * Plants the crop at a given location.
     *
     * @param item     the crop.
     * @param position the location.
     * @return true if successful.
     */
    private boolean plantCrop(final ItemStack item, @NotNull final BlockPos position)
    {
        if (item.isEmpty() || !FarmField.canPlant(item)) return false;
        final Item seed = item.getItem();
        if ((seed == Items.MELON_SEEDS || seed == Items.PUMPKIN_SEEDS) && prevPos != null
              && (!WorldUtil.isBlockLoaded(world, prevPos) || !world.isEmptyBlock(prevPos.above())))
        {
            return true;
        }
        final BlockPos target = position.above();
        final BlockState crop = ((BlockItem) seed).getBlock().defaultBlockState();
        if (!world.isEmptyBlock(target) || !crop.canSurvive(world, target)) return true;
        final int slot = worker.getCitizenInventoryHandler().findFirstSlotInInventoryWith(seed);
        if (slot == -1) return false;
        final ItemStack planted = getInventory().extractItem(slot, 1, false);
        if (planted.isEmpty()) return false;
        if (!world.setBlockAndUpdate(target, crop))
        {
            storeOrDrop(planted);
            return true;
        }
        worker.decreaseSaturationForContinuousAction();
        return true;
    }

    /**
     * Checks if the crop should be harvested.
     *
     * @param position the position to check.
     * @return position of harvestable block or null
     */
    private BlockPos findHarvestableSurface(@NotNull final BlockPos position, final boolean fertilize)
    {
        final BlockPos surface = getSurfacePos(position);
        if (surface == null) return null;
        final BlockState state = world.getBlockState(surface.above());
        if (state.is(Blocks.PUMPKIN) || state.is(Blocks.MELON)) return surface;
        return state.getBlock() instanceof CropBlock crop && (fertilize || crop.isMaxAge(state)) ? surface : null;
    }

    /**
     * Check if a block is a crop.
     *
     * @param block the block.
     * @return true if so.
     */
    public boolean isCrop(final Block block)
    {
        return block instanceof CropBlock;
    }

    @Override
    protected List<ItemStack> increaseBlockDrops(final List<ItemStack> drops)
    {
        final double increaseCrops = worker.getCitizenColonyHandler().getColony().getResearchManager().getResearchEffects().getEffectStrength(FARMING);
        if (increaseCrops == 0)
        {
            return drops;
        }

        final List<ItemStack> newDrops = new ArrayList<>();
        for (final ItemStack stack : drops)
        {
            final ItemStack drop = stack.copy();
            if (worker.getRandom().nextDouble() < increaseCrops)
            {
                drop.setCount(drop.getCount() * 2);
            }
            newDrops.add(drop);
        }

        return newDrops;
    }

    @Override
    public int getBreakSpeedLevel()
    {
        return getSecondarySkillLevel();
    }

    /**
     * Harvest the crop (only if pams is installed).
     *
     * @param pos the position to harvest.
     */
    private boolean harvestCrop(@NotNull final BlockPos pos)
    {
        final ItemStack tool = worker.getMainHandItem();

        final int fortune = ItemStackUtils.getFortuneOf(tool);
        final BlockState state = world.getBlockState(pos);

        final double chance = worker.getCitizenColonyHandler().getColony().getResearchManager().getResearchEffects().getEffectStrength(FARMING);

        final List<ItemStack> drops = state.getDrops(new LootParams.Builder((ServerLevel) world).withLuck(fortune)
                         .withParameter(LootContextParams.ORIGIN, worker.position())
                         .withParameter(LootContextParams.TOOL, tool)
                         .withParameter(LootContextParams.THIS_ENTITY, getCitizen()));
        if (!(state.getBlock() instanceof CropBlock crop) || !world.setBlockAndUpdate(pos, crop.getStateForAge(0))) return false;

        for (final ItemStack item : drops)
        {
            final ItemStack drop = item.copy();
            if (worker.getRandom().nextDouble() < chance)
            {
                drop.setCount(drop.getCount() * 2);
            }
            storeOrDrop(drop);
        }
        this.incrementActionsDone();
        worker.decreaseSaturationForContinuousAction();
        return true;
    }

    /**
     * Get's the slot in which the hoe is in.
     *
     * @return slot number
     */
    private int getHoeSlot()
    {
        return InventoryUtils.getFirstSlotOfItemHandlerContainingTool(getInventory(), ToolType.HOE, TOOL_LEVEL_WOOD_OR_GOLD, building.getMaxToolLevel());
    }

    /**
     * Returns the farmer's worker instance. Called from outside this class.
     *
     * @return citizen object
     */
    @Nullable
    public AbstractEntityCitizen getCitizen()
    {
        return worker;
    }
}
