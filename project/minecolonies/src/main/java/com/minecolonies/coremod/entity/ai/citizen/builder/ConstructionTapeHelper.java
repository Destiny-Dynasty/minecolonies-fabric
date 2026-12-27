package com.minecolonies.coremod.entity.ai.citizen.builder;

import com.minecolonies.coremod.colony.workorders.AbstractWorkOrder;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.server.level.ServerLevel;
import com.minecolonies.fabric.capability.MinecoloniesColonySavedData;
import com.minecolonies.coremod.colony.buildings.AbstractSchematicProvider;
import com.minecolonies.api.util.WorldUtil;
import com.minecolonies.api.util.BlockPosUtil;
import com.minecolonies.api.tileentities.TileEntityColonyBuilding;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.IColony;
import com.ldtteam.structurize.storage.ServerFutureProcessor;
import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.workorders.IWorkOrder;
import com.minecolonies.coremod.MineColonies;
import com.minecolonies.coremod.blocks.decorative.BlockConstructionTape;
import com.minecolonies.coremod.util.ColonyUtils;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.core.Direction;
import net.minecraft.util.Tuple;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Helper class to place and remove constructionTapes from the buildings.
 */
public final class ConstructionTapeHelper
{
    public static final DirectionProperty FACING    = HorizontalDirectionalBlock.FACING;
    public static final BooleanProperty   CORNER    = BlockConstructionTape.CORNER;

    /**
     * Private Constructor to hide implicit one. Intentionally empty.
     */
    private ConstructionTapeHelper() {}

    public static void placeConstructionTape(@NotNull final IWorkOrder order, @NotNull final Level world)
    {
        final IColony colony = IColonyManager.getInstance().getIColony(world, order.getLocation());
        if (colony != null) placeConstructionTape(order, colony);
    }

    public static void removeConstructionTape(@NotNull final IWorkOrder order, @NotNull final Level world)
    {
        final IColony colony = IColonyManager.getInstance().getIColony(world, order.getLocation());
        if (colony != null) removeConstructionTape(order, colony);
    }

    public static void placeConstructionTape(@NotNull final IWorkOrder order, @NotNull final IColony colony)
    {
        if (MineColonies.getConfig().getServer().builderPlaceConstructionTape.get()) updateOrder(order, colony, true);
    }

    public static void removeConstructionTape(@NotNull final IWorkOrder order, @NotNull final IColony colony)
    {
        updateOrder(order, colony, false);
    }

    private static void updateOrder(final IWorkOrder order, final IColony colony, final boolean place)
    {
        if (!(colony.getWorld() instanceof ServerLevel world)) return;
        if (order instanceof AbstractWorkOrder local && local.getMeasuredBounds() != null)
        {
            updateTape(order, colony, place, world, local.getMeasuredBounds());
            return;
        }
        final var pending = order.getBlueprintFuture();
        if (pending == null) return;
        ServerFutureProcessor.queueBlueprint(new ServerFutureProcessor.BlueprintProcessingData(pending, world, plan -> {
            if (plan == null || colony.getWorld() != world) return;
            updateTape(order, colony, place, world, ColonyUtils.calculateCorners(order.getLocation(), world, plan, order.getRotation(), order.isMirrored()));
        }));
    }

    private static void updateTape(final IWorkOrder order, final IColony colony, final boolean place,
                                   final ServerLevel world, final Tuple<BlockPos, BlockPos> bounds)
    {
        if (place)
        {
            if (colony.getWorkManager().getWorkOrder(order.getID()) == order) placeConstructionTape(bounds, world);
            return;
        }
        for (final IWorkOrder live : colony.getWorkManager().getWorkOrders().values())
        {
            if (live.getLocation().equals(order.getLocation())) return;
        }
        removeConstructionTape(bounds, world);
    }

    public static void placeConstructionTape(@NotNull final IBuilding building, @NotNull final Level world)
    {
        final String pack = building.getStructurePack();
        final String path = building.getBlueprintPath();
        if (path == null || path.isEmpty() || pack == null || pack.isEmpty()) return;
        final BlockPos anchor = building.getPosition();
        final int level = building.getBuildingLevel();
        final boolean mirrored = building.isMirrored();
        final boolean built = building.isBuilt();
        final var plan = StructurePacks.getBlueprintFuture(pack, path);
        if (plan == null) return;
        ServerFutureProcessor.queueBlueprint(new ServerFutureProcessor.BlueprintProcessingData(plan, world, blueprint -> {
            if (blueprint == null || building.getColony().getWorld() != world || !WorldUtil.isBlockLoaded(world, anchor)
                  || building.getColony().getBuildingManager().getBuilding(anchor) != building
                  || level != building.getBuildingLevel() || mirrored != building.isMirrored() || built != building.isBuilt()
                  || !pack.equals(building.getStructurePack()) || !path.equals(building.getBlueprintPath())) return;
            final int rotation = TileEntityColonyBuilding.rotationFor(blueprint, world.getBlockState(anchor), mirrored);
            final var placement = TileEntityColonyBuilding.Placement.of(anchor, blueprint,
              BlockPosUtil.getRotationFromRotations(rotation < 0 ? building.getRotation() : rotation), mirrored ? Mirror.FRONT_BACK : Mirror.NONE);
            if (building instanceof AbstractSchematicProvider schematic) schematic.usePlacement(placement);
            else building.setCorners(placement.min(), placement.max());
            placeConstructionTape(new Tuple<>(placement.min(), placement.max()), world);
        }));
    }

    /** Visit each perimeter column once, including corners, even for reversed bounds. */
    public static void placeConstructionTape(final Tuple<BlockPos, BlockPos> corners, @NotNull final Level world)
    {
        if (!MineColonies.getConfig().getServer().builderPlaceConstructionTape.get()) return;
        final BlockPos lo = corners.getA();
        final BlockPos hi = corners.getB();
        final int minX = Math.min(lo.getX(), hi.getX()) - 1;
        final int maxX = Math.max(lo.getX(), hi.getX()) + 1;
        final int minZ = Math.min(lo.getZ(), hi.getZ()) - 1;
        final int maxZ = Math.max(lo.getZ(), hi.getZ()) + 1;
        final int y = Math.max(lo.getY(), hi.getY());
        final int height = y - Math.min(lo.getY(), hi.getY());
        final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        final PendingTapeRemovals pending = world instanceof ServerLevel level ? MinecoloniesColonySavedData.get(level).tape() : null;
        for (int x = minX; x <= maxX; ++x)
        {
            final boolean corner = x == minX || x == maxX;
            place(world, cursor.set(x, y, minZ), height, corner, x == minX ? Direction.EAST : Direction.SOUTH, pending);
            place(world, cursor.set(x, y, maxZ), height, corner, x == maxX ? Direction.WEST : Direction.NORTH, pending);
        }
        for (int z = minZ + 1; z < maxZ; ++z)
        {
            place(world, cursor.set(minX, y, z), height, false, Direction.EAST, pending);
            place(world, cursor.set(maxX, y, z), height, false, Direction.WEST, pending);
        }
    }

    private static void place(final Level world, final BlockPos column, final int height, final boolean corner, final Direction face,
      @Nullable final PendingTapeRemovals pending)
    {
        if (pending != null) pending.beforePlacement((ServerLevel) world, column);
        final BlockPos pos = firstValidPosition(column, world, height);
        if (pos == null) return;
        final var tape = ModBlocks.blockConstructionTape.defaultBlockState().setValue(CORNER, corner);
        world.setBlockAndUpdate(pos, BlockConstructionTape.getPlacementState(tape, world, pos, face));
    }

    @Nullable
    public static BlockPos firstValidPosition(@NotNull final BlockPos target, @NotNull final Level world, final int height)
    {
        if (!WorldUtil.isBlockLoaded(world, target)) return null;
        final int top = Math.min(world.getMaxBuildHeight() - 2, target.getY());
        final int min = Math.max(world.getMinBuildHeight(), target.getY() - height - 5);
        final BlockPos.MutableBlockPos cursor = target.mutable().setY(top + 1);
        BlockState above = world.getBlockState(cursor);
        for (int y = top; y >= min; --y)
        {
            final BlockState state = world.getBlockState(cursor.setY(y));
            if (state.canOcclude() && !above.canOcclude() && (above.canBeReplaced() || above.isAir())) return cursor.above();
            above = state;
        }
        return null;
    }

    public static void removeConstructionTape(final Tuple<BlockPos, BlockPos> corners, @NotNull final Level world)
    {
        final BlockPos lo = corners.getA();
        final BlockPos hi = corners.getB();
        final int minX = Math.min(lo.getX(), hi.getX()) - 1;
        final int maxX = Math.max(lo.getX(), hi.getX()) + 1;
        final int minZ = Math.min(lo.getZ(), hi.getZ()) - 1;
        final int maxZ = Math.max(lo.getZ(), hi.getZ()) + 1;
        final int minY = Math.min(lo.getY(), hi.getY()) - 5;
        final int maxY = Math.max(lo.getY(), hi.getY()) + 1;
        final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        final Block tape = ModBlocks.blockConstructionTape;
        for (int x = minX; x <= maxX; ++x)
        {
            removeTapeIfNecessary(world, cursor.set(x, 0, minZ), tape, minY, maxY);
            removeTapeIfNecessary(world, cursor.set(x, 0, maxZ), tape, minY, maxY);
        }
        for (int z = minZ + 1; z < maxZ; ++z)
        {
            removeTapeIfNecessary(world, cursor.set(minX, 0, z), tape, minY, maxY);
            removeTapeIfNecessary(world, cursor.set(maxX, 0, z), tape, minY, maxY);
        }
    }

    public static void removeTapeIfNecessary(@NotNull final Level world, @NotNull final BlockPos pos, @NotNull final Block tape,
      final int minHeight, final int maxHeight)
    {
        final int minY = Math.max(minHeight, world.getMinBuildHeight());
        final int maxY = Math.min(maxHeight, world.getMaxBuildHeight() - 1);
        if (minY > maxY) return;
        if (!WorldUtil.isBlockLoaded(world, pos))
        {
            if (world instanceof ServerLevel level && tape == ModBlocks.blockConstructionTape)
            {
                MinecoloniesColonySavedData.get(level).tape().defer(pos, minY, maxY);
            }
            return;
        }
        final BlockPos.MutableBlockPos cursor = pos.mutable();
        for (int y = minY; y <= maxY; ++y)
        {
            if (world.getBlockState(cursor.setY(y)).is(tape))
            {
                world.removeBlock(cursor.immutable(), false);
                break;
            }
        }
    }
}
