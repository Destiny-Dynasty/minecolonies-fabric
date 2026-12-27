package com.minecolonies.fabric.gametest;

import net.minecraft.util.RandomSource;
import com.minecolonies.coremod.entity.ai.citizen.lumberjack.EntityAIWorkLumberjack;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import com.minecolonies.api.compatibility.CompatibilityManager;
import com.minecolonies.api.util.WorldUtil;
import net.minecraft.util.Tuple;
import net.minecraft.world.level.ChunkPos;
import com.minecolonies.coremod.blocks.decorative.BlockConstructionTape;
import com.minecolonies.coremod.entity.ai.citizen.builder.ConstructionTapeHelper;
import com.minecolonies.coremod.entity.ai.citizen.builder.PendingTapeRemovals;
import com.minecolonies.api.util.constant.BuildingConstants;
import com.minecolonies.coremod.colony.buildings.modules.MinerLevelManagementModule;
import com.minecolonies.coremod.entity.ai.citizen.miner.Node;
import com.minecolonies.coremod.entity.ai.citizen.miner.MinerLevel;
import com.minecolonies.api.util.Vec2i;
import com.minecolonies.coremod.colony.buildings.AbstractSchematicProvider;
import com.minecolonies.api.tileentities.TileEntityColonyBuilding;
import com.minecolonies.api.blocks.ModBlocks;
import net.minecraft.nbt.Tag;
import com.minecolonies.coremod.colony.colonyEvents.raidEvents.pirateEvent.ShipSize;
import com.minecolonies.coremod.colony.colonyEvents.raidEvents.pirateEvent.PirateRaidEvent;
import com.minecolonies.coremod.colony.colonyEvents.raidEvents.pirateEvent.ShipBasedRaiderUtils;
import com.minecolonies.coremod.colony.managers.EventManager;
import com.minecolonies.api.util.constant.NbtTagConstants;
import com.minecolonies.api.util.constant.Constants;
import com.minecolonies.api.colony.colonyEvents.EventStatus;
import com.minecolonies.api.colony.IColonyManager;
import com.ldtteam.structurize.storage.StructurePacks;
import com.ldtteam.structurize.blueprints.v1.BlueprintTagUtils;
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
    public void fungusReplacesOnlyOneWartAndPreservesOtherLoot(final GameTestHelper helper)
    {
        final var random = RandomSource.create(38281L);
        for (final var wart : List.of(Items.WARPED_WART_BLOCK, Items.NETHER_WART_BLOCK))
        {
            final List<ItemStack> drops = List.of(new ItemStack(Items.CRIMSON_STEM, 2), new ItemStack(wart, 4));
            final var fungus = wart == Items.WARPED_WART_BLOCK ? Items.WARPED_FUNGUS : Items.CRIMSON_FUNGUS;
            int converted = 0;
            for (int roll = 0; roll < 256; ++roll)
            {
                final List<ItemStack> result = EntityAIWorkLumberjack.replaceWartDrops(drops, random);
                helper.assertTrue(result.get(0) == drops.get(0) && drops.get(1).getCount() == 4, "A fungus roll changed the original loot");
                if (result == drops) continue;
                ++converted;
                helper.assertTrue(result.size() == 3 && result.get(1).is(wart) && result.get(1).getCount() == 3
                  && result.get(2).is(fungus) && result.get(2).getCount() == 1, "A fungus removed an unrelated drop or consumed a whole stack");
            }
            helper.assertTrue(converted > 0 && converted < 256, "Seed did not exercise both outcomes");
        }
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = BATCH)
    public void learnedSaplingsBelongToOneSave(final GameTestHelper helper)
    {
        final var manager = new CompatibilityManager();
        final var oak = Blocks.OAK_LEAVES.defaultBlockState();
        final var other = Blocks.FLOWERING_AZALEA_LEAVES.defaultBlockState();
        final var tree = new ItemStack(Items.OAK_SAPLING);
        manager.connectLeafToSapling(oak, tree);
        final CompoundTag before = new CompoundTag();
        manager.write(before);
        manager.connectLeafToSapling(other, tree);
        final CompoundTag after = new CompoundTag();
        manager.write(after);
        tree.shrink(1);
        manager.resetWorldData();
        helper.assertTrue(manager.getSaplingForLeaf(oak) == null && !before.equals(after), "World reset retained learned leaves or modified an old snapshot");
        manager.read(after);
        manager.read(before);
        helper.assertTrue(manager.getSaplingForLeaf(oak.setValue(LeavesBlock.DISTANCE, 1)).is(Items.OAK_SAPLING)
          && manager.getSaplingForLeaf(other).is(Items.OAK_SAPLING) && manager.getSaplingForLeaf(Blocks.BIRCH_LEAVES.defaultBlockState()) == null,
          "A shared sapling lost its second leaf variant or matched an unrelated tree");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = BATCH)
    public void constructionBorderVisitsCornersAndDefersUnloadedCleanup(final GameTestHelper helper)
    {
        final var world = helper.getLevel();
        final var center = helper.absolutePos(new BlockPos(3, 2, 3));
        final var bounds = new Tuple<>(center.offset(1, 2, 1), center.offset(-1, 0, -1));
        final BlockPos wet = center.north(2);
        for (int dx = -2; dx <= 2; ++dx)
        {
            for (int dz = -2; dz <= 2; ++dz)
            {
                world.setBlockAndUpdate(center.offset(dx, -1, dz), Blocks.STONE.defaultBlockState());
            }
        }
        world.setBlockAndUpdate(wet, Blocks.WATER.defaultBlockState());
        ConstructionTapeHelper.placeConstructionTape(bounds, world);
        for (int dx = -2; dx <= 2; ++dx)
        {
            for (int dz = -2; dz <= 2; ++dz)
            {
                final var state = world.getBlockState(center.offset(dx, 0, dz));
                final boolean border = Math.max(Math.abs(dx), Math.abs(dz)) == 2;
                helper.assertTrue(state.is(ModBlocks.blockConstructionTape) == border, "Incorrect perimeter at " + dx + "/" + dz);
                if (border) helper.assertTrue(state.getValue(BlockConstructionTape.CORNER) == (Math.abs(dx) == 2 && Math.abs(dz) == 2),
                  "Straight tape and corner swapped");
            }
        }
        helper.assertTrue(world.getBlockState(wet).getValue(BlockConstructionTape.WATERLOGGED), "Border lost its water");
        final var cleanup = new PendingTapeRemovals();
        cleanup.defer(wet, wet.getY() - 2, wet.getY() + 2);
        cleanup.defer(wet, wet.getY() - 2, wet.getY() + 2);
        final var stored = new CompoundTag();
        cleanup.write(stored);
        helper.assertTrue(stored.getLongArray("minecolonies:pending_tape").length == 2, "Duplicate removal survived");
        final var restored = new PendingTapeRemovals();
        restored.read(stored);
        restored.flush(world);
        helper.assertTrue(world.getBlockState(wet).is(ModBlocks.blockConstructionTape), "Pending tape removed before chunk notification");
        restored.onLoad(new ChunkPos(wet).toLong());
        restored.flush(world);
        restored.write(stored);
        helper.assertTrue(stored.isEmpty() && world.getBlockState(wet).is(Blocks.WATER), "Completed cleanup retained data or removed water");
        ConstructionTapeHelper.removeConstructionTape(bounds, world);
        for (final BlockPos pos : BlockPos.betweenClosed(center.offset(-2, 0, -2), center.offset(2, 0, 2)))
        {
            helper.assertTrue(!world.getBlockState(pos).is(ModBlocks.blockConstructionTape), "Left construction tape at " + pos);
        }
        final BlockPos far = center.east(1000000);
        helper.assertTrue(!WorldUtil.isBlockLoaded(world, far), "Unexpectedly loaded test chunk");
        ConstructionTapeHelper.removeTapeIfNecessary(world, far, ModBlocks.blockConstructionTape, far.getY(), far.getY() + 1);
        helper.assertTrue(!WorldUtil.isBlockLoaded(world, far) && ConstructionTapeHelper.firstValidPosition(far, world, 8) == null,
          "A border scan loaded a chunk");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = BATCH)
    public void savedMineSharesOpenNodesAndNeverReopensFinishedTunnels(final GameTestHelper helper)
    {
        final BlockPos site = helper.absolutePos(new BlockPos(2, 1, 2));
        final Vec2i center = new Vec2i(site.getX(), site.getZ());
        final Node shaft = new Node(center.getX(), center.getZ(), null);
        shaft.setStyle(Node.NodeType.SHAFT);
        shaft.setStatus(Node.NodeStatus.COMPLETED);
        final Node west = new Node(site.getX() - 7, site.getZ(), center);
        west.setStyle(Node.NodeType.TUNNEL);
        west.setStatus(Node.NodeStatus.IN_PROGRESS);
        west.setRot(2);
        final Node east = new Node(site.getX() + 7, site.getZ(), center);
        east.setStyle(Node.NodeType.TUNNEL);
        east.setStatus(Node.NodeStatus.COMPLETED);
        final ListTag nodes = new ListTag();
        for (final Node node : List.of(shaft, west, east))
        {
            final CompoundTag saved = new CompoundTag();
            node.write(saved);
            nodes.add(saved);
        }
        final CompoundTag layer = new CompoundTag();
        layer.putInt("Depth", site.getY());
        layer.putInt("LadderX", site.getX());
        layer.putInt("LadderZ", site.getZ());
        layer.put("Nodes", nodes);
        final ListTag queue = new ListTag();
        queue.add(nodes.getCompound(1).copy());
        queue.add(nodes.getCompound(1).copy());
        layer.put("OpenNodes", queue);
        final ListTag levels = new ListTag();
        levels.add(layer);
        final CompoundTag saved = new CompoundTag();
        saved.put(BuildingConstants.TAG_LEVELS, levels);
        saved.putInt(BuildingConstants.TAG_CURRENT_LEVEL, 1);
        saved.put(BuildingConstants.TAG_ACTIVE, nodes.getCompound(1).copy());
        saved.put(BuildingConstants.TAG_OLD, nodes.getCompound(2).copy());

        final var module = new MinerLevelManagementModule();
        final CompoundTag legacy = new CompoundTag();
        legacy.putInt(BuildingConstants.TAG_STARTING_LEVEL, 0);
        module.deserializeNBT(legacy);
        helper.assertTrue(!module.hasStartingLevelShaft(), "An old unstarted mine acquired a shaft target");
        module.setStartingLevelShaft(0);
        final CompoundTag atZero = new CompoundTag();
        module.serializeNBT(atZero);
        module.deserializeNBT(atZero);
        helper.assertTrue(module.hasStartingLevelShaft() && module.getStartingLevelShaft() == 0, "A shaft at Y=0 lost its target on restart");
        module.deserializeNBT(saved);
        module.deserializeNBT(saved);
        final MinerLevel mine = module.getCurrentLevel();
        helper.assertTrue(module.getNumberOfLevels() == 1 && mine != null, "Repeated load duplicated layers or kept an invalid selection");
        final Node active = module.getActiveNode();
        helper.assertTrue(active != null && active == mine.getOpenNode(shaft.getWestNodeCenter()) && active == mine.getRandomNode(null)
            && active.getRot().orElse(-1) == 2 && mine.getOpenNode(shaft.getEastNodeCenter()) == null, "Detached mine cursor or completed tunnel in the open queue");
        helper.assertTrue(shaft.getRandomNextNode(mine, 0) == active, "West was unreachable even as the only open direction");
        final CompoundTag roundTrip = new CompoundTag();
        module.serializeNBT(roundTrip);
        helper.assertTrue(roundTrip.contains(BuildingConstants.TAG_ACTIVE) && roundTrip.contains(BuildingConstants.TAG_OLD),
          "Loading the current tunnel discarded the previous tunnel");
        mine.closeNextNode(2, west, helper.getLevel());
        final Node finishedEast = mine.resolve(east);
        helper.assertTrue(mine.route(active, finishedEast).equals(List.of(mine.getLadderNode(), finishedEast))
                && mine.route(finishedEast, active).equals(List.of(mine.getLadderNode(), active))
                && mine.route(active, active).isEmpty() && mine.nearestCompleted(site.west(7)) == active,
          "A cross-shaft route skipped its fork or changed the current job");
        final var brokenA = new Node(site.getX(), site.getZ() + 7, new Vec2i(site.getX(), site.getZ() + 14));
        final var brokenB = new Node(site.getX(), site.getZ() + 14, new Vec2i(site.getX(), site.getZ() + 7));
        brokenA.setStatus(Node.NodeStatus.COMPLETED);
        brokenB.setStatus(Node.NodeStatus.COMPLETED);
        for (final Node broken : List.of(brokenA, brokenB))
        {
            broken.setStyle(Node.NodeType.TUNNEL);
            final CompoundTag record = new CompoundTag();
            broken.write(record);
            nodes.add(record);
        }
        final var cyclic = new MinerLevel(layer);
        helper.assertTrue(cyclic.route(cyclic.resolve(brokenA), cyclic.getLadderNode()).isEmpty(), "A cyclic branch produced waypoints");
        final int count = mine.getNumberOfNodes();
        mine.closeNextNode(2, west, helper.getLevel());
        helper.assertTrue(active.getStatus() == Node.NodeStatus.COMPLETED && mine.getOpenNode(shaft.getWestNodeCenter()) == null
            && mine.getNumberOfNodes() == count && module.getActiveNode() != active, "A detached close reopened or duplicated the tunnel");
        helper.succeed();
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
                        final BlockPos worldAnchor = new BlockPos(-30, 91, 15);
                        final var bounds = TileEntityColonyBuilding.Placement.of(worldAnchor, preview, rotation, mirror);
                        helper.assertTrue(preview.getRotation() == turn && preview.getMirror() == before, "Measuring a plan rotated the preview");
                        preview.rotateWithMirror(rotation, mirror, helper.getLevel());
                        final Blueprint fresh = plan();
                        fresh.rotateWithMirror(rotation, mirror, helper.getLevel());
                        final BlockPos first = worldAnchor.subtract(fresh.getPrimaryBlockOffset());
                        helper.assertTrue(bounds.min().equals(first) && bounds.max().equals(first.offset(fresh.getSizeX() - 1, fresh.getSizeY() - 1, fresh.getSizeZ() - 1)),
                          "Predicted footprint differs from full rotation: " + before + "/" + turn + " to " + mirror + "/" + rotation);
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
        final int[] failures = {0};
        ServerFutureProcessor.queueBlueprint(new ServerFutureProcessor.BlueprintProcessingData(cancelled, level, bp -> callbacks.add("cancelled")),
          () -> ++failures[0]);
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
            helper.assertTrue(failures[0] == 1, "Cancelled plan did not release its owner exactly once");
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

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = BATCH)
    public void shipWaterlineIncludesBothCornersAndHeadroom(final GameTestHelper helper)
    {
        final var level = helper.getLevel();
        final BlockPos from = helper.absolutePos(new BlockPos(1, 1, 1));
        final BlockPos to = from.offset(1, 0, 1);
        final List<java.util.function.Predicate<net.minecraft.world.level.block.state.BlockState>> allowed = List.of(s -> s.is(Blocks.ICE));
        helper.assertTrue(!ShipBasedRaiderUtils.isSurfaceAreaMostlyMaterial(allowed, level, from.getY(), from, from, 0.85),
          "A one-cell footprint was accepted without checking the material");
        for (final BlockPos pos : BlockPos.betweenClosed(from, to)) level.setBlockAndUpdate(pos, Blocks.ICE.defaultBlockState());
        level.setBlockAndUpdate(to, Blocks.STONE.defaultBlockState());
        helper.assertTrue(!ShipBasedRaiderUtils.isSurfaceAreaMostlyMaterial(allowed, level, from.getY(), from, to, 0.85)
            && ShipBasedRaiderUtils.isSurfaceAreaMostlyMaterial(allowed, level, from.getY(), to, from, 0.75),
          "Incorrect threshold for reversed or inclusive ship corners");
        level.setBlockAndUpdate(from.above(5), Blocks.STONE.defaultBlockState());
        helper.assertTrue(!ShipBasedRaiderUtils.isSurfaceAreaMostlyMaterial(allowed, level, from.getY(), from, to, 0.75),
          "Obstructed ship accepted");
        level.setBlockAndUpdate(from.above(5), Blocks.AIR.defaultBlockState());
        helper.succeed();
    }

    private static int backups(final EventManager manager)
    {
        final CompoundTag tag = new CompoundTag();
        manager.getStructureManager().writeToNBT(tag);
        return tag.getCompound("eventstructure_manager").getList(NbtTagConstants.TAG_SCHEMATIC_LIST, Tag.TAG_COMPOUND).size();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_ship_recovery", timeoutTicks = 360)
    public void orphanedShipAfterRestartRestoresTerrainOnce(final GameTestHelper helper)
    {
        final var world = helper.getLevel();
        final BlockPos hall = helper.absolutePos(new BlockPos(2, 1, 2));
        final var colony = IColonyManager.getInstance().createColony(world, hall, helper.makeMockServerPlayerInLevel(), "Ship test", Constants.DEFAULT_STYLE);
        final EventManager manager = new EventManager(colony);
        final PirateRaidEvent event = new PirateRaidEvent(colony);
        final BlockPos surface = new BlockPos(hall.getX(), world.getMinBuildHeight() + 144, hall.getZ());
        event.setSpawnPoint(surface);
        event.setShipSize(ShipSize.SMALL);
        event.setStatus(EventStatus.PREPARING);
        manager.addEvent(event);
        final Blueprint ship = StructurePacks.getBlueprint(Constants.STORAGE_STYLE, "decorations/ships/small_pirate_ship.blueprint");
        helper.assertTrue(ship != null, "Missing the bundled pirate ship");
        ship.rotateWithMirror(Rotation.CLOCKWISE_90, Mirror.NONE, world);
        final BlockPos marker = BlueprintTagUtils.getFirstPosForTag(ship, "normal");
        helper.assertTrue(marker != null, "Rotated ship lost its raider tag");
        final BlockPos spawner = surface.above(BlueprintTagUtils.getGroundAnchorOffset(ship, 4)).offset(marker);
        world.setBlockAndUpdate(spawner, Blocks.EMERALD_BLOCK.defaultBlockState());
        final EventManager recovered = new EventManager(colony);
        helper.startSequence().thenExecute(() -> {
            helper.assertTrue(manager.getStructureManager().spawnTemporaryStructure(ship, surface, event.getID()), "Ship was rejected");
            helper.assertTrue(!manager.getStructureManager().spawnTemporaryStructure(ship, surface, event.getID()), "Overlapping backup replaced original");
            event.onUpdate();
            helper.assertTrue(event.getStatus() == EventStatus.PREPARING && backups(manager) == 1, "Spawn reached WAITING before placement");
            final CompoundTag partial = new CompoundTag();
            manager.writeToNBT(partial);
            final EventManager interrupted = new EventManager(colony);
            interrupted.readFromNBT(partial);
            helper.assertTrue(interrupted.getEventByID(event.getID()).getStatus() == EventStatus.CANCELED && backups(interrupted) == 1,
              "Interrupted placement would overwrite its own backup after restart");
        }).thenWaitUntil(() -> helper.assertTrue(event.getStatus() == EventStatus.PROGRESSING && world.getBlockState(spawner).is(Blocks.SPAWNER),
          "Ship did not place its spawner"))
          .thenExecute(() -> {
              event.addSpawner(spawner);
              helper.assertTrue(event.serializeNBT().getInt("spawnerCount") == 1, "Duplicate callback counted the same spawner twice");
              event.setStatus(EventStatus.DONE);
              event.onFinish();
              manager.getEvents().remove(event.getID());
              final CompoundTag saved = new CompoundTag();
              manager.writeToNBT(saved);
              recovered.readFromNBT(saved.copy());
              recovered.onColonyTick(colony);
              recovered.getStructureManager().loadBackupForEvent(event.getID());
              helper.assertTrue(backups(recovered) == 1, "Disposed the backup before restoring any blocks");
          }).thenWaitUntil(() -> helper.assertTrue(backups(recovered) == 0, "Orphan cleanup never finished"))
          .thenExecute(() -> {
              helper.assertTrue(world.getBlockState(spawner).is(Blocks.EMERALD_BLOCK), "Lost the original terrain under the spawner");
              world.setBlockAndUpdate(spawner, Blocks.AIR.defaultBlockState());
          }).thenSucceed();
    }

    // GameTest runs ticks without a 50 ms delay. The shared structure reader runs in wall time.
    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_hut_refresh", timeoutTicks = 800)
    public void outdatedHutConsumesOneBlueprintAndRejectsStaleData(final GameTestHelper helper)
    {
        final var world = helper.getLevel();
        final BlockPos pos = helper.absolutePos(new BlockPos(2, 1, 2));
        helper.setBlock(new BlockPos(2, 1, 2), ModBlocks.blockHutBuilder);
        final var colony = IColonyManager.getInstance().createColony(world, pos, helper.makeMockServerPlayerInLevel(), "Refresh test", Constants.STORAGE_STYLE);
        final TileEntityColonyBuilding tile = (TileEntityColonyBuilding) world.getBlockEntity(pos);
        final String path = "fundamentals/builder1.blueprint";
        tile.setPackName(Constants.STORAGE_STYLE);
        tile.setBlueprintPath("fundamentals\\builder1");
        helper.assertTrue(path.equals(tile.getBlueprintPath()), "Anchor stem did not resolve to its blueprint");
        tile.setSchematicName("builder1");
        final var building = (AbstractSchematicProvider) colony.getBuildingManager().addNewBuilding(tile, world);
        tile.setColony(colony);
        tile.setBuilding(building);
        building.setBuildingLevel(1);
        building.cachedRotation = -1;
        building.setBlueprintPath("fundamentals/builder1");
        helper.assertTrue(path.equals(building.getBlueprintPath()), "Building stored an extensionless anchor");
        final var state = building.serializeNBT();
        helper.assertTrue(!state.contains(NbtTagConstants.TAG_ROTATION) && building.cachedRotation == -1, "Saving decoded an uncached blueprint");
        tile.setSchematicName("outdated");
        building.setTileEntity(tile);
        helper.assertTrue(tile.isRefreshingSchematic(), "No blueprint was requested when attaching an outdated hut");
        tile.setBlueprintPath("fundamentals/builder1");
        helper.assertTrue(tile.isRefreshingSchematic(), "Equivalent stem cancelled pending metadata");
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(!tile.isRefreshingSchematic(),
          "Asynchronous hut refresh did not finish at " + pos)).thenExecute(() -> {
              helper.assertTrue(!tile.isOutdated() && tile.getSchematicName().equals("builder1"),
                "Completed blueprint was not applied to the original hut");
              helper.assertTrue(tile.getBlueprintPath().equals(path), "The hut lost its pack-relative path");
              tile.setSchematicName("local");
              building.onColonyTick(colony);
              building.onColonyTick(colony);
              helper.assertTrue(tile.getSchematicName().equals("local"), "Completed request applied more than once");
              tile.reactivate();
              helper.assertTrue(tile.isRefreshingSchematic(), "Reactivation did not request a refresh");
              tile.setSchematicName("local-override");
              helper.assertTrue(!tile.isRefreshingSchematic(), "A local edit left an obsolete blueprint active");
              tile.setSchematicName("local");
              tile.reactivate();
              tile.setBlueprintPath("fundamentals/builder2.blueprint");
              helper.assertTrue(!tile.isRefreshingSchematic(), "Changing the path did not cancel the stale blueprint");
          }).thenExecuteAfter(10, () -> helper.assertTrue(tile.getSchematicName().equals("local")
            && tile.getBlueprintPath().endsWith("builder2.blueprint"), "Stale blueprint overwrote a subsequent edit")).thenSucceed();
    }
}
