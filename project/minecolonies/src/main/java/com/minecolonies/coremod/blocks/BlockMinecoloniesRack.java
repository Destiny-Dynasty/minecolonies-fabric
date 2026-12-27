package com.minecolonies.coremod.blocks;

import com.minecolonies.fabric.inventory.ContainerUpdateHooks;
import net.minecraft.world.level.chunk.LevelChunk;
import com.ldtteam.domumornamentum.block.IMateriallyTexturedBlock;
import com.ldtteam.domumornamentum.block.IMateriallyTexturedBlockComponent;
import com.minecolonies.api.blocks.AbstractBlockMinecoloniesRack;
import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.blocks.types.RackType;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.permissions.Action;
import com.minecolonies.api.tileentities.AbstractTileEntityRack;
import com.minecolonies.api.tileentities.TileEntityRack;
import com.minecolonies.api.util.InventoryUtils;
import com.minecolonies.api.util.constant.Constants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.entity.player.Player;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.Level;
import net.minecraft.server.level.ServerLevel;
import com.minecolonies.fabric.network.NetworkHooks;
import com.minecolonies.fabric.inventory.IItemHandler;
import org.jetbrains.annotations.NotNull;

import org.jetbrains.annotations.Nullable;
import java.util.*;

import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;

/**
 * Block for the shelves of the warehouse.
 */
public class BlockMinecoloniesRack extends AbstractBlockMinecoloniesRack<BlockMinecoloniesRack>  implements IMateriallyTexturedBlock
{
    /**
     * The hardness this block has.
     */
    private static final float BLOCK_HARDNESS = 10.0F;

    /**
     * This blocks name.
     */
    private static final String BLOCK_NAME = "blockminecoloniesrack";

    /**
     * The resistance this block has.
     */
    private static final float RESISTANCE = Float.POSITIVE_INFINITY;

    /**
     * Smaller shape.
     */
    private static final VoxelShape SHAPE = Shapes.box(0.1, 0.1, 0.1, 0.9, 0.9, 0.9);

    public BlockMinecoloniesRack()
    {
        super(Properties.of().mapColor(MapColor.WOOD).sound(SoundType.WOOD).strength(BLOCK_HARDNESS, RESISTANCE));
        this.registerDefaultState(this.defaultBlockState().setValue(FACING, Direction.NORTH).setValue(VARIANT, RackType.DEFAULT));
    }

    @Override
    public ResourceLocation getRegistryName()
    {
        return new ResourceLocation(Constants.MOD_ID, BLOCK_NAME);
    }

    @Override
    public boolean propagatesSkylightDown(final BlockState state, @NotNull final BlockGetter reader, @NotNull final BlockPos pos)
    {
        return true;
    }

    @NotNull
    @Override
    public VoxelShape getShape(final BlockState state, final BlockGetter worldIn, final BlockPos pos, final CollisionContext context)
    {
        return SHAPE;
    }

    @NotNull
    @Override
    public VoxelShape getCollisionShape(final BlockState state, final BlockGetter level, final BlockPos pos, final CollisionContext ctx)
    {
        return Shapes.block();
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(final BlockPlaceContext context)
    {
        final BlockPos pos = context.getClickedPos();
        final BlockState state = defaultBlockState();

        for(Direction direction : UPDATE_SHAPE_ORDER)
        {
            if (direction != Direction.DOWN && direction != Direction.UP)
            {
                final BlockState relativeState = context.getLevel().getBlockState(pos.relative(direction));
                if (relativeState.getBlock() == ModBlocks.blockRack && !relativeState.getValue(VARIANT).isDoubleVariant())
                {
                    return state.setValue(VARIANT, RackType.EMPTYAIR).setValue(FACING, direction);
                }
            }
        }

        if (context.getPlayer() != null)
        {
            return defaultBlockState().setValue(FACING, context.getPlayer().getDirection().getOpposite());
        }
        return super.getStateForPlacement(context);
    }



    /**
     * Convert the BlockState into the correct metadata value.
     *
     * @deprecated (Remove this as soon as minecraft offers anything better).
     */
    @NotNull
    @Override
    @Deprecated
    public BlockState rotate(@NotNull final BlockState state, final Rotation rot)
    {
        return state.setValue(FACING, rot.rotate(state.getValue(FACING)));
    }

    /**
     * @deprecated (Remove this as soon as minecraft offers anything better).
     */
    @NotNull
    @Override
    @Deprecated
    public BlockState mirror(@NotNull final BlockState state, final Mirror mirrorIn)
    {
        return state.rotate(mirrorIn.getRotation(state.getValue(FACING)));
    }

    @Override
    @NotNull
    public BlockState updateShape(
      @NotNull final BlockState state,
      @NotNull final Direction dir,
      final BlockState state2,
      @NotNull final LevelAccessor level,
      @NotNull final BlockPos pos1,
      @NotNull final BlockPos pos2)
    {
        if (!dir.getAxis().isHorizontal()) return super.updateShape(state, dir, state2, level, pos1, pos2);
        final boolean doubleRack = state.getValue(VARIANT).isDoubleVariant();
        final boolean facingBack = state2.is(ModBlocks.blockRack) && state2.getValue(VARIANT).isDoubleVariant()
          && state2.getValue(FACING) == dir.getOpposite();
        if (doubleRack && dir == state.getValue(FACING) && !facingBack && level.getBlockEntity(pos1) instanceof TileEntityRack rack)
        {
            return state.setValue(VARIANT, rack.isEmpty() ? RackType.DEFAULT : RackType.FULL);
        }
        if (!doubleRack && facingBack && level.getBlockEntity(pos1) instanceof TileEntityRack rack
          && level.getBlockEntity(pos2) instanceof TileEntityRack other)
        {
            final RackType variant = state2.getValue(VARIANT) == RackType.EMPTYAIR
              ? (rack.isEmpty() && other.isEmpty() ? RackType.DEFAULTDOUBLE : RackType.FULLDOUBLE)
              : RackType.EMPTYAIR;
            return state.setValue(VARIANT, variant).setValue(FACING, dir);
        }
        return super.updateShape(state, dir, state2, level, pos1, pos2);
    }

    @Override
    public void onPlace(final BlockState state, final Level level, final BlockPos pos, final BlockState oldState, final boolean moving)
    {
        super.onPlace(state, level, pos, oldState, moving);
        if (!level.isClientSide && oldState.getBlock() != this)
        {
            level.scheduleTick(pos, this, 1);
        }
    }

    @Override
    public void tick(final BlockState state, final ServerLevel level, final BlockPos pos, final RandomSource random)
    {
        if (level.getBlockEntity(pos) instanceof TileEntityRack rack)
        {
            ContainerUpdateHooks.of(level).applyRackUpgrade(level, rack);
            if (state.getValue(VARIANT).isDoubleVariant()) normalizeDoubleRack(level, pos);
        }
    }

    /**
     * Visit the two existing maps without constructing a union of their keys. Pending NBT has no
     * block entity instance yet. Inspect only its block state and leave unpacking to the block tick.
     */
    public static void scheduleLoadedRacks(final ServerLevel level, final LevelChunk chunk)
    {
        if (!chunk.getBlockEntities().isEmpty())
        {
            for (final BlockEntity entity : chunk.getBlockEntities().values())
            {
                if (entity instanceof TileEntityRack && !entity.isRemoved() && entity.getBlockState().getBlock() instanceof BlockMinecoloniesRack block)
                    level.scheduleTick(entity.getBlockPos(), block, 1);
            }
        }
        if (!chunk.pendingBlockEntities.isEmpty())
        {
            for (final BlockPos pos : chunk.pendingBlockEntities.keySet())
            {
                if (chunk.getBlockState(pos).getBlock() instanceof BlockMinecoloniesRack block)
                    level.scheduleTick(pos, block, 1);
            }
        }
    }

    /**
     * Repair malformed mutual pairs without replacing either block entity or
     * changing its inventory, capacity or warehouse ownership. Valid pairs keep
     * their original visible half. Called after placement and once on chunk load.
     */
    public static void normalizeDoubleRack(final ServerLevel level, final BlockPos pos)
    {
        final BlockState state = level.getBlockState(pos);
        if (state.getBlock() != ModBlocks.blockRack || !state.getValue(VARIANT).isDoubleVariant())
        {
            return;
        }

        final BlockPos otherPos = pos.relative(state.getValue(FACING));
        // Never generate or synchronously load a neighboring chunk for this repair.
        if (level.getChunkSource().getChunkNow(otherPos.getX() >> 4, otherPos.getZ() >> 4) == null)
        {
            return;
        }
        final BlockState otherState = level.getBlockState(otherPos);
        if (otherState.getBlock() != ModBlocks.blockRack
              || !otherState.getValue(VARIANT).isDoubleVariant()
              || otherState.getValue(FACING) != state.getValue(FACING).getOpposite()
              || !(level.getBlockEntity(pos) instanceof TileEntityRack rack)
              || !(level.getBlockEntity(otherPos) instanceof TileEntityRack otherRack))
        {
            return;
        }

        final boolean hidden = state.getValue(VARIANT) == RackType.EMPTYAIR;
        final boolean otherHidden = otherState.getValue(VARIANT) == RackType.EMPTYAIR;
        final boolean ownerHere = hidden == otherHidden ? pos.compareTo(otherPos) < 0 : !hidden;
        final RackType ownerVariant = rack.isEmpty() && otherRack.isEmpty() ? RackType.DEFAULTDOUBLE : RackType.FULLDOUBLE;
        if (hidden != otherHidden && (ownerHere ? state : otherState).getValue(VARIANT) == ownerVariant) return;
        level.setBlockAndUpdate(pos, state.setValue(VARIANT, ownerHere ? ownerVariant : RackType.EMPTYAIR));
        level.setBlockAndUpdate(otherPos, otherState.setValue(VARIANT, ownerHere ? RackType.EMPTYAIR : ownerVariant));
        rack.invalidateCap();
        otherRack.invalidateCap();
    }

    @Override
    public void spawnAfterBreak(final BlockState state, final ServerLevel worldIn, final BlockPos pos, final ItemStack stack, final boolean p_222953_)
    {
        final BlockEntity tileentity = worldIn.getBlockEntity(pos);
        if (tileentity instanceof TileEntityRack)
        {
            final IItemHandler handler = ((AbstractTileEntityRack) tileentity).getInventory();
            InventoryUtils.dropItemHandler(handler, worldIn, pos.getX(), pos.getY(), pos.getZ());
        }
        super.spawnAfterBreak(state, worldIn, pos, stack, p_222953_);
    }

    @Override
    public InteractionResult use(
      final BlockState state,
      final Level worldIn,
      final BlockPos pos,
      final Player player,
      final InteractionHand hand,
      final BlockHitResult ray)
    {
        final IColony colony = IColonyManager.getInstance().getColonyByPosFromWorld(worldIn, pos);
        final BlockEntity tileEntity = worldIn.getBlockEntity(pos);

        if ((colony == null || colony.getPermissions().hasPermission(player, Action.ACCESS_HUTS))
              && tileEntity instanceof TileEntityRack)
        {
            final TileEntityRack rack = (TileEntityRack) tileEntity;
            if (!worldIn.isClientSide)
            {
                final AbstractTileEntityRack other = rack.getOtherChest();
                int size = rack.getInventory().getSlots();
                if (other != null)
                {
                    final IColony adjacent = IColonyManager.getInstance().getColonyByPosFromWorld(worldIn, other.getBlockPos());
                    if (adjacent != null && adjacent != colony && !adjacent.getPermissions().hasPermission(player, Action.ACCESS_HUTS))
                        return InteractionResult.FAIL;
                    size += other.getInventory().getSlots();
                }
                final int slots = size;
                NetworkHooks.openScreen((ServerPlayer) player, rack,
                  buf -> buf.writeBlockPos(pos).writeBlockPos(other == null ? BlockPos.ZERO : other.getBlockPos()).writeVarInt(slots));
            }
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.FAIL;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder)
    {
        builder.add(FACING, VARIANT);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(@NotNull final BlockPos blockPos, @NotNull final BlockState blockState)
    {
        return new TileEntityRack(blockPos, blockState);
    }

    @Override
    public List<ItemStack> getDrops(final BlockState state, final LootParams.Builder builder)
    {
        final List<ItemStack> drops = new ArrayList<>();
        drops.add(new ItemStack(this, 1));
        return drops;
    }

    @Override
    public void onRemove(BlockState state, @NotNull Level worldIn, @NotNull BlockPos pos, BlockState newState, boolean isMoving)
    {
        if (state.getBlock() != newState.getBlock())
        {
            BlockEntity tileEntity = worldIn.getBlockEntity(pos);
            if (tileEntity instanceof TileEntityRack)
            {
                TileEntityRack tileEntityRack = (TileEntityRack) tileEntity;
                InventoryUtils.dropItemHandler(tileEntityRack.getInventory(),
                  worldIn,
                  tileEntityRack.getBlockPos().getX(),
                  tileEntityRack.getBlockPos().getY(),
                  tileEntityRack.getBlockPos().getZ());
                worldIn.updateNeighbourForOutputSignal(pos, this);
            }

            super.onRemove(state, worldIn, pos, newState, isMoving);
        }
    }

    @Override
    public @NotNull Block getBlock()
    {
        return this;
    }

    @Override
    public @NotNull Collection<IMateriallyTexturedBlockComponent> getComponents()
    {
        return Collections.emptyList();
    }
}
