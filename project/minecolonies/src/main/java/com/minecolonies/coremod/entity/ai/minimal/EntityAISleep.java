package com.minecolonies.coremod.entity.ai.minimal;

import com.minecolonies.coremod.entity.citizen.citizenhandlers.CitizenSleepHandler;
import com.ldtteam.domumornamentum.block.decorative.PanelBlock;
import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.entity.ai.IStateAI;
import com.minecolonies.api.entity.ai.statemachine.states.CitizenAIState;
import com.minecolonies.api.entity.ai.statemachine.states.IState;
import com.minecolonies.api.entity.ai.statemachine.tickratestatemachine.TickingTransition;
import com.minecolonies.api.entity.citizen.VisibleCitizenStatus;
import com.minecolonies.api.sounds.EventType;
import com.minecolonies.api.util.CompatibilityUtils;
import com.minecolonies.api.util.SoundUtils;
import com.minecolonies.coremod.Network;
import com.minecolonies.coremod.colony.buildings.modules.BedHandlingModule;
import com.minecolonies.coremod.colony.buildings.modules.BuildingModules;
import com.minecolonies.coremod.entity.citizen.EntityCitizen;
import com.minecolonies.coremod.network.messages.client.SleepingParticleMessage;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

import static com.minecolonies.api.util.constant.CitizenConstants.RANGE_TO_BE_HOME;
import static com.minecolonies.api.util.constant.HappinessConstants.SLEPTTONIGHT;
import static com.minecolonies.coremod.entity.ai.minimal.EntityAISleep.SleepState.*;

/**
 * AI to send Entity to sleep.
 */
public class EntityAISleep implements IStateAI
{
    /**
     * Interval between sleeping particles
     */
    private static final int TICK_INTERVAL = 30;

    /**
     * Chance to play goHomeSound.
     */
    private static final int CHANCE = 33;

    /**
     * Max ticks of putting the citizen to bed.
     */
    private static final int MAX_BED_TICKS = 10;

    /**
     * The citizen.
     */
    private final EntityCitizen citizen;

    /**
     * Bed the citizen is using atm.
     */
    private BlockPos usedBed = null;

    /**
     * Ticks of putting the citizen into bed.
     */
    private int bedTicks = 0;
    private int nextBed;

    public enum SleepState implements IState
    {
        WALKING_HOME,
        FIND_BED,
        SLEEPING;
    }

    /**
     * Initiate the sleep task.
     *
     * @param citizen the citizen which should sleep.
     */
    public EntityAISleep(final EntityCitizen citizen)
    {
        this.citizen = citizen;
        // 100 blocks - 30 seconds - straight line
        citizen.getCitizenAI().addTransition(new TickingTransition<>(CitizenAIState.SLEEP, () -> true, this::checkSleep, 20));

        citizen.getCitizenAI().addTransition(new TickingTransition<>(WALKING_HOME, () -> true, this::walkHome, 30));
        citizen.getCitizenAI().addTransition(new TickingTransition<>(FIND_BED, () -> true, this::findBed, 30));
        citizen.getCitizenAI().addTransition(new TickingTransition<>(SLEEPING, () -> true, this::sleep, TICK_INTERVAL));
    }

    /**
     * Checks for sleep
     *
     * @return
     */
    private IState checkSleep()
    {
        initAI();
        if (citizen.getCitizenSleepHandler().isAsleep())
        {
            usedBed = citizen.getCitizenSleepHandler().getBedLocation();
            return SLEEPING;
        }
        return WALKING_HOME;
    }

    /**
     * Walking to the home/bed position
     *
     * @return
     */
    private IState walkHome()
    {
        if (atHome()) return FIND_BED;
        citizen.getCitizenData().setVisibleStatus(VisibleCitizenStatus.SLEEP);
        goHome();
        return WALKING_HOME;
    }

    private boolean atHome()
    {
        final IBuilding home = citizen.getCitizenData().getHomeBuilding();
        return home == null ? citizen.getRestrictCenter().distSqr(citizen.blockPosition()) <= RANGE_TO_BE_HOME
                 : home.isInBuilding(citizen.blockPosition());
    }

    private IState findBed()
    {
        if (citizen.getCitizenSleepHandler().isAsleep())
        {
            usedBed = citizen.getCitizenSleepHandler().getBedLocation();
            return SLEEPING;
        }
        if (bedTicks < 0)
        {
            ++bedTicks;
            return FIND_BED;
        }
        final IBuilding hut = citizen.getCitizenData().getHomeBuilding();
        if (hut == null || !hut.hasModule(BuildingModules.BED))
        {
            usedBed = null;
            bedTicks = -4;
            return atHome() ? FIND_BED : WALKING_HOME;
        }
        final BedHandlingModule module = hut.getModule(BuildingModules.BED);
        if (usedBed == null || !module.containsBed(usedBed) || !canUseBed(hut, usedBed))
        {
            usedBed = null;
            bedTicks = 0;
            if (!atHome()) return WALKING_HOME;
            final List<BlockPos> beds = module.bedsForSleep();
            for (int i = 0; i < beds.size(); ++i)
            {
                if (nextBed >= beds.size()) nextBed = 0;
                final BlockPos candidate = beds.get(nextBed++);
                if (canUseBed(hut, candidate))
                {
                    usedBed = candidate;
                    break;
                }
            }
            if (usedBed == null)
            {
                bedTicks = -4;
                return FIND_BED;
            }
        }
        if (citizen.isWorkerAtSiteWithMove(usedBed, 3))
        {
            if (citizen.getCitizenSleepHandler().trySleep(usedBed))
            {
                citizen.getCitizenData().getCitizenHappinessHandler().resetModifier(SLEPTTONIGHT);
                return SLEEPING;
            }
            usedBed = null;
        }
        else if (++bedTicks >= MAX_BED_TICKS)
        {
            usedBed = null;
        }
        return FIND_BED;
    }

    public void initAI()
    {
        usedBed = null;
        bedTicks = 0;
        nextBed = 0;
    }

    private boolean canUseBed(final IBuilding hut, final BlockPos pos)
    {
        final Level level = citizen.level();
        if (!CitizenSleepHandler.isFreeBed(level, pos) || isBedOccupied(hut, pos)) return false;
        final BlockState above = level.getBlockState(pos.above());
        return above.is(BlockTags.BEDS) || above.getBlock() instanceof PanelBlock || above.getBlock() instanceof TrapDoorBlock || !above.isSolid();
    }

    private IState sleep()
    {
        if (!citizen.getCitizenSleepHandler().isAsleep() || usedBed == null || usedBed.distSqr(citizen.blockPosition()) > 9)
        {
            if (citizen.getCitizenSleepHandler().isAsleep()) citizen.getCitizenSleepHandler().onWakeUp();
            initAI();
            return WALKING_HOME;
        }
        Network.getNetwork().sendToTrackingEntity(new SleepingParticleMessage(citizen.getX(), citizen.getY() + 1.0d, citizen.getZ()), citizen);
        return null;
    }

    /**
     * While going home play a goHome sound for the specific worker by chance.
     */
    private void goHome()
    {
        final BlockPos pos = citizen.getCitizenSleepHandler().findHomePos();
        if (!citizen.isWorkerAtSiteWithMove(pos, 2) && citizen.getPose() == Pose.SLEEPING)
        {
            citizen.setPose(Pose.STANDING);
        }

        final int chance = citizen.getRandom().nextInt(CHANCE);
        if (chance <= 1 && citizen.getCitizenColonyHandler().getWorkBuilding() != null && citizen.getCitizenJobHandler().getColonyJob() != null)
        {
            SoundUtils.playSoundAtCitizenWith(CompatibilityUtils.getWorldFromCitizen(citizen), citizen.blockPosition(), EventType.OFF_TO_BED, citizen.getCitizenData());
            //add further workers as soon as available.
        }
    }

    /**
     * Checks whether any of the citizens living in this hut are sleeping in the given bed.
     *
     * @param hut the hut this citizen is living in.
     * @param bed the bed to check.
     * @return whether any of the citizens living in this hut are sleeping in the given bed.
     */
    private boolean isBedOccupied(IBuilding hut, BlockPos bed)
    {
        for (final ICitizenData occupant : hut.getAssignedCitizenSnapshot())
        {
            if (occupant.isAsleep() && bed.equals(occupant.getBedPos())) return true;
        }
        return false;
    }
}
