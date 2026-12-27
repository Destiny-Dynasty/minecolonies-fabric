package com.minecolonies.api.inventory.container;

import static com.minecolonies.api.util.constant.InventoryConstants.INVENTORY_COLUMNS;
import com.minecolonies.api.colony.permissions.Action;
import org.jetbrains.annotations.Nullable;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.inventory.ModContainers;
import com.minecolonies.api.tileentities.TileEntityColonyBuilding;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.core.BlockPos;
import org.jetbrains.annotations.NotNull;

/**
 * Container for a registered colony hut.
 */
public class ContainerBuildingInventory extends AbstractRackMenu
{
    @Nullable private final TileEntityColonyBuilding hut;
    private final int colonyId;

    public static ContainerBuildingInventory fromFriendlyByteBuf(final int id, final Inventory player, final FriendlyByteBuf data)
    {
        return new ContainerBuildingInventory(id, player, data.readVarInt(),
          find(player, data.readBlockPos(), TileEntityColonyBuilding.class), readSlots(data));
    }

    public ContainerBuildingInventory(final int id, final Inventory player, final int colonyId, final BlockPos pos)
    {
        this(id, player, colonyId, find(player, pos, TileEntityColonyBuilding.class), 0);
    }

    public ContainerBuildingInventory(final int id, final Inventory player, final int colonyId,
      @Nullable final TileEntityColonyBuilding hut, final int slots)
    {
        super(ModContainers.buildingInv.get(), id, player, hut, null, slots);
        this.hut = hut;
        this.colonyId = colonyId;
    }

    @Override
    public boolean stillValid(@NotNull final Player player)
    {
        if (player.level().isClientSide) return true;
        if (!liveInventories(player) || hut.getColonyId() != colonyId || !hut.isUsableByPlayer(player)) return false;
        final IColony colony = hut.getColony();
        // A hut can be opened remotely from the building UI, as long as it is
        // still registered in the same colony and the player retains access.
        return colony != null && colony.getBuildingManager().getBuilding(hut.getBlockPos()) != null
          && colony.getPermissions().hasPermission(player, Action.MANAGE_HUTS)
          && colony.getPermissions().hasPermission(player, Action.ACCESS_HUTS);
    }

    public int getSize()
    {
        return getRackSlots() / INVENTORY_COLUMNS;
    }
}
