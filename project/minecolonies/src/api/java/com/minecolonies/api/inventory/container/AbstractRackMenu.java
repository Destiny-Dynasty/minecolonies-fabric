package com.minecolonies.api.inventory.container;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.permissions.Action;
import com.minecolonies.api.tileentities.AbstractTileEntityRack;
import com.minecolonies.api.util.WorldUtil;
import com.minecolonies.fabric.inventory.IItemHandler;
import com.minecolonies.fabric.inventory.SlotItemHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import static com.minecolonies.api.util.constant.InventoryConstants.*;

/** Shared slot ordering, validation and transfers for racks, huts and graves. */
public abstract class AbstractRackMenu extends AbstractContainerMenu
{
    private final AbstractTileEntityRack first;
    private final AbstractTileEntityRack second;
    private final IItemHandler firstInventory;
    private final IItemHandler secondInventory;
    private final int rackSlots;

    protected AbstractRackMenu(final MenuType<?> type, final int id, final Inventory player,
      @Nullable final AbstractTileEntityRack first, @Nullable final AbstractTileEntityRack second, final int clientSlots)
    {
        super(type, id);
        this.first = first;
        this.second = second;
        firstInventory = first == null ? null : first.getInventory();
        secondInventory = second == null ? null : second.getInventory();

        final int split = firstInventory == null ? 0 : firstInventory.getSlots();
        final int physicalSlots = split + (secondInventory == null ? 0 : secondInventory.getSlots());
        final boolean client = player.player.level().isClientSide;
        rackSlots = client && clientSlots > 0 ? clientSlots : physicalSlots;
        // The server may open a remote hut outside client view distance. Menu sync
        // supplies its contents independently of block updates and chunk lifetime.
        final SimpleContainer mirror = client ? new SimpleContainer(rackSlots) : null;
        final int rows = rackSlots / INVENTORY_COLUMNS;
        final int columns = rows <= INVENTORY_BAR_SIZE ? INVENTORY_COLUMNS : rackSlots / INVENTORY_BAR_SIZE + 1;
        for (int i = 0; i < rackSlots; ++i)
        {
            final int x = INVENTORY_BAR_SIZE + i % columns * PLAYER_INVENTORY_OFFSET_EACH;
            final int y = (1 + i / columns) * PLAYER_INVENTORY_OFFSET_EACH;
            if (mirror != null) addSlot(new Slot(mirror, i, x, y));
            else if (i < split) addSlot(new RackSlot(first, i, x, y));
            else addSlot(new RackSlot(second, i - split, x, y));
        }

        final int offset = PLAYER_INVENTORY_OFFSET_EACH * Math.min(rows, INVENTORY_BAR_SIZE) + (rows > INVENTORY_BAR_SIZE ? 2 : 0);
        for (int i = 0; i < INVENTORY_ROWS; ++i)
        {
            for (int j = 0; j < INVENTORY_COLUMNS; ++j)
            {
                addSlot(new Slot(player, j + (i + 1) * INVENTORY_COLUMNS,
                  PLAYER_INVENTORY_INITIAL_X_OFFSET + j * PLAYER_INVENTORY_OFFSET_EACH,
                  PLAYER_INVENTORY_INITIAL_Y_OFFSET + offset + i * PLAYER_INVENTORY_OFFSET_EACH));
            }
        }
        for (int i = 0; i < INVENTORY_COLUMNS; ++i)
        {
            addSlot(new Slot(player, i, PLAYER_INVENTORY_INITIAL_X_OFFSET + i * PLAYER_INVENTORY_OFFSET_EACH,
              PLAYER_INVENTORY_HOTBAR_OFFSET + offset));
        }
    }

    private static final class RackSlot extends SlotItemHandler
    {
        private final AbstractTileEntityRack owner;

        private RackSlot(final AbstractTileEntityRack owner, final int slot, final int x, final int y)
        {
            super(owner.getInventory(), slot, x, y);
            this.owner = owner;
        }

        @Override
        public void setChanged()
        {
            // Vanilla merges may mutate a live stack without calling set().
            if (owner.getInventory() == itemHandler) owner.updateItemStorage(index);
        }
    }

    public final int getRackSlots()
    {
        return rackSlots;
    }

    protected static int readSlots(final FriendlyByteBuf buf)
    {
        if (!buf.isReadable()) return 0;
        final int slots = buf.readVarInt();
        return slots > 0 && slots < Short.MAX_VALUE && slots % INVENTORY_COLUMNS == 0 ? slots : 0;
    }

    @Nullable
    protected static <T extends AbstractTileEntityRack> T find(final Inventory player, final BlockPos pos, final Class<T> type)
    {
        if (!WorldUtil.isBlockLoaded(player.player.level(), pos)) return null;
        final BlockEntity tile = player.player.level().getBlockEntity(pos);
        return type.isInstance(tile) && !tile.isRemoved() ? type.cast(tile) : null;
    }

    private static boolean live(final Player player, final AbstractTileEntityRack rack, final IItemHandler inventory)
    {
        return rack != null && !rack.isRemoved() && player.level() == rack.getLevel() && inventory == rack.getInventory()
          && WorldUtil.isBlockLoaded(player.level(), rack.getBlockPos()) && player.level().getBlockEntity(rack.getBlockPos()) == rack;
    }

    protected final boolean liveInventories(final Player player)
    {
        return live(player, first, firstInventory) && (second == null || live(player, second, secondInventory));
    }

    protected static boolean canAccess(final Player player, final AbstractTileEntityRack rack)
    {
        final IColony colony = IColonyManager.getInstance().getColonyByPosFromWorld(player.level(), rack.getBlockPos());
        return colony == null || colony.getPermissions().hasPermission(player, Action.ACCESS_HUTS);
    }

    @Override
    public boolean stillValid(@NotNull final Player player)
    {
        return player.level().isClientSide || liveInventories(player)
          && first.getBlockPos().closerToCenterThan(player.position(), 8.0)
          && canAccess(player, first) && (second == null || canAccess(player, second));
    }

    @Override
    @NotNull
    public ItemStack quickMoveStack(@NotNull final Player player, final int index)
    {
        if (index < 0 || index >= slots.size() || !stillValid(player)) return ItemStack.EMPTY;
        final Slot slot = slots.get(index);
        if (!slot.hasItem() || !slot.mayPickup(player)) return ItemStack.EMPTY;
        final ItemStack original = slot.getItem().copy();
        final ItemStack remaining = original.copy();
        final boolean fromRack = index < rackSlots;
        if (!moveItemStackTo(remaining, fromRack ? rackSlots : 0, fromRack ? slots.size() : rackSlots, fromRack)
          || remaining.getCount() == original.getCount()) return ItemStack.EMPTY;
        slot.setByPlayer(remaining.isEmpty() ? ItemStack.EMPTY : remaining);
        slot.onTake(player, remaining);
        return original;
    }
}
