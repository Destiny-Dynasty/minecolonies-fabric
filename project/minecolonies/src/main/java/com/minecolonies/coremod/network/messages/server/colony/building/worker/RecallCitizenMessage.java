package com.minecolonies.coremod.network.messages.server.colony.building.worker;

import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.views.IBuildingView;
import com.minecolonies.api.util.MessageUtils;
import com.minecolonies.coremod.network.messages.server.AbstractBuildingServerMessage;
import com.minecolonies.coremod.util.TeleportHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import com.minecolonies.fabric.network.NetworkEvent;
import net.minecraft.world.level.Level;


import static com.minecolonies.api.util.constant.TranslationConstants.WARNING_CITIZEN_RECALL_FAILED;

/**
 * Recalls the citizen to the hut. Created: May 26, 2014
 *
 * @author Colton
 */
public class RecallCitizenMessage extends AbstractBuildingServerMessage<IBuilding>
{
    /**
     * Empty public constructor.
     */
    public RecallCitizenMessage()
    {
        super();
    }

    @Override
    protected void toBytesOverride(final FriendlyByteBuf buf)
    {

    }

    @Override
    protected void fromBytesOverride(final FriendlyByteBuf buf)
    {

    }

    public RecallCitizenMessage(final IBuildingView building)
    {
        super(building);
    }

    /**
     * Creates a server-bound recall request without requiring a client-side building view.
     *
     * @param dimensionId the colony dimension.
     * @param colonyId    the colony id.
     * @param buildingId  the building position.
     */
    public RecallCitizenMessage(final ResourceKey<Level> dimensionId, final int colonyId, final BlockPos buildingId)
    {
        super(dimensionId, colonyId, buildingId);
    }

    @Override
    protected void onExecute(final NetworkEvent.Context ctxIn, final boolean isLogicalServer, final IColony colony, final IBuilding building)
    {
        boolean failed = false;
        for (final ICitizenData citizen : building.getAssignedCitizenSnapshot())
        {
            if (!TeleportHelper.recallCitizen(citizen, colony.getWorld(), building.getPosition())) failed = true;
        }
        if (failed && ctxIn.getSender() != null)
        {
            MessageUtils.format(WARNING_CITIZEN_RECALL_FAILED).sendTo(ctxIn.getSender());
        }
    }
}
