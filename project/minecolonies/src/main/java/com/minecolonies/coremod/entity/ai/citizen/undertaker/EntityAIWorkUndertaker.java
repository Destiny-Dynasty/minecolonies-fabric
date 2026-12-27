package com.minecolonies.coremod.entity.ai.citizen.undertaker;

import com.minecolonies.api.advancements.AdvancementTriggers;
import com.minecolonies.api.colony.GraveData;
import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.entity.ai.statemachine.AITarget;
import com.minecolonies.api.entity.ai.statemachine.states.IAIState;
import com.minecolonies.api.entity.citizen.AbstractEntityCitizen;
import com.minecolonies.api.entity.citizen.Skill;
import com.minecolonies.api.entity.citizen.VisibleCitizenStatus;
import com.minecolonies.api.entity.pathfinding.AbstractAdvancedPathNavigate;
import com.minecolonies.api.tileentities.TileEntityGrave;
import com.minecolonies.api.util.InventoryUtils;
import com.minecolonies.api.util.MessageUtils;
import com.minecolonies.api.util.Tuple;
import com.minecolonies.api.util.constant.ToolType;
import com.minecolonies.coremod.colony.buildings.modules.GraveyardManagementModule;
import com.minecolonies.coremod.colony.buildings.workerbuildings.BuildingGraveyard;
import com.minecolonies.coremod.colony.jobs.JobUndertaker;
import com.minecolonies.coremod.entity.ai.basic.AbstractEntityAIInteract;
import com.minecolonies.coremod.util.AdvancementUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Random;

import static com.minecolonies.api.entity.ai.statemachine.states.AIWorkerState.*;
import static com.minecolonies.api.research.util.ResearchConstants.*;
import static com.minecolonies.api.util.constant.Constants.DEFAULT_SPEED;
import static com.minecolonies.api.util.constant.ToolLevelConstants.TOOL_LEVEL_WOOD_OR_GOLD;
import static com.minecolonies.api.util.constant.TranslationConstants.MESSAGE_INFO_CITIZEN_UNDERTAKER_GRAVEYARD_NO_SPACE;
import static com.minecolonies.api.util.constant.TranslationConstants.MESSAGE_INFO_CITIZEN_UNDERTAKER_RESURRECTED_SUCCESS;
import static com.minecolonies.api.util.constant.UndertakerConstants.*;

/**
 * Undertaker AI class.
 */
public class EntityAIWorkUndertaker extends AbstractEntityAIInteract<JobUndertaker, BuildingGraveyard>
{
    /**
     * The random variable.
     */
    private final Random random = new Random();

    /**
     * A counter to delay some task.
     */
    private int effortCounter = 0;

    @Nullable
    private GraveData activeGrave;

    /**
     * The current pos to grave to build.
     */
    private Tuple<BlockPos, Direction> burialPos = null;

    /**
     * Constructor for the Undertaker. Defines the tasks the Undertaker executes.
     *
     * @param job a undertaker job to use.
     */
    public EntityAIWorkUndertaker(@NotNull final JobUndertaker job)
    {
        super(job);
        super.registerTargets(
          new AITarget(IDLE, START_WORKING, REQUEST_DELAY),
          new AITarget(START_WORKING, this::startWorking, STANDARD_DELAY),
          new AITarget(WANDER, this::wander, STANDARD_DELAY),
          new AITarget(EMPTY_GRAVE, this::emptyGrave, STANDARD_DELAY),
          new AITarget(TRY_RESURRECT, this::tryResurrect, STANDARD_DELAY),
          new AITarget(DIG_GRAVE, this::digGrave, STANDARD_DELAY),
          new AITarget(BURY_CITIZEN, this::buryCitizen, STANDARD_DELAY)
        );
        worker.setCanPickUpLoot(true);
    }

    @Override
    public Class<BuildingGraveyard> getExpectedBuildingClass()
    {
        return BuildingGraveyard.class;
    }

    /**
     * Prepares the undertaker for digging.
     * Also requests the tools and checks if the undertaker has queued graves.
     *
     * @return the next IAIState
     */
    @NotNull
    private IAIState startWorking()
    {
        worker.getCitizenData().setVisibleStatus(VisibleCitizenStatus.WORKING);
        worker.getCitizenData().setIdleAtJob(false);
        final GraveyardManagementModule module = building.getFirstModuleOccurance(GraveyardManagementModule.class);
        final GraveData pending = module.getLastGraveData();
        if (pending != null)
        {
            // Older saves copied the entire source grave into the module before digging it.
            if (pending.getCitizenDataNBT() != null && building.getReservedGrave() != null)
            {
                module.setLastGraveData(null);
            }
            else
            {
                burialPos = building.getRandomFreeVisualGravePos();
                if (burialPos != null) return BURY_CITIZEN;
            }
        }

        final BlockPos pos = building.getGraveToWorkOn();
        if (pos == null) return WANDER;
        if (walkToBuilding()) return getState();
        if (world.getBlockEntity(pos) instanceof TileEntityGrave tile && tile.getGraveData() instanceof GraveData data)
        {
            if (activeGrave != data) effortCounter = 0;
            activeGrave = data;
            return EMPTY_GRAVE;
        }
        building.ClearCurrentGrave();
        return WANDER;
    }

    @Nullable
    private BlockPos activePosition()
    {
        final BlockPos pos = building.getReservedGrave();
        if (pos != null && activeGrave != null && world.getBlockEntity(pos) instanceof TileEntityGrave tile
              && tile.getGraveData() == activeGrave) return pos;
        worker.setSprinting(false);
        activeGrave = null;
        effortCounter = 0;
        return null;
    }

    /**
     * The undertaker wander in the city, learning more about magic
     *
     * @return the next IAIState
     */
    @NotNull
    private IAIState wander()
    {
        if (worker.getNavigation().isDone())
        {
            if (building.isInBuilding(worker.blockPosition()))
            {
                worker.getNavigation().moveToRandomPos(10, DEFAULT_SPEED, building.getCorners(), AbstractAdvancedPathNavigate.RestrictionType.XYZ, false);
            }
            else
            {
                walkToBuilding();
            }
        }

        return IDLE;
    }

    /**
     * The undertaker empty the inventory from a grave to the graveyard inventory
     * The undertake will make multiple trip if needed
     *
     * @return the next IAIState
     */
    private IAIState emptyGrave()
    {
        if (building == null || checkForToolOrWeapon(ToolType.SHOVEL)) return IDLE;
        final BlockPos gravePos = activePosition();
        if (gravePos == null) return IDLE;
        worker.getCitizenData().setVisibleStatus(EMPTYING_ICON);
        worker.setSprinting(worker.getCitizenColonyHandler().getColony().getResearchManager().getResearchEffects().getEffectStrength(UNDERTAKER_RUN) > 0);
        unequip();

        // Still moving to the block
        if (walkToBlock(gravePos, 3))
        {
            return getState();
        }

        worker.setSprinting(false);
        final BlockEntity entity = world.getBlockEntity(gravePos);
        if (entity instanceof TileEntityGrave grave)
        {
            if (grave.isEmpty())
            {
                return grave.hasAttemptedResurrection() ? DIG_GRAVE : TRY_RESURRECT;
            }

            if (worker.getInventoryCitizen().isFull())
            {
                return INVENTORY_FULL;
            }

            if (effortCounter < EFFORT_EMPTY_GRAVE)
            {
                worker.swing(InteractionHand.MAIN_HAND);
                effortCounter += Math.max(1, getPrimarySkillLevel());
                return getState();
            }
            effortCounter = 0;

            //at position - try to take all item
            InventoryUtils.transferAllItemHandler(grave.getInventory(), worker.getInventoryCitizen());
            if (!grave.isEmpty()) return INVENTORY_FULL;
            return grave.hasAttemptedResurrection() ? DIG_GRAVE : TRY_RESURRECT;
        }

        return IDLE;
    }

    /**
     * The undertaker dig (remove) the grave tile entity of a fallen citizen
     *
     * @return the next IAIState
     */
    private IAIState digGrave()
    {
        if (checkForToolOrWeapon(ToolType.SHOVEL)) return IDLE;
        final BlockPos gravePos = activePosition();
        if (gravePos == null) return IDLE;

        worker.getCitizenData().setVisibleStatus(DIGGING_ICON);
        worker.setSprinting(worker.getCitizenColonyHandler().getColony().getResearchManager().getResearchEffects().getEffectStrength(UNDERTAKER_RUN) > 0);
        if (walkToBlock(gravePos, 3)) return getState();
        worker.setSprinting(false);
        if (!(world.getBlockEntity(gravePos) instanceof TileEntityGrave grave)) return IDLE;
        if (!grave.isEmpty()) return EMPTY_GRAVE;
        equipShovel();
        worker.swing(InteractionHand.MAIN_HAND);
        // mineBlock already removes the block, charges durability and collects drops.
        if (!mineBlock(gravePos) || world.getBlockEntity(gravePos) == grave) return getState();

        building.getFirstModuleOccurance(GraveyardManagementModule.class).queueBurial(activeGrave);
        finishGrave(gravePos);
        worker.decreaseSaturationForAction();
        worker.getCitizenData().getCitizenSkillHandler().addXpToSkill(getModuleForJob().getPrimarySkill(), XP_PER_DIG, worker.getCitizenData());
        return BURY_CITIZEN;
    }

    private void finishGrave(final BlockPos pos)
    {
        building.getColony().getGraveManager().removeGrave(pos);
        building.ClearCurrentGrave();
        activeGrave = null;
        effortCounter = 0;
    }

    /**
     * Attempt to resurrect buried citizen from its citizen data
     * Randomize to see if resurrection successful and resurrect if need be
     *
     * @return the next IAIState
     */
    private IAIState tryResurrect()
    {
        if (checkForToolOrWeapon(ToolType.SHOVEL)) return IDLE;
        final BlockPos gravePos = activePosition();
        if (gravePos == null) return IDLE;
        unequip();
        if (walkToBlock(gravePos, 3)) return getState();
        if (!(world.getBlockEntity(gravePos) instanceof TileEntityGrave grave)) return IDLE;
        if (!grave.isEmpty()) return EMPTY_GRAVE;
        if (activeGrave.getCitizenDataNBT() == null || grave.hasAttemptedResurrection()) return DIG_GRAVE;
        if (effortCounter < EFFORT_RESURRECT)
        {
            worker.swing(InteractionHand.MAIN_HAND);
            effortCounter += Math.max(1, getSecondarySkillLevel());
            return getState();
        }
        effortCounter = 0;
        if (!grave.beginResurrection()) return DIG_GRAVE;
        final double totemChance = getTotemResurrectChance();
        final double chance = getResurrectChance(building, totemChance);
        if (totemChance > 0 && random.nextDouble() <= TOTEM_BREAK_CHANCE)
        {
            worker.getInventoryCitizen().extractItem(InventoryUtils.findFirstSlotInItemHandlerWith(worker.getInventoryCitizen(), Items.TOTEM_OF_UNDYING), 1, false);
            worker.playSound(SoundEvents.TOTEM_USE, 1.0f, 1.0f);
        }
        if (chance < random.nextDouble()) return DIG_GRAVE;
        final var colony = building.getColony();
        final ICitizenData citizenData = colony.getCitizenManager().resurrectCivilianData(activeGrave.getCitizenDataNBT().copy(), true, world, gravePos);
        if (world.getBlockEntity(gravePos) == grave) world.setBlockAndUpdate(gravePos, Blocks.AIR.defaultBlockState());
        finishGrave(gravePos);
        MessageUtils.format(MESSAGE_INFO_CITIZEN_UNDERTAKER_RESURRECTED_SUCCESS, citizenData.getName()).sendTo(colony).forManagers();
        colony.getCitizenManager().updateCitizenMourn(citizenData, false);
        AdvancementUtils.TriggerAdvancementPlayersForColony(colony, playerMP -> AdvancementTriggers.CITIZEN_RESURRECT.trigger(playerMP));
        return INVENTORY_FULL;
    }

    /**
     * Calculate chance of resurrection from multiple factor: Undertaker Skill, Building Level, Research, Mystical Sites in the city
     *
     * @param buildingGraveyard the building.
     * @param totemChance the bonus before the totem can break.
     * @return the chance of resurrection
     */
    private double getResurrectChance(@NotNull final BuildingGraveyard buildingGraveyard, final double totemChance)
    {
        double chance = buildingGraveyard.getBuildingLevel() * RESURRECT_BUILDING_LVL_WEIGHT +
                worker.getCitizenData().getCitizenSkillHandler().getLevel(Skill.Mana) * RESURRECT_WORKER_MANA_LVL_WEIGHT +
                worker.getCitizenColonyHandler().getColony().getResearchManager().getResearchEffects().getEffectStrength(RESURRECT_CHANCE) +
                totemChance;

        final double cap = MAX_RESURRECTION_CHANCE + worker.getCitizenColonyHandler().getColony().getBuildingManager().getMysticalSiteMaxBuildingLevel() * MAX_RESURRECTION_CHANCE_MYSTICAL_LVL_BONUS + totemChance;
        if (chance > cap) { chance = cap; }
        return chance;
    }

    /**
     * Check for a totem of undying, the required research, and get the increased resurrection chance
     *
     * @return the chance increase that the totem provides
     */
    private double getTotemResurrectChance()
    {
        final int totems = InventoryUtils.getItemCountInItemHandler(worker.getInventoryCitizen(), Items.TOTEM_OF_UNDYING);

        if (totems > 0)
        {
            AdvancementUtils.TriggerAdvancementPlayersForColony(worker.getCitizenColonyHandler().getColony(), playerMP -> AdvancementTriggers.UNDERTAKER_TOTEM.trigger(playerMP));
        }

        if (worker.getCitizenColonyHandler().getColony().getResearchManager().getResearchEffects().getEffectStrength(USE_TOTEM) > 0)
        {
            if ( totems == 1 )
            {
                return SINGLE_TOTEM_RESURRECTION_CHANCE_BONUS;
            }
            else if ( totems > 1 )
            {
                return MULTIPLE_TOTEMS_RESURRECTION_CHANCE_BONUS;
            }
        }

        return 0;
    }

    /**
     * The Undertaker search for an empty grave site in the graveyard and build a named graved with
     * the name of the citizen and its job as text
     *
     * @return the next IAIState
     */
    private IAIState buryCitizen()
    {
        @Nullable final BuildingGraveyard buildingGraveyard = building;
        final GraveyardManagementModule module = buildingGraveyard.getFirstModuleOccurance(GraveyardManagementModule.class);

        if (module.getLastGraveData() == null) return INVENTORY_FULL;
        if (checkForToolOrWeapon(ToolType.SHOVEL)) return IDLE;
        worker.getCitizenData().setVisibleStatus(BURYING_ICON);

        if (burialPos == null || !building.getGravePositions().contains(burialPos)
              || !world.hasChunkAt(burialPos.getA()) || !world.getBlockState(burialPos.getA()).isAir())
        {
            burialPos = building.getRandomFreeVisualGravePos();
        }

        if (burialPos == null || burialPos.getA() == null)
        {
            // couldn't find a place to dig a grave
            worker.getCitizenChatHandler()
              .sendLocalizedChat(Component.translatable(MESSAGE_INFO_CITIZEN_UNDERTAKER_GRAVEYARD_NO_SPACE, module.getLastGraveData().getCitizenName()));
            return INVENTORY_FULL;
        }

        if (walkToBlock(burialPos.getA(), 3))
        {
            return getState();
        }

        if (effortCounter < EFFORT_BURY)
        {
            equipShovel();
            worker.swing(InteractionHand.MAIN_HAND);
            effortCounter += Math.max(1, getPrimarySkillLevel());
            return getState();
        }
        effortCounter = 0;
        unequip();

        if (module.tryBuryCitizenHere(burialPos))
        {
            AdvancementUtils.TriggerAdvancementPlayersForColony(building.getColony(), playerMP -> AdvancementTriggers.CITIZEN_BURY.trigger(playerMP));
        }
        burialPos = null;
        return INVENTORY_FULL;
    }

    /**
     * Sets the shovel as held item.
     */
    private void equipShovel()
    {
        worker.getCitizenItemHandler().setHeldItem(InteractionHand.MAIN_HAND, getShovelSlot());
    }

    /**
     * Sets the nothing as held item.
     */
    private void unequip()
    {
        worker.getCitizenItemHandler().removeHeldItem();
    }

    /**
     * Get's the slot in which the shovel is in.
     *
     * @return slot number
     */
    private int getShovelSlot()
    {
        return InventoryUtils.getFirstSlotOfItemHandlerContainingTool(getInventory(), ToolType.SHOVEL, TOOL_LEVEL_WOOD_OR_GOLD, building.getMaxToolLevel());
    }

    /**
     * Returns the undertaker's worker instance. Called from outside this class.
     *
     * @return citizen object
     */
    @Nullable
    public AbstractEntityCitizen getCitizen()
    {
        return worker;
    }
}
