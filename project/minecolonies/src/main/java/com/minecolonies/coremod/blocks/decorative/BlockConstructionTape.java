package com.minecolonies.coremod.blocks.decorative;

import net.minecraft.server.level.ServerLevel;
import com.minecolonies.api.util.WorldUtil;
import com.minecolonies.api.blocks.decorative.AbstractBlockMinecoloniesConstructionTape;
import com.minecolonies.api.util.constant.Constants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.Direction.Axis;

import net.minecraft.world.level.block.state.BlockBehaviour.Properties;

/**
 * This block is used as a border to show the size of the building. It also shows that the building is in the progress of being built.
 */
public class BlockConstructionTape extends AbstractBlockMinecoloniesConstructionTape<BlockConstructionTape>
{
    /**
     * This blocks name.
     */
    private static final String BLOCK_NAME = "blockconstructiontape";
    private static final Direction[] SIDES = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};

    /**
     * Constructor for the Construction Tape decoration.
     */
    public BlockConstructionTape()
    {
        super(Properties.of()
                .mapColor(MapColor.PLANT)
                .sound(SoundType.WOOD)
                .replaceable()
                .pushReaction(PushReaction.DESTROY)
                .ignitedByLava()
                .isRedstoneConductor((state, getter, pos) -> false)
                .forceSolidOff()
                .strength(0.0f).noCollission().noLootTable());

        this.shapes = makeShapes(2, 2, 16, 0, 16);

        this.registerDefaultState(this.defaultBlockState()
                .setValue(NORTH, false)
                .setValue(EAST, false)
                .setValue(SOUTH, false)
                .setValue(WEST, false)
                .setValue(FACING, Direction.NORTH)
                .setValue(WATERLOGGED, false)
                .setValue(CORNER, false)
        );
    }

    @Override
    public ResourceLocation getRegistryName()
    {
        return new ResourceLocation(Constants.MOD_ID, BLOCK_NAME);
    }

    @NotNull
    @Override
    public VoxelShape getShape(final BlockState state, final BlockGetter worldIn, final BlockPos pos, final CollisionContext context)
    {
        return super.getShape(state, worldIn, pos, context);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(final BlockPlaceContext context)
    {
        // Get the closest horizontal axis for the default orientation
        Direction[] faces = context.getNearestLookingDirections();

        return BlockConstructionTape.getPlacementState(
          super.getStateForPlacement(context),
          context.getLevel(),
          context.getClickedPos(),
          faces[0].get2DDataValue() >= 0 ? faces[0] : faces[1]
        );
    }

    @NotNull
    @Override
    public BlockState updateShape(
      @NotNull final BlockState stateIn,
      final Direction dir,
      final BlockState state,
      final LevelAccessor worldIn,
      @NotNull final BlockPos currentPos,
      final BlockPos pos)
    {
        if (stateIn.getValue(WATERLOGGED))
        {
            worldIn.scheduleTick(currentPos, Fluids.WATER, Fluids.WATER.getTickDelay(worldIn));
        }

        return BlockConstructionTape.getPlacementState(
          super.updateShape(stateIn, dir, state, worldIn, currentPos, pos), worldIn, currentPos, stateIn.getValue(FACING)
        );
    }

    /**
     * A static version of getStateForPlacement to allow helpers to interact with states
     *
     * @param state the block state to configure
     * @param world the world
     * @param pos   the position of the new state
     * @param face  the default direction of the tape when there are no connections
     * @return the configured state
     */
    public static BlockState getPlacementState(@Nullable BlockState state, BlockGetter world, BlockPos pos, Direction face)
    {
        if (state == null || !(state.getBlock() instanceof BlockConstructionTape)) return state;
        final int mask = connectionMask(world, pos, face, state.getValue(CORNER));
        return state.setValue(NORTH, (mask & bit(Direction.NORTH)) != 0)
                 .setValue(EAST, (mask & bit(Direction.EAST)) != 0)
                 .setValue(SOUTH, (mask & bit(Direction.SOUTH)) != 0)
                 .setValue(WEST, (mask & bit(Direction.WEST)) != 0)
                 .setValue(FACING, face)
                 .setValue(WATERLOGGED, world.getFluidState(pos).getType() == Fluids.WATER);
    }

    private static int bit(final Direction direction)
    {
        return 1 << direction.get2DDataValue();
    }

    private static int connectionMask(final BlockGetter world, final BlockPos pos, final Direction face, final boolean corner)
    {
        int mask = 0;
        final var cursor = pos.mutable();
        for (final Direction side : SIDES)
        {
            cursor.setWithOffset(pos, side);
            if (hasTape(world, pos, cursor)) mask |= bit(side);
        }
        final int count = Integer.bitCount(mask);
        if (corner && count < 2) return bit(face) | bit(face.getClockWise());
        if (count == 0)
        {
            return face.getAxis() == Axis.X ? bit(Direction.SOUTH) | bit(Direction.NORTH) : bit(Direction.EAST) | bit(Direction.WEST);
        }
        if (count == 1)
        {
            final Direction only = Direction.from2DDataValue(Integer.numberOfTrailingZeros(mask));
            return mask | bit(only.getOpposite());
        }
        if (count == 3)
        {
            final Direction stem = Direction.from2DDataValue(Integer.numberOfTrailingZeros(15 ^ mask)).getOpposite();
            if (canRemoveTStem(world, pos, stem)) mask &= ~bit(stem);
        }
        return mask;
    }

    public static List<Direction> getConnections(BlockGetter world, BlockPos pos, Direction face, boolean corner)
    {
        final int mask = connectionMask(world, pos, face, corner);
        final List<Direction> sides = new ArrayList<>(4);
        for (final Direction side : SIDES) if ((mask & bit(side)) != 0) sides.add(side);
        return sides;
    }

    protected static boolean canConnect(BlockGetter world, BlockPos pos, Direction face)
    {
        return hasTape(world, pos, pos.relative(face));
    }

    private static boolean hasTape(final BlockGetter world, final BlockPos pos, final BlockPos adjacent)
    {
        if (world instanceof ServerLevel level && ((pos.getX() >> 4) != (adjacent.getX() >> 4) || (pos.getZ() >> 4) != (adjacent.getZ() >> 4))
              && !WorldUtil.isBlockLoaded(level, adjacent)) return false;
        return world.getBlockState(adjacent).getBlock() instanceof BlockConstructionTape;
    }

    protected static boolean canRemoveTStem(BlockGetter world, BlockPos pos, Direction face)
    {
        final BlockState neighbor = world.getBlockState(pos.relative(face));
        if (!(neighbor.getBlock() instanceof BlockConstructionTape)) return false;
        switch (face)
        {
            case NORTH:
                return !neighbor.getValue(NORTH) && neighbor.getValue(EAST) && neighbor.getValue(WEST);
            case EAST:
                return !neighbor.getValue(EAST) && neighbor.getValue(NORTH) && neighbor.getValue(SOUTH);
            case SOUTH:
                return !neighbor.getValue(SOUTH) && neighbor.getValue(EAST) && neighbor.getValue(WEST);
            case WEST:
                return !neighbor.getValue(WEST) && neighbor.getValue(NORTH) && neighbor.getValue(SOUTH);
        }
        return false;
    }

    @Override
    public boolean propagatesSkylightDown(final BlockState state, @NotNull final BlockGetter reader, @NotNull final BlockPos pos)
    {
        return true;
    }

    @Override
    public void onLand(final Level worldIn, final BlockPos pos, final BlockState fallingState, final BlockState hitState, final FallingBlockEntity blockEntity)
    {
        worldIn.setBlockAndUpdate(pos, BlockConstructionTape.getPlacementState(
          fallingState, worldIn, pos, fallingState.getValue(FACING)
        ));
    }

    @Override
    protected void createBlockStateDefinition(final StateDefinition.Builder<Block, BlockState> builder)
    {
        builder.add(NORTH, EAST, SOUTH, WEST, FACING, CORNER, WATERLOGGED);
    }
}
