package com.minecolonies.api.tileentities;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.requestsystem.requestable.IDeliverable;
import com.minecolonies.api.crafting.ItemStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import com.minecolonies.fabric.inventory.IItemHandlerModifiable;
import com.minecolonies.fabric.inventory.ItemStackHandler;
import com.minecolonies.fabric.capability.Capability;
import com.minecolonies.fabric.capability.ICapabilityProvider;
import com.minecolonies.fabric.util.LazyOptional;
import org.jetbrains.annotations.NotNull;

import org.jetbrains.annotations.NotNull;
import java.util.function.Predicate;

import static com.minecolonies.api.util.constant.Constants.DEFAULT_SIZE;

public abstract class AbstractTileEntityRack extends BlockEntity implements MenuProvider, ICapabilityProvider
{
    /**
     * whether this rack is in a warehouse or not. defaults to not set by the warehouse building upon being built
     */
    protected boolean inWarehouse = false;

    /**
     * Pos of the owning building.
     */
    protected BlockPos buildingPos = BlockPos.ZERO;

    /**
     * The inventory of the tileEntity.
     */
    protected ItemStackHandler inventory;

    /**
     * Fabric has no universal Forge capability method on vanilla block entities.
     * Rack subclasses override this for their inventory; the base implementation
     * keeps the provider contract available to building and inventory helpers.
     */
    @Override
    public <T> LazyOptional<T> getCapability(final Capability<T> capability, final Direction side)
    {
        return LazyOptional.empty();
    }

    /**
     * Create a new rack.
     * @param tileEntityTypeIn the specific block entity type.
     * @param pos the position.
     * @param state its state.
     */
    public AbstractTileEntityRack(final BlockEntityType<?> tileEntityTypeIn, final BlockPos pos, final BlockState state)
    {
        super(tileEntityTypeIn, pos, state);
        inventory = createInventory(DEFAULT_SIZE);
    }

    /**
     * Create a rack with a specific inventory size.
     * @param tileEntityTypeIn the specific block entity type.
     * @param pos the position.
     * @param state its state.
     * @param size the ack size.
     */
    public AbstractTileEntityRack(final BlockEntityType<?> tileEntityTypeIn, final BlockPos pos, final BlockState state, final int size)
    {
        super(tileEntityTypeIn, pos, state);
        inventory = createInventory(size);
    }

    /**
     * Rack inventory type.
     */
    public class RackInventory extends ItemStackHandler
    {
        public RackInventory(final int defaultSize)
        {
            super(defaultSize);
        }

        /** For a full load or resize. Caller owns this stack and rebuilds the index once. */
        final void restore(final int slot, final ItemStack stack)
        {
            stacks[slot] = stack;
        }

        @Override
        protected void onContentsChanged(final int slot)
        {
            if (this == inventory) updateItemStorage(slot);
            super.onContentsChanged(slot);
        }

        @Override
        public void setStackInSlot(final int slot, final @NotNull ItemStack stack)
        {
            if (slot < 0 || slot >= getSlots())
            {
                return;
            }
            if (!ItemStack.matches(stack, stacks[slot])) stacks[slot] = stack.copy();
            // Vanilla may already have modified our stack in place. The per-slot snapshot
            // distinguishes a real change from a redundant Slot.setChanged after a click.
            onContentsChanged(slot);
        }
    }

    /**
     * Create the inventory that belongs to the rack.
     *
     * @param slots the number of slots.
     * @return the created inventory,
     */
    public abstract ItemStackHandler createInventory(final int slots);

    /**
     * Update the warehouse if available with the updated stack.
     *
     * @param stack the incoming stack.
     */
    public void updateWarehouseIfAvailable(final ItemStack stack)
    {
        if (stack.isEmpty() || level == null || level.isClientSide || isRemoved()
          || !inWarehouse && buildingPos.equals(BlockPos.ZERO) && !(this instanceof TileEntityColonyBuilding))
        {
            return;
        }

        final IColony colony = IColonyManager.getInstance().getColonyByPosFromWorld(level, worldPosition);
        if (colony == null) return;

        if (inWarehouse)
        {
            colony.getRequestManager().onColonyUpdate(request ->
              request.getRequest() instanceof IDeliverable deliverable && deliverable.matches(stack));
        }
        else
        {
            final IBuilding building = colony.getBuildingManager().getBuilding(buildingPos);
            if (building != null)
            {
                building.overruleNextOpenRequestWithStack(stack);
                building.markDirty();
            }
        }
    }

    /**
     * Set the value for inWarehouse
     *
     * @param isInWarehouse is this rack in a warehouse?
     */
    public abstract void setInWarehouse(Boolean isInWarehouse);

    /**
     * Get the amount of free slots in the inventory. This method checks the content list, it is therefore extremely fast.
     *
     * @return the amount of free slots (an integer).
     */
    public abstract int getFreeSlots();

    /**
     * Check if a similar/same item as the stack is in the inventory. This method checks the content list, it is therefore extremely fast.
     *
     * @param stack             the stack to check.
     * @param count             the min count it should have.
     * @param ignoreDamageValue ignore the damage value.
     * @return true if so.
     */
    public abstract boolean hasItemStack(ItemStack stack, final int count, boolean ignoreDamageValue);

    /**
     * Check if a similar/same item as the stack is in the inventory. And return the count if so.
     *
     * @param stack             the stack to check.
     * @param ignoreDamageValue ignore the damage value.
     * @param ignoreNBT         if nbt should be ignored.
     * @return the quantity or 0.
     */
    public abstract int getCount(ItemStack stack, boolean ignoreDamageValue, final boolean ignoreNBT);

    /**
     * Check if a similar/same item as the stack is in the inventory. And return the count if so.
     *
     * @param storage the storage to match.
     * @return the quantity or 0.
     */
    public abstract int getCount(ItemStorage storage);

    /**
     * Check if a similar/same item as the stack is in the inventory. This method checks the content list, it is therefore extremely fast.
     *
     * @param itemStackSelectionPredicate the predicate to test the stack against.
     * @return true if so.
     */
    public abstract boolean hasItemStack(@NotNull Predicate<ItemStack> itemStackSelectionPredicate);

    /**
     * Check if a similar stack is in the rack.
     *
     * @param stack stack to check.
     * @return a set of different results depending on the similarity metric.
     */
    public abstract boolean hasSimilarStack(@NotNull ItemStack stack);

    /**
     * Upgrade the rack by 1. This adds 9 more slots and copies the inventory to the new one.
     */
    public abstract void upgradeRackSize();

    /**
     * Set the building pos it belongs to.
     *
     * @param pos the pos of the building.
     */
    public void setBuildingPos(final BlockPos pos)
    {
        if (level != null && (buildingPos == null || !buildingPos.equals(pos)))
        {
            setChanged();
        }
        this.buildingPos = pos;
    }

    /**
     * Get the upgrade size.
     *
     * @return the upgrade size.
     */
    public abstract int getUpgradeSize();

    /* Get the amount of items matching a predicate in the inventory.
     * @param predicate the predicate.
     * @return the total count.
     */
    public abstract int getItemCount(Predicate<ItemStack> predicate);

    /**
     * Scans through the whole storage and updates it.
     */
    public abstract void updateItemStorage();

    /** Notify the rack of a live slot change. Returns false if its indexed value was already current. */
    public boolean updateItemStorage(final int slot)
    {
        updateItemStorage();
        return true;
    }

    /**
     * Update the blockState of the rack. Switch between connected, single, full and empty texture.
     */
    protected abstract void updateBlockState();

    /**
     * Get the other double chest or null.
     *
     * @return the tileEntity of the other half or null.
     */
    public abstract AbstractTileEntityRack getOtherChest();

    /**
     * Checks if the chest is empty. This method checks the content list, it is therefore extremely fast.
     *
     * @return true if so.
     */
    public abstract boolean isEmpty();

    public IItemHandlerModifiable getInventory()
    {
        return inventory;
    }
}
