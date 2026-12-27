package com.minecolonies.api.tileentities;

import net.minecraft.world.item.ItemStack;
import com.minecolonies.api.colony.buildings.IBuilding;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import static com.minecolonies.api.colony.requestsystem.requestable.deliveryman.AbstractDeliverymanRequestable.getPlayerActionPriority;

/**
 * Class which handles the tileEntity for the Stash block.
 */
public class TileEntityStash extends TileEntityColonyBuilding
{

    /**
     * Constructor of the stash based on a tile entity type
     *
     * @param type tile entity type
     */
    public TileEntityStash(final BlockEntityType<? extends TileEntityStash> type, final BlockPos pos, final BlockState state)
    {
        super(type, pos, state);
    }

    /**
     * Default constructor of the stash
     */
    public TileEntityStash(final BlockPos pos, final BlockState state)
    {
        super(MinecoloniesTileEntities.STASH.get(), pos, state);
    }

    @Override
    public void updateWarehouseIfAvailable(final ItemStack stack)
    {
        if (stack.isEmpty() || level == null || level.isClientSide || isRemoved()) return;
        final IBuilding building = getBuilding();
        if (building != null) building.createPickupRequest(getPlayerActionPriority(true));
    }
}
