package com.minecolonies.api.inventory.container;

import org.jetbrains.annotations.Nullable;
import com.minecolonies.api.blocks.AbstractBlockMinecoloniesRack;
import com.minecolonies.api.blocks.types.RackType;
import com.minecolonies.api.inventory.ModContainers;
import com.minecolonies.api.tileentities.AbstractTileEntityRack;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.core.BlockPos;
import org.jetbrains.annotations.NotNull;

/**
 * The container class for the rack.
 */
public class ContainerRack extends AbstractRackMenu
{
    @Nullable public final AbstractTileEntityRack rack;
    @Nullable public final AbstractTileEntityRack neighborRack;
    private final boolean reversed;

    public static ContainerRack fromFriendlyByteBuf(final int id, final Inventory player, final FriendlyByteBuf data)
    {
        final BlockPos pos = data.readBlockPos();
        data.readBlockPos(); // Legacy neighbor position. Only the reciprocal live pair is authoritative.
        return new ContainerRack(id, player, find(player, pos, AbstractTileEntityRack.class), readSlots(data));
    }

    public ContainerRack(final int id, final Inventory player, final BlockPos pos, final BlockPos neighbor)
    {
        this(id, player, find(player, pos, AbstractTileEntityRack.class), 0);
    }

    public ContainerRack(final int id, final Inventory player, @Nullable final AbstractTileEntityRack rack, final int slots)
    {
        this(id, player, rack, rack == null ? null : rack.getOtherChest(), slots);
    }

    private ContainerRack(final int id, final Inventory player, @Nullable final AbstractTileEntityRack rack,
      @Nullable final AbstractTileEntityRack neighbor, final int slots)
    {
        this(id, player, rack, neighbor, slots, neighbor != null && rack.getBlockState().getValue(AbstractBlockMinecoloniesRack.VARIANT) == RackType.EMPTYAIR);
    }

    private ContainerRack(final int id, final Inventory player, final AbstractTileEntityRack rack,
      final AbstractTileEntityRack neighbor, final int slots, final boolean reversed)
    {
        super(ModContainers.rackInv.get(), id, player, reversed ? neighbor : rack, reversed ? rack : neighbor, slots);
        this.rack = rack;
        this.neighborRack = neighbor;
        this.reversed = reversed;
    }

    @Override
    public boolean stillValid(@NotNull final Player player)
    {
        return player.level().isClientSide || super.stillValid(player) && rack.getOtherChest() == neighborRack
          && (neighborRack == null || reversed == (rack.getBlockState().getValue(AbstractBlockMinecoloniesRack.VARIANT) == RackType.EMPTYAIR));
    }
}
