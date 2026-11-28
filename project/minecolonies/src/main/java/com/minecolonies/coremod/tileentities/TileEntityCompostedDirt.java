package com.minecolonies.coremod.tileentities;

import com.ldtteam.structurize.util.BlockUtils;
import com.minecolonies.api.tileentities.ITickable;
import com.minecolonies.api.tileentities.MinecoloniesTileEntities;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.NotNull;

import static com.minecolonies.api.util.constant.Constants.TICKS_SECOND;
import static com.minecolonies.api.util.constant.Constants.UPDATE_FLAG;

/**
 * The composted dirty tileEntity to grow all kinds of flowers.
 */
public class TileEntityCompostedDirt extends BlockEntity implements ITickable
{
    private static final int COMPOST_DURATION = 300 * TICKS_SECOND;
    private int ticksRemaining;
    private double percentage;
    private ItemStack flower = ItemStack.EMPTY;

    /**
     * Constructor to create an instance of this tileEntity.
     */
    public TileEntityCompostedDirt(final BlockPos pos, final BlockState state)
    {
        super(MinecoloniesTileEntities.COMPOSTED_DIRT.get(), pos, state);
    }

    @Override
    public void tick()
    {
        if (!(level instanceof ServerLevel world) || !isComposted())
        {
            return;
        }
        if (ticksRemaining % TICKS_SECOND == 0)
        {
            world.sendParticles(ParticleTypes.HAPPY_VILLAGER, worldPosition.getX() + 0.5D,
              worldPosition.getY() + 1, worldPosition.getZ() + 0.5D, 1, 0.2D, 0, 0.2D, 0);
            if (world.random.nextDouble() * 100 < percentage)
            {
                growFlower(world);
            }
        }
        if (--ticksRemaining == 0)
        {
            flower = ItemStack.EMPTY;
        }
        // Persist elapsed active time even when a quiet chunk is saved and unloaded.
        world.blockEntityChanged(worldPosition);
    }

    private void growFlower(final ServerLevel world)
    {
        final BlockPos position = worldPosition.above();
        if (!world.isEmptyBlock(position) || world.isOutsideBuildHeight(position))
        {
            return;
        }
        final BlockState plant = BlockUtils.getBlockStateFromStack(flower);
        if (plant.getBlock() instanceof DoublePlantBlock)
        {
            if (!world.isOutsideBuildHeight(position.above()) && world.isEmptyBlock(position.above()))
            {
                DoublePlantBlock.placeAt(world, plant, position, UPDATE_FLAG);
            }
        }
        else
        {
            world.setBlockAndUpdate(position, plant);
        }
    }

    @Override
    protected void saveAdditional(final CompoundTag tag)
    {
        super.saveAdditional(tag);
        if (isComposted())
        {
            tag.putInt("compostTicksRemaining", ticksRemaining);
            tag.putDouble("growthChance", percentage);
            tag.put("flower", flower.save(new CompoundTag()));
        }
    }

    @Override
    public void load(final CompoundTag tag)
    {
        super.load(tag);
        flower = tag.contains("flower", Tag.TAG_COMPOUND) ? ItemStack.of(tag.getCompound("flower")) : ItemStack.EMPTY;
        percentage = tag.getDouble("growthChance");
        ticksRemaining = !flower.isEmpty() && percentage >= 0 && percentage <= 100
                           ? Math.min(COMPOST_DURATION, Math.max(0, tag.getInt("compostTicksRemaining"))) : 0;
    }

    /**
     * Method for the composter to call to start producing flowers.
     *
     * @param percentage the chance for this block to appear per second.
     * @param flower     the flower to grow.
     */
    public void compost(final double percentage, @NotNull final ItemStack flower)
    {
        if (percentage >= 0 && percentage <= 100 && !flower.isEmpty())
        {
            this.percentage = percentage;
            this.flower = flower.copy();
            this.ticksRemaining = COMPOST_DURATION;
            setChanged();
        }
    }

    /**
     * Check if the current compost tile entity is running.
     *
     * @return true if so.
     */
    public boolean isComposted()
    {
        return ticksRemaining > 0;
    }
}
