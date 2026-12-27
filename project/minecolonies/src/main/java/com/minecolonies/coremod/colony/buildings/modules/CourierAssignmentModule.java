package com.minecolonies.coremod.colony.buildings.modules;

import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.HiringMode;
import com.minecolonies.api.colony.buildings.modules.*;
import com.minecolonies.api.colony.jobs.ModJobs;
import com.minecolonies.api.colony.jobs.registry.JobEntry;
import com.minecolonies.coremod.colony.jobs.JobDeliveryman;
import net.minecraft.nbt.CompoundTag;
import org.jetbrains.annotations.NotNull;


import static com.minecolonies.api.util.constant.NbtTagConstants.*;

/**
 * The Courier module for the warehouse.
 */
public class CourierAssignmentModule extends AbstractAssignedCitizenModule implements IAssignsJob, IBuildingEventsModule, ITickingModule, IPersistentModule
{
    @Override
    public boolean assignCitizen(final ICitizenData citizen)
    {
        return citizen != null && citizen.getJob() instanceof JobDeliveryman job && job.findWareHouse() == null && super.assignCitizen(citizen);
    }

    @Override
    public void onColonyTick(@NotNull final IColony colony)
    {
        for (final ICitizenData data : getAssignmentSnapshot())
        {
            if (!(data.getJob() instanceof JobDeliveryman job) || job.findWareHouse() != building) removeCitizen(data);
        }
        if (isFull() || !(getHiringMode() == HiringMode.AUTO || getHiringMode() == HiringMode.DEFAULT && !colony.isManualHiring())) return;
        for (final ICitizenData data : colony.getCitizenManager().getCitizenSnapshot())
        {
            if (data.getJob() instanceof JobDeliveryman && !hasAssignedCitizen(data) && assignCitizen(data) && isFull()) break;
        }
    }

    @Override
    public void deserializeNBT(CompoundTag compound)
    {
        super.deserializeNBT(compound);

        if (compound.contains(getModuleSerializationIdentifier()))
        {
            compound = compound.getCompound(getModuleSerializationIdentifier());
        }

        final int[] residentIds = compound.getIntArray(TAG_COURIERS);
        for (final int citizenId : residentIds)
        {
            final ICitizenData citizen = building.getColony().getCitizenManager().getCivilian(citizenId);
            if (citizen != null)
            {
                super.assignCitizen(citizen);
            }
        }
    }

    @Override
    public void serializeNBT(final CompoundTag compound)
    {
        super.serializeNBT(compound);
        if (!assignedCitizen.isEmpty())
        {
            final int[] residentIds = new int[assignedCitizen.size()];
            for (int i = 0; i < assignedCitizen.size(); ++i)
            {
                residentIds[i] = assignedCitizen.get(i).getId();
            }
            compound.putIntArray(TAG_COURIERS, residentIds);
        }
    }

    @Override
    public void onRemoval(final ICitizenData citizen)
    {
        building.getColony().getBuildingManager().onWorkStationChanged(CourierAssignmentModule.class);
    }

    @Override
    public void onAssignment(final ICitizenData citizen)
    {
        building.getColony().getBuildingManager().onWorkStationChanged(CourierAssignmentModule.class);
    }

    @Override
    public int getModuleMax()
    {
        return this.building.getBuildingLevel() * 2;
    }

    @Override
    public JobEntry getJobEntry()
    {
        return ModJobs.delivery.get();
    }

    @Override
    protected String getModuleSerializationIdentifier()
    {
        return "warehouse";
    }
}
