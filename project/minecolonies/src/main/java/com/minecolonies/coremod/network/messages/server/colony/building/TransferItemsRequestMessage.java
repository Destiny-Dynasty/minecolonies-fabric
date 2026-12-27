package com.minecolonies.coremod.network.messages.server.colony.building;

import java.util.function.IntSupplier;
import com.minecolonies.coremod.colony.buildings.AbstractBuilding;
import com.minecolonies.fabric.inventory.IItemHandler;
import com.minecolonies.fabric.capability.ForgeCapabilities;
import com.minecolonies.api.util.WorldUtil;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.views.IBuildingView;
import com.minecolonies.api.util.InventoryUtils;
import com.minecolonies.api.util.ItemStackUtils;
import com.minecolonies.api.util.MessageUtils;
import com.minecolonies.coremod.MineColonies;
import com.minecolonies.coremod.network.messages.server.AbstractBuildingServerMessage;
import net.minecraft.ChatFormatting;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import com.minecolonies.fabric.inventory.InvWrapper;
import com.minecolonies.fabric.network.NetworkEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;


/**
 * Transfer some items from the player inventory to the Builder's chest or additional chests. Created: January 20, 2017
 *
 * @author xavierh
 */
public class TransferItemsRequestMessage extends AbstractBuildingServerMessage<IBuilding>
{
    /**
     * How many item need to be transfer from the player inventory to the building chest.
     */
    private ItemStack itemStack;

    /**
     * How many item need to be transfer from the player inventory to the building chest.
     */
    private int quantity;

    /**
     * Attempt a resolve or not.
     */
    private boolean attemptResolve;

    /**
     * Empty constructor used when registering the
     */
    public TransferItemsRequestMessage()
    {
        super();
    }

    /**
     * Creates a Transfer Items request
     *
     * @param building       AbstractBuilding of the request.
     * @param itemStack      to be take from the player for the building
     * @param quantity       of item needed to be transfered
     * @param attemptResolve whether to attempt to resolve.
     */
    public TransferItemsRequestMessage(@NotNull final IBuildingView building, final ItemStack itemStack, final int quantity, final boolean attemptResolve)
    {
        super(building);
        this.itemStack = itemStack;
        this.quantity = quantity;
        this.attemptResolve = attemptResolve;
    }

    /**
     * Creates a server-bound transfer request from stable world identifiers.
     *
     * @param dimensionId    the dimension containing the building
     * @param colonyId       the colony owning the building
     * @param buildingId     the building position
     * @param itemStack      the item to transfer
     * @param quantity       the requested quantity
     * @param attemptResolve whether to overrule the next open request
     */
    public TransferItemsRequestMessage(final ResourceKey<Level> dimensionId, final int colonyId, final BlockPos buildingId,
      final ItemStack itemStack, final int quantity, final boolean attemptResolve)
    {
        super(dimensionId, colonyId, buildingId);
        this.itemStack = itemStack;
        this.quantity = quantity;
        this.attemptResolve = attemptResolve;
    }

    @Override
    public void fromBytesOverride(@NotNull final FriendlyByteBuf buf)
    {
        itemStack = buf.readItem();
        quantity = buf.readInt();
        attemptResolve = buf.readBoolean();
    }

    @Override
    public void toBytesOverride(@NotNull final FriendlyByteBuf buf)
    {
        buf.writeItem(itemStack);
        buf.writeInt(quantity);
        buf.writeBoolean(attemptResolve);
    }

    @Override
    protected void onExecute(final NetworkEvent.Context ctxIn, final boolean isLogicalServer, final IColony colony, final IBuilding building)
    {
        final Player player = ctxIn.getSender();
        if (player == null || player.isSpectator() || quantity <= 0 || ItemStackUtils.isEmpty(itemStack)
              || player.level() != colony.getWorld() || !WorldUtil.isBlockLoaded(player.level(), building.getID())) return;
        final var tile = building.getTileEntity();
        if (tile == null || tile.isRemoved()) return;
        final var target = building.getCapability(ForgeCapabilities.ITEM_HANDLER, null).orElse(null);
        if (target == null) return;

        final var source = new InvWrapper(player.getInventory());
        final var before = !player.isCreative() && MineColonies.getConfig().getServer().debugInventories.get()
          ? InventoryUtils.getAllItemsForProviders(tile, source) : null;
        final IntSupplier move = () -> player.isCreative() ? supplyCreative(target) : transfer(player, source, target);
        final int moved = building instanceof AbstractBuilding hut ? hut.applyInventoryTransfer(move) : move.getAsInt();
        if (moved > 0)
        {
            tile.setChanged();
            if (attemptResolve) building.overruleNextOpenRequestWithStack(itemStack);
        }
        // Also resync a rejected transfer, so the UI can clear its pending button.
        building.markDirty();
        if (moved < quantity && (player.isCreative() || InventoryUtils.hasItemInItemHandler(source,
              stack -> ItemStackUtils.compareItemStacksIgnoreStackSize(stack, itemStack, true, true))))
        {
            MessageUtils.format(Component.translatable("entity.builder.inventoryfull", itemStack.getDisplayName()).withStyle(ChatFormatting.RED)).sendTo(player);
        }
        if (before != null) InventoryUtils.doStorageSetsMatch(before, InventoryUtils.getAllItemsForProviders(tile, source), true);
    }

    private int supplyCreative(final IItemHandler target)
    {
        int moved = 0;
        for (int slot = 0, slots = target.getSlots(); slot < slots && moved < quantity; ++slot)
        {
            final int count = Math.min(quantity - moved, itemStack.getMaxStackSize());
            final ItemStack left = target.insertItem(slot, itemStack.copyWithCount(count), false);
            moved += count - left.getCount();
        }
        return moved;
    }

    /** Transfer the real server stack, retaining its metadata even if a recipe ignores some NBT keys. */
    private int transfer(final Player player, final InvWrapper source, final IItemHandler target)
    {
        int moved = 0;
        for (int slot = 0, slots = source.getSlots(); slot < slots && moved < quantity; ++slot)
        {
            final ItemStack held = source.getStackInSlot(slot);
            if (held.isEmpty() || !ItemStackUtils.compareItemStacksIgnoreStackSize(held, itemStack, true, true)) continue;
            final ItemStack taken = source.extractItem(slot, quantity - moved, false);
            if (taken.isEmpty()) continue;
            final int count = taken.getCount();
            final ItemStack left = InventoryUtils.addItemStackToItemHandlerWithResult(target, taken);
            moved += count - left.getCount();
            if (!left.isEmpty())
            {
                final ItemStack overflow = source.insertItem(slot, left, false);
                if (!overflow.isEmpty()) player.getInventory().placeItemBackInInventory(overflow);
            }
        }
        return moved;
    }

}
