package com.minecolonies.fabric.gametest;

import com.minecolonies.coremod.colony.buildings.AbstractSchematicProvider;
import com.minecolonies.api.tileentities.TileEntityColonyBuilding;
import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.util.constant.NbtTagConstants;
import com.minecolonies.api.util.constant.Constants;
import com.minecolonies.api.colony.IColonyManager;
import com.ldtteam.structurize.blueprints.v1.BlueprintUtil;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.placement.StructurePlacer;
import com.ldtteam.structurize.placement.structure.CreativeStructureHandler;
import com.ldtteam.structurize.storage.ServerFutureProcessor;
import com.ldtteam.structurize.util.PlacementSettings;
import com.ldtteam.structurize.util.TickedWorldOperation;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FurnaceBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/** Covers the same structure access patterns used by builders, raid placement and client previews. */
public final class MineColoniesStructureGameTests implements FabricGameTest
{
    private static final String BATCH = "minecolonies_plans";
    private static final BlockPos ANCHOR = new BlockPos(1, 0, 0);
    private static final BlockPos FURNACE = new BlockPos(3, 1, 2);

    private static Blueprint plan()
    {
        final Blueprint plan = new Blueprint((short) 5, (short) 2, (short) 3);
        plan.addBlockState(ANCHOR, Blocks.STONE.defaultBlockState());
        plan.addBlockState(FURNACE, Blocks.FURNACE.defaultBlockState().setValue(FurnaceBlock.FACING, Direction.EAST));
        plan.addBlockState(BlockPos.ZERO, Blocks.STRUCTURE_VOID.defaultBlockState());
        plan.setCachePrimaryOffset(ANCHOR);
        final CompoundTag tile = new CompoundTag();
        tile.putInt("x", FURNACE.getX());
        tile.putInt("y", FURNACE.getY());
        tile.putInt("z", FURNACE.getZ());
        tile.putInt("BurnTime", 48);
        plan.getTileEntities()[1][2][3] = tile;
        return plan;
    }

    private static CompoundTag entity(final double x)
    {
        final ListTag pos = new ListTag();
        pos.add(DoubleTag.valueOf(x));
        pos.add(DoubleTag.valueOf(1.0D));
        pos.add(DoubleTag.valueOf(2.25D));
        final CompoundTag tag = new CompoundTag();
        tag.put("Pos", pos);
        return tag;
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = BATCH)
    public void terrainRoundTripRetainsOddRowsAndProtectsInventories(final GameTestHelper helper)
    {
        final var world = helper.getLevel();
        final BlockPos start = helper.absolutePos(new BlockPos(1, 2, 1));
        final BlockPos middle = start.offset(1, 0, 1);
        final BlockPos end = start.offset(2, 0, 2);
        world.setBlockAndUpdate(start, Blocks.STONE.defaultBlockState());
        world.setBlockAndUpdate(middle, Blocks.IRON_BLOCK.defaultBlockState());
        world.setBlockAndUpdate(end, Blocks.DIAMOND_BLOCK.defaultBlockState());
        final Blueprint snapshot = BlueprintUtil.captureTerrain(world, start, (short) 3, (short) 1, (short) 3, middle);
        helper.assertTrue(snapshot != null && snapshot.getEntities().length == 0, "Unexpected entity capture");
        final CompoundTag saved = BlueprintUtil.writeBlueprintToNBT(snapshot);
        final int[] raw = saved.getIntArray("blocks");
        helper.assertTrue(raw.length == 5 && raw[0] == 1 << 16 && raw[2] == 2 << 16 && raw[4] == 3 << 16,
          "Packed rows must share their boundary and pad the final half word");
        final Blueprint loaded = BlueprintUtil.readBlueprintFromNBT(saved);
        helper.assertTrue(loaded.getPrimaryBlockOffset().equals(middle.subtract(start)), "Lost the terrain restoration offset");
        for (final BlockPos pos : BlockPos.betweenClosed(start, end))
        {
            helper.assertTrue(loaded.getBlockState(pos.subtract(start)) == world.getBlockState(pos), "Changed block in saved terrain at " + pos);
        }
        world.setBlockAndUpdate(end, Blocks.CHEST.defaultBlockState());
        helper.assertTrue(BlueprintUtil.captureTerrain(world, start, (short) 3, (short) 1, (short) 3, middle) == null,
          "Raid may overwrite an inventory");
        world.setBlockAndUpdate(end, Blocks.BEDROCK.defaultBlockState());
        helper.assertTrue(BlueprintUtil.captureTerrain(world, start, (short) 3, (short) 1, (short) 3, middle) == null,
          "Raid may overwrite an unbreakable block");
        world.setBlockAndUpdate(end, Blocks.AIR.defaultBlockState());
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = BATCH)
    public void blueprintAccessFreezesCursorsAndObservesEdits(final GameTestHelper helper)
    {
        final Blueprint plan = plan();
        final CompoundTag a = entity(3.25D), b = entity(3.75D);
        plan.setEntities(new CompoundTag[] {a, null, entity(5.25D), b});
        final BlockPos.MutableBlockPos cursor = FURNACE.mutable();
        final var hidden = plan.getBluePrintPositionInfo(cursor, false);
        final var visible = plan.getBluePrintPositionInfo(cursor, true);
        cursor.set(BlockPos.ZERO);
        helper.assertTrue(visible.getPos().equals(FURNACE) && visible.getBlockInfo().getPos().equals(FURNACE)
            && hidden.getEntities().length == 0 && visible.getEntities().length == 2
            && visible.getEntities()[0] == a && visible.getEntities()[1] == b, "Lost entity order or retained the caller's mutable cursor");
        helper.assertTrue(plan.getCachedEntitiesAsMap().size() == 30 && plan.getBlockInfoAsMap().size() == 30
            && plan.getBlockInfoAsList().get(28).getPos().equals(FURNACE), "The public structure views changed order or shape");
        final CompoundTag moved = plan.getTileEntityData(new BlockPos(20, 12, 41), FURNACE);
        helper.assertTrue(moved.getInt("x") == 23 && moved.getInt("y") == 13 && moved.getInt("z") == 43
            && visible.getBlockInfo().getTileEntityData().getInt("x") == 3, "Positioning a block entity modified the source");
        plan.setEntities(new CompoundTag[] {b});
        helper.assertTrue(plan.getBluePrintPositionInfo(FURNACE, true).getEntities().length == 1
            && plan.getCachedEntitiesAsMap().get(FURNACE)[0] == b, "setEntities left stale entries");
        plan.addBlockState(ANCHOR, Blocks.GOLD_BLOCK.defaultBlockState());
        helper.assertTrue(plan.getBluePrintPositionInfo(ANCHOR, false).getBlockInfo().getState().is(Blocks.GOLD_BLOCK)
            && plan.getBlockInfoAsMap().get(ANCHOR).getState().is(Blocks.GOLD_BLOCK)
            && plan.getRawBlockState(BlockPos.ZERO.west()) == null && plan.getBlockInfo(new BlockPos(5, 0, 0)) == null,
          "Adding a block left cached state behind or aliased an out-of-bounds position");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = BATCH)
    public void successivePreviewTransformsMatchFreshPlacement(final GameTestHelper helper)
    {
        for (final Mirror before : Mirror.values())
        {
            for (final Rotation turn : Rotation.values())
            {
                for (final Mirror mirror : Mirror.values())
                {
                    for (final Rotation rotation : Rotation.values())
                    {
                        final Blueprint preview = plan();
                        preview.rotateWithMirror(turn, before, helper.getLevel());
                        preview.getBluePrintPositionInfo(preview.getPrimaryBlockOffset(), true);
                        preview.getBlockInfoAsMap();
                        preview.rotateWithMirror(rotation, mirror, helper.getLevel());
                        final Blueprint fresh = plan();
                        fresh.rotateWithMirror(rotation, mirror, helper.getLevel());
                        helper.assertTrue(preview.getSizeX() == fresh.getSizeX() && preview.getSizeZ() == fresh.getSizeZ()
                            && preview.getPrimaryBlockOffset().equals(fresh.getPrimaryBlockOffset()),
                          "Changed footprint or anchor after a second transform");
                        int voids = 0;
                        for (final var cell : fresh.getBlockInfoAsList())
                        {
                            final var actual = preview.getBluePrintPositionInfo(cell.getPos(), true).getBlockInfo();
                            helper.assertTrue(actual.equals(cell), "Preview and placed blocks diverged at " + cell.getPos()
                              + " going from " + before + "/" + turn + " to " + mirror + "/" + rotation);
                            if (actual.getState().is(Blocks.STRUCTURE_VOID)) ++voids;
                        }
                        helper.assertTrue(voids == 1, "A structure void turned into palette entry zero");
                    }
                }
            }
        }
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = BATCH)
    public void pendingPlansDoNotBlockEachOtherOrRunTwice(final GameTestHelper helper)
    {
        final var level = helper.getLevel();
        final CompletableFuture<Blueprint> slow = new CompletableFuture<>();
        final CompletableFuture<Blueprint> cancelled = new CompletableFuture<>();
        cancelled.cancel(false);
        final List<String> callbacks = new ArrayList<>();
        ServerFutureProcessor.queueBlueprint(new ServerFutureProcessor.BlueprintProcessingData(slow, level, bp -> callbacks.add("slow")));
        ServerFutureProcessor.queueBlueprint(new ServerFutureProcessor.BlueprintProcessingData(cancelled, level, bp -> callbacks.add("cancelled")));
        ServerFutureProcessor.queueBlueprint(new ServerFutureProcessor.BlueprintProcessingData(CompletableFuture.completedFuture(plan()), level, bp -> {
            callbacks.add("ready");
            ServerFutureProcessor.queueBlueprint(new ServerFutureProcessor.BlueprintProcessingData(CompletableFuture.completedFuture(bp), level,
              nested -> callbacks.add("nested")));
        }));
        helper.runAfterDelay(4, () -> {
            helper.assertTrue(callbacks.equals(List.of("ready", "nested")), "A slow or cancelled task interfered with ready plans");
            slow.complete(plan());
        });
        helper.runAfterDelay(8, () -> {
            helper.assertTrue(callbacks.equals(List.of("ready", "nested", "slow")) && !Thread.currentThread().isInterrupted(),
              "A structure callback was duplicated, lost or interrupted the server");
            helper.succeed();
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = BATCH)
    public void automaticStructuresSkipPlayerUndoHistory(final GameTestHelper helper)
    {
        final var handler = new CreativeStructureHandler(helper.getLevel(), helper.absolutePos(ANCHOR), plan(),
          new PlacementSettings(Mirror.NONE, Rotation.NONE), false);
        final StructurePlacer placer = new StructurePlacer(handler);
        final TickedWorldOperation automatic = new TickedWorldOperation(placer, null);
        final var player = helper.makeMockPlayer();
        final TickedWorldOperation manual = new TickedWorldOperation(placer, player);
        helper.assertTrue(automatic.getChangeStorage() == null && manual.getChangeStorage() != null
            && manual.getChangeStorage().getPlayerID().equals(player.getUUID()), "Wrong owner for structure undo metadata");
        final var nether = helper.getLevel().getServer().getLevel(Level.NETHER);
        if (nether != null) helper.assertTrue(!automatic.apply(nether), "Placed into another dimension");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_hut_refresh", timeoutTicks = 220)
    public void outdatedHutConsumesOneBlueprintAndRejectsStaleData(final GameTestHelper helper)
    {
        final var world = helper.getLevel();
        final BlockPos pos = helper.absolutePos(new BlockPos(2, 1, 2));
        helper.setBlock(new BlockPos(2, 1, 2), ModBlocks.blockHutBuilder);
        final var colony = IColonyManager.getInstance().createColony(world, pos, helper.makeMockServerPlayerInLevel(), "Refresh test", Constants.STORAGE_STYLE);
        final TileEntityColonyBuilding tile = (TileEntityColonyBuilding) world.getBlockEntity(pos);
        final String path = "fundamentals/builder1.blueprint";
        tile.setPackName(Constants.STORAGE_STYLE);
        tile.setBlueprintPath(path);
        tile.setSchematicName("builder1");
        final var building = (AbstractSchematicProvider) colony.getBuildingManager().addNewBuilding(tile, world);
        tile.setColony(colony);
        tile.setBuilding(building);
        building.setBuildingLevel(1);
        building.cachedRotation = -1;
        final var state = building.serializeNBT();
        helper.assertTrue(!state.contains(NbtTagConstants.TAG_ROTATION) && building.cachedRotation == -1, "Saving decoded an uncached blueprint");
        tile.setSchematicName("outdated");
        building.setTileEntity(tile);
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(!tile.isOutdated() && tile.getSchematicName().equals("builder1"),
          "Outdated hut never consumed its asynchronous blueprint")).thenExecute(() -> {
              helper.assertTrue(tile.getBlueprintPath().equals(path), "The hut lost its pack-relative path");
              tile.setSchematicName("local");
              building.onColonyTick(colony);
              building.onColonyTick(colony);
              helper.assertTrue(tile.getSchematicName().equals("local"), "Completed request applied more than once");
              tile.reactivate();
              tile.setBlueprintPath("fundamentals/builder2.blueprint");
          }).thenExecuteAfter(10, () -> helper.assertTrue(tile.getSchematicName().equals("local")
            && tile.getBlueprintPath().endsWith("builder2.blueprint"), "Stale blueprint overwrote a subsequent edit")).thenSucceed();
    }
}
