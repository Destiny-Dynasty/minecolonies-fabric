package com.minecolonies.coremod.tileentities;

import com.minecolonies.api.blocks.AbstractBlockBarrel;
import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.crafting.CompostRecipe;
import com.minecolonies.api.items.ModItems;
import com.minecolonies.api.tileentities.AbstractTileEntityBarrel;
import com.minecolonies.api.tileentities.ITickable;
import com.minecolonies.api.tileentities.MinecoloniesTileEntities;
import com.minecolonies.api.util.MessageUtils;
import com.minecolonies.api.util.WorldUtil;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Random;

public class TileEntityBarrel extends AbstractTileEntityBarrel implements ITickable
{
    /**
     * True if the barrel has finished composting and the items are ready to harvest
     */
    private              boolean done          = false;
    /**
     * The number of items that the barrel contains
     */
    private              int     items         = 0;
    /**
     * The timer for the composting process
     */
    private              int     timer         = 0;
    /**
     * The number the timer has to reach to finish composting. Number of Minecraft ticks in 2 whole days
     */
    private static final int     TIMER_END     = 24000;
    /**
     * The average of ticks that passes between actually ticking the tileEntity
     */
    private static final int     AVERAGE_TICKS = 20;

    public TileEntityBarrel(final BlockPos pos, final BlockState state)
    {
        super(MinecoloniesTileEntities.BARREL.get(), pos, state);
    }

    /**
     * Update method to be called by Minecraft every tick
     */
    @Override
    public void tick()
    {
        if (!checkIfWorking() || !(level instanceof ServerLevel world)) return;
        if (world.getGameTime() % (world.random.nextInt(AVERAGE_TICKS * 2) + 1) == 0)
        {
            doBarrelCompostTick(world);
        }
    }

    /**
     * Advance one compost step on the server
     *
     * @param worldIn the world
     * @param pos     the position
     * @param state   the state of the block
     * @param rand    Random class
     */
    public void updateTick(final Level worldIn, final BlockPos pos, final BlockState state, final Random rand)
    {
        if (worldIn instanceof ServerLevel server && checkIfWorking()) doBarrelCompostTick(server);
    }

    private void doBarrelCompostTick(final Level worldIn)
    {
        timer++;
        worldIn.blockEntityChanged(worldPosition);
        if (timer >= TIMER_END / AVERAGE_TICKS)
        {
            timer = 0;
            items = 0;
            done = true;
            this.updateBlock(worldIn);
        }
    }

    /**
     * Method called when a player uses the block. Takes the needed items from the player.
     *
     * @param playerIn  the player
     * @param itemstack the itemStack on the hand of the player
     * @param hitFace   the side of the barrel the player hit.
     *                  Passing null when composting is complete will insert resulting compost directly into inventory, spawning overflow as an ItemEntity
     * @return if the barrel took any item
     */
    public boolean useBarrel(final Player playerIn, final ItemStack itemstack, @Nullable Direction hitFace)
    {
        if (done)
        {
            ItemStack compostStack = new ItemStack(ModItems.compost, 6);
            if (hitFace != null) // Spawn all as ItemEntity
            {
                playerIn.level().addFreshEntity(new ItemEntity(playerIn.level(), worldPosition.getX() + 0.5, worldPosition.getY() + 1.75, worldPosition.getZ() + 0.5, compostStack, hitFace.getStepX() / 5f, hitFace.getStepY() / 5f + 0.2f, hitFace.getStepZ() / 5f));
                this.level.playSound(null, worldPosition, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 1, 1);
            }
            else // Insert directly into inventory, spawning overflow as ItemEntity
            {
                playerIn.getInventory().add(compostStack);
                if (!compostStack.isEmpty())
                {
                    playerIn.level().addFreshEntity(new ItemEntity(playerIn.level(), worldPosition.getX() + 0.5, worldPosition.getY() + 1.75, worldPosition.getZ() + 0.5, compostStack, 0, 0.2f, 0));
                }
                this.level.playSound(null, worldPosition, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 1, 1);
            }
            done = false;
            updateBlock(level);
            return true;
        }

        final CompostRecipe recipe = findCompostRecipe(itemstack);
        if (recipe == null)
        {
            return false;
        }

        if (items == AbstractTileEntityBarrel.MAX_ITEMS)
        {
            MessageUtils.format("entity.barrel.working").sendTo(playerIn);
            return false;
        }
        else
        {
            return consumeNeededItems(itemstack, recipe);
        }
    }

    private boolean consumeNeededItems(final ItemStack stack, final CompostRecipe recipe)
    {
        final int strength = recipe.getStrength();
        if (strength <= 0 || stack.isEmpty() || done || items >= MAX_ITEMS) return false;

        // Charge the last partial unit as well. Limit the multiplication for large
        // strengths from data packs and never shrink more than the offered stack.
        final int consumed = Math.min(stack.getCount(), 1 + (MAX_ITEMS - items - 1) / strength);
        items = Math.min(MAX_ITEMS, items + consumed * Math.min(strength, MAX_ITEMS));
        stack.shrink(consumed);
        updateBlock(level);
        return true;
    }

    public static boolean isCompostable(final ItemStack stack)
    {
        return !stack.isEmpty() && findCompostRecipe(stack) != null;
    }

    @Nullable
    private static CompostRecipe findCompostRecipe(final ItemStack itemStack)
    {
        return IColonyManager.getInstance().getCompatibilityManager()
                .getCopyOfCompostRecipes().get(itemStack.getItem());
        // TODO: use the recipe to get the ferment time and output count?
        // tricky because they might use multiple items with different values
    }

    /**
     * Updates the block between the server and the client
     *
     * @param worldIn the world
     */
    public void updateBlock(final Level worldIn)
    {
        final BlockState barrel = level.getBlockState(worldPosition);
        if (barrel.getBlock() == ModBlocks.blockBarrel)
        {
            worldIn.setBlockAndUpdate(worldPosition, AbstractBlockBarrel.changeStateOverFullness(this, barrel));
            setChanged();
        }
    }

    @Override
    public void saveAdditional(final CompoundTag compound)
    {
        super.saveAdditional(compound);

        compound.putInt("items", this.items);
        compound.putInt("timer", this.timer);
        compound.putBoolean("done", this.done);
    }

    @Override
    public void load(final CompoundTag compound)
    {
        super.load(compound);
        this.done = compound.getBoolean("done");
        this.items = done ? 0 : Math.max(0, Math.min(MAX_ITEMS, compound.getInt("items")));
        this.timer = checkIfWorking() ? Math.max(0, Math.min(TIMER_END / AVERAGE_TICKS - 1, compound.getInt("timer"))) : 0;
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
        return saveWithId();
    }

    public void onDataPacket(final Connection net, final ClientboundBlockEntityDataPacket packet)
    {
        final CompoundTag compound = packet.getTag();
        this.load(compound);
        setChanged();
    }

    @Override
    public void setChanged()
    {
        if (level != null)
        {
            WorldUtil.markChunkDirty(level, worldPosition);
        }
    }

    public final void handleUpdateTag(final CompoundTag tag)
    {
        this.items = tag.getInt("items");
        this.timer = tag.getInt("timer");
        this.done = tag.getBoolean("done");
    }

    /**
     * Returns the number of items that the block contains
     *
     * @return the number of items
     */
    @Override
    public int getItems()
    {
        return items;
    }

    /**
     * Returns if the barrel has finished composting
     *
     * @return true if done, false if not
     */
    @Override
    public boolean isDone()
    {
        return this.done;
    }

    //INTERFACE WITH AI PAWNS

    /***
     * Checks if the barrel is composting
     * @return true if the number of items is equal to the maximum. If not, false.
     */
    @Override
    public boolean checkIfWorking()
    {
        return this.items == MAX_ITEMS;
    }

    /***
     * Lets the AI insert items into the barrel.
     * @param item the itemStack to be placed inside it.
     * @return false if the item couldn't be cosumed. True if it could
     */
    @Override
    public boolean addItem(final ItemStack item)
    {
        if (item.isEmpty() || done || items >= MAX_ITEMS) return false;
        final CompostRecipe recipe = findCompostRecipe(item);
        return recipe != null && consumeNeededItems(item, recipe);
    }

    /***
     * Lets the AI retrieve the compost when the barrel has done processing it.
     * @return The generated compost. If the barrel is not ready yet to be harvested, it will return an empty itemStack.
     */
    @Override
    public ItemStack retrieveCompost(final double multiplier)
    {
        if (this.done)
        {
            this.done = false;
            this.updateBlock(this.level);
            return new ItemStack(ModItems.compost, (int) (6 * multiplier));
        }
        return ItemStack.EMPTY;
    }
}
