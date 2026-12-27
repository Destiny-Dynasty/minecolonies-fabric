package com.minecolonies.coremod.network.messages.server.colony.building.home;

import com.minecolonies.api.IMinecoloniesAPI;
import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.views.IBuildingView;
import com.minecolonies.api.colony.jobs.registry.JobEntry;
import com.minecolonies.coremod.colony.buildings.DefaultBuildingInstance;
import com.minecolonies.coremod.colony.buildings.modules.AbstractAssignedCitizenModule;
import com.minecolonies.coremod.colony.buildings.modules.LivingBuildingModule;
import com.minecolonies.coremod.colony.buildings.modules.WorkerBuildingModule;
import com.minecolonies.coremod.network.messages.server.AbstractBuildingServerMessage;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import com.minecolonies.fabric.network.NetworkEvent;
import org.jetbrains.annotations.NotNull;

/**
 * Message class which manages the messages assigning or unassigning of citizens.
 */
public class AssignUnassignMessage extends AbstractBuildingServerMessage<DefaultBuildingInstance>
{
    /**
     * If assigning (true) else unassigning.
     */
    private boolean assign;

    /**
     * The citizen to assign/unassigning.
     */
    private int citizenID;

    /**
     * The job entry.
     */
    private JobEntry jobEntry;

    /**
     * Empty public constructor.
     */
    public AssignUnassignMessage()
    {
        super();
    }

    /**
     * Creates object for the player to assigning or unassigning a citizen.
     *
     * @param building  view of the building to read data from
     * @param assign    assign or unassigning the citizens
     * @param citizenID the id of the citizen to fill the job.
     * @param entry the job entry.
     */
    public AssignUnassignMessage(@NotNull final IBuildingView building, final boolean assign, final int citizenID, final JobEntry entry)
    {
        super(building);
        this.assign = assign;
        this.citizenID = citizenID;
        this.jobEntry = entry;
    }

    /**
     * Creates a server-bound message from stable world identifiers.
     *
     * @param dimensionId the dimension containing the building
     * @param colonyId    the colony owning the building
     * @param buildingId  the building position
     * @param assign      assign or unassign the citizen
     * @param citizenID   the citizen id to update
     * @param entry       the job entry, or {@code null} for a residence
     */
    public AssignUnassignMessage(final ResourceKey<Level> dimensionId, final int colonyId, final BlockPos buildingId,
      final boolean assign, final int citizenID, final JobEntry entry)
    {
        super(dimensionId, colonyId, buildingId);
        this.assign = assign;
        this.citizenID = citizenID;
        this.jobEntry = entry;
    }

    /**
     * Transformation from a byteStream to the variables.
     *
     * @param buf the used byteBuffer.
     */
    @Override
    public void fromBytesOverride(@NotNull final FriendlyByteBuf buf)
    {
        assign = buf.readBoolean();
        citizenID = buf.readInt();
        if (buf.readBoolean())
        {
            jobEntry = com.minecolonies.fabric.network.FabricBufUtils.readRegistryId(buf, com.minecolonies.api.colony.jobs.registry.IJobRegistry.getInstance());
        }
    }

    /**
     * Transformation to a byteStream.
     *
     * @param buf the used byteBuffer.
     */
    @Override
    public void toBytesOverride(@NotNull final FriendlyByteBuf buf)
    {
        buf.writeBoolean(assign);
        buf.writeInt(citizenID);
        if (jobEntry == null)
        {
            buf.writeBoolean(false);
        }
        else
        {
            buf.writeBoolean(true);
            com.minecolonies.fabric.network.FabricBufUtils.writeRegistryId(buf, IMinecoloniesAPI.getInstance().getJobRegistry(), jobEntry);
        }
    }

    @Override
    public boolean errorIfCastFails()
    {
        return false;
    }

    @Override
    public void onExecute(
      final NetworkEvent.Context ctxIn, final boolean isLogicalServer, final IColony colony, final DefaultBuildingInstance building)
    {
        final ICitizenData citizen = colony.getCitizenManager().getCivilian(citizenID);
        if (citizen == null) return;
        if (jobEntry == null)
        {
            if (building.hasModule(LivingBuildingModule.class)) apply(building.getFirstModuleOccurance(LivingBuildingModule.class), citizen);
            return;
        }
        for (final WorkerBuildingModule module : building.getModuleSnapshot(WorkerBuildingModule.class))
        {
            if (module.getJobEntry() == jobEntry)
            {
                apply(module, citizen);
                return;
            }
        }
    }

    private void apply(final AbstractAssignedCitizenModule module, final ICitizenData citizen)
    {
        if (assign == module.hasAssignedCitizen(citizen)) return;
        if (assign) module.assignCitizen(citizen);
        else module.removeCitizen(citizen);
    }
}
