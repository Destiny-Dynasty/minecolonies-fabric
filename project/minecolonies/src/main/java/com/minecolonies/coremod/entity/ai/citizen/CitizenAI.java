package com.minecolonies.coremod.entity.ai.citizen;

import com.minecolonies.api.colony.interactionhandling.ChatPriority;
import com.minecolonies.api.entity.ai.IStateAI;
import com.minecolonies.api.entity.ai.ITickingStateAI;
import com.minecolonies.api.entity.ai.statemachine.AIEventTarget;
import com.minecolonies.api.entity.ai.statemachine.AITarget;
import com.minecolonies.api.entity.ai.statemachine.states.AIBlockingEventType;
import com.minecolonies.api.entity.ai.statemachine.states.CitizenAIState;
import com.minecolonies.api.entity.ai.statemachine.states.IState;
import com.minecolonies.api.entity.citizen.VisibleCitizenStatus;
import com.minecolonies.api.entity.citizen.citizenhandlers.ICitizenColonyHandler;
import com.minecolonies.api.util.CompatibilityUtils;
import com.minecolonies.api.util.WorldUtil;
import com.minecolonies.api.util.constant.CitizenConstants;
import com.minecolonies.coremod.MineColonies;
import com.minecolonies.coremod.colony.buildings.modules.WorkerBuildingModule;
import com.minecolonies.coremod.colony.interactionhandling.StandardInteraction;
import com.minecolonies.coremod.colony.jobs.AbstractJobGuard;
import com.minecolonies.coremod.colony.jobs.JobPupil;
import com.minecolonies.coremod.entity.ai.minimal.*;
import com.minecolonies.coremod.entity.citizen.EntityCitizen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.monster.Monster;

import static com.minecolonies.api.entity.citizen.VisibleCitizenStatus.*;
import static com.minecolonies.api.research.util.ResearchConstants.WORKING_IN_RAIN;
import static com.minecolonies.api.util.constant.CitizenConstants.*;
import static com.minecolonies.api.util.constant.Constants.DEFAULT_SPEED;
import static com.minecolonies.api.util.constant.TranslationConstants.*;
import static com.minecolonies.coremod.entity.ai.minimal.EntityAIEatTask.RESTAURANT_LIMIT;
import static com.minecolonies.coremod.entity.citizen.citizenhandlers.CitizenDiseaseHandler.SEEK_DOCTOR_HEALTH;

/**
 * High level AI for citizens, which switches between all the different AI states like sleeping,working,fleeing etc
 */
public class CitizenAI implements IStateAI
{
    /**
     * Citizen this AI belongs to
     */
    private final EntityCitizen citizen;

    /**
     * The last citizen AI state
     */
    private IState lastState = CitizenAIState.IDLE;

    public CitizenAI(final EntityCitizen citizen)
    {
        this.citizen = citizen;

        citizen.getCitizenAI().addTransition(new AIEventTarget<IState>(AIBlockingEventType.EVENT, () -> true, this::decideAiTask, 10));
        registerWorkAI();

        // Each task installs its own transitions in the citizen state machine.
        new EntityAICitizenAvoidEntity(citizen, Monster.class, (float) DISTANCE_OF_ENTITY_AVOID, LATER_RUN_SPEED_AVOID, INITIAL_RUN_SPEED_AVOID);
        new EntityAIEatTask(citizen);
        new EntityAICitizenWander(citizen, DEFAULT_SPEED);
        new EntityAISickTask(citizen);
        new EntityAISleep(citizen);
        new EntityAIMournCitizen(citizen, DEFAULT_SPEED);
    }

    /**
     * Registers callbacks for the work/job AI
     */
    private void registerWorkAI()
    {
        citizen.getCitizenAI().addTransition(new AITarget<>(CitizenAIState.WORK, () -> true, () ->
        {
            if (citizen.getCitizenJobHandler().getColonyJob() == null)
            {
                citizen.getCitizenData().setWorking(false);
                citizen.getCitizenData().setVisibleStatus(HOUSE);
                return CitizenAIState.IDLE;
            }

            final ITickingStateAI ai = citizen.getCitizenJobHandler().getColonyJob().getWorkerAI();
            if (ai != null)
            {
                ai.resetAI();
            }
            citizen.getCitizenData().setVisibleStatus(VisibleCitizenStatus.WORKING);
            return CitizenAIState.WORKING;
        }, 10));

        citizen.getCitizenAI().addTransition(new AITarget<>(CitizenAIState.WORKING, () -> true, () ->
        {
            if (citizen.getCitizenJobHandler().getColonyJob() != null)
            {
                final ITickingStateAI ai = citizen.getCitizenJobHandler().getColonyJob().getWorkerAI();
                if (ai != null)
                {
                    citizen.getCitizenJobHandler().getColonyJob().getWorkerAI().tick();
                }
            }

            return CitizenAIState.WORKING;
        }, 1));
    }

    private static final Component RAID_PROMPT = Component.translatable(COM_MINECOLONIES_COREMOD_ENTITY_CITIZEN_RAID);
    private static final Component RAIN_PROMPT = Component.translatable(COM_MINECOLONIES_COREMOD_ENTITY_CITIZEN_RAINING);

    private void notifyOnce(final Component prompt, final ChatPriority priority)
    {
        if (!citizen.getCitizenData().hasInteraction(prompt))
        {
            citizen.getCitizenData().triggerInteraction(new StandardInteraction(prompt.copy(), priority));
        }
    }

    /**
     * Keep the active subtask when the choice has not changed. Returning IDLE
     * on every decision would also consume the tick and clear the icon just set.
     */
    private IState choose(final CitizenAIState next, final VisibleCitizenStatus status)
    {
        if (next == lastState)
        {
            if (next == CitizenAIState.IDLE)
            {
                final var visible = citizen.getCitizenData().getStatus();
                if (citizen.getCitizenAI().getState() == CitizenAIState.IDLE || visible == null || visible == HOUSE || visible == BAD_WEATHER)
                {
                    citizen.getCitizenData().setVisibleStatus(status);
                }
                return null;
            }
            if (citizen.getCitizenAI().getState() != CitizenAIState.IDLE)
            {
                if (status != null) citizen.setVisibleStatusIfNone(status);
                return null;
            }
        }
        citizen.getCitizenData().setVisibleStatus(status);
        lastState = next;
        return next;
    }

    private IState decideAiTask()
    {
        if (citizen.getCitizenDiseaseHandler().sleepsAtHospital())
        {
            if (citizen.getCitizenDiseaseHandler().isSick() || citizen.getCitizenDiseaseHandler().isHurt())
            {
                return choose(CitizenAIState.SICK, VisibleCitizenStatus.SICK);
            }
            citizen.getCitizenSleepHandler().onWakeUp();
        }

        if (citizen.getCitizenJobHandler().getColonyJob() instanceof AbstractJobGuard guardJob)
        {
            if (shouldEat())
            {
                return choose(CitizenAIState.EATING, null);
            }

            // Sick
            if (citizen.getCitizenDiseaseHandler().isSick() && guardJob.canAIBeInterrupted())
            {
                return choose(CitizenAIState.SICK, VisibleCitizenStatus.SICK);
            }

            return choose(CitizenAIState.WORK, null);
        }

        // Sick at hospital
        if (citizen.getCitizenColonyHandler().getColony().getRaiderManager().isRaided())
        {
            notifyOnce(RAID_PROMPT, ChatPriority.IMPORTANT);
            return choose(CitizenAIState.SLEEP, RAIDED);
        }

        // Sleeping
        if (!WorldUtil.isPastTime(CompatibilityUtils.getWorldFromCitizen(citizen), NIGHT - 2000))
        {
            if (lastState == CitizenAIState.SLEEP)
            {
                citizen.getCitizenAI().setCurrentDelay(20 * 15);
                return choose(CitizenAIState.SLEEP, SLEEP);
            }

            if (citizen.getCitizenSleepHandler().shouldGoSleep())
            {
                citizen.getCitizenData().onGoSleep();
                return choose(CitizenAIState.SLEEP, SLEEP);
            }
        }
        else
        {
            if (citizen.getCitizenSleepHandler().isAsleep())
            {
                if (citizen.getCitizenDiseaseHandler().isSick())
                {
                    final BlockPos bedPos = citizen.getCitizenSleepHandler().getBedLocation();
                    if (bedPos == null || bedPos.distSqr(citizen.blockPosition()) > 5)
                    {
                        citizen.getCitizenSleepHandler().onWakeUp();
                    }
                }
                else
                {
                    citizen.getCitizenSleepHandler().onWakeUp();
                }
            }
        }

        // Sick
        if (citizen.getCitizenDiseaseHandler().isSick() || citizen.getCitizenDiseaseHandler().isHurt())
        {
            return choose(CitizenAIState.SICK, VisibleCitizenStatus.SICK);
        }

        // Eating
        if (shouldEat())
        {
            return choose(CitizenAIState.EATING, null);
        }

        // Mourning
        if (citizen.getCitizenData().getCitizenMournHandler().isMourning() && citizen.getCitizenData().getCitizenMournHandler().shouldMourn())
        {
            if (lastState != CitizenAIState.MOURN)
            {
                citizen.getCitizenData().triggerInteraction(new StandardInteraction(Component.translatable(COM_MINECOLONIES_COREMOD_ENTITY_CITIZEN_MOURNING,
                  citizen.getCitizenData().getCitizenMournHandler().getDeceasedCitizens().iterator().next()),
                  Component.translatable(COM_MINECOLONIES_COREMOD_ENTITY_CITIZEN_MOURNING),
                  ChatPriority.IMPORTANT));
            }
            return choose(CitizenAIState.MOURN, MOURNING);
        }

        // A death recorded today is pending until the next dawn. Only the
        // colony's wake-up handler advances and completes the mourning period.
        if (CompatibilityUtils.getWorldFromCitizen(citizen).isRaining() && !shouldWorkWhileRaining() && !WorldUtil.isNetherType(citizen.level()))
        {
            if (!citizen.getCitizenData().getCitizenMournHandler().isMourning())
            {
                notifyOnce(RAIN_PROMPT, ChatPriority.HIDDEN);
            }
            return choose(CitizenAIState.IDLE, BAD_WEATHER);
        }

        // Work
        if (citizen.isBaby() && citizen.getCitizenJobHandler().getColonyJob() instanceof JobPupil && citizen.level().getDayTime() % 24000 > NOON)
        {
            return choose(CitizenAIState.IDLE, HOUSE);
        }

        if (citizen.getCitizenJobHandler().getColonyJob() != null)
        {
            return choose(CitizenAIState.WORK, null);
        }

        return choose(CitizenAIState.IDLE, HOUSE);
    }

    /**
     * Checks if the citizen should be eating
     *
     * @return
     */
    public boolean shouldEat()
    {
        if (citizen.getCitizenData().justAte())
        {
            return false;
        }

        if (citizen.getCitizenJobHandler().getColonyJob() != null && !citizen.getCitizenJobHandler().getColonyJob().canAIBeInterrupted())
        {
            return false;
        }

        if (lastState == CitizenAIState.EATING)
        {
            return true;
        }

        if (citizen.getCitizenDiseaseHandler().isSick() && citizen.getCitizenSleepHandler().isAsleep())
        {
            return false;
        }

        return citizen.getCitizenData().getSaturation() <= CitizenConstants.AVERAGE_SATURATION &&
                 (citizen.getCitizenData().getSaturation() <= RESTAURANT_LIMIT ||
                    (citizen.getCitizenData().getSaturation() < LOW_SATURATION && citizen.getHealth() < SEEK_DOCTOR_HEALTH));
    }

    /**
     * Checks if the citizen should work even when it rains.
     *
     * @return true if his building level is bigger than 5.
     */
    private boolean shouldWorkWhileRaining()
    {
        if (MineColonies.getConfig().getServer().workersAlwaysWorkInRain.get())
        {
            return true;
        }

        final ICitizenColonyHandler colonyHandler = citizen.getCitizenColonyHandler();
        if (colonyHandler.getColony().getResearchManager().getResearchEffects().getEffectStrength(WORKING_IN_RAIN) > 0)
        {
            return true;
        }

        if (colonyHandler.getWorkBuilding() != null)
        {
            if (colonyHandler.getWorkBuilding().hasModule(WorkerBuildingModule.class))
            {
                return colonyHandler.getWorkBuilding().getFirstModuleOccurance(WorkerBuildingModule.class).canWorkDuringTheRain();
            }
        }
        return false;
    }
}
