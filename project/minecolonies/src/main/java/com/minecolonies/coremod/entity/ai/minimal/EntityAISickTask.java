package com.minecolonies.coremod.entity.ai.minimal;

import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.interactionhandling.ChatPriority;
import com.minecolonies.api.entity.ai.IStateAI;
import com.minecolonies.api.entity.ai.statemachine.states.CitizenAIState;
import com.minecolonies.api.entity.ai.statemachine.states.IState;
import com.minecolonies.api.entity.ai.statemachine.tickratestatemachine.TickingTransition;
import com.minecolonies.api.entity.citizen.VisibleCitizenStatus;
import com.minecolonies.api.util.BlockPosUtil;
import com.minecolonies.api.util.Disease;
import com.minecolonies.api.util.SoundUtils;
import com.minecolonies.coremod.Network;
import com.minecolonies.coremod.colony.buildings.workerbuildings.BuildingHospital;
import com.minecolonies.coremod.colony.interactionhandling.StandardInteraction;
import com.minecolonies.coremod.entity.citizen.EntityCitizen;
import com.minecolonies.coremod.network.messages.client.CircleParticleEffectMessage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BedBlock;

import java.util.List;

import static com.minecolonies.api.util.constant.GuardConstants.BASIC_VOLUME;
import static com.minecolonies.api.util.constant.TranslationConstants.NO_HOSPITAL;
import static com.minecolonies.api.util.constant.TranslationConstants.WAITING_FOR_CURE;
import static com.minecolonies.coremod.entity.ai.minimal.EntityAISickTask.DiseaseState.*;

/**
 * Routes sick and injured citizens to a hospital and applies complete treatments.
 */
public class EntityAISickTask implements IStateAI
{
    /**
     * Min distance to hut before pathing to hospital.
     */
    private static final int MIN_DIST_TO_HUT = 5;

    /**
     * Min distance to hospital before trying to find a bed.
     */
    private static final int MIN_DIST_TO_HOSPITAL = 3;

    /**
     * Min distance to the hospital in general.
     */
    private static final long MINIMUM_DISTANCE_TO_HOSPITAL = 10;

    /**
     * Required time to cure.
     */
    private static final int REQUIRED_TIME_TO_CURE = 60;

    /**
     * Chance for a random cure to happen.
     */
    private static final int CHANCE_FOR_RANDOM_CURE = 10;

    /**
     * Attempts to position right in the bed.
     */
    private static final int GOING_TO_BED_ATTEMPTS = 20;

    // Travel retries and actual treatment progress are separate clocks.
    private int travelAttempts;
    private int waitingTicks;
    private Disease treatment;

    /**
     * Bed the citizen is walking towards.
     */
    private BlockPos usedBed;

    /**
     * The different types of AIStates related to treatment.
     */
    public enum DiseaseState implements IState
    {
        CHECK_FOR_CURE,
        GO_TO_HUT,
        SEARCH_HOSPITAL,
        GO_TO_HOSPITAL,
        WAIT_FOR_CURE,
        FIND_EMPTY_BED,
        APPLY_CURE,
        WANDER
    }

    /**
     * The citizen assigned to this task.
     */
    private final EntityCitizen citizen;

    /**
     * Restaurant to which the citizen should path.
     */
    private BlockPos placeToPath;

    /**
     * Instantiates this task.
     *
     * @param citizen the citizen.
     */
    public EntityAISickTask(final EntityCitizen citizen)
    {
        super();
        this.citizen = citizen;

        citizen.getCitizenAI().addTransition(new TickingTransition<>(CitizenAIState.SICK, this::isSick, () -> CHECK_FOR_CURE, 20));
        citizen.getCitizenAI().addTransition(new TickingTransition<>(WANDER, () -> true, this::wander, 200));

        citizen.getCitizenAI().addTransition(new TickingTransition<>(CHECK_FOR_CURE, () -> true, this::checkForCure, 20));
        citizen.getCitizenAI().addTransition(new TickingTransition<>(GO_TO_HUT, () -> true, this::goToHut, 20));
        citizen.getCitizenAI().addTransition(new TickingTransition<>(SEARCH_HOSPITAL, () -> true, this::searchHospital, 20));
        citizen.getCitizenAI().addTransition(new TickingTransition<>(GO_TO_HOSPITAL, () -> true, this::goToHospital, 20));
        citizen.getCitizenAI().addTransition(new TickingTransition<>(WAIT_FOR_CURE, () -> true, this::waitForCure, 20));
        citizen.getCitizenAI().addTransition(new TickingTransition<>(APPLY_CURE, () -> true, this::applyCure, 20));
        citizen.getCitizenAI().addTransition(new TickingTransition<>(FIND_EMPTY_BED, () -> true, this::findEmptyBed, 20));
    }

    private boolean isSick()
    {
        if (citizen.getCitizenDiseaseHandler().isSick()
              || citizen.getCitizenDiseaseHandler().isHurt())
        {
            reset();
            return true;
        }

        return false;
    }

    /**
     * Do a bit of wandering.
     *
     * @return start over.
     */
    public DiseaseState wander()
    {
        citizen.getNavigation().moveToRandomPos(10, 0.6D);
        return CHECK_FOR_CURE;
    }

    /**
     * Find an empty bed to ly in.
     *
     * @return the next state to go to.
     */
    private IState findEmptyBed()
    {
        final BuildingHospital hospital = destination();
        if (hospital == null) return SEARCH_HOSPITAL;
        if (citizen.getCitizenSleepHandler().isAsleep()) return WAIT_FOR_CURE;
        if (usedBed == null || !hospital.canUseBed(usedBed))
        {
            usedBed = hospital.findFreeBed();
            travelAttempts = 0;
            if (usedBed == null) return WAIT_FOR_CURE;
        }
        if (citizen.isWorkerAtSiteWithMove(usedBed, MIN_DIST_TO_HOSPITAL))
        {
            hospital.tryAdmit(usedBed, citizen);
            usedBed = null;
            travelAttempts = 0;
            return WAIT_FOR_CURE;
        }
        if (++travelAttempts >= GOING_TO_BED_ATTEMPTS)
        {
            usedBed = null;
            travelAttempts = 0;
            return WAIT_FOR_CURE;
        }
        return FIND_EMPTY_BED;
    }

    /**
     * Actual action of eating.
     *
     * @return the next state to go to, if successful idle.
     */
    private IState applyCure()
    {
        final IState next = checkForCure();
        if (next != APPLY_CURE) return next;
        final List<ItemStack> list = treatment.getCure();
        final ItemStack ingredient = list.get(citizen.getRandom().nextInt(list.size()));
        final var inventory = citizen.getInventoryCitizen();
        for (int slot = 0; slot < inventory.getSlots(); ++slot)
        {
            if (ItemStack.isSameItem(inventory.getStackInSlot(slot), ingredient))
            {
                citizen.getCitizenItemHandler().setMainHeldItem(slot);
                break;
            }
        }
        citizen.swing(InteractionHand.MAIN_HAND);
        citizen.playSound(SoundEvents.NOTE_BLOCK_HARP.value(), (float) BASIC_VOLUME, (float) SoundUtils.getRandomPentatonic(citizen.getRandom()));
        Network.getNetwork().sendToTrackingEntity(
          new CircleParticleEffectMessage(
            citizen.position().add(0, 2, 0),
            ParticleTypes.HAPPY_VILLAGER,
            waitingTicks), citizen);


        waitingTicks++;
        if (waitingTicks < REQUIRED_TIME_TO_CURE)
        {
            return APPLY_CURE;
        }

        if (!treatment.consumeCure(citizen.getInventoryCitizen())) return CHECK_FOR_CURE;
        cure();
        return CitizenAIState.IDLE;
    }

    /**
     * Cure the citizen.
     */
    private void cure()
    {
        citizen.getCitizenDiseaseHandler().cure();
        citizen.setHealth(citizen.getMaxHealth());
        reset();
    }

    /**
     * Stay in bed while waiting to be cured.
     *
     * @return the next state to go to.
     */
    private IState waitForCure()
    {
        final IState state = checkForCure();
        if (state != GO_TO_HUT) return state;
        final BuildingHospital hospital = destination();
        if (hospital == null)
        {
            if (citizen.getCitizenSleepHandler().isAsleep()) citizen.getCitizenSleepHandler().onWakeUp();
            return SEARCH_HOSPITAL;
        }
        if (citizen.getCitizenSleepHandler().isAsleep())
        {
            final BlockPos bed = citizen.getCitizenSleepHandler().getBedLocation();
            if (!hospital.ownsBed(bed, citizen.getCivilianID()) || !citizen.level().hasChunkAt(bed)
                  || !(citizen.level().getBlockState(bed).getBlock() instanceof BedBlock)
                  || citizen.blockPosition().distSqr(bed) > 5)
            {
                citizen.getCitizenSleepHandler().onWakeUp();
            }
            else if (!citizen.getCitizenDiseaseHandler().sleepsAtHospital())
            {
                citizen.getCitizenDiseaseHandler().setSleepsAtHospital();
            }
        }
        if (!citizen.getCitizenSleepHandler().isAsleep()
              && BlockPosUtil.getDistance2D(placeToPath, citizen.blockPosition()) > MINIMUM_DISTANCE_TO_HOSPITAL) return GO_TO_HOSPITAL;
        // A spontaneous recovery must never take a partial recipe from the patient.
        if (citizen.getRandom().nextInt(10000) < CHANCE_FOR_RANDOM_CURE)
        {
            cure();
            return CitizenAIState.IDLE;
        }
        return citizen.getCitizenSleepHandler().isAsleep() ? WAIT_FOR_CURE : FIND_EMPTY_BED;
    }

    private BuildingHospital destination()
    {
        if (placeToPath == null) return null;
        final IBuilding building = citizen.getCitizenData().getColony().getBuildingManager().getBuilding(placeToPath);
        return building instanceof BuildingHospital hospital && hospital.getBuildingLevel() > 0 ? hospital : null;
    }

    /**
     * Go to the hut to try to get food there first.
     *
     * @return the next state to go to.
     */
    private IState goToHut()
    {
        final IBuilding work = citizen.getCitizenData().getWorkBuilding();
        if (work == null || citizen.getCitizenSleepHandler().isAsleep()
              || citizen.isWorkerAtSiteWithMove(work.getPosition(), MIN_DIST_TO_HUT)
              || ++travelAttempts >= GOING_TO_BED_ATTEMPTS)
        {
            travelAttempts = 0;
            return SEARCH_HOSPITAL;
        }
        return GO_TO_HUT;
    }

    /**
     * Go to the previously found placeToPath to get cure.
     *
     * @return the next state to go to.
     */
    private IState goToHospital()
    {
        if (destination() == null) return SEARCH_HOSPITAL;
        final IState state = checkForCure();
        if (state != GO_TO_HUT) return state;
        if (citizen.getCitizenSleepHandler().isAsleep() || citizen.isWorkerAtSiteWithMove(placeToPath, MIN_DIST_TO_HOSPITAL)) return WAIT_FOR_CURE;
        // Re-evaluate distant or unreachable hospitals occasionally, not on every step.
        return ++travelAttempts >= GOING_TO_BED_ATTEMPTS * 3 ? SEARCH_HOSPITAL : GO_TO_HOSPITAL;
    }

    /**
     * Search for a placeToPath within the colony of the citizen.
     *
     * @return the next state to go to.
     */
    private IState searchHospital()
    {
        travelAttempts = 0;
        usedBed = null;
        final ICitizenData data = citizen.getCitizenData();
        final IColony colony = data.getColony();
        placeToPath = null;
        if (citizen.getCitizenSleepHandler().isAsleep())
        {
            final BlockPos bed = citizen.getCitizenSleepHandler().getBedLocation();
            for (final IBuilding building : colony.getBuildingManager().getBuildings().values())
            {
                if (building instanceof BuildingHospital hospital && hospital.getBuildingLevel() > 0 && hospital.ownsBed(bed, citizen.getCivilianID()))
                {
                    placeToPath = hospital.getPosition();
                    citizen.getCitizenDiseaseHandler().setSleepsAtHospital();
                    return WAIT_FOR_CURE;
                }
            }
            citizen.getCitizenSleepHandler().onWakeUp();
        }
        placeToPath = colony.getBuildingManager().getBestBuilding(citizen, BuildingHospital.class);
        final String id = citizen.getCitizenDiseaseHandler().getDisease();
        if (!id.isEmpty())
        {
            final Disease disease = IColonyManager.getInstance().getCompatibilityManager().getDisease(id);
            if (disease == null) return CHECK_FOR_CURE;
            final String key = placeToPath == null ? NO_HOSPITAL : WAITING_FOR_CURE;
            final Component prompt = Component.translatable(key, disease.getName(), disease.getCureString());
            if (!data.hasInteraction(prompt))
            {
                data.triggerInteraction(new StandardInteraction(prompt, Component.translatable(key), ChatPriority.BLOCKING));
            }
        }
        if (placeToPath != null) return GO_TO_HOSPITAL;
        return id.isEmpty() ? CitizenAIState.IDLE : WANDER;
    }

    /**
     * Checks if the citizen has the cure in the inventory and makes a decision based on that.
     *
     * @return the next state to go to.
     */
    private IState checkForCure()
    {
        final var handler = citizen.getCitizenDiseaseHandler();
        final String id = handler.getDisease();
        if (id.isEmpty())
        {
            if (handler.isHurt()) return GO_TO_HUT;
            if (handler.sleepsAtHospital()) citizen.getCitizenSleepHandler().onWakeUp();
            reset();
            return CitizenAIState.IDLE;
        }
        final Disease disease = IColonyManager.getInstance().getCompatibilityManager().getDisease(id);
        if (disease == null)
        {
            handler.cure();
            reset();
            return CitizenAIState.IDLE;
        }
        if (disease.hasCure(citizen.getInventoryCitizen()))
        {
            if (treatment != disease) waitingTicks = 0;
            treatment = disease;
            return APPLY_CURE;
        }
        if (treatment != null)
        {
            treatment = null;
            waitingTicks = 0;
            citizen.getCitizenItemHandler().setMainHeldItem(-1);
        }
        return GO_TO_HUT;
    }

    /**
     * Resets the state of the AI.
     */
    private void reset()
    {
        waitingTicks = 0;
        travelAttempts = 0;
        treatment = null;
        usedBed = null;
        citizen.stopUsingItem();
        citizen.getCitizenItemHandler().setMainHeldItem(-1);
        placeToPath = null;
    }

    // TODO: Citizen AI should set status icons
    public void start()
    {
        citizen.getCitizenData().setVisibleStatus(VisibleCitizenStatus.SICK);
    }
}
