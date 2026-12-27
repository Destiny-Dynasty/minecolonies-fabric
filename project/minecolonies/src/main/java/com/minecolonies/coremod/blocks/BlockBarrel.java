package com.minecolonies.coremod.blocks;

import com.minecolonies.api.blocks.AbstractBlockBarrel;
import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.blocks.types.BarrelType;
import com.minecolonies.api.util.constant.Constants;
import com.minecolonies.coremod.tileentities.TileEntityBarrel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class BlockBarrel extends AbstractBlockBarrel<BlockBarrel> implements EntityBlock
{
    /**
     * The hardness this block has.
     */
    private static final float  BLOCK_HARDNESS = 5F;
    /**
     * This blocks name.
     */
    private static final String BLOCK_NAME     = "barrel_block";
    private static final VoxelShape SHAPE = Shapes.box(0, 0, 0, 1, 1.5, 1);
    /**
     * The resistance this block has.
     */
    private static final float  RESISTANCE     = 1F;

    public BlockBarrel()
    {
        super(Properties.of().mapColor(MapColor.WOOD).sound(SoundType.WOOD).strength(BLOCK_HARDNESS, RESISTANCE));
        this.registerDefaultState(this.defaultBlockState().setValue(AbstractBlockBarrel.FACING, Direction.NORTH).setValue(VARIANT, BarrelType.ZERO));
    }

    @Override
    public ResourceLocation getRegistryName()
    {
        return new ResourceLocation(Constants.MOD_ID, BLOCK_NAME);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder)
    {
        builder.add(AbstractBlockBarrel.FACING, VARIANT);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(@NotNull final BlockPos blockPos, @NotNull final BlockState blockState)
    {
        return new TileEntityBarrel(blockPos, blockState);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(final Level level, final BlockState state, final BlockEntityType<T> type)
    {
        // Vanilla refreshes the ticker on a change of barrel state.
        final BarrelType variant = state.getValue(VARIANT);
        if (level.isClientSide || variant != BarrelType.WORKING) return null;
        return (world, pos, block, entity) -> {
            if (entity instanceof TileEntityBarrel barrel) barrel.tick();
        };
    }

    @Override
    @NotNull
    public InteractionResult use(
      final BlockState state,
      final Level worldIn,
      final BlockPos pos,
      final Player player,
      final InteractionHand hand,
      final BlockHitResult ray)
    {
        if (!(worldIn.getBlockEntity(pos) instanceof TileEntityBarrel barrel)) return InteractionResult.PASS;
        final ItemStack stack = player.getItemInHand(hand);
        if (!barrel.isDone() && !TileEntityBarrel.isCompostable(stack)) return InteractionResult.PASS;
        if (!worldIn.isClientSide) barrel.useBarrel(player, stack, ray.getDirection());
        return InteractionResult.sidedSuccess(worldIn.isClientSide);
    }

    /** Completed barrels are static. Only clients near one need its ambient effect. */
    @Override
    public void animateTick(final BlockState state, final Level level, final BlockPos pos, final RandomSource random)
    {
        if (state.getValue(VARIANT) == BarrelType.DONE)
        {
            level.addParticle(ParticleTypes.HAPPY_VILLAGER, pos.getX() + 0.2 + 0.6 * random.nextDouble(), pos.getY() + 1.5,
              pos.getZ() + 0.2 + 0.6 * random.nextDouble(), 0, 0, 0);
        }
    }

    @NotNull
    @Override
    public VoxelShape getShape(final BlockState state, final BlockGetter worldIn, final BlockPos pos, final CollisionContext context)
    {
        return SHAPE;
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
        return state.setValue(AbstractBlockBarrel.FACING, rot.rotate(state.getValue(AbstractBlockBarrel.FACING)));
    }

    /**
     * @deprecated (Remove this as soon as minecraft offers anything better).
     */
    @NotNull
    @Override
    @Deprecated
    public BlockState mirror(@NotNull final BlockState state, final Mirror mirrorIn)
    {
        return state.rotate(mirrorIn.getRotation(state.getValue(AbstractBlockBarrel.FACING)));
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(final BlockPlaceContext context)
    {
        return super.getStateForPlacement(context).setValue(AbstractBlockBarrel.FACING, context.getHorizontalDirection());
    }

    @Override
    public boolean canSurvive(final BlockState state, final LevelReader worldIn, final BlockPos pos)
    {
        return !worldIn.isEmptyBlock(pos.below())
                 && worldIn.getBlockState(pos.below()).getBlock() != ModBlocks.blockBarrel;
    }
}
