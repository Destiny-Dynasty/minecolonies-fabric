package com.minecolonies.fabric.gametest;

import net.minecraft.world.level.pathfinder.Node;
import com.minecolonies.api.entity.pathfinding.PathingStuckHandler;
import com.minecolonies.api.entity.pathfinding.AbstractAdvancedPathNavigate.RestrictionType;
import com.minecolonies.api.util.BlockPosUtil;
import com.ldtteam.domumornamentum.block.decorative.TimberFrameBlock;
import com.minecolonies.api.entity.pathfinding.PathResult;
import com.minecolonies.api.util.WorldUtil;
import com.minecolonies.api.util.Pond;
import com.minecolonies.api.util.Tuple;
import com.minecolonies.coremod.entity.pathfinding.pathjobs.PathJobFindWater;
import com.minecolonies.coremod.entity.ai.citizen.guard.RangedGuardPathing;
import com.minecolonies.coremod.entity.pathfinding.CachingBlockLookup;
import com.minecolonies.coremod.entity.pathfinding.PathPointExtended;
import com.minecolonies.coremod.entity.pathfinding.pathjobs.PathJobMoveAwayFromLocation;
import com.minecolonies.coremod.entity.pathfinding.ChunkCache;
import com.minecolonies.coremod.entity.pathfinding.MNode;
import com.minecolonies.coremod.entity.pathfinding.MinecoloniesAdvancedPathNavigate;
import com.minecolonies.coremod.entity.pathfinding.pathjobs.AbstractPathJob;
import com.minecolonies.coremod.entity.pathfinding.pathjobs.PathJobCanSee;
import com.minecolonies.coremod.entity.pathfinding.pathjobs.PathJobMoveToLocation;
import com.minecolonies.coremod.entity.pathfinding.pathjobs.PathJobRandomPos;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.pathfinder.Path;

import java.util.Collection;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/** Regression probes for path origins above lower, independently walkable floors. */
public final class MineColoniesPathStartGameTests implements FabricGameTest
{
    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_navigation")
    public void mixedWaypointsRetainProgressAndRoadSpeed(final GameTestHelper helper)
    {
        clearColumn(helper);
        final Villager mob = mobAt(helper, 1.75D, 1.0D, 1.75D);
        final BlockPos at = mob.blockPosition();
        final var level = helper.getLevel();
        level.setBlockAndUpdate(at.below(), Blocks.STONE_BRICKS.defaultBlockState());
        mob.setOnGround(true);
        final var nav = new MinecoloniesAdvancedPathNavigate(mob, level);
        final PathPointExtended first = new PathPointExtended(at.west());
        final PathPointExtended last = new PathPointExtended(at.east(2));
        final BlockPos mid = at.east();
        final Path route = new Path(List.of(first, new Node(mid.getX(), mid.getY(), mid.getZ()), last), at.east(2), true);
        route.setNextNodeIndex(1);
        helper.assertTrue(nav.moveTo(route, 0.8), "Could not accept a mixed route");
        nav.tick();
        helper.assertTrue(nav.getPath().getNextNodeIndex() == 1 && nav.getPath().getNode(2) == last
            && nav.getPath().getNode(1) instanceof PathPointExtended && mob.getMoveControl().getWantedX() == mid.getX() + 0.5,
          "Lost a waypoint when converting part of a route");
        helper.assertTrue(Math.abs(mob.getMoveControl().getSpeedModifier() - 1.04) < 1.0e-6,
          "Road speed read the next block or was overwritten before reaching move control");
        level.setBlockAndUpdate(at.below(), Blocks.STONE.defaultBlockState());
        nav.tick();
        helper.assertTrue(mob.getMoveControl().getSpeedModifier() == 0.8, "Road speed leaked onto ordinary ground");
        final var attribute = mob.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
        attribute.setBaseValue(0.4);
        mob.tickCount = 7;
        mob.getMoveControl().tick();
        helper.assertTrue(Math.abs(mob.getSpeed() - 0.32) < 1.0e-5, "Movement used a stale attribute after a change");
        nav.stop();
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_navigation")
    public void swimmerKeepsFirstBankNodeAndBaseSpeed(final GameTestHelper helper)
    {
        clearColumn(helper);
        class Swimmer extends Villager
        {
            boolean swimming;
            Swimmer(final ServerLevel level) { super(EntityType.VILLAGER, level); }
            @Override public boolean isInWater() { return swimming; }
        }
        final var mob = new Swimmer(helper.getLevel());
        final BlockPos at = helper.absolutePos(new BlockPos(1, 1, 2));
        mob.setPos(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        mob.swimming = true;
        final var nav = new MinecoloniesAdvancedPathNavigate(mob, helper.getLevel());
        nav.setSwimSpeedFactor(1.5);
        final BlockPos bank = at.east().above();
        final var route = new Path(List.of(new PathPointExtended(at), new PathPointExtended(bank),
          new PathPointExtended(bank.east())), bank.east(), true);
        route.setNextNodeIndex(1);
        helper.assertTrue(nav.moveTo(route, 0.9), "Swimming route was rejected");
        nav.tick();
        helper.assertTrue(nav.getPath().getNextNodeIndex() == 1 && mob.getMoveControl().getWantedX() == bank.getX() + 0.5
            && Math.abs(mob.getMoveControl().getSpeedModifier() - 1.35) < 1e-6,
          "Swimmer skipped the bank on a height change or lost the swim modifier");
        mob.swimming = false;
        nav.tick();
        helper.assertTrue(nav.getSpeedFactor() == 0.9 && mob.getMoveControl().getSpeedModifier() == 0.9,
          "Swim multiplier persisted on dry land");
        mob.setPos(bank.getX() + 1.5, bank.getY(), bank.getZ() + 0.5);
        nav.tick();
        helper.assertTrue(nav.isDone(), "Walking failed to complete the final waypoint");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_navigation", timeoutTicks = 120)
    public void changedOrderSupersedesPendingRoute(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        for (int x = 0; x < 4; ++x) helper.setBlock(new BlockPos(x, 0, 1), Blocks.STONE);
        final Villager mob = mobAt(helper, 1.5D, 1.0D, 1.5D);
        final MinecoloniesAdvancedPathNavigate nav = new MinecoloniesAdvancedPathNavigate(mob, level);
        final BlockPos start = mob.blockPosition();
        final BlockPos end = start.west();
        final AtomicReference<PathResult<AbstractPathJob>> replacement = new AtomicReference<>();
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(WorldUtil.isEntityBlockLoaded(level, start), "Waiting for route terrain"))
          .thenExecute(() ->
          {
              final PathResult<AbstractPathJob> first = nav.moveToXYZ(start.getX() + 2, start.getY(), start.getZ(), 1.0D);
              final PathResult<AbstractPathJob> same = nav.moveToXYZ(start.getX() + 2, start.getY(), start.getZ(), 1.3D);
              helper.assertTrue(first != null && first == same && nav.getSpeedFactor() == 1.3D, "Same goal must update speed without requeueing");
              replacement.set(nav.moveToXYZ(end.getX(), end.getY(), end.getZ(), 1.0D));
              helper.assertTrue(replacement.get() != first && first.isCancelled() && end.equals(nav.getDestination()),
                "A changed goal must supersede an in-flight order");
          }).thenWaitUntil(() -> helper.assertTrue(replacement.get().isPathReachingDestination(), "New order did not reach the new target"))
          .thenExecute(() ->
          {
              helper.assertTrue(replacement.get().getPath().getTarget().equals(end), "Path belongs to the superseded target");
              nav.stop();
          }).thenSucceed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_navigation")
    public void fastMovementAndRailExitRespectTheActualWaypoint(final GameTestHelper helper)
    {
        final Villager mob = mobAt(helper, 2.5D, 1.0D, 1.5D);
        final BlockPos at = mob.blockPosition();
        final PathPointExtended last = new PathPointExtended(at.east());
        final Path test = new Path(List.of(new PathPointExtended(at.west(2)), new PathPointExtended(at.west()),
          new PathPointExtended(at), last), at.east(), true);
        class Navigation extends MinecoloniesAdvancedPathNavigate
        {
            Navigation(final Villager entity) { super(entity, entity.level()); }
            void follow(final Path route) { path = route; followThePath(); }
            void checkVehicle() { canUpdatePath(); }
        }
        final Navigation nav = new Navigation(mob);
        nav.follow(test);
        helper.assertTrue(test.getNextNodeIndex() == 3, "Fast citizen was steered back to a point it already passed");
        test.setNextNodeIndex(0);
        ((PathPointExtended) test.getNode(0)).setOnRails(true);
        nav.follow(test);
        helper.assertTrue(test.getNextNodeIndex() == 0, "Lookahead skipped a rail transition");
        last.setRailsExit();
        test.setNextNodeIndex(3);
        final var vehicle = EntityType.MINECART.create(helper.getLevel());
        helper.assertTrue(vehicle != null && mob.startRiding(vehicle, true), "Cannot mount vanilla test cart");
        nav.checkVehicle();
        helper.assertTrue(!mob.isPassenger() && !vehicle.isRemoved(), "Rail exit must not delete a player's cart");
        nav.stop();
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_navigation", timeoutTicks = 120)
    public void rangedRetreatStartsAtTheGuardWithIsolatedCosts(final GameTestHelper helper)
    {
        for (int x = 0; x < 4; ++x) helper.setBlock(new BlockPos(x, 0, 1), Blocks.STONE);
        final Villager guard = mobAt(helper, 1.5, 1.0, 1.5);
        final Villager enemy = mobAt(helper, 2.5, 1.0, 1.5);
        final MinecoloniesAdvancedPathNavigate nav = new MinecoloniesAdvancedPathNavigate(guard, guard.level());
        final double original = nav.getPathingOptions().jumpCost;
        final BlockPos origin = guard.blockPosition();
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(WorldUtil.isEntityBlockLoaded(helper.getLevel(), origin), "Waiting for combat terrain"))
          .thenExecute(() ->
          {
              for (final int distance : new int[] {7, 12})
              {
                  final PathResult<AbstractPathJob> result = RangedGuardPathing.move(nav, enemy, origin, distance, 1.0);
                  helper.assertTrue(result != null && result.getJob() instanceof PathJobMoveAwayFromLocation
                    && result.getJob().getStart().equals(origin), "Ranged retreat started at the enemy");
                  helper.assertTrue(result.getJob().getPathingOptions().jumpCost == 0.01 && nav.getPathingOptions().jumpCost == original,
                    "Combat movement settings leaked to civilian navigation");
                  nav.stop();
              }
          }).thenSucceed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_navigation", timeoutTicks = 120)
    public void hazardsAreNotValidLandingCells(final GameTestHelper helper)
    {
        final BlockPos start = helper.absolutePos(new BlockPos(1, 3, 1));
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(WorldUtil.isEntityBlockLoaded(helper.getLevel(), start), "Waiting for terrain"))
          .thenExecute(() ->
          {
              final ServerLevel level = helper.getLevel();
              level.setBlock(start.below(), Blocks.STONE.defaultBlockState(), 2);
              level.setBlock(start.west().below(), Blocks.STONE.defaultBlockState(), 2);
              level.setBlock(start.west(), Blocks.LAVA.defaultBlockState(), 2);
              level.setBlock(start.east().below(2), Blocks.LAVA.defaultBlockState(), 2);
              level.setBlock(start.south().below(2), Blocks.WATER.defaultBlockState(), 2);
              level.setBlock(start.north().below(), Blocks.MAGMA_BLOCK.defaultBlockState(), 2);
              final int[] heights = new int[5];
              new PathJobMoveToLocation(level, start, start, 4, null)
              {
                  @Override
                  protected Path search()
                  {
                      final MNode origin = new MNode(start, 0);
                      getPathingOptions().setCanSwim(true);
                      heights[0] = getGroundHeight(origin, start.west());
                      heights[1] = getGroundHeight(origin, start.east());
                      heights[2] = getGroundHeight(origin, start.north());
                      heights[3] = getGroundHeight(origin, start.south());
                      getPathingOptions().setCanSwim(false);
                      heights[4] = getGroundHeight(origin, start.south());
                      return null;
                  }
              }.call();
              helper.assertTrue(heights[0] < -256 && heights[1] < -256 && heights[2] < -256,
                "Shallow lava, lava drops or magma were considered safe even in a deep world");
              helper.assertTrue(heights[3] == start.getY() - 1 && heights[4] < -256, "Water landing ignored swimming ability");
          }).thenSucceed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_navigation", timeoutTicks = 120)
    public void rangedSightUsesTheTargetCapturedWithTheOrder(final GameTestHelper helper)
    {
        for (int x = 0; x < 4; ++x) helper.setBlock(new BlockPos(x, 0, 1), Blocks.STONE);
        final Villager guard = mobAt(helper, 1.5, 1, 1.5);
        final Villager target = mobAt(helper, 2.5, 1, 1.5);
        final BlockPos start = guard.blockPosition();
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(WorldUtil.isEntityBlockLoaded(helper.getLevel(), start), "Waiting for combat terrain"))
          .thenExecute(() ->
          {
              final PathJobCanSee job = new PathJobCanSee(guard, target, helper.getLevel(), target.blockPosition(), 6);
              helper.setBlock(new BlockPos(1, 2, 2), Blocks.STONE);
              target.setPos(guard.getX(), guard.getY(), guard.getZ() + 2);
              final Path captured = job.call();
              final Path blocked = new PathJobCanSee(guard, target, helper.getLevel(), target.blockPosition(), 6).call();
              helper.assertTrue(captured != null && captured.canReach() && captured.getNodeCount() == 1,
                "Worker read the target's live position after dispatch");
              helper.assertTrue(blocked != null && (!blocked.canReach() || blocked.getNodeCount() > 1),
                "New order ignored the obstruction in the target's new direction");
          }).thenSucceed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_pond", timeoutTicks = 120)
    public void fishingRequiresConnectedWaterAndADifferentBank(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos water = helper.absolutePos(new BlockPos(3, 1, 3));
        final BlockPos bank = water.west().above();
        final BlockPos from = bank.west();
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(WorldUtil.isEntityBlockLoaded(level, water.east(6))
          && WorldUtil.isEntityBlockLoaded(level, from), "Waiting for fishing area")).thenExecute(() ->
        {
            for (final Direction dir : List.of(Direction.EAST, Direction.WEST, Direction.NORTH, Direction.SOUTH))
            {
                final BlockPos center = water.relative(dir, 2);
                final Direction side = dir.getClockWise();
                for (int i = 0; i <= 6; ++i) level.setBlock(water.relative(dir, i), Blocks.WATER.defaultBlockState(), 2);
                for (int i = -2; i <= 2; ++i) level.setBlock(center.relative(side, i), Blocks.WATER.defaultBlockState(), 2);
                helper.assertTrue(Pond.checkWater(level, water, 6, 2), "Connected pool rejected on " + dir);
                level.setBlock(water.relative(dir, 4), Blocks.STONE.defaultBlockState(), 2);
                helper.assertTrue(!Pond.checkWater(level, water, 6, 2), "Cast crossed land on " + dir);
                level.setBlock(water.relative(dir, 4), Blocks.WATER.defaultBlockState(), 2);
                level.setBlock(center.relative(side, 1), Blocks.STONE.defaultBlockState(), 2);
                helper.assertTrue(!Pond.checkWater(level, water, 6, 2), "Lateral gap ignored on " + dir);
                level.setBlock(center.relative(side, 1), Blocks.WATER.defaultBlockState(), 2);
                if (dir == Direction.EAST)
                {
                    class Probe extends PathJobFindWater
                    {
                        Probe(final List<Tuple<BlockPos, BlockPos>> known) { super(level, from, bank, 12, known, null); }
                        boolean accept() { return isAtDestination(new MNode(new MNode(from, 0), bank, 1, 0, 1)); }
                    }
                    final Probe first = new Probe(List.of());
                    helper.assertTrue(first.accept() && water.equals(first.getResult().pond) && bank.equals(first.getResult().parent),
                      "Fisher did not retain the casting position and bank");
                    final Probe known = new Probe(List.of(new Tuple<>(water, bank)));
                    helper.assertTrue(!known.accept() && known.getResult().pond == null, "Previously visited bank accepted as a new one");
                }
                for (int i = 0; i <= 6; ++i) level.setBlock(water.relative(dir, i), Blocks.AIR.defaultBlockState(), 2);
                for (int i = -2; i <= 2; ++i) level.setBlock(center.relative(side, i), Blocks.AIR.defaultBlockState(), 2);
            }
        }).thenSucceed();
    }

    @GameTestGenerator
    public Collection<TestFunction> pathStartTests()
    {
        return List.of(
          test("domum_floor", helper -> upperFloor(helper, BuiltInRegistries.BLOCK.stream()
            .filter(TimberFrameBlock.class::isInstance).findFirst().orElseThrow().defaultBlockState(), 6.0D)),
          test("glass_floor", helper -> upperFloor(helper, Blocks.GLASS.defaultBlockState(), 6.0D)),
          test("top_slab", helper -> upperFloor(helper, Blocks.OAK_SLAB.defaultBlockState()
            .setValue(BlockStateProperties.SLAB_TYPE, SlabType.TOP), 6.0D)),
          test("bottom_slab", helper -> upperFloor(helper, Blocks.OAK_SLAB.defaultBlockState(), 5.5D)),
          test("stairs", helper -> upperFloor(helper, Blocks.OAK_STAIRS.defaultBlockState(), 6.0D)),
          test("closed_trapdoor", helper -> upperFloor(helper, Blocks.OAK_TRAPDOOR.defaultBlockState()
            .setValue(BlockStateProperties.HALF, Half.TOP), 6.0D)),
          test("carpet", helper -> upperFloor(helper, Blocks.WHITE_CARPET.defaultBlockState(), 5.0625D)),
          test("platform_edge", MineColoniesPathStartGameTests::platformEdge),
          test("grounded_door", MineColoniesPathStartGameTests::groundedDoor),
          test("unobstructed_fall", MineColoniesPathStartGameTests::unobstructedFall));
    }

    private static TestFunction test(final String name, final Consumer<GameTestHelper> probe)
    {
        return new TestFunction("minecolonies_path_start", "path_start_" + name,
          FabricGameTest.EMPTY_STRUCTURE, 40, 0, true, probe);
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_navigation")
    public void searchRingsAreSymmetricAndStopAtWorldLimits(final GameTestHelper helper)
    {
        final ServerLevel world = helper.getLevel();
        final BlockPos center = new BlockPos(-20, world.getMaxBuildHeight() - 1, -40);
        final var visited = new java.util.HashSet<BlockPos>();
        final BlockPos none = BlockPosUtil.findAround(world, center, 2, 3, (level, pos) ->
        {
            helper.assertTrue(!world.isOutsideBuildHeight(pos) && visited.add(pos.immutable()), "Duplicate or invalid search position " + pos);
            return false;
        });
        helper.assertTrue(none == null && visited.size() == 3 * 7 * 7 && visited.contains(center.offset(3, -2, 3)),
          "Omitted a corner or stopped after reaching the build ceiling");
        final BlockPos found = BlockPosUtil.findAround(world, center, 3, 0, (level, pos) -> pos.equals(center.below(3)));
        helper.assertTrue(found != null && found.equals(center.below(3)) && found == found.immutable(), "Vertical scan missed its target or leaked the cursor");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_navigation")
    public void finishedPathsDoNotIndexPastTheLastNodeDuringRecovery(final GameTestHelper helper)
    {
        final Villager mob = mobAt(helper, 1.5, 1, 1.5);
        final BlockPos goal = mob.blockPosition().east(8);
        final Path finished = new Path(List.of(new Node(goal.getX(), goal.getY(), goal.getZ())), goal, true);
        finished.advance();
        final int[] moves = {0};
        final MinecoloniesAdvancedPathNavigate nav = new MinecoloniesAdvancedPathNavigate(mob, helper.getLevel())
        {
            @Override public Path getPath() { return finished; }
            @Override public BlockPos getDestination() { return goal; }
            @Override public BlockPos getDesiredPos() { return null; }
            @Override public void stop() { }
            @Override public PathResult<AbstractPathJob> moveAwayFromXYZ(final BlockPos start, final double range, final double speed, final boolean safe)
            {
                ++moves[0];
                return null;
            }
        };
        final PathingStuckHandler recovery = PathingStuckHandler.createStuckHandler().withDelayBeforeStuckActions(1);
        for (int i = 0; i < 240; i++) recovery.checkStuck(nav);
        helper.assertTrue(moves[0] == 1, "Finished paths must permit one controlled recovery");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_navigation", timeoutTicks = 120)
    public void shortIndoorWalksStayInsideTheRoom(final GameTestHelper helper)
    {
        for (int x = 1; x <= 3; x++)
        {
            for (int z = 1; z <= 3; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
                helper.setBlock(new BlockPos(x, 1, z), Blocks.AIR);
                helper.setBlock(new BlockPos(x, 2, z), Blocks.AIR);
            }
        }
        final ServerLevel world = helper.getLevel();
        final BlockPos start = helper.absolutePos(new BlockPos(2, 1, 2));
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(WorldUtil.isEntityBlockLoaded(world, start), "Waiting for room"))
          .thenExecute(() ->
          {
              for (int i = 0; i < 16; ++i)
              {
                  final PathJobRandomPos job = new PathJobRandomPos(world, start, 10, 12, null,
                    start.offset(1, 0, 1), start.offset(-1, 0, -1), RestrictionType.XYZ);
                  final Path route = job.call();
                  helper.assertTrue(route != null && route.canReach() && route.getNodeCount() > 1
                    && job.isInRestrictedArea(route.getEndNode().asBlockPos()), "No valid short walk in an open 3x3 room");
              }
          }).thenSucceed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_navigation")
    public void wanderingOrdersRespectBoundsAndSpeedChanges(final GameTestHelper helper)
    {
        final Villager mob = mobAt(helper, 1.5, 1, 1.5);
        final MinecoloniesAdvancedPathNavigate nav = new MinecoloniesAdvancedPathNavigate(mob, helper.getLevel());
        final BlockPos center = mob.blockPosition();
        final BlockPos.MutableBlockPos corner = center.east(3).mutable();
        final var room = new net.minecraft.util.Tuple<BlockPos, BlockPos>(center.west(3), corner);
        final var free = nav.moveToRandomPos(5, 0.6);
        final var first = nav.moveToRandomPos(5, 0.7, room, RestrictionType.XYZ, false);
        helper.assertTrue(free.isCancelled() && first != free, "Free roaming escaped the room");
        helper.assertTrue(nav.moveToRandomPos(5, 0.9, room, RestrictionType.XYZ, false) == first && nav.getSpeedFactor() == 0.9,
          "Repeated order was not coalesced or speed did not change");
        corner.move(Direction.EAST);
        final var larger = nav.moveToRandomPos(5, 0.9, room, RestrictionType.XYZ, false);
        helper.assertTrue(first.isCancelled() && first != larger, "Held a mutable room corner");
        final var doors = nav.moveToRandomPos(5, 0.9, room, RestrictionType.XYZ, true);
        helper.assertTrue(larger.isCancelled() && doors != larger, "Ignored door priorities");
        final var around = nav.moveToRandomPosAroundX(3, 0.6, center);
        helper.assertTrue(doors.isCancelled() && around != doors && nav.moveToRandomPos(3, 0.6) != around, "Reused a different wandering order");
        nav.stop();
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_navigation", timeoutTicks = 120)
    public void acceptedDestinationIsRecordedOnce(final GameTestHelper helper)
    {
        helper.setBlock(new BlockPos(1, 0, 1), Blocks.STONE);
        final BlockPos start = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(WorldUtil.isEntityBlockLoaded(helper.getLevel(), start), "Waiting for path terrain"))
          .thenExecute(() ->
          {
              final int[] checks = {0};
              // A deterministic version of a patrol's random destination predicate.
              final PathJobRandomPos patrol = new PathJobRandomPos(helper.getLevel(), start, 2, 8, null)
              {
                  @Override
                  protected boolean isAtDestination(final MNode node)
                  {
                      return ++checks[0] == 1;
                  }
              };
              final Path path = patrol.call();
              helper.assertTrue(path != null && path.canReach() && checks[0] == 1,
                "The returned path must use the search decision, even when a subsequent roll would fail");
          }).thenSucceed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_navigation", timeoutTicks = 120)
    public void distantPathSnapshotPreservesOnlyLoadedTerrain(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos near = helper.absolutePos(new BlockPos(1, 1, 1));
        final BlockPos far = near.offset(4096, 0, 4096);
        helper.setBlock(new BlockPos(1, 1, 1), Blocks.DIAMOND_BLOCK);
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(WorldUtil.isEntityBlockLoaded(level, near), "Waiting for path terrain"))
          .thenExecute(() ->
          {
              final int loaded = level.getChunkSource().getLoadedChunksCount();
              for (final BlockPos end : List.of(near, far))
              {
                  final ChunkCache snapshot = new ChunkCache(level, near, end, 0, level.dimensionType());
                  helper.assertTrue(snapshot.hasChunk(near.getX() >> 4, near.getZ() >> 4) && snapshot.getBlockState(near).is(Blocks.DIAMOND_BLOCK),
                    "Both nearby and distant routes must retain the loaded starting terrain");
                  helper.assertTrue(!snapshot.hasChunk(far.getX() >> 4, far.getZ() >> 4) && snapshot.getBlockState(far).isAir(),
                    "Missing route chunks must stay absent");
                  helper.assertTrue(!snapshot.isEmpty() && snapshot.getWorldBorder() == level.getWorldBorder()
                    && snapshot.getSeaLevel() == level.getSeaLevel() && snapshot.getBiome(near).is(level.getBiome(near).unwrapKey().orElseThrow()),
                    "Path cache lost dimension or biome information");
                  final var height = net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE;
                  helper.assertTrue(snapshot.getHeightmapPos(height, near).equals(level.getHeightmapPos(height, near))
                    && snapshot.getHeight(height, far.getX(), far.getZ()) == level.getMinBuildHeight(),
                    "Path cache must use the captured heightmaps without loading the destination");
                  final CachingBlockLookup lookup = new CachingBlockLookup(near, snapshot);
                  for (int dx = -3; dx <= 3; ++dx)
                  {
                      for (int dy = -3; dy <= 3; ++dy)
                      {
                          for (int dz = -3; dz <= 3; ++dz)
                          {
                              final BlockPos pos = near.offset(dx, dy, dz);
                              helper.assertTrue(lookup.getBlockState(pos) == snapshot.getBlockState(pos)
                                && lookup.getBlockState(pos.getX(), pos.getY(), pos.getZ()) == snapshot.getBlockState(pos), "Block lookup alias at " + pos);
                          }
                      }
                  }
                  lookup.resetToNextPos(far);
                  helper.assertTrue(lookup.getBlockState(far).isAir(), "Moving the cache leaked the old center block");
              }
              helper.assertTrue(level.getChunkSource().getLoadedChunksCount() == loaded, "Building a route snapshot must not load additional chunks");
          }).thenSucceed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_navigation", timeoutTicks = 240)
    public void blockedRouteRetriesAfterTerrainOpens(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        for (int x = 0; x <= 3; x++)
        {
            for (int z = 0; z < 3; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
                for (int y = 1; y <= 3; y++)
                {
                    final boolean wall = x < 3 && (x != 1 || z != 1);
                    helper.setBlock(new BlockPos(x, y, z), wall ? Blocks.STONE : Blocks.AIR);
                }
            }
        }
        final Villager mob = mobAt(helper, 1.5D, 1.0D, 1.5D);
        final MinecoloniesAdvancedPathNavigate nav = new MinecoloniesAdvancedPathNavigate(mob, level);
        final BlockPos target = helper.absolutePos(new BlockPos(3, 1, 1));
        final AtomicReference<PathResult<AbstractPathJob>> result = new AtomicReference<>();
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(WorldUtil.isEntityBlockLoaded(level, target), "Waiting for path terrain"))
          .thenExecute(() ->
          {
              nav.moveToXYZ(target.getX(), -8.5D, target.getZ(), 1.0D);
              helper.assertTrue(nav.getDestination().getY() == -9, "Underground targets must use their containing block");
              nav.stop();
              result.set(nav.moveToXYZ(target.getX(), target.getY(), target.getZ(), 1.0D));
          })
          .thenWaitUntil(() ->
          {
              nav.tick();
              helper.assertTrue(result.get().isCancelled(), "An enclosed citizen must report a failed route");
          })
          .thenExecute(() ->
          {
              nav.stop();
              for (int y = 1; y <= 3; y++)
              {
                  helper.setBlock(new BlockPos(2, y, 1), Blocks.AIR);
              }
              helper.assertTrue(nav.moveToXYZ(target.getX(), target.getY(), target.getZ(), 1.0D) == result.get(),
                "A stationary retry inside the cooldown must reuse the completed failure, even after stop");
          })
          .thenExecuteAfter(10, () ->
          {
              nav.tick();
              final PathResult<AbstractPathJob> retry = nav.moveToXYZ(target.getX(), target.getY(), target.getZ(), 1.0D);
              helper.assertTrue(retry != result.get(), "The first retry must start a new job after ten ticks");
              result.set(retry);
          })
          .thenWaitUntil(() -> helper.assertTrue(result.get().isPathReachingDestination(), "The retry must find the newly opened passage"))
          .thenExecute(nav::stop).thenSucceed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_navigation", timeoutTicks = 120)
    public void tallLadderKeepsDistinctPathNodes(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final int height = 257;
        final BlockPos origin = helper.absolutePos(new BlockPos(1, 12, 1));
        final BlockPos start = new BlockPos(origin.getX(), Math.min(origin.getY(), level.getMaxBuildHeight() - height - 2), origin.getZ());
        final BlockPos landing = start.east().above(height);
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(WorldUtil.isEntityBlockLoaded(level, start), "Waiting for ladder terrain"))
          .thenExecute(() ->
          {
              for (int i = -1; i <= height; i++)
              {
                  helper.assertTrue(level.isEmptyBlock(start.above(i)) && level.isEmptyBlock(start.east().above(i)),
                    "The tall ladder probe needs two clear columns");
              }
              final BlockState ladder = Blocks.LADDER.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.WEST);
              final int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
              try
              {
                  level.setBlock(start.below(), Blocks.STONE.defaultBlockState(), flags);
                  for (int i = 0; i < height; i++)
                  {
                      level.setBlock(start.east().above(i), Blocks.STONE.defaultBlockState(), flags);
                      level.setBlock(start.above(i), ladder, flags);
                  }
                  final Path path = new PathJobMoveToLocation(level, start, landing, 40, null).call();
                  helper.assertTrue(path != null && path.canReach() && path.getEndNode().asBlockPos().equals(landing),
                    "The search must distinguish rungs whose Y coordinates differ by 256");
              }
              finally
              {
                  for (int i = height - 1; i >= 0; i--)
                  {
                      level.setBlock(start.above(i), Blocks.AIR.defaultBlockState(), flags);
                      level.setBlock(start.east().above(i), Blocks.AIR.defaultBlockState(), flags);
                  }
                  level.setBlock(start.below(), Blocks.AIR.defaultBlockState(), flags);
              }
          }).thenSucceed();
    }

    private static void clearColumn(final GameTestHelper helper)
    {
        for (int x = 0; x <= 2; x++)
        {
            for (int z = 0; z <= 2; z++)
            {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
                for (int y = 1; y <= 8; y++)
                {
                    helper.setBlock(new BlockPos(x, y, z), Blocks.AIR);
                }
            }
        }
    }

    private static Villager mobAt(final GameTestHelper helper, final double x, final double y, final double z)
    {
        final Villager mob = EntityType.VILLAGER.create(helper.getLevel());
        helper.assertTrue(mob != null, "Could not create path-origin probe mob");
        final BlockPos origin = helper.absolutePos(BlockPos.ZERO);
        mob.setPos(origin.getX() + x, origin.getY() + y, origin.getZ() + z);
        return mob;
    }

    private static void upperFloor(final GameTestHelper helper, final BlockState floor, final double feetY)
    {
        clearColumn(helper);
        helper.setBlock(new BlockPos(1, 5, 1), floor);
        final Villager mob = mobAt(helper, 1.5D, feetY, 1.5D);
        mob.setOnGround(true);
        // A half slab uses the integer node above its fractional top surface.
        final BlockPos expected = floor.is(Blocks.OAK_SLAB)
                                    && floor.getValue(BlockStateProperties.SLAB_TYPE) == SlabType.BOTTOM
                                    ? mob.blockPosition().above() : mob.blockPosition();
        assertStart(helper, mob, expected);
    }

    private static void platformEdge(final GameTestHelper helper)
    {
        clearColumn(helper);
        helper.setBlock(new BlockPos(0, 5, 1), Blocks.STONE);
        // Its center is over air, but part of its feet remains supported by the platform.
        final Villager mob = mobAt(helper, 1.1D, 6.0D, 1.5D);
        mob.setOnGround(true);
        assertStart(helper, mob, mob.blockPosition());
    }

    private static void groundedDoor(final GameTestHelper helper)
    {
        clearColumn(helper);
        helper.setBlock(new BlockPos(1, 1, 1), Blocks.OAK_DOOR);
        final Villager mob = mobAt(helper, 1.5D, 1.0D, 1.5D);
        mob.setOnGround(true);
        assertStart(helper, mob, mob.blockPosition());
    }

    private static void unobstructedFall(final GameTestHelper helper)
    {
        clearColumn(helper);
        final Villager mob = mobAt(helper, 1.5D, 4.0D, 1.5D);
        assertStart(helper, mob, helper.absolutePos(new BlockPos(1, 1, 1)));
    }

    private static void assertStart(final GameTestHelper helper, final Villager mob, final BlockPos expected)
    {
        final BlockPos actual = AbstractPathJob.prepareStart(mob);
        helper.assertTrue(expected.equals(actual),
          "Path origin crossed a support: entity=" + mob.position() + "; expected=" + expected + "; actual=" + actual);
        helper.succeed();
    }
}
