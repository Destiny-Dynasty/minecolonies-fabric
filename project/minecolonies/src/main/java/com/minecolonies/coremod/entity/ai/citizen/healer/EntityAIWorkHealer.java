package com.minecolonies.coremod.entity.ai.citizen.healer;

import java.util.function.Predicate;
import com.google.common.collect.ImmutableList;
import com.google.common.reflect.TypeToken;
import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.interactionhandling.ChatPriority;
import com.minecolonies.api.colony.requestsystem.request.IRequest;
import com.minecolonies.api.colony.requestsystem.requestable.Stack;
import com.minecolonies.api.entity.ai.statemachine.AITarget;
import com.minecolonies.api.entity.ai.statemachine.states.IAIState;
import com.minecolonies.api.util.*;
import com.minecolonies.coremod.Network;
import com.minecolonies.coremod.colony.buildings.workerbuildings.BuildingHospital;
import com.minecolonies.coremod.colony.interactionhandling.StandardInteraction;
import com.minecolonies.coremod.colony.jobs.JobHealer;
import com.minecolonies.coremod.entity.ai.basic.AbstractEntityAIInteract;
import com.minecolonies.coremod.entity.citizen.EntityCitizen;
import com.minecolonies.coremod.network.messages.client.CircleParticleEffectMessage;
import com.minecolonies.coremod.network.messages.client.StreamParticleEffectMessage;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import com.minecolonies.fabric.capability.ForgeCapabilities;
import com.minecolonies.fabric.inventory.IItemHandler;
import org.jetbrains.annotations.NotNull;

import static com.minecolonies.api.entity.ai.statemachine.states.AIWorkerState.*;
import static com.minecolonies.api.util.constant.TranslationConstants.PATIENT_FULL_INVENTORY;

/**
 * Healer AI class.
 */
public class EntityAIWorkHealer extends AbstractEntityAIInteract<JobHealer, BuildingHospital>
{
    /**
     * Base XP per successful treatment.
     */
    private static final double BASE_XP_GAIN = 2;

    /**
     * How many of each cure item it should try to request at a time.
     */
    private static final int REQUEST_COUNT = 16;

    /**
     * The current patient.
     */
    private Patient currentPatient = null;

    /**
     * Progress of the free treatment.
     */
    private int progressTicks = 0;

    /**
     * Progress ticks for a free treatment.
     */
    private static final int MAX_PROGRESS_TICKS = 30;

    /**
     * Remote patient to treat.
     */
    private ICitizenData remotePatient;

    /**
     * Player to heal.
     */
    private Player playerToHeal;

    /**
     * Constructor for the Cook. Defines the tasks the cook executes.
     *
     * @param job a cook job to use.
     */
    public EntityAIWorkHealer(@NotNull final JobHealer job)
    {
        super(job);
        super.registerTargets(
          new AITarget(IDLE, START_WORKING, 1),
          new AITarget(START_WORKING, DECIDE, 1),
          new AITarget(DECIDE, this::decide, 20),
          new AITarget(CURE, this::cure, 20),
          new AITarget(FREE_CURE, this::freeCure, 20),
          new AITarget(CURE_PLAYER, this::curePlayer, 20),
          new AITarget(REQUEST_CURE, this::requestCure, 20),
          new AITarget(WANDER, this::wander, 20)

        );
        worker.setCanPickUpLoot(true);
    }

    /**
     * Decide what to do next. Check if all patients are up date, else update their states. Then check if there is any patient we can cure or request things for.
     *
     * @return the next state to go to.
     */
    private IAIState decide()
    {
        if (walkToBuilding())
        {
            return DECIDE;
        }

        currentPatient = null;
        progressTicks = 0;
        for (final EntityCitizen citizen : WorldUtil.getEntitiesWithinBuilding(world, EntityCitizen.class, building,
          cit -> needsTreatment(cit) && cit.getCitizenData().getColony() == building.getColony()))
        {
            if (citizen != worker) building.checkOrCreatePatientFile(citizen.getCivilianID());
        }
        for (final Patient patient : building.getPatients())
        {
            final EntityCitizen citizen = patientEntity(patient);
            if (citizen == null)
            {
                building.removePatientFile(patient);
                continue;
            }
            final Disease disease = IColonyManager.getInstance().getCompatibilityManager().getDisease(citizen.getCitizenDiseaseHandler().getDisease());
            if (disease == null)
            {
                if (citizen.getCitizenDiseaseHandler().isSick()) continue;
                currentPatient = patient;
                return CURE;
            }
            if (disease.hasCure(citizen.getInventoryCitizen()))
            {
                patient.setState(Patient.PatientState.TREATED);
                continue;
            }
            if (patient.getState() != Patient.PatientState.REQUESTED)
            {
                currentPatient = patient;
                return REQUEST_CURE;
            }
            if (testRandomCureChance())
            {
                currentPatient = patient;
                return FREE_CURE;
            }
            final IAIState next = supplies(disease, citizen, false);
            if (next != null)
            {
                currentPatient = patient;
                return next;
            }
        }

        for (final Player player : WorldUtil.getEntitiesWithinBuilding(world, Player.class, building, this::canHealPlayer))
        {
            playerToHeal = player;
            return CURE_PLAYER;
        }

        final ICitizenData data = building.getColony().getCitizenManager().getRandomCitizen();
        if (data != null && data.getEntity().isPresent() && data.getEntity().get().getHealth() < 10.0
              && BlockPosUtil.getDistance2D(data.getEntity().get().blockPosition(), building.getPosition()) < building.getBuildingLevel() * 40)
        {
            remotePatient = data;
            return WANDER;
        }
        return DECIDE;
    }

    /**
     * Request the cure for a given patient.
     *
     * @return the next state to go to.
     */
    private IAIState requestCure()
    {
        final EntityCitizen citizen = patientEntity(currentPatient);
        if (citizen == null) return DECIDE;
        if (walkToBlock(citizen.blockPosition())) return REQUEST_CURE;
        final Disease disease = IColonyManager.getInstance().getCompatibilityManager().getDisease(citizen.getCitizenDiseaseHandler().getDisease());
        currentPatient.setState(Patient.PatientState.REQUESTED);
        if (disease != null) supplies(disease, citizen, true);
        return DECIDE;
    }

    private static final TypeToken<Stack> STACK_TYPE = TypeToken.of(Stack.class);

    private boolean needsTreatment(final EntityCitizen citizen)
    {
        return citizen.isAlive() && citizen.getCitizenData() != null &&
                 (citizen.getCitizenDiseaseHandler().isSick() || citizen.getCitizenDiseaseHandler().isHurt());
    }

    /** An old file may outlive its patient or an ID may have been reused. */
    private EntityCitizen patientEntity(final Patient patient)
    {
        if (!building.hasPatient(patient)) return null;
        final ICitizenData data = building.getColony().getCitizenManager().getCivilian(patient.getId());
        if (data == null || !(data.getEntity().orElse(null) instanceof EntityCitizen citizen) || citizen == worker
              || citizen.level() != world || !needsTreatment(citizen) || !building.isInBuilding(citizen.blockPosition())) return null;
        return citizen;
    }

    private boolean requested(final ImmutableList<IRequest<? extends Stack>> requests, final ItemStack cure)
    {
        for (final IRequest<? extends Stack> request : requests)
        {
            if (ItemStack.isSameItem(request.getRequest().getStack(), cure)) return true;
        }
        return false;
    }

    /** Consider the patient's partial dose, the healer's inventory and hospital stores together. */
    private IAIState supplies(final Disease disease, final EntityCitizen citizen, final boolean order)
    {
        ImmutableList<IRequest<? extends Stack>> open = null;
        ImmutableList<IRequest<? extends Stack>> completed = null;
        IItemHandler stores = null;
        boolean waiting = false;
        Tuple<Predicate<ItemStack>, Integer> pickup = null;
        for (final ItemStack ingredient : disease.getCure())
        {
            final int dose = Disease.missing(citizen.getInventoryCitizen(), ingredient, ingredient.getCount());
            if (dose == 0) continue;
            if (!citizen.getInventoryCitizen().canAccept(ingredient))
            {
                inventoryFull(citizen);
                return null;
            }
            final int need = Disease.missing(worker.getInventoryCitizen(), ingredient, dose);
            if (need == 0) continue;
            if (stores == null) stores = building.getCapability(ForgeCapabilities.ITEM_HANDLER).orElse(null);
            if (stores != null && InventoryUtils.getItemCountInItemHandler(stores, stack -> ItemStack.isSameItem(stack, ingredient)) >= need)
            {
                if (pickup == null) pickup = new Tuple<>(stack -> ItemStack.isSameItem(stack, ingredient), dose);
                continue;
            }
            waiting = true;
            if (open == null)
            {
                open = building.getOpenRequestsOfType(worker.getCitizenData().getId(), STACK_TYPE);
                completed = building.getCompletedRequestsOfType(worker.getCitizenData(), STACK_TYPE);
            }
            if (!requested(open, ingredient) && !requested(completed, ingredient))
            {
                if (!order) return REQUEST_CURE;
                worker.getCitizenData().createRequestAsync(new Stack(ingredient.copyWithCount(1), Math.max(need, REQUEST_COUNT), 1));
            }
        }
        if (waiting || order) return null;
        if (pickup == null) return CURE;
        needsCurrently = pickup;
        return GATHERING_REQUIRED_MATERIALS;
    }

    private void inventoryFull(final EntityCitizen citizen)
    {
        final Component prompt = Component.translatable(PATIENT_FULL_INVENTORY);
        if (!citizen.getCitizenData().hasInteraction(prompt))
        {
            citizen.getCitizenData().triggerInteraction(new StandardInteraction(prompt, ChatPriority.BLOCKING));
        }
    }

    /**
     * Give a citizen the cure.
     *
     * @return the next state to go to.
     */
    private IAIState cure()
    {
        final EntityCitizen citizen = patientEntity(currentPatient);
        if (citizen == null) return DECIDE;
        if (walkToBlock(citizen.blockPosition())) return CURE;
        final String name = citizen.getCitizenDiseaseHandler().getDisease();
        if (name.isEmpty())
        {
            citizen.heal(10);
            if (citizen.getCitizenDiseaseHandler().sleepsAtHospital()) citizen.getCitizenSleepHandler().onWakeUp();
            building.removePatientFile(currentPatient);
            worker.getCitizenExperienceHandler().addExperience(BASE_XP_GAIN);
            return DECIDE;
        }

        final Disease disease = IColonyManager.getInstance().getCompatibilityManager().getDisease(name);
        if (disease == null || disease.hasCure(citizen.getInventoryCitizen())) return DECIDE;
        final var source = worker.getInventoryCitizen();
        final var destination = citizen.getInventoryCitizen();
        for (final ItemStack ingredient : disease.getCure())
        {
            int need = Disease.missing(destination, ingredient, ingredient.getCount());
            for (int slot = 0; slot < source.getSlots() && need > 0; ++slot)
            {
                if (ItemStack.isSameItem(source.getStackInSlot(slot), ingredient)) need -= source.deposit(slot, need, destination);
            }
            if (need > 0)
            {
                if (!destination.canAccept(ingredient)) inventoryFull(citizen);
                return DECIDE;
            }
        }
        if (disease.hasCure(destination))
        {
            worker.getCitizenExperienceHandler().addExperience(BASE_XP_GAIN);
            currentPatient.setState(Patient.PatientState.TREATED);
        }
        return DECIDE;
    }

    /**
     * Do free cure magic.
     *
     * @return the next state to go to.
     */
    private IAIState freeCure()
    {
        final EntityCitizen citizen = patientEntity(currentPatient);
        if (citizen == null || !citizen.getCitizenDiseaseHandler().isSick()) return DECIDE;
        if (walkToBlock(citizen.blockPosition()))
        {
            progressTicks = 0;
            return FREE_CURE;
        }

        progressTicks++;
        if (progressTicks < MAX_PROGRESS_TICKS)
        {
            Network.getNetwork().sendToTrackingEntity(
              new StreamParticleEffectMessage(
                worker.position().add(0, 2, 0),
                citizen.position(),
                ParticleTypes.HEART,
                progressTicks % MAX_PROGRESS_TICKS,
                MAX_PROGRESS_TICKS), worker);

            Network.getNetwork().sendToTrackingEntity(
              new CircleParticleEffectMessage(
                worker.position().add(0, 2, 0),
                ParticleTypes.HEART,
                progressTicks), worker);

            return getState();
        }

        progressTicks = 0;
        worker.getCitizenExperienceHandler().addExperience(BASE_XP_GAIN);
        citizen.getCitizenDiseaseHandler().cure();
        currentPatient.setState(Patient.PatientState.TREATED);
        currentPatient = null;
        return DECIDE;
    }

    /**
     * Cure the player.
     *
     * @return the next sate to go to.
     */
    private IAIState curePlayer()
    {
        final Player player = playerToHeal;
        if (player != null && canHealPlayer(player) && building.isInBuilding(player.blockPosition()))
        {
            if (walkToBlock(player.blockPosition())) return getState();
            player.heal(player.getMaxHealth() - player.getHealth() - (5 - building.getBuildingLevel()));
            worker.getCitizenExperienceHandler().addExperience(1);
        }
        playerToHeal = null;
        return DECIDE;
    }

    private boolean canHealPlayer(final Player player)
    {
        return player.level() == world && player.isAlive() && !player.isSpectator()
                 && player.getHealth() < player.getMaxHealth() - 2 * (5 - building.getBuildingLevel());
    }

    @Override
    public IAIState getStateAfterPickUp()
    {
        return DECIDE;
    }

    /**
     * Wander around in the colony from citizen to citizen.
     *
     * @return the next state to go to.
     */
    private IAIState wander()
    {
        if (remotePatient == null || !(remotePatient.getEntity().orElse(null) instanceof EntityCitizen citizen)
              || !citizen.isAlive() || citizen.level() != world || citizen.getHealth() >= 10
              || building.getColony().getCitizenManager().getCivilian(remotePatient.getId()) != remotePatient
              || BlockPosUtil.getDistance2D(citizen.blockPosition(), building.getPosition()) >= building.getBuildingLevel() * 40)
        {
            remotePatient = null;
            return DECIDE;
        }
        if (walkToBlock(citizen.blockPosition())) return getState();
        final float amount = citizen.getMaxHealth() - citizen.getHealth() - (5 - building.getBuildingLevel());
        if (amount > 0)
        {
            Network.getNetwork().sendToTrackingEntity(new CircleParticleEffectMessage(citizen.position(), ParticleTypes.HEART, 1), worker);
            citizen.heal(amount);
            citizen.markDirty(10);
            worker.getCitizenExperienceHandler().addExperience(1);
        }
        remotePatient = null;
        return START_WORKING;
    }

    /**
     * Check if we can cure a citizen randomly. Currently it is done workerLevel/10 times every hour (at least 1).
     *
     * @return true if so.
     */
    private boolean testRandomCureChance()
    {
        return worker.getRandom().nextInt(60 * 60) <= Math.max(1, getSecondarySkillLevel() / 20);
    }

    @Override
    public Class<BuildingHospital> getExpectedBuildingClass()
    {
        return BuildingHospital.class;
    }
}
