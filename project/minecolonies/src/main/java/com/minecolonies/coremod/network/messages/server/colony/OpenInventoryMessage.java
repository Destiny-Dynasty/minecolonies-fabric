package com.minecolonies.coremod.network.messages.server.colony;

import com.minecolonies.api.colony.permissions.Action;
import com.minecolonies.api.tileentities.TileEntityColonyBuilding;
import com.minecolonies.api.util.WorldUtil;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyView;
import com.minecolonies.api.colony.buildings.views.IBuildingView;
import com.minecolonies.api.entity.citizen.AbstractEntityCitizen;
import com.minecolonies.coremod.network.messages.server.AbstractColonyServerMessage;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import com.minecolonies.fabric.network.NetworkEvent;
import com.minecolonies.fabric.network.NetworkHooks;
import org.jetbrains.annotations.NotNull;

/**
 * Message sent to open an inventory.
 */
public class OpenInventoryMessage extends AbstractColonyServerMessage
{
    /***
     * The inventory name.
     */
    private String name;

    /**
     * The inventory type.
     */
    private InventoryType inventoryType;

    /**
     * The entities id.
     */
    private int entityID;

    /**
     * The position of the inventory block/entity.
     */
    private BlockPos tePos;

    /**
     * Empty public constructor.
     */
    public OpenInventoryMessage()
    {
        super();
    }

    /**
     * Creates an open inventory message for the citizen.
     *
     * @param name   the name of the citizen.
     * @param id     its id.
     * @param colony the colony of the network message
     */
    public OpenInventoryMessage(IColonyView colony, @NotNull final String name, final int id)
    {
        super(colony);
        inventoryType = InventoryType.INVENTORY_CITIZEN;
        this.name = name;
        this.entityID = id;
    }

    /**
     * Creates an open inventory message for a building.
     *
     * @param building the building we're executing on.
     */
    public OpenInventoryMessage(final IBuildingView building)
    {
        super(building.getColony());
        inventoryType = InventoryType.INVENTORY_CHEST;
        name = "";
        tePos = building.getID();
    }

    /**
     * Creates a server-bound citizen-inventory message without requiring a client colony view.
     *
     * @param dimensionId colony dimension
     * @param colonyId colony id
     * @param name custom citizen inventory name
     * @param id citizen entity id
     */
    public OpenInventoryMessage(final ResourceKey<Level> dimensionId, final int colonyId,
                                @NotNull final String name, final int id)
    {
        super(dimensionId, colonyId);
        inventoryType = InventoryType.INVENTORY_CITIZEN;
        this.name = name;
        this.entityID = id;
    }

    /**
     * Creates a server-bound rack/grave inventory message without requiring a client colony view.
     *
     * @param dimensionId colony dimension
     * @param colonyId colony id
     * @param tePos inventory block position
     */
    public OpenInventoryMessage(final ResourceKey<Level> dimensionId, final int colonyId, final BlockPos tePos)
    {
        super(dimensionId, colonyId);
        inventoryType = InventoryType.INVENTORY_CHEST;
        name = "";
        this.tePos = tePos;
    }

    @Override
    public void fromBytesOverride(@NotNull final FriendlyByteBuf buf)
    {

        inventoryType = InventoryType.values()[buf.readInt()];
        name = buf.readUtf(32767);
        switch (inventoryType)
        {
            case INVENTORY_CITIZEN:
                entityID = buf.readInt();
                break;
            case INVENTORY_CHEST:
                tePos = buf.readBlockPos();
                break;
        }
    }

    @Override
    public void toBytesOverride(@NotNull final FriendlyByteBuf buf)
    {

        buf.writeInt(inventoryType.ordinal());
        buf.writeUtf(name);
        switch (inventoryType)
        {
            case INVENTORY_CITIZEN:
                buf.writeInt(entityID);
                break;
            case INVENTORY_CHEST:
                buf.writeBlockPos(tePos);
                break;
        }
    }

    @Override
    protected void onExecute(final NetworkEvent.Context ctxIn, final boolean isLogicalServer, final IColony colony)
    {
        final ServerPlayer player = ctxIn.getSender();
        if (player == null || player.level() != colony.getWorld())
        {
            return;
        }
        switch (inventoryType)
        {
            case INVENTORY_CITIZEN:
                doCitizenInventory(player, colony);
                break;
            case INVENTORY_CHEST:
                doHutInventory(player, colony);
                break;
            default:
                break;
        }
    }

    private void doCitizenInventory(final ServerPlayer player, final IColony colony)
    {
        if (!(player.level().getEntity(entityID) instanceof AbstractEntityCitizen citizen)
          || !citizen.isAlive() || citizen.getCitizenColonyHandler().getColony() != colony) return;

        final var data = citizen.getCitizenData();
        if (data == null || data.getEntity().orElse(null) != citizen || data.getColony() != colony) return;
        final var work = data.getWorkBuilding();
        NetworkHooks.openScreen(player, citizen, buf -> buf.writeVarInt(colony.getID()).writeVarInt(citizen.getCivilianID())
          .writeVarInt(data.getInventory().getSlots()).writeVarInt(work == null ? 0 : work.getBuildingLevel()).writeVarInt(citizen.getId()));
    }

    private void doHutInventory(final ServerPlayer player, final IColony colony)
    {
        if (!colony.getPermissions().hasPermission(player, Action.ACCESS_HUTS)
          || !WorldUtil.isBlockLoaded(player.level(), tePos)
          || colony.getBuildingManager().getBuilding(tePos) == null
          || !(player.level().getBlockEntity(tePos) instanceof TileEntityColonyBuilding hut)
          || hut.isRemoved() || hut.getColony() != colony || !hut.isUsableByPlayer(player)) return;

        NetworkHooks.openScreen(player, hut, buf -> buf.writeVarInt(colony.getID()).writeBlockPos(tePos).writeVarInt(hut.getInventory().getSlots()));
    }

    /**
     * Type of inventory.
     */
    private enum InventoryType
    {
        INVENTORY_CITIZEN,
        INVENTORY_CHEST
    }
}
