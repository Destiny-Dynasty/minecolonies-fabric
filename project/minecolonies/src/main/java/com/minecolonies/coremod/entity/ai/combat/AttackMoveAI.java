package com.minecolonies.coremod.entity.ai.combat;

import com.minecolonies.api.entity.ai.statemachine.states.IState;
import com.minecolonies.api.entity.ai.statemachine.tickratestatemachine.ITickRateStateMachine;
import com.minecolonies.api.entity.ai.statemachine.tickratestatemachine.TickingTransition;
import com.minecolonies.api.entity.combat.CombatAIStates;
import com.minecolonies.api.entity.combat.threat.IThreatTableEntity;
import com.minecolonies.api.entity.pathfinding.AbstractAdvancedPathNavigate;
import com.minecolonies.api.entity.pathfinding.PathResult;
import com.minecolonies.api.util.DamageSourceKeys;
import com.minecolonies.coremod.entity.pathfinding.MinecoloniesAdvancedPathNavigate;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;

import static com.minecolonies.api.util.constant.Constants.HALF_ROTATION;
import static com.minecolonies.api.util.constant.GuardConstants.TURN_AROUND;

/**
 * Moves the entity and triggers the attack
 */
public class AttackMoveAI<T extends Mob & IThreatTableEntity> extends TargetAI<T>
{
    /**
     * Time after which we ignore the target
     */
    private static final long STOP_PERSECUTION_AFTER = 20 * 60;

    /**
     * Current walking path
     */
    private PathResult<?> targetPath;
    private BlockPos plannedTarget;
    private BlockPos plannedFrom;
    private long retryAfter;

    /**
     * Time at which the next attack happens, worldtime + attackspeed(delay)
     */
    protected long nextAttackTime = 0;

    private int stalledAttempts;

    public AttackMoveAI(final T owner, final ITickRateStateMachine stateMachine)
    {
        super(owner, 80, stateMachine);

        stateMachine.addTransition(new TickingTransition<>(CombatAIStates.ATTACKING, () -> true, this::tryAttack, 5));
        stateMachine.addTransition(new TickingTransition<>(CombatAIStates.ATTACKING, () -> true, this::move, 10));
    }

    /**
     * Moves towards the target entity and checks visibility and reachability
     *
     * @return true if no more targets
     */
    private IState move()
    {
        if (!checkForTarget()) return CombatAIStates.NO_TARGET;

        final long now = user.level().getGameTime();
        final boolean canSeeTarget = user.getSensing().hasLineOfSight(target);
        if (canSeeTarget)
        {
            targetEntry.setLastSeen(now);
            if (isInAttackDistance(target)) return null;
        }
        else if (now - targetEntry.getLastSeen() > STOP_PERSECUTION_AFTER)
        {
            resetTarget();
            return CombatAIStates.NO_TARGET;
        }

        user.lookAt(target, (float) HALF_ROTATION, (float) HALF_ROTATION);
        user.getLookControl().setLookAt(target, (float) HALF_ROTATION, (float) HALF_ROTATION);
        final BlockPos goal = target.blockPosition();
        final double range = Math.max(0, getAttackDistance());
        // A visibility or retreat path deliberately ends away from the enemy. Compare against
        // where the enemy was when planning, and let useful partial paths finish walking.
        final boolean moved = plannedTarget == null || plannedTarget.distSqr(goal) > Math.max(1, range * range - 1);
        if (moved)
        {
            stalledAttempts = 0;
            retryAfter = 0;
        }
        else
        {
            if (now < retryAfter || (targetPath != null && !user.getNavigation().isDone())) return null;
            if (targetPath != null)
            {
                final boolean interrupted = targetPath.isCancelled() && (!targetPath.hasPath()
                      || targetPath.getPathLength() > 1 && !targetPath.getPath().isDone());
                if (!interrupted && plannedFrom.equals(user.blockPosition()))
                {
                    // Only penalize a completed attempt once. Repeated stationary visibility
                    // searches also back off, independently of the regular walk retry cache.
                    user.getThreatTable().addThreat(target, -1);
                    if (targetEntry.getThreat() < 5)
                    {
                        resetTarget();
                        return CombatAIStates.NO_TARGET;
                    }
                    retryAfter = now + (10L << Math.min(stalledAttempts++, 3));
                    targetPath = null;
                    return null;
                }
                stalledAttempts = 0;
            }
        }
        plannedTarget = goal.immutable();
        plannedFrom = user.blockPosition().immutable();
        targetPath = moveInAttackPosition(target);
        return null;
    }

    @Override
    protected boolean checkForTarget()
    {
        final LivingEntity previous = target;
        final boolean found = super.checkForTarget();
        if (found && target != previous) clearPursuit();
        return found;
    }

    @Override
    protected void clearTarget()
    {
        super.clearTarget();
        clearPursuit();
    }

    private void clearPursuit()
    {
        if (user.getNavigation() instanceof MinecoloniesAdvancedPathNavigate navigation)
        {
            navigation.stopIfFollowing(targetPath);
        }
        targetPath = null;
        plannedTarget = null;
        plannedFrom = null;
        stalledAttempts = 0;
        retryAfter = 0;
    }

    /** Check the attack radius without taking a square root. */
    protected boolean isInAttackDistance(final LivingEntity target)
    {
        final double range = getAttackDistance();
        return range >= 0 && user.distanceToSqr(target) <= range * range;
    }

    /**
     * Check and trigger an attack
     *
     * @return
     */
    protected IState tryAttack()
    {
        if (!checkForTarget()) return CombatAIStates.NO_TARGET;
        if (!canAttack())
        {
            // Losing the weapon must release this pursuit and active use without blacklisting the target.
            clearTarget();
            return CombatAIStates.NO_TARGET;
        }

        if (nextAttackTime >= user.level().getGameTime() || !isInDistanceForAttack(target))
        {
            return null;
        }

        if (user.getSensing().hasLineOfSight(target))
        {
            stalledAttempts = 0;
            retryAfter = 0;
            user.lookAt(target, (float) TURN_AROUND, (float) TURN_AROUND);
            doAttack(target);
            nextAttackTime = user.level().getGameTime() + getAttackDelay();
        }

        return null;
    }

    /**
     * Whether we can attack
     *
     * @return
     */
    public boolean canAttack()
    {
        return true;
    }

    /**
     * Check if the target is in distance for beeing attacked
     *
     * @param target target to check
     * @return true if we do attack
     */
    protected boolean isInDistanceForAttack(final LivingEntity target)
    {
        return isInAttackDistance(target);
    }

    /**
     * The actual attack triggered on the target
     *
     * @param target
     */
    protected void doAttack(final LivingEntity target)
    {
        target.hurt(target.level().damageSources().source(DamageSourceKeys.DEFAULT, user), 5);
        user.swing(InteractionHand.MAIN_HAND);
    }

    /**
     * Get the attack distance
     *
     * @return distance in blocks
     */
    protected double getAttackDistance()
    {
        return 5;
    }

    /**
     * Get the delay to next attack in ticks
     *
     * @return default 40 ticks
     */
    protected int getAttackDelay()
    {
        return 40;
    }

    /**
     * Movement to get into attack position
     *
     * @param target target to move towards
     * @return path result
     */
    protected PathResult moveInAttackPosition(final LivingEntity target)
    {
        return ((AbstractAdvancedPathNavigate) user.getNavigation()).moveToLivingEntity(target, 1d);
    }
}
