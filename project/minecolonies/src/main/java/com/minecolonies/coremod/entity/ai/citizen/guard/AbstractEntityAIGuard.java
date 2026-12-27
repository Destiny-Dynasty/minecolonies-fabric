package com.minecolonies.coremod.entity.ai.citizen.guard;

import com.minecolonies.api.util.ItemStackUtils;
import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.IGuardBuilding;
import com.minecolonies.api.colony.buildings.modules.ISettingsModule;
import com.minecolonies.api.colony.jobs.ModJobs;
import com.minecolonies.api.colony.permissions.Action;
import com.minecolonies.api.colony.requestsystem.location.ILocation;
import com.minecolonies.api.entity.ai.statemachine.AIOneTimeEventTarget;
import com.minecolonies.api.entity.ai.statemachine.AITarget;
import com.minecolonies.api.entity.ai.statemachine.states.IAIState;
import com.minecolonies.api.entity.citizen.AbstractEntityCitizen;
import com.minecolonies.api.entity.citizen.Skill;
import com.minecolonies.api.entity.combat.CombatAIStates;
import com.minecolonies.api.entity.combat.threat.IThreatTableEntity;
import com.minecolonies.api.util.BlockPosUtil;
import com.minecolonies.api.util.InventoryUtils;
import com.minecolonies.api.util.constant.ToolType;
import com.minecolonies.coremod.Network;
import com.minecolonies.coremod.colony.buildings.AbstractBuildingGuards;
import com.minecolonies.coremod.colony.buildings.modules.EntityListModule;
import com.minecolonies.coremod.colony.buildings.modules.MinerLevelManagementModule;
import com.minecolonies.coremod.colony.buildings.modules.settings.GuardTaskSetting;
import com.minecolonies.coremod.colony.buildings.workerbuildings.BuildingMiner;
import com.minecolonies.coremod.colony.jobs.AbstractJobGuard;
import com.minecolonies.coremod.entity.SittingEntity;
import com.minecolonies.coremod.entity.ai.basic.AbstractEntityAIFight;
import com.minecolonies.coremod.entity.ai.citizen.miner.MinerLevel;
import com.minecolonies.coremod.entity.citizen.EntityCitizen;
import com.minecolonies.coremod.network.messages.client.SleepingParticleMessage;
import com.minecolonies.coremod.util.TeleportHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import com.minecolonies.fabric.registry.FabricRegistries;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.lang.ref.WeakReference;
import java.util.Random;

import static com.minecolonies.api.entity.ai.statemachine.states.AIWorkerState.*;
import static com.minecolonies.api.research.util.ResearchConstants.*;
import static com.minecolonies.api.util.constant.Constants.*;
import static com.minecolonies.api.util.constant.GuardConstants.*;
import static com.minecolonies.coremod.colony.buildings.AbstractBuildingGuards.HOSTILE_LIST;

/**
 * Class taking of the abstract guard methods for all fighting AIs.
 *
 * @param <J> the generic job.
 */
public abstract class AbstractEntityAIGuard<J extends AbstractJobGuard<J>, B extends AbstractBuildingGuards> extends AbstractEntityAIFight<J, B>
{
    /**
     * Entities to kill before dumping into chest.
     */
    private static final int ACTIONS_UNTIL_DUMPING = 5;

    /**
     * Max derivation of current position when patrolling.
     */
    private static final int MAX_PATROL_DERIVATION = 80;

    /**
     * How far off patrols are alterated to match a raider attack point, sq dist
     */
    public static final int PATROL_DEVIATION_RAID_POINT = 40 * 40;

    /**
     * Max derivation of current position when following..
     */
    private static final int MAX_FOLLOW_DERIVATION = 30;

    /**
     * Max derivation of current position when guarding.
     */
    private static final int MAX_GUARD_DERIVATION = 10;

    /**
     * The amount of time the guard counts as in combat after last combat action
     */
    protected static final int COMBAT_TIME = 30 * 20;

    /**
     * The current target for our guard.
     */
    protected LivingEntity target = null;

    /**
     * The current blockPos we're patrolling at.
     */
    private BlockPos currentPatrolPoint = null;

    /**
     * The guard building assigned to this job.
     */
    protected final IGuardBuilding buildingGuards;

    /**
     * The interval between sleeping particles
     */
    private static final int PARTICLE_INTERVAL = 30;

    /**
     * Interval between sleep checks
     */
    private static final int SHOULD_SLEEP_INTERVAL = 200;

    /**
     * Interval between guard task updates
     */
    private static final int GUARD_TASK_INTERVAL = 100;

    /**
     * Interval between guard regen updates
     */
    private static final int GUARD_REGEN_INTERVAL = 40;

    /**
     * Amount of regular actions before the action counter is increased
     */
    private static final int ACTION_INCREASE_INTERVAL = 10;

    /**
     * The timer for sleeping.
     */
    private int sleepTimer = 0;

    /**
     * Timer for the wakeup AI.
     */
    protected int wakeTimer = 0;

    /**
     * Timer for fighting, goes down to 0 when hasnt been fighting for a while
     */
    protected int fighttimer = 0;

    /**
     * The sleeping guard we found
     */
    protected WeakReference<EntityCitizen> sleepingGuard = new WeakReference<>(null);

    /**
     * Random generator for this AI.
     */
    private Random randomGenerator = new Random();

    /**
     * Small timer for increasing actions done for continuous actions
     */
    private int regularActionTimer = 0;

    /**
     * The last position a guard did some guard task on
     */
    private BlockPos lastGuardActionPos;

    private ToolType lastTool;
    private int lastToolLevel;
    private int lastToolRevision;
    private int lastToolSlot = -1;

    public AbstractEntityAIGuard(@NotNull final J job)
    {
        super(job);
        super.registerTargets(
          new AITarget(DECIDE, CombatAIStates.NO_TARGET, 1),
          new AITarget(CombatAIStates.NO_TARGET, this::shouldSleep, () -> GUARD_SLEEP, SHOULD_SLEEP_INTERVAL),
          new AITarget(GUARD_SLEEP, this::sleep, 1),
          new AITarget(GUARD_SLEEP, this::sleepParticles, PARTICLE_INTERVAL),
          new AITarget(GUARD_REGEN, this::regen, GUARD_REGEN_INTERVAL),
          new AITarget(GUARD_FLEE, this::flee, 20),
          new AITarget(CombatAIStates.ATTACKING, this::shouldFlee, () -> GUARD_FLEE, GUARD_REGEN_INTERVAL),
          new AITarget(CombatAIStates.NO_TARGET, this::decide, GUARD_TASK_INTERVAL),
          new AITarget(GUARD_WAKE, this::wakeUpGuard, TICKS_SECOND),

          new AITarget(CombatAIStates.ATTACKING, this::inCombat, 8)
        );

        buildingGuards = building;
        lastGuardActionPos = buildingGuards.getPosition();
    }

    /**
     * Updates fight timer during combat
     */
    private IAIState inCombat()
    {
        if (!hasTool())
        {
            if (fighttimer > 0)
            {
                fighttimer = 0;
                onCombatLeave();
            }
            return PREPARING;
        }
        if (fighttimer <= 0) onCombatEnter();
        fighttimer = COMBAT_TIME;
        return null;
    }

    /**
     * On combat enter
     */
    private void onCombatEnter()
    {
        worker.setCanBeStuck(false);
        worker.getNavigation().getPathingOptions().setCanUseRails(false);
    }

    /**
     * On combat leave
     */
    private void onCombatLeave()
    {
        worker.getNavigation().getPathingOptions().setCanUseRails(((EntityCitizen) worker).canPathOnRails());
        worker.setCanBeStuck(true);
    }

    /**
     * Wake up a nearby sleeping guard
     *
     * @return next state
     */
    private IAIState wakeUpGuard()
    {
        final EntityCitizen sleeper = sleepingGuard.get();
        if (((EntityCitizen) worker).getThreatTable().getTargetMob() != null)
        {
            sleepingGuard.clear();
            return CombatAIStates.ATTACKING;
        }
        if (sleeper == null || !sleeper.isAlive() || sleeper.level() != worker.level()
              || sleeper.getCitizenColonyHandler().getColony() != worker.getCitizenColonyHandler().getColony()
              || !(sleeper.getCitizenJobHandler().getColonyJob() instanceof AbstractJobGuard<?> guard)
              || !guard.isAsleep())
        {
            sleepingGuard.clear();
            return CombatAIStates.NO_TARGET;
        }

        if (BlockPosUtil.getDistanceSquared(sleeper.blockPosition(), worker.blockPosition()) > 4)
        {
            if (++wakeTimer <= 10)
            {
                worker.getNavigation().moveToLivingEntity(sleeper, 1.0);
                return getState();
            }
        }
        else
        {
            worker.swing(InteractionHand.OFF_HAND);
            // Wake by ending the sleep state, never by recording an ally as the last attacker.
            guard.getWorkerAI().sleepTimer = 0;
        }
        sleepingGuard.clear();
        return CombatAIStates.NO_TARGET;
    }

    /**
     * Whether the guard should fall asleep.
     *
     * @return true if so
     */
    private boolean shouldSleep()
    {
        if (worker.getLastHurtByMob() != null || target != null || fighttimer > 0)
        {
            return false;
        }

        final double chance = 1 - worker.getCitizenColonyHandler().getColony().getResearchManager().getResearchEffects().getEffectStrength(SLEEP_LESS);

        // Chance to fall asleep every 10sec, Chance is 1 in (10 + level/2) = 1 in Level1:5,Level2:6 Level6:8 Level 12:11 etc
        if (worker.getRandom().nextInt((int) (worker.getCitizenData().getCitizenSkillHandler().getLevel(Skill.Adaptability) * 0.5) + 20) == 1
              && worker.getRandom().nextDouble() < chance)
        {
            // Sleep for 2500-3000 ticks
            sleepTimer = worker.getRandom().nextInt(500) + 2500;
            SittingEntity.sitDown(worker.blockPosition(), worker, sleepTimer);

            return true;
        }

        return false;
    }

    /**
     * Emits sleeping particles and regens hp when asleep
     *
     * @return the next state to go into
     */
    private IAIState sleepParticles()
    {
        Network.getNetwork().sendToTrackingEntity(new SleepingParticleMessage(worker.getX(), worker.getY() + 2.0d, worker.getZ()), worker);

        if (worker.getHealth() < worker.getMaxHealth())
        {
            worker.setHealth(worker.getHealth() + 0.5f);
        }

        return null;
    }

    /**
     * Sleep activity
     *
     * @return the next state to go into
     */
    private IAIState sleep()
    {
        if (worker.getLastHurtByMob() != null || (sleepTimer -= getTickRate()) < 0)
        {
            stopSleeping();
            return ((EntityCitizen) worker).getThreatTable().getTargetMob() == null
                     ? CombatAIStates.NO_TARGET : CombatAIStates.ATTACKING;
        }

        worker.getLookControl()
          .setLookAt(worker.getX() + worker.getDirection().getStepX(),
            worker.getY() + worker.getDirection().getStepY(),
            worker.getZ() + worker.getDirection().getStepZ(),
            0f,
            30f);
        return null;
    }

    /**
     * Stops the guard from sleeping
     */
    private void stopSleeping()
    {
        if (getState() == GUARD_SLEEP && worker.getVehicle() instanceof SittingEntity)
        {
            worker.stopRiding();
            worker.setPos(worker.getX(), worker.getY() + 1, worker.getZ());
            worker.getCitizenExperienceHandler().addExperience(1);
        }
    }

    /**
     * Whether the guard should flee
     *
     * @return
     */
    private boolean shouldFlee()
    {
        if (buildingGuards.shallRetrieveOnLowHealth() && worker.getHealth() < ((int) worker.getMaxHealth() * 0.2D) && worker.distanceToSqr(building.getID().getCenter()) > 20)
        {
            return worker.getCitizenColonyHandler().getColony().getResearchManager().getResearchEffects().getEffectStrength(RETREAT) > 0;
        }

        return false;
    }

    /**
     * Regen at the building and continue when more than half health.
     *
     * @return next state to go to.
     */
    private IAIState regen()
    {
        final LivingEntity threat = ((EntityCitizen) worker).getThreatTable().getTargetMob();
        if (threat != null && threat.distanceToSqr(worker) < 100)
        {
            return CombatAIStates.ATTACKING;
        }

        if (worker.getHealth() < ((int) worker.getMaxHealth() * 0.75D) && buildingGuards.shallRetrieveOnLowHealth())
        {
            if (!worker.hasEffect(MobEffects.REGENERATION))
            {
                worker.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 200));
            }
            return GUARD_REGEN;
        }

        return START_WORKING;
    }

    /**
     * Flee to the building.
     *
     * @return next state to go to.
     */
    private IAIState flee()
    {
        if (!worker.hasEffect(MobEffects.MOVEMENT_SPEED))
        {
            final double effect = worker.getCitizenColonyHandler().getColony().getResearchManager().getResearchEffects().getEffectStrength(FLEEING_SPEED);
            if (effect > 0)
            {
                worker.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 200, (int) (0 + effect)));
            }
        }

        if (walkToBuilding())
        {
            return GUARD_FLEE;
        }

        return GUARD_REGEN;
    }

    /**
     * Guard at a specific position.
     *
     * @return the next state to run into.
     */
    private IAIState guard()
    {
        guardMovement();
        return getState();
    }

    /**
     * Movement when guarding
     */
    public void guardMovement()
    {
        worker.isWorkerAtSiteWithMove(buildingGuards.getGuardPos(), GUARD_POS_RANGE);
    }

    /**
     * Follow a player.
     *
     * @return the next state to run into.
     */
    private IAIState follow()
    {
        if (buildingGuards instanceof AbstractBuildingGuards tower && tower.checkTemporaryFollow()) return DECIDE;
        final BlockPos target = buildingGuards.getPositionToFollow();
        if (BlockPosUtil.getDistance2D(worker.blockPosition(), target) > MAX_FOLLOW_DERIVATION)
        {
            TeleportHelper.teleportCitizen(worker, worker.getCommandSenderWorld(), target);
            return null;
        }
        worker.isWorkerAtSiteWithMove(target, buildingGuards.isTightGrouping() ? GUARD_FOLLOW_TIGHT_RANGE : GUARD_FOLLOW_LOSE_RANGE);
        return null;
    }

    @Override
    protected int getActionsDoneUntilDumping()
    {
        return ACTIONS_UNTIL_DUMPING * building.getBuildingLevel();
    }

    /**
     * Rally to a location. This function assumes that the given location is reachable by the worker.
     *
     * @return the next state to run into.
     */
    private IAIState rally(final ILocation location)
    {
        final ICitizenData citizenData = worker.getCitizenData();
        if (!worker.isWorkerAtSiteWithMove(location.getInDimensionLocation()
            .offset(randomGenerator.nextInt(GUARD_FOLLOW_TIGHT_RANGE) - GUARD_FOLLOW_TIGHT_RANGE / 2,
              0,
              randomGenerator.nextInt(GUARD_FOLLOW_TIGHT_RANGE) - GUARD_FOLLOW_TIGHT_RANGE / 2),
          GUARD_FOLLOW_TIGHT_RANGE) && citizenData != null)
        {
            if (!worker.hasEffect(MobEffects.MOVEMENT_SPEED))
            {
                // Guards will rally faster with higher skill.
                // Considering 99 is the maximum for any skill, the maximum theoretical getJobModifier() = 99 + 99/4 = 124. We want them to have Speed 5
                // when they're at half-max, so at about skill60. Therefore, divide the skill by 20.
                worker.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED,
                  5 * TICKS_SECOND,
                  Mth.clamp((citizenData.getCitizenSkillHandler().getLevel(Skill.Adaptability) / 20), 2, 5),
                  false,
                  false));
            }
        }

        return null;
    }

    @Override
    protected IAIState startWorkingAtOwnBuilding()
    {
        if (buildingGuards != null)
        {
            buildingGuards.setTempNextPatrolPoint(buildingGuards.getPosition());
        }
        return DECIDE;
    }

    /**
     * Patrol between a list of patrol points.
     *
     * @return the next patrol point to go to.
     */
    public IAIState patrol()
    {
        if (buildingGuards.requiresManualTarget())
        {
            if (currentPatrolPoint == null || worker.isWorkerAtSiteWithMove(currentPatrolPoint, 3))
            {
                if (worker.getRandom().nextInt(5) <= 1)
                {
                    currentPatrolPoint = buildingGuards.getColony().getBuildingManager().getRandomBuilding(b -> true);
                }
                else
                {
                    currentPatrolPoint = findRandomPositionToWalkTo(20);
                }

                if (currentPatrolPoint != null)
                {
                    setNextPatrolTarget(currentPatrolPoint);
                }
            }
        }
        else
        {
            if (currentPatrolPoint == null)
            {
                currentPatrolPoint = buildingGuards.getNextPatrolTarget(false);
            }

            if (currentPatrolPoint != null && (worker.isWorkerAtSiteWithMove(currentPatrolPoint, 3)))
            {
                buildingGuards.arrivedAtPatrolPoint(worker);
            }
        }
        return null;
    }

    /**
     * Patrol between all completed nodes in the assigned mine
     *
     * @return the next point to patrol to
     */
    public IAIState patrolMine()
    {
        if (buildingGuards.getMinePos() == null)
        {
            return PREPARING;
        }
        if (currentPatrolPoint == null || worker.isWorkerAtSiteWithMove(currentPatrolPoint, 2))
        {
            final IBuilding building = buildingGuards.getColony().getBuildingManager().getBuilding(buildingGuards.getMinePos());
            if (building != null)
            {
                if (building instanceof BuildingMiner)
                {
                    final BuildingMiner buildingMiner = (BuildingMiner) building;
                    final MinerLevel level = buildingMiner.getFirstModuleOccurance(MinerLevelManagementModule.class).getCurrentLevel();
                    if (level == null)
                    {
                        setNextPatrolTarget(buildingMiner.getPosition());
                    }
                    else
                    {
                        setNextPatrolTarget(level.getRandomCompletedNode(buildingMiner));
                    }
                }
                else
                {
                    buildingGuards.getFirstModuleOccurance(ISettingsModule.class).getSetting(AbstractBuildingGuards.GUARD_TASK).set(GuardTaskSetting.PATROL);
                }
            }
            else
            {
                buildingGuards.getFirstModuleOccurance(ISettingsModule.class).getSetting(AbstractBuildingGuards.GUARD_TASK).set(GuardTaskSetting.PATROL);
            }
        }
        return null;
    }

    /**
     * Sets the next patrol target, and moves to it if patrolling
     *
     * @param target the next patrol target.
     */
    public void setNextPatrolTarget(final BlockPos target)
    {
        currentPatrolPoint = target;
        if (getState() == GUARD_SLEEP) sleepTimer = 0;
        if (getState() == CombatAIStates.NO_TARGET)
        {
            worker.isWorkerAtSiteWithMove(currentPatrolPoint, 2);
        }
    }

    /** Only remember a successful selection. Mutable tools still need a fresh eligibility check. */
    private int findWeapon(final ToolType type, final int limit)
    {
        final var inventory = worker.getInventoryCitizen();
        if (lastToolSlot >= 0 && type == lastTool && lastToolLevel == limit && lastToolRevision == inventory.getRevision()
              && ItemStackUtils.hasToolLevel(inventory.getStackInSlot(lastToolSlot), type, 0, limit))
        {
            return lastToolSlot;
        }
        lastTool = type;
        lastToolLevel = limit;
        lastToolRevision = inventory.getRevision();
        lastToolSlot = InventoryUtils.getFirstSlotOfItemHandlerContainingTool(inventory, type, 0, limit);
        return lastToolSlot;
    }

    boolean equipWeapon(final ToolType type)
    {
        if (worker.getCitizenData() == null || worker.getCitizenData().getWorkBuilding() != buildingGuards
              || worker.getCitizenColonyHandler().getColony() == null) return false;
        final int slot = findWeapon(type, buildingGuards.getMaxToolLevel());
        if (slot < 0) return false;
        final var inventory = worker.getInventoryCitizen();
        if (inventory.getHeldItemSlot(InteractionHand.MAIN_HAND) != slot || worker.getMainHandItem() != inventory.getStackInSlot(slot))
        {
            worker.getCitizenItemHandler().setMainHeldItem(slot);
        }
        return true;
    }

    /**
     * Check if the worker has the required tool to fight.
     *
     * @return true if so.
     */
    public boolean hasTool()
    {
        final int limit = buildingGuards.getMaxToolLevel();
        for (int i = 0; i < toolsNeeded.size(); ++i)
        {
            if (findWeapon(toolsNeeded.get(i), limit) < 0) return false;
        }
        return true;
    }

    /**
     * Visit only the nearest eligible guards. Only selected responders wake up, gain experience or move.
     */
    public static void callGuards(final IColony colony, final BlockPos origin, final long rangeSq, final int limit,
                                  @Nullable final EntityCitizen caller, @Nullable final LivingEntity attacker)
    {
        if (limit < 1) return;
        final BlockPos destination = attacker == null ? origin : attacker.blockPosition();
        final AbstractEntityAIGuard<?, ?>[] closest = new AbstractEntityAIGuard<?, ?>[limit];
        final long[] distances = new long[limit];
        int count = 0;
        for (final ICitizenData citizen : colony.getCitizenManager().getCitizenSnapshot())
        {
            if (!(citizen.getJob() instanceof AbstractJobGuard<?> job)
                  || !(citizen.getEntity().orElse(null) instanceof EntityCitizen guard)
                  || guard == caller || !guard.isAlive() || guard.level() != colony.getWorld()) continue;
            final AbstractEntityAIGuard<?, ?> ai = job.getWorkerAI();
            if (ai == null) continue;
            final long distance = BlockPosUtil.getDistanceSquared(guard.blockPosition(), origin);
            if (distance >= rangeSq) continue;
            if (attacker != null) guard.getThreatTable().addThreat(attacker, 0);
            if ((count == limit && distance >= distances[limit - 1]) || !ai.canHelp(destination)) continue;

            int insert = Math.min(count, limit - 1);
            while (insert > 0 && distances[insert - 1] > distance)
            {
                closest[insert] = closest[insert - 1];
                distances[insert] = distances[insert - 1];
                --insert;
            }
            closest[insert] = ai;
            distances[insert] = distance;
            if (count < limit) ++count;
        }
        for (int i = 0; i < count; i++)
        {
            if (attacker == null) closest[i].setNextPatrolTarget(origin);
            else closest[i].startHelpCitizen(attacker);
        }
    }

    /**
     * Assigning the guard to help a citizen.
     *
     * @param attacker the citizens attacker.
     */
    public void startHelpCitizen(final LivingEntity attacker)
    {
        if (canHelp(attacker.blockPosition()))
        {
            stopSleeping();
            ((IThreatTableEntity) worker).getThreatTable().addThreat(attacker, 20);
            registerTarget(new AIOneTimeEventTarget(CombatAIStates.ATTACKING));
        }
    }

    /**
     * Check if we can help a citizen
     *
     * @return true if not fighting/helping already
     * @param pos
     */
    public boolean canHelp(final BlockPos pos)
    {
        return (getState() == CombatAIStates.NO_TARGET || getState() == GUARD_SLEEP) && canBeInterrupted()
                 && (!GuardTaskSetting.GUARD.equals(buildingGuards.getTask()) || isWithinPersecutionDistance(pos, getPersecutionDistance()));
    }

    /**
     * Decide what we should do next! Ticked once every GUARD_TASK_INTERVAL Ticks
     *
     * @return the next IAIState.
     */
    protected IAIState decide()
    {
        final ILocation rallyLocation = buildingGuards.getRallyLocation();

        if (regularActionTimer++ > ACTION_INCREASE_INTERVAL)
        {
            incrementActionsDone();
            regularActionTimer = 0;
        }

        if (worker.getRandom().nextDouble() < 0.05)
        {
            equipInventoryArmor();
        }

        if (!hasTool())
        {
            return PREPARING;
        }

        if (fighttimer > 0)
        {
            fighttimer -= GUARD_TASK_INTERVAL;
            if (fighttimer <= 0)
            {
                onCombatLeave();
            }
        }
        else
        {
            worker.stopUsingItem();
            lastGuardActionPos = worker.blockPosition();
        }

        if (rallyLocation != null || buildingGuards.getTask().equals(GuardTaskSetting.FOLLOW))
        {
            worker.addEffect(new MobEffectInstance(GLOW_EFFECT, GLOW_EFFECT_DURATION, GLOW_EFFECT_MULTIPLIER, false, false));
        }
        else
        {
            worker.removeEffect(GLOW_EFFECT);
        }

        if (sleepingGuard.get() != null && fighttimer <= 0 && rallyLocation == null && !GuardTaskSetting.FOLLOW.equals(buildingGuards.getTask()))
        {
            return GUARD_WAKE;
        }
        if (rallyLocation != null && rallyLocation.isReachableFromLocation(worker.getLocation()))
        {
            return rally(rallyLocation);
        }

        return switch (buildingGuards.getTask())
                 {
                     case GuardTaskSetting.PATROL -> patrol();
                     case GuardTaskSetting.GUARD -> guard();
                     case GuardTaskSetting.FOLLOW -> follow();
                     case GuardTaskSetting.PATROL_MINE -> patrolMine();
                     default -> PREPARING;
                 };
    }

    /**
     * Check if a position is within the allowed persecution distance.
     *
     * @param entityPos the position to check.
     * @return true if so.
     */
    public boolean isWithinPersecutionDistance(final BlockPos entityPos, final double attackRange)
    {
        final BlockPos reference = getTaskReferencePoint();
        final double range = getPersecutionDistance() + Math.max(0, attackRange);
        return reference != null && BlockPosUtil.getDistanceSquared(reference, entityPos) <= range * range;
    }

    /**
     * Get the reference point from which the guard comes.
     *
     * @return the position depending ont he task.
     */
    private BlockPos getTaskReferencePoint()
    {
        final ILocation location = buildingGuards.getRallyLocation();
        if (location != null)
        {
            return location.getInDimensionLocation();
        }
        switch (buildingGuards.getTask())
        {
            case GuardTaskSetting.PATROL:
            case GuardTaskSetting.PATROL_MINE:
                return lastGuardActionPos;
            case GuardTaskSetting.FOLLOW:
                return buildingGuards.getPositionToFollow();
            default:
                return buildingGuards.getGuardPos();
        }
    }

    /**
     * Returns the block distance at which a guard should chase his target
     *
     * @return the block distance at which a guard should chase his target
     */
    private int getPersecutionDistance()
    {
        if (buildingGuards.getRallyLocation() != null)
        {
            return MAX_FOLLOW_DERIVATION;
        }
        switch (buildingGuards.getTask())
        {
            case GuardTaskSetting.PATROL:
            case GuardTaskSetting.PATROL_MINE:
                return MAX_PATROL_DERIVATION;
            case GuardTaskSetting.FOLLOW:
                return MAX_FOLLOW_DERIVATION;
            default:
                return MAX_GUARD_DERIVATION + (getModuleForJob().getJobEntry() == ModJobs.knight.get() ? 20 : 0);
        }
    }

    @Override
    public boolean canBeInterrupted()
    {
        if (fighttimer > 0 || getState() == CombatAIStates.ATTACKING || worker.getLastAttacker() != null || buildingGuards.getRallyLocation() != null || buildingGuards.getTask()
          .equals(GuardTaskSetting.FOLLOW))
        {
            return false;
        }
        return super.canBeInterrupted();
    }

    /**
     * Set the citizen to wakeup
     *
     * @param citizen
     */
    public void setWakeCitizen(final EntityCitizen citizen)
    {
        // Defer the wake-up to an idle decision. A real threat discovered later in
        // this same search must take precedence over waking a nearby guard.
        if (sleepingGuard.get() == null)
        {
            sleepingGuard = new WeakReference<>(citizen);
            wakeTimer = 0;
        }
    }

    @Override
    public Class<B> getExpectedBuildingClass()
    {
        return (Class<B>) AbstractBuildingGuards.class;
    }

    /**
     * Check whether the target is attackable
     *
     * @param user
     * @param entity
     * @return
     */
    public static boolean isAttackableTarget(final AbstractEntityCitizen user, final LivingEntity entity)
    {
        if (user == entity || user.level() != entity.level() || user.getCitizenData() == null
              || !(user.getCitizenData().getWorkBuilding() instanceof AbstractBuildingGuards building)) return false;
        final var type = FabricRegistries.ENTITY_TYPES.getKey(entity.getType());
        if (IColonyManager.getInstance().getCompatibilityManager().getAllMonsters().contains(type))
        {
            final EntityListModule excluded = building.getModuleMatching(EntityListModule.class, m -> m.getId().equals(HOSTILE_LIST));
            if (excluded != null && !excluded.isEntityInList(type)) return true;
        }

        final IColony colony = user.getCitizenColonyHandler().getColony();
        if (colony == null)
        {
            return false;
        }

        // Players
        if (entity instanceof Player && (colony.getPermissions().hasPermission((Player) entity, Action.GUARDS_ATTACK)
                                           || colony.isValidAttackingPlayer((Player) entity)))
        {
            return true;
        }

        // Other colonies guard citizen attacking the colony
        if (entity instanceof EntityCitizen && colony.isValidAttackingGuard((AbstractEntityCitizen) entity))
        {
            return true;
        }

        return false;
    }
}
