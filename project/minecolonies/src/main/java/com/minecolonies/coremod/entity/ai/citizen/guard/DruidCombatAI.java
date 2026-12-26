package com.minecolonies.coremod.entity.ai.citizen.guard;

import com.google.common.collect.ImmutableList;
import com.minecolonies.api.colony.guardtype.registry.ModGuardTypes;
import com.minecolonies.api.entity.ai.statemachine.tickratestatemachine.ITickRateStateMachine;
import com.minecolonies.api.entity.citizen.Skill;
import com.minecolonies.api.entity.combat.threat.ThreatTableEntry;
import com.minecolonies.api.entity.pathfinding.PathResult;
import com.minecolonies.api.items.ModItems;
import com.minecolonies.api.util.InventoryUtils;
import com.minecolonies.coremod.colony.buildings.AbstractBuildingGuards;
import com.minecolonies.coremod.colony.buildings.modules.settings.GuardTaskSetting;
import com.minecolonies.coremod.colony.jobs.AbstractJobGuard;
import com.minecolonies.coremod.colony.jobs.JobDruid;
import com.minecolonies.coremod.entity.DruidPotionEntity;
import com.minecolonies.coremod.entity.ai.combat.AttackMoveAI;
import com.minecolonies.coremod.entity.citizen.EntityCitizen;
import com.minecolonies.coremod.entity.pathfinding.MinecoloniesAdvancedPathNavigate;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.level.Level;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import static com.minecolonies.api.research.util.ResearchConstants.DRUID_USE_POTIONS;
import static com.minecolonies.api.util.constant.GuardConstants.*;
import static com.minecolonies.api.util.constant.StatisticsConstants.MOBS_KILLED;
import static com.minecolonies.coremod.entity.ai.basic.AbstractEntityAIFight.SPEED_LEVEL_BONUS;

/**
 * Druid combat AI
 */
public class DruidCombatAI extends AttackMoveAI<EntityCitizen>
{
    /**
     * Short reservations keep nearby Druids from throwing support potions at
     * the same ally while the first potion is still in flight. Keys are entity
     * ids rather than entity references, and the Level keys are weak.
     */
    private static final Map<Level, Reservations> SUPPORT_TARGET_RESERVATIONS = new WeakHashMap<>();

    /**
     * How long a support target stays reserved while its potion travels.
     */
    private static final long SUPPORT_RESERVATION_TICKS = 60;

    /**
     * List of potential positive effects.
     */
    private static final ImmutableList<MobEffect> SUPPORT_EFFECTS = ImmutableList.of(MobEffects.DAMAGE_BOOST, MobEffects.SATURATION, MobEffects.HEAL, MobEffects.DAMAGE_RESISTANCE);

    /**
     * List of potential positive effects.
     */
    private static final ImmutableList<MobEffect> ADVERSE_EFFECTS = ImmutableList.of(MobEffects.MOVEMENT_SLOWDOWN, MobEffects.WEAKNESS);

    /**
     * The xp per thrown potion
     */
    private static final double PER_POTION_XP = 0.05D;

    /**
     * The value of the speed which the guard will move.
     */
    private static final double COMBAT_SPEED = 1.0;

    /**
     * Potion velocity.
     */
    public static final float POTION_VELOCITY = 0.5f;

    /**
     * Flee chance
     */
    private static final int FLEE_CHANCE = 3;

    /**
     * The parent combat AI.
     */
    private final AbstractEntityAIGuard<JobDruid, AbstractBuildingGuards> parentAI;

    /**
     * If the last attack was an instant effect potion.
     */
    private boolean instantEffect;

    public DruidCombatAI(
      final EntityCitizen owner,
      final ITickRateStateMachine stateMachine,
      final AbstractEntityAIGuard parentAI)
    {
        super(owner, stateMachine);

        this.parentAI = parentAI;
    }

    @Override
    protected void doAttack(final LivingEntity target)
    {
        if (user.distanceToSqr(target) < RANGED_FLEE_SQDIST)
        {
            if (user.getRandom().nextInt(FLEE_CHANCE) == 0 &&
                  !((AbstractBuildingGuards) user.getCitizenData().getWorkBuilding()).getTask().equals(GuardTaskSetting.GUARD))
            {
                user.getNavigation().moveAwayFromLivingEntity(target, getAttackDistance() / 2.0, getCombatMovementSpeed());
            }
        }
        else
        {
            user.getNavigation().stop();
        }

        user.swing(InteractionHand.MAIN_HAND);

        final int level = user.getCitizenData().getCitizenSkillHandler().getLevel(ModGuardTypes.druid.get().getSecondarySkill());
        final int time = Math.max(1, user.getCitizenData().getCitizenSkillHandler().getLevel(ModGuardTypes.druid.get().getPrimarySkill())) * 20;

        final float inaccuracy = 99f / Math.max(1, level);
        final MobEffect effect;
        final ItemStack stack = new ItemStack(Items.SPLASH_POTION);
        boolean gotMaterial = false;
        if (user.getCitizenColonyHandler().getColony().getResearchManager().getResearchEffects().getEffectStrength(DRUID_USE_POTIONS) > 0
              && InventoryUtils.hasItemInItemHandler(user.getInventoryCitizen(), item -> item.getItem() == ModItems.magicpotion))
        {
            gotMaterial = true;
        }
        final boolean hostileTarget = AbstractEntityAIGuard.isAttackableTarget(user, target);
        if (hostileTarget)
        {
            effect = ADVERSE_EFFECTS.get(user.getRandom().nextInt(gotMaterial ? 2 : 1));
        }
        else
        {
            if (gotMaterial && isSupportAlly(target) && target.getHealth() <= target.getMaxHealth() * 0.5f)
            {
                effect = MobEffects.HEAL;
            }
            else
            {
                effect = SUPPORT_EFFECTS.get(user.getRandom().nextInt(gotMaterial ? 4 : 1));
            }
        }

        PotionUtils.setCustomEffects(stack, Collections.singleton(new MobEffectInstance(effect, time, gotMaterial ? 2 : 0)));
        if (!hostileTarget && isSupportAlly(target))
        {
            reserveSupportTarget(user.level(), target, user);
        }
        DruidPotionEntity.throwPotionAt(stack, target, user, user.getCommandSenderWorld(), POTION_VELOCITY, inaccuracy, null);

        if (gotMaterial)
        {
            InventoryUtils.removeStackFromItemHandler(user.getCitizenData().getInventory(), new ItemStack(ModItems.magicpotion, 1), 1);
        }

        this.instantEffect = effect.isInstantenous();

        user.setItemInHand(InteractionHand.MAIN_HAND, stack);

        user.getThreatTable().removeCurrentTarget();

        user.decreaseSaturationForContinuousAction();
        user.getCitizenExperienceHandler().addExperience(PER_POTION_XP);
    }

    @Override
    protected int getAttackDelay()
    {
        return this.instantEffect ? super.getAttackDelay() * 2 : super.getAttackDelay();
    }

    @Override
    protected double getAttackDistance()
    {
        return attackDistanceTo(target);
    }

    private double attackDistanceTo(final LivingEntity candidate)
    {
        int attackDist = BASE_DISTANCE_FOR_POTION_ATTACK;
        // + 1 Blockrange per building level for a total of +5 from building level
        if (user.getCitizenData() == null || !(user.getCitizenData().getWorkBuilding() instanceof AbstractBuildingGuards post)) return attackDist;
        attackDist += post.getBuildingLevel();

        if (candidate != null)
        {
            attackDist += user.getY() - candidate.getY();
        }

        return Math.max(1, attackDist);
    }

    @Override
    protected PathResult moveInAttackPosition(final LivingEntity target)
    {
        if (user.getCitizenData() == null || !(user.getCitizenData().getWorkBuilding() instanceof AbstractBuildingGuards building)) return null;
        return RangedGuardPathing.move((MinecoloniesAdvancedPathNavigate) user.getNavigation(), target,
          building.getGuardPos(), 12, getCombatMovementSpeed());
    }

    /**
     * Get combat speed
     *
     * @return movent speed
     */
    protected double getCombatMovementSpeed()
    {
        double levelAdjustment = user.getCitizenData().getCitizenSkillHandler().getLevel(Skill.Mana) * SPEED_LEVEL_BONUS;
        levelAdjustment += (user.getCitizenData().getWorkBuilding().getBuildingLevel() - 1) * SPEED_LEVEL_BONUS;

        levelAdjustment = Math.min(levelAdjustment, 0.3);
        return COMBAT_SPEED + levelAdjustment;
    }

    @Override
    protected boolean isAttackableTarget(final LivingEntity entity)
    {
        if (wasAffectedByDruid(entity)) return false;
        if (AbstractEntityAIGuard.isAttackableTarget(user, entity) || isSupportAlly(entity)) return true;
        final int lastHurt = entity.getLastHurtByMobTimestamp();
        return entity instanceof Player && !entity.isSpectator() && lastHurt > 0
               && entity.tickCount >= lastHurt && entity.tickCount - lastHurt < 20 * 30;
    }

    @Override
    protected int getAdditionalThreat(final LivingEntity entity)
    {
        final int hostilePriority = GuardThreatPriority.getInitialPriority(user, entity);
        if (hostilePriority > 0)
        {
            return hostilePriority;
        }

        if (!isSupportAlly(entity))
        {
            return 0;
        }

        final EntityCitizen ally = (EntityCitizen) entity;
        final float healthRatio = ally.getHealth() / ally.getMaxHealth();
        if (healthRatio <= 0.3f)
        {
            return 120;
        }
        if (isGuardInCombat(ally))
        {
            return 95;
        }

        return 65 + Math.round((1.0f - healthRatio) * 20);
    }

    @Override
    protected boolean checkForTarget()
    {
        if (!super.checkForTarget()) return false;
        if (isSupportAlly(target) && isSupportTargetReservedByOther(user.level(), target, user))
        {
            // Another druid's potion is in flight. Do not blacklist this ally for two minutes.
            user.getThreatTable().removeCurrentTarget();
            clearTarget();
            return false;
        }
        return true;
    }

    @Override
    protected boolean searchNearbyTarget()
    {
        if (checkForTarget())
        {
            return true;
        }

        final List<LivingEntity> entities = user.level().getEntitiesOfClass(LivingEntity.class, getSearchArea());

        if (entities.isEmpty())
        {
            return false;
        }

        int targetsUnderEffect = 0;
        boolean foundTarget = false;
        IntOpenHashSet targetsHandledByOtherDruids = null;
        for (final LivingEntity entity : entities)
        {
            if (entity instanceof EntityCitizen otherDruid && otherDruid != user
                  && otherDruid.getCitizenData() != null && otherDruid.getCitizenData().getJob() instanceof JobDruid
                  && otherDruid.getCitizenColonyHandler().getColony() == user.getCitizenColonyHandler().getColony())
            {
                final ThreatTableEntry otherTarget = otherDruid.getThreatTable().getTarget();
                if (otherTarget != null && otherTarget.getEntity().isAlive())
                {
                    if (targetsHandledByOtherDruids == null) targetsHandledByOtherDruids = new IntOpenHashSet();
                    targetsHandledByOtherDruids.add(otherTarget.getEntity().getId());
                }
            }
        }

        for (final LivingEntity entity : entities)
        {
            if (entity == user || !entity.isAlive() || skipSearch(entity)) continue;
            if (wasAffectedByDruid(entity))
            {
                targetsUnderEffect++;
                continue;
            }
            if (isSupportAlly(entity) && ((targetsHandledByOtherDruids != null && targetsHandledByOtherDruids.contains(entity.getId()))
                  || isSupportTargetReservedByOther(user.level(), entity, user))) continue;
            if (isEntityValidTarget(entity) && user.getSensing().hasLineOfSight(entity))
            {
                addTargetThreat(entity);
                foundTarget = true;
            }
        }

        return foundTarget && targetsUnderEffect <= parentAI.building.getBuildingLevel() * 2 && checkForTarget();
    }

    /**
     * Whether an entity is a colony ally that can benefit from a support potion.
     */
    private boolean isSupportAlly(final LivingEntity entity)
    {
        if (!(entity instanceof EntityCitizen ally) || ally == user || ally.getCitizenData() == null)
        {
            return false;
        }

        final var colony = user.getCitizenColonyHandler().getColony();
        if (colony == null || ally.getCitizenColonyHandler().getColony() != colony)
        {
            return false;
        }

        return ally.getHealth() < ally.getMaxHealth() || isGuardInCombat(ally);
    }

    /**
     * Whether a colony guard has an active combat target.
     */
    private boolean isGuardInCombat(final EntityCitizen citizen)
    {
        return citizen.getCitizenData() != null && citizen.getCitizenData().getJob() instanceof AbstractJobGuard
                 && citizen.getThreatTable().getTargetMob() != null;
    }

    private static boolean isSupportTargetReservedByOther(final Level level, final LivingEntity target, final EntityCitizen druid)
    {
        synchronized (SUPPORT_TARGET_RESERVATIONS)
        {
            final Reservations reservations = SUPPORT_TARGET_RESERVATIONS.get(level);
            if (reservations == null) return false;
            final SupportReservation slot = reservations.byTarget.get(target.getId());
            return slot != null && level.getGameTime() < slot.expiresAt && slot.ownerEntityId != druid.getId();
        }
    }

    private static void reserveSupportTarget(final Level level, final LivingEntity target, final EntityCitizen druid)
    {
        synchronized (SUPPORT_TARGET_RESERVATIONS)
        {
            final Reservations reservations = SUPPORT_TARGET_RESERVATIONS.computeIfAbsent(level, ignored -> new Reservations());
            final long now = level.getGameTime();
            if (now >= reservations.nextSweep)
            {
                reservations.byTarget.values().removeIf(slot -> slot.expiresAt <= now);
                reservations.nextSweep = now + SUPPORT_RESERVATION_TICKS;
            }
            reservations.byTarget.put(target.getId(), new SupportReservation(druid.getId(), now + SUPPORT_RESERVATION_TICKS));
        }
    }

    /** Values never retain the weak level key or an entity. */
    private static final class Reservations
    {
        private final Int2ObjectOpenHashMap<SupportReservation> byTarget = new Int2ObjectOpenHashMap<>();
        private long nextSweep;
    }

    private record SupportReservation(int ownerEntityId, long expiresAt) { }

    /**
     * Check if an entity has one of the potion effects the druid hands out.
     * @param entity the entity to check for.
     * @return true if so.
     */
    private boolean wasAffectedByDruid(final LivingEntity entity)
    {
        return entity.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) || entity.hasEffect(MobEffects.SATURATION) || entity.hasEffect(MobEffects.DAMAGE_BOOST) || entity.hasEffect(MobEffects.WEAKNESS) || entity.hasEffect(MobEffects.DAMAGE_RESISTANCE) || entity.hasEffect(MobEffects.HEAL);
    }

    @Override
    protected boolean isWithinPersecutionDistance(final LivingEntity target)
    {
        return user.getCitizenData() != null && user.getCitizenData().getWorkBuilding() instanceof AbstractBuildingGuards
               && user.getCitizenColonyHandler().getColony() != null
               && parentAI.isWithinPersecutionDistance(target.blockPosition(), attackDistanceTo(target));
    }

    @Override
    protected boolean skipSearch(final LivingEntity entity)
    {
        // Found a sleeping guard nearby
        if (entity instanceof EntityCitizen citizen && user.getRandom().nextInt(10) < 1
              && citizen.getCitizenColonyHandler().getColony() == user.getCitizenColonyHandler().getColony())
        {
            if (citizen.getCitizenJobHandler().getColonyJob() instanceof AbstractJobGuard<?> guard && guard.isAsleep()
                  && user.getSensing().hasLineOfSight(citizen))
            {
                parentAI.setWakeCitizen(citizen);
                return true;
            }
        }

        return false;
    }

    @Override
    protected int getYSearchRange()
    {
        if (user.getCitizenData() != null && user.getCitizenData().getWorkBuilding() instanceof AbstractBuildingGuards post
              && GuardTaskSetting.GUARD.equals(post.getTask()))
        {
            return Y_VISION + 25;
        }

        return Y_VISION;
    }

    @Override
    protected void onTargetDied(final LivingEntity entity)
    {
        if (user.getCitizenColonyHandler().getColony() == null || !AbstractEntityAIGuard.isAttackableTarget(user, entity)) return;
        parentAI.incrementActionsDoneAndDecSaturation();
        user.getCitizenExperienceHandler().addExperience(EXP_PER_MOB_DEATH);
        user.getCitizenColonyHandler().getColony().getStatisticsManager().increment(MOBS_KILLED);
    }
}
