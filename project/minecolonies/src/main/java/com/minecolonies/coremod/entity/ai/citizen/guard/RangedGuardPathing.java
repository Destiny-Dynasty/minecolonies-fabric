package com.minecolonies.coremod.entity.ai.citizen.guard;

import com.minecolonies.api.entity.pathfinding.PathResult;
import com.minecolonies.api.entity.pathfinding.PathingOptions;
import com.minecolonies.api.util.BlockPosUtil;
import com.minecolonies.coremod.entity.pathfinding.MinecoloniesAdvancedPathNavigate;
import com.minecolonies.coremod.entity.pathfinding.pathjobs.AbstractPathJob;
import com.minecolonies.coremod.entity.pathfinding.pathjobs.PathJobCanSee;
import com.minecolonies.coremod.entity.pathfinding.pathjobs.PathJobMoveAwayFromLocation;
import com.minecolonies.coremod.entity.pathfinding.pathjobs.PathJobMoveToLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import org.jetbrains.annotations.Nullable;

/** Shared movement decisions for rangers and druids. All input is captured before dispatch. */
public final class RangedGuardPathing
{
    private static final PathingOptions COMBAT = new PathingOptions().withOnPathCost(0.8).withJumpCost(0.01)
                                                  .withDropCost(1.5).withCanEnterDoors(true).withCanSwim(true);

    static
    {
        COMBAT.setCanOpenDoors(true);
    }

    private RangedGuardPathing() { }

    @Nullable
    public static PathResult<AbstractPathJob> move(final MinecoloniesAdvancedPathNavigate navigation, final LivingEntity target,
                                                   final BlockPos guardPost, final int retreatDistance, final double speed)
    {
        final Mob guard = navigation.getOurEntity();
        if (guard.level() != target.level() || !target.isAlive()) return null;
        final BlockPos enemy = target.blockPosition();
        final AbstractPathJob job;
        if (BlockPosUtil.getDistanceSquared(enemy, guard.blockPosition()) <= 4.0)
        {
            job = new PathJobMoveAwayFromLocation(guard.level(), AbstractPathJob.prepareStart(guard), enemy,
              retreatDistance, (int) guard.getAttributeValue(Attributes.FOLLOW_RANGE), guard);
        }
        else if (BlockPosUtil.getDistance2D(enemy, guard.blockPosition()) >= 20)
        {
            job = new PathJobMoveToLocation(guard.level(), AbstractPathJob.prepareStart(guard), enemy, 200, guard);
        }
        else
        {
            job = new PathJobCanSee(guard, target, guard.level(), guardPost, 40);
        }
        // Copy into the job, not the navigator. A worker may run immediately on submission.
        return navigation.setPathJob(job, null, speed, true, options -> options.importFrom(COMBAT));
    }
}
