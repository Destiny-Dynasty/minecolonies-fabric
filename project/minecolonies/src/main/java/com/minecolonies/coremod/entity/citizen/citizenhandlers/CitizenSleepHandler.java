package com.minecolonies.coremod.entity.citizen.citizenhandlers;

import net.minecraft.world.level.Level;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.interactionhandling.ChatPriority;
import com.minecolonies.api.entity.citizen.AbstractEntityCitizen;
import com.minecolonies.api.entity.citizen.citizenhandlers.ICitizenSleepHandler;
import com.minecolonies.api.util.BlockPosUtil;
import com.minecolonies.api.util.EntityUtils;
import com.minecolonies.api.util.WorldUtil;
import com.minecolonies.coremod.colony.interactionhandling.SimpleNotificationInteraction;
import com.minecolonies.coremod.colony.interactionhandling.StandardInteraction;
import com.minecolonies.coremod.colony.jobs.JobMiner;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.Vec3;

import static com.minecolonies.api.entity.citizen.AbstractEntityCitizen.DATA_BED_POS;
import static com.minecolonies.api.entity.citizen.AbstractEntityCitizen.DATA_IS_ASLEEP;
import static com.minecolonies.api.research.util.ResearchConstants.WORK_LONGER;
import static com.minecolonies.api.util.constant.CitizenConstants.NIGHT;
import static com.minecolonies.api.util.constant.Constants.HALF_BLOCK;
import static com.minecolonies.api.util.constant.TranslationConstants.COM_MINECOLONIES_COREMOD_ENTITY_CITIZEN_SLEEPING;

/**
 * Handles the sleep of the citizen.
 */
public class CitizenSleepHandler implements ICitizenSleepHandler
{
    /**
     * The additional weight for Y diff
     */
    private static final double Y_DIFF_WEIGHT = 1.5;

    /**
     * The rough time traveling one block takes, in ticks
     */
    private static final double TIME_PER_BLOCK           = 6;
    private static final double MAX_NO_COMPLAIN_DISTANCE = 160;

    /**
     * The citizen assigned to this manager.
     */
    private final AbstractEntityCitizen citizen;

    /**
     * Constructor for the experience handler.
     *
     * @param citizen the citizen owning the handler.
     */
    public CitizenSleepHandler(final AbstractEntityCitizen citizen)
    {
        this.citizen = citizen;
    }

    /**
     * Is the citizen a sleep?
     *
     * @return true when a sleep.
     */
    @Override
    public boolean isAsleep()
    {
        if (citizen.getCitizenData() != null)
        {
            return citizen.getCitizenData().isAsleep();
        }

        return citizen.getEntityData().get(DATA_IS_ASLEEP);
    }

    /**
     * Sets if the citizen is a sleep. Caution: Use trySleep(BlockPos) for better control
     *
     * @param isAsleep True to make the citizen sleep.
     */
    private void setIsAsleep(final boolean isAsleep)
    {
        if (citizen.getCitizenData() != null)
        {
            citizen.getCitizenData().setAsleep(isAsleep);
        }
        citizen.getEntityData().set(DATA_IS_ASLEEP, isAsleep);
    }

    /** Verify a complete, loaded pair before a citizen approaches or occupies it. */
    public static boolean isFreeBed(final Level level, final BlockPos pos)
    {
        if (level == null || pos == null || !level.hasChunkAt(pos)) return false;
        final BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof BedBlock) || state.getValue(BedBlock.PART) != BedPart.HEAD
              || state.getValue(BedBlock.OCCUPIED)) return false;
        final BlockPos feet = pos.relative(state.getValue(BedBlock.FACING).getOpposite());
        if (!level.hasChunkAt(feet)) return false;
        final BlockState foot = level.getBlockState(feet);
        return foot.is(state.getBlock()) && foot.getValue(BedBlock.PART) == BedPart.FOOT
                 && foot.getValue(BedBlock.FACING) == state.getValue(BedBlock.FACING) && !foot.getValue(BedBlock.OCCUPIED);
    }

    /** Update both halves without requesting missing chunks or touching an unrelated bed. */
    public static boolean setBedOccupation(final Level level, final BlockPos pos, final boolean occupied)
    {
        if (level == null || !level.hasChunkAt(pos)) return false;
        final BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof BedBlock) || state.getValue(BedBlock.PART) != BedPart.HEAD) return true;
        final BlockPos feet = pos.relative(state.getValue(BedBlock.FACING).getOpposite());
        if (!level.hasChunkAt(feet)) return false;
        if (!occupied)
        {
            for (final var player : level.players())
            {
                if (player.isSleeping() && pos.equals(player.getSleepingPos().orElse(null))) return true;
            }
        }
        if (state.getValue(BedBlock.OCCUPIED) != occupied) level.setBlock(pos, state.setValue(BedBlock.OCCUPIED, occupied), 3);
        final BlockState foot = level.getBlockState(feet);
        if (foot.is(state.getBlock()) && foot.getValue(BedBlock.PART) == BedPart.FOOT
              && foot.getValue(BedBlock.FACING) == state.getValue(BedBlock.FACING) && foot.getValue(BedBlock.OCCUPIED) != occupied)
        {
            level.setBlock(feet, foot.setValue(BedBlock.OCCUPIED, occupied), 3);
        }
        return true;
    }

    @Override
    public boolean trySleep(final BlockPos bedLocation)
    {
        if (isAsleep()) return bedLocation.equals(getBedLocation());
        if (citizen.getCitizenData() == null || !WorldUtil.isEntityBlockLoaded(citizen.level(), bedLocation)
              || !isFreeBed(citizen.level(), bedLocation)) return false;
        final BlockState state = citizen.level().getBlockState(bedLocation);
        setBedOccupation(citizen.level(), bedLocation, true);

        citizen.setPose(Pose.SLEEPING);
        citizen.getNavigation().stop();

        final double zOffset = state.getValue(BedBlock.FACING).getAxis() == Direction.Axis.Z && citizen.getCitizenData().isChild() ? 0 : HALF_BLOCK;
        final double xOffset = state.getValue(BedBlock.FACING).getAxis() == Direction.Axis.X && citizen.getCitizenData().isChild() ? 0 : HALF_BLOCK;

        citizen.setPos(((double) bedLocation.getX() + xOffset),
          (double) bedLocation.getY() + 0.6875D,
          ((double) bedLocation.getZ() + zOffset));
        citizen.setSleepingPos(bedLocation.immutable());

        citizen.setDeltaMovement(Vec3.ZERO);
        citizen.hasImpulse = true;

        //Remove item while citizen is asleep.
        citizen.getCitizenItemHandler().removeHeldItem();

        setIsAsleep(true);

        citizen.getCitizenData().triggerInteraction(new StandardInteraction(Component.translatable(COM_MINECOLONIES_COREMOD_ENTITY_CITIZEN_SLEEPING), ChatPriority.HIDDEN));

        if (citizen.getCitizenData() != null)
        {
            citizen.getCitizenData().setBedPos(bedLocation.immutable());
        }
        citizen.getEntityData().set(DATA_BED_POS, bedLocation.immutable());

        citizen.getCitizenData().getColony().getCitizenManager().onCitizenSleep();

        return true;
    }

    /**
     * Called when the citizen wakes up.
     */
    @Override
    public void onWakeUp()
    {
        final boolean asleep = isAsleep();
        final boolean admitted = citizen.getCitizenDiseaseHandler().sleepsAtHospital();
        citizen.getCitizenDiseaseHandler().leaveHospital();
        if (asleep)
        {
            final BlockPos bed = getBedLocation();
            if (!admitted && !BlockPos.ZERO.equals(bed)) setBedOccupation(citizen.level(), bed, false);
            spawnCitizenFromBed();
        }
        citizen.setPose(Pose.STANDING);
        citizen.clearSleepingPos();
        setIsAsleep(false);
        if (asleep) notifyCitizenHandlersOfWakeUp();
    }

    private void notifyCitizenHandlersOfWakeUp()
    {
        if (citizen.getCitizenColonyHandler().getWorkBuilding() != null)
        {
            citizen.getCitizenColonyHandler().getWorkBuilding().onWakeUp();
        }
        if (citizen.getCitizenJobHandler().getColonyJob() != null)
        {
            citizen.getCitizenJobHandler().getColonyJob().onWakeUp();
        }

        final IBuilding homeBuilding = citizen.getCitizenColonyHandler().getHomeBuilding();
        if (homeBuilding != null)
        {
            homeBuilding.onWakeUp();
        }
    }

    private void spawnCitizenFromBed()
    {
        final BlockPos spawn;
        final BlockState bedState = getBedLocation().equals(BlockPos.ZERO) || citizen.blockPosition().distSqr(getBedLocation()) > 9 || !citizen.level().hasChunkAt(getBedLocation())
                                      ? null : citizen.level().getBlockState(getBedLocation());
        if (bedState != null && bedState.getBlock() instanceof BedBlock)
        {
            if (bedState.getValue(BedBlock.PART) == BedPart.HEAD)
            {
                final BlockPos relPos = getBedLocation().relative(bedState.getValue(BedBlock.FACING).getOpposite());
                final BlockState lowerState = citizen.level().hasChunkAt(relPos) ? citizen.level().getBlockState(relPos) : null;
                if (lowerState != null && lowerState.is(bedState.getBlock()) && lowerState.getValue(BedBlock.PART) == BedPart.FOOT)
                {
                    spawn = EntityUtils.getSpawnPoint(citizen.level(), relPos);
                }
                else
                {
                    spawn = EntityUtils.getSpawnPoint(citizen.level(), getBedLocation());
                }
            }
            else
            {
                spawn = EntityUtils.getSpawnPoint(citizen.level(), getBedLocation());
            }
        }
        else
        {
            spawn = citizen.blockPosition();
        }

        if (spawn != null && !spawn.equals(BlockPos.ZERO))
        {
            citizen.setPos(spawn.getX() + HALF_BLOCK, spawn.getY(), spawn.getZ() + HALF_BLOCK);
        }

        setIsAsleep(false);
        if (citizen.getCitizenData() != null)
        {
            citizen.getCitizenData().setBedPos(BlockPos.ZERO);
        }
        citizen.getEntityData().set(DATA_BED_POS, BlockPos.ZERO);
    }

    @Override
    public BlockPos findHomePos()
    {
        final BlockPos pos = citizen.getRestrictCenter();
        if (pos.equals(BlockPos.ZERO))
        {
            if (citizen.getCitizenColonyHandler().getColony().hasTownHall())
            {
                return citizen.getCitizenColonyHandler().getColony().getBuildingManager().getTownHall().getPosition();
            }

            return citizen.getCitizenColonyHandler().getColony().getCenter();
        }

        return pos;
    }

    /**
     * Get the bed location of the citizen.
     *
     * @return the bed location.
     */
    @Override
    public BlockPos getBedLocation()
    {
        return citizen.getEntityData().get(DATA_BED_POS);
    }

    @Override
    public boolean shouldGoSleep()
    {
        final BlockPos homePos = findHomePos();
        BlockPos citizenPos = citizen.blockPosition();

        int additionalDist = 0;

        if(citizen.isInvisible())
        {
            return false;
        }

        // Additional distance for miners
        if (citizen.getCitizenData().getJob() instanceof JobMiner && citizen.getCitizenData().getWorkBuilding() != null && citizen.getCitizenData().getWorkBuilding().getPosition().getY() - 20 > citizenPos.getY())
        {
            final BlockPos workPos = citizen.getCitizenData().getWorkBuilding().getID();
            additionalDist = (int) BlockPosUtil.getDistance2D(citizenPos, workPos) + Math.abs(citizenPos.getY() - workPos.getY()) * 3;
            citizenPos = workPos;
        }

        // Calc distance with some y weight
        final int xDiff = Math.abs(homePos.getX() - citizenPos.getX());
        final int zDiff = Math.abs(homePos.getZ() - citizenPos.getZ());
        final int yDiff = (int) (Math.abs(homePos.getY() - citizenPos.getY()) * Y_DIFF_WEIGHT);

        final double timeNeeded = (Math.sqrt(xDiff * xDiff + zDiff * zDiff + yDiff * yDiff) + additionalDist) * TIME_PER_BLOCK;

        // Estimated arrival is 1hour past night
        final double timeLeft = (citizen.getCitizenColonyHandler().getColony().getResearchManager().getResearchEffects().getEffectStrength(WORK_LONGER) == 0
                                   ? NIGHT : NIGHT + citizen.getCitizenColonyHandler().getColony().getResearchManager().getResearchEffects().getEffectStrength(WORK_LONGER) * 1000) - (citizen.level().getDayTime() % 24000);
        if (timeLeft <= 0 || (timeLeft - timeNeeded <= 0))
        {
            if (citizen.getCitizenData().getWorkBuilding() != null)
            {
                final double workHomeDistance = Math.sqrt(BlockPosUtil.getDistanceSquared(homePos, citizen.getCitizenData().getWorkBuilding().getID()));
                if (workHomeDistance > MAX_NO_COMPLAIN_DISTANCE)
                {
                    citizen.getCitizenData()
                      .triggerInteraction(new SimpleNotificationInteraction(Component.translatable("com.minecolonies.coremod.gui.chat.hometoofar"), ChatPriority.IMPORTANT));
                }
            }
            return true;
        }

        return false;
    }
}
