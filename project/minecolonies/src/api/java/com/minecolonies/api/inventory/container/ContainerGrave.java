package com.minecolonies.api.inventory.container;

import org.jetbrains.annotations.Nullable;
import com.minecolonies.api.inventory.ModContainers;
import com.minecolonies.api.tileentities.AbstractTileEntityGrave;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.network.FriendlyByteBuf;

/**
 * The container class for the grave.
 */
public class ContainerGrave extends AbstractRackMenu
{
    @Nullable public final AbstractTileEntityGrave grave;

    public static ContainerGrave fromFriendlyByteBuf(final int id, final Inventory player, final FriendlyByteBuf data)
    {
        return new ContainerGrave(id, player, data);
    }

    public ContainerGrave(final int id, final Inventory player, final FriendlyByteBuf data)
    {
        this(id, player, find(player, data.readBlockPos(), AbstractTileEntityGrave.class), readSlots(data));
    }

    public ContainerGrave(final int id, final Inventory player, @Nullable final AbstractTileEntityGrave grave, final int slots)
    {
        super(ModContainers.graveInv.get(), id, player, grave, null, slots);
        this.grave = grave;
    }
}
