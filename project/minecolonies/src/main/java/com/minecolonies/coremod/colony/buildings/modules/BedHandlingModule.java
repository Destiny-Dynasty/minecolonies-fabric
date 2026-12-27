package com.minecolonies.coremod.colony.buildings.modules;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.entity.LivingEntity;
import com.minecolonies.coremod.entity.citizen.citizenhandlers.CitizenSleepHandler;
import com.minecolonies.api.colony.buildings.modules.*;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

import org.jetbrains.annotations.NotNull;

import java.util.*;

import static com.minecolonies.api.util.constant.NbtTagConstants.TAG_BEDS;

/**
 * The class of the citizen hut.
 */
public class BedHandlingModule extends AbstractBuildingModule implements IModuleWithExternalBlocks, IPersistentModule, IBuildingEventsModule
{
    /**
     * List of all beds.
     */
    @NotNull
    private final Set<BlockPos> bedList = new HashSet<>();
    private List<BlockPos> snapshot;

    @Override
    public void deserializeNBT(final CompoundTag compound)
    {
        bedList.clear();
        snapshot = null;
        final ListTag bedTagList = compound.getList(TAG_BEDS, Tag.TAG_COMPOUND);
        for (int i = 0; i < bedTagList.size(); ++i)
        {
            final CompoundTag bedCompound = bedTagList.getCompound(i);
            final BlockPos bedPos = NbtUtils.readBlockPos(bedCompound);
            bedList.add(bedPos);
        }
    }

    @Override
    public void serializeNBT(final CompoundTag compound)
    {
        if (!bedList.isEmpty())
        {
            @NotNull final ListTag bedTagList = new ListTag();
            for (@NotNull final BlockPos pos : bedList)
            {
                bedTagList.add(NbtUtils.writeBlockPos(pos));
            }
            compound.put(TAG_BEDS, bedTagList);
        }
    }

    @Override
    public void onBlockPlacedInBuilding(@NotNull final BlockState blockState, @NotNull final BlockPos pos, @NotNull final Level world)
    {
        BlockPos registrationPosition = pos;
        if (blockState.getBlock() instanceof BedBlock)
        {
            if (blockState.getValue(BedBlock.PART) == BedPart.FOOT)
            {
                registrationPosition = registrationPosition.relative(blockState.getValue(BedBlock.FACING));
            }

            if (bedList.add(registrationPosition.immutable())) snapshot = null;
        }
    }

    @Override
    public List<BlockPos> getRegisteredBlocks()
    {
        return new ArrayList<>(bedList);
    }

    public boolean containsBed(final BlockPos pos)
    {
        return bedList.contains(pos);
    }

    /** Repair pre-existing abandoned reservations once when this hut's beds are first requested. */
    public List<BlockPos> bedsForSleep()
    {
        if (snapshot == null)
        {
            snapshot = List.copyOf(bedList);
            for (final BlockPos pos : snapshot) releaseAbandonedBed(pos);
        }
        return snapshot;
    }

    private void releaseAbandonedBed(final BlockPos pos)
    {
        final Level world = building.getColony().getWorld();
        if (world == null || world.isClientSide || !world.hasChunkAt(pos)) return;
        final BlockState state = world.getBlockState(pos);
        if (!(state.getBlock() instanceof BedBlock) || !state.getValue(BedBlock.OCCUPIED)) return;
        for (final var resident : building.getAssignedCitizenSnapshot())
        {
            if (resident.isAsleep() && pos.equals(resident.getBedPos())) return;
        }
        if (world.getEntitiesOfClass(LivingEntity.class, new AABB(pos).inflate(1),
              entity -> entity.isSleeping() && pos.equals(entity.getSleepingPos().orElse(null))).isEmpty())
        {
            CitizenSleepHandler.setBedOccupation(world, pos, false);
        }
    }

}
