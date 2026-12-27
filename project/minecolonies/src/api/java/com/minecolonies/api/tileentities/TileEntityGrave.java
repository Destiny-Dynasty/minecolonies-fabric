package com.minecolonies.api.tileentities;

import com.minecolonies.api.blocks.AbstractBlockMinecoloniesGrave;
import com.minecolonies.api.blocks.types.GraveType;
import com.minecolonies.api.colony.GraveData;
import com.minecolonies.api.inventory.container.ContainerGrave;
import com.minecolonies.api.util.InventoryUtils;
import com.minecolonies.api.util.WorldUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;

import org.jetbrains.annotations.Nullable;

import static com.minecolonies.api.util.constant.Constants.*;
import static com.minecolonies.api.util.constant.NbtTagConstants.*;

/**
 * Tile entity for the graves.
 */
public class TileEntityGrave extends AbstractTileEntityGrave
{
    private static final String TAG_ATTEMPTED = "resurrectionAttempted";
    private boolean attempted;

    /** An interruption to unload inventory or change tools must not reroll a failed resurrection. */
    public boolean beginResurrection()
    {
        if (attempted || !isEmpty() || graveData == null || graveData.getCitizenDataNBT() == null) return false;
        attempted = true;
        setChanged();
        return true;
    }

    public boolean hasAttemptedResurrection()
    {
        return attempted;
    }

    private static final String TAG_GRAVE_DATA = "gravedata";

    public TileEntityGrave(final BlockEntityType<? extends TileEntityGrave> type, final BlockPos pos, final BlockState state)
    {
        super(type, pos, state);
    }

    public TileEntityGrave(final BlockPos pos, final BlockState state)
    {
        super(MinecoloniesTileEntities.GRAVE.get(), pos, state);
    }

    @Override
    public void updateBlockState()
    {
        if (level != null && level.getBlockState(worldPosition).getBlock() instanceof AbstractBlockMinecoloniesGrave)
        {
            final BlockState state = level.getBlockState(worldPosition).setValue(AbstractBlockMinecoloniesGrave.VARIANT, decayed ? GraveType.DECAYED : GraveType.DEFAULT);
            if (!level.getBlockState(worldPosition).equals(state))
            {
                level.setBlockAndUpdate(worldPosition, state);
            }
        }
    }

    @Override
    public void load(final CompoundTag compound)
    {
        super.load(compound);

        attempted = compound.getBoolean(TAG_ATTEMPTED);
        decay_timer         = compound.contains(TAG_DECAY_TIMER) ? compound.getInt(TAG_DECAY_TIMER) : DEFAULT_DECAY_TIMER;
        decayed             = compound.contains(TAG_DECAYED) ? compound.getBoolean(TAG_DECAYED) :false;

        if (compound.contains(TAG_GRAVE_DATA))
        {
            graveData = new GraveData();
            graveData.read(compound.getCompound(TAG_GRAVE_DATA));
        }
        else graveData = null;
    }

    @Override
    public void saveAdditional(final CompoundTag compound)
    {
        super.saveAdditional(compound);

        compound.putInt(TAG_DECAY_TIMER, decay_timer);
        compound.putBoolean(TAG_DECAYED, decayed);
        compound.putBoolean(TAG_ATTEMPTED, attempted);

        if(graveData != null)
        {
            compound.put(TAG_GRAVE_DATA, graveData.write());
        }
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket()
    {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @NotNull
    @Override
    public CompoundTag getUpdateTag()
    {
        // No resurrection data in chunk updates. The inventory has a separate menu mirror.
        final CompoundTag tag = new CompoundTag();
        tag.putInt(TAG_DECAY_TIMER, decay_timer);
        tag.putBoolean(TAG_DECAYED, decayed);
        if (graveData instanceof GraveData data) tag.put(TAG_GRAVE_DATA, data.writeSummary());
        return tag;
    }

    @Override
    public void onDataPacket(final Connection net, final ClientboundBlockEntityDataPacket packet)
    {
        this.load(packet.getTag());
    }

    @Override
    public void handleUpdateTag(final CompoundTag tag)
    {
        this.load(tag);
    }

    @Override
    public void setChanged()
    {
        if (level != null)
        {
            WorldUtil.markChunkDirty(level, worldPosition);
        }
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(final int id, @NotNull final Inventory inv, @NotNull final Player player)
    {
        return new ContainerGrave(id, inv, this, 0);
    }

    @NotNull
    @Override
    public Component getDisplayName()
    {
        return Component.literal("Grave");
    }

    /**
     * Update the decay of this grave onColonyTick
     * When the timer elapses, decay the grave and reset the timer, if the grave is already decayed - remove the tile entity from the world
     *
     * @param delay number of tick between each call
     * @return true if the grave still exist, false otherwise
     **/
    public boolean onColonyTick(final double delay)
    {
        if (this.hasLevel() && !level.isClientSide && decay_timer != -1)
        {
            decay_timer -= delay;
            if (decay_timer <= 0)
            {
                if (!decayed)
                {
                    decayed = true;
                    decay_timer = DEFAULT_DECAY_TIMER;
                    updateBlockState();
                }
                else
                {
                    InventoryUtils.dropItemHandler(inventory, level, this.worldPosition.getX(), this.worldPosition.getY(), this.worldPosition.getZ());
                    level.setBlockAndUpdate(this.worldPosition, Blocks.AIR.defaultBlockState());
                    return false;
                }
            }
        }

        return true;
    }
}
