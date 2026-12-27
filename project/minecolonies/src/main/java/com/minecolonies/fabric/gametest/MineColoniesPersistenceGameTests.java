package com.minecolonies.fabric.gametest;

import com.minecolonies.coremod.event.EventHandler;
import net.minecraft.server.level.ServerPlayer;
import com.minecolonies.coremod.colony.Colony;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import com.minecolonies.coremod.util.ChunkCapData;
import com.minecolonies.coremod.util.ChunkClaimBatch;
import com.minecolonies.coremod.util.ColonyUtils;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.jobs.ModJobs;
import com.minecolonies.api.util.Tuple;
import com.minecolonies.api.util.WorldUtil;
import com.minecolonies.coremod.colony.jobs.JobFisherman;
import com.minecolonies.coremod.entity.pathfinding.ChunkCache;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.IColonyTagCapability;
import com.minecolonies.api.colony.IChunkmanagerCapability;
import com.minecolonies.api.util.ChunkLoadStorage;
import com.minecolonies.api.util.constant.Constants;
import com.minecolonies.coremod.MineColonies;
import com.minecolonies.coremod.colony.ColonyView;
import com.minecolonies.coremod.colony.IColonyManagerCapability;
import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.tileentities.TileEntityColonyBuilding;
import com.minecolonies.coremod.util.ChunkDataHelper;
import com.minecolonies.fabric.capability.CapabilityHooks;
import com.minecolonies.fabric.capability.MinecoloniesColonySavedData;
import com.minecolonies.fabric.capability.MinecoloniesChunkUpdateSavedData;
import com.ldtteam.structurize.storage.StructurePacks;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import org.slf4j.LoggerFactory;

import java.util.Collection;
import java.util.List;

/** Opt-in, sequential tests. Run each phase in the SAME isolated world, with a real stop/restart between phases. */
public final class MineColoniesPersistenceGameTests implements FabricGameTest
{
    private static final BlockPos CENTER = new BlockPos(40, -60, 40);
    private static final ChunkPos MANUAL = new ChunkPos(220, 220);
    private static final ChunkPos BUILDING = new ChunkPos(221, 220);
    private static final ChunkPos QUEUED = new ChunkPos(240, 240);
    private static final ChunkPos QUEUED_BUILDING = new ChunkPos(241, 240);
    private static final BlockPos BUILDING_ANCHOR = CENTER.offset(10, 0, 0);

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_claim_storage")
    public void stationaryVisitorFollowsNewClaimsAndRespawns(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos center = helper.absolutePos(new BlockPos(1, 1, 1));
        final LevelChunk chunk = level.getChunkAt(center);
        final IColonyManagerCapability manager = CapabilityHooks.getCapability(level, MineColonies.COLONY_MANAGER_CAP, null)
          .resolve().orElseThrow();
        final ServerPlayer first = helper.makeMockServerPlayerInLevel();
        final ServerPlayer second = helper.makeMockServerPlayerInLevel();
        first.setPos(center.getX(), center.getY(), center.getZ());
        second.setPos(first.position());
        first.tickCount = 3;
        second.tickCount = 4;
        final IColonyTagCapability cap = claims(chunk);
        final int previous = cap.getOwningColony();
        final IColony colony = manager.createColony(level, center);
        colony.setName("Stationary visitor");
        colony.getPermissions().setOwner(first);
        try
        {
            final var viewers = colony.getPackageManager().getCloseSubscribers();
            final ChunkClaimBatch visit = ChunkClaimBatch.of(first);
            cap.setOwningColony(0, chunk);
            visit.refreshVisit(first);
            helper.assertTrue(!viewers.contains(first), "Unclaimed territory kept a visitor");
            cap.setOwningColony(colony.getID(), chunk);
            visit.queue(chunk);
            visit.refreshVisit(first);
            visit.refreshVisit(first);
            helper.assertTrue(viewers.size() == 1 && viewers.contains(first), "Stationary visitor missed a new colony");
            EventHandler.onPlayerRespawn(first, second, false);
            helper.assertTrue(viewers.size() == 1 && viewers.contains(second) && !viewers.contains(first)
                && !colony.getPackageManager().getImportantColonyPlayers().contains(first), "Respawn retained the old player");
            cap.setOwningColony(0, chunk);
            ChunkClaimBatch.of(second).queue(chunk);
            ChunkClaimBatch.of(second).refreshVisit(second);
            helper.assertTrue(viewers.isEmpty(), "Stationary player remained after relinquishing a claim");
        }
        finally
        {
            cap.setOwningColony(previous, chunk);
            manager.deleteColony(colony.getID());
        }
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_claim_storage")
    public void untouchedChunksStayEmptyAndClaimsAreChunkLocal(final GameTestHelper helper)
    {
        final LevelChunk first = new LevelChunk(helper.getLevel(), MANUAL);
        final LevelChunk second = new LevelChunk(helper.getLevel(), MANUAL);
        helper.assertTrue(CapabilityHooks.getOwningColony(first) == 0 && CapabilityHooks.writeChunkData(first) == null
          && CapabilityHooks.findClaims(first) == null, "An unclaimed read or save must not allocate a provider");

        final CompoundTag oldEmpty = (CompoundTag) IColonyTagCapability.Storage.writeNBT(
          IColony.CLOSE_COLONY_CAP, new IColonyTagCapability.Impl(), null);
        CapabilityHooks.readChunkData(first, oldEmpty);
        helper.assertTrue(CapabilityHooks.findClaims(first) == null, "Legacy empty tags should stay lazy");
        claims(first).setCloseColonies(List.of(8, 9));
        final CompoundTag nearby = CapabilityHooks.writeChunkData(first);
        helper.assertTrue(nearby != null && CapabilityHooks.findClaims(second) == null, "Claims leaked to a different chunk instance");
        CapabilityHooks.readChunkData(second, nearby);
        helper.assertTrue(claims(second).getStaticClaimColonies().containsAll(List.of(8, 9)), "Static claims with no owner were lost");
        claims(first).reset(first);
        helper.assertTrue(CapabilityHooks.writeChunkData(first) == null, "Cleared claims still serialized");
        claims(first).getAllClaimingBuildings().put(4, java.util.Set.of(BUILDING_ANCHOR));
        helper.assertTrue(CapabilityHooks.writeChunkData(first) != null, "Building-only claim was lost");
        CapabilityHooks.readChunkData(second, oldEmpty);
        helper.assertTrue(claims(second).isEmpty(), "Empty data must still reset an existing provider");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_claim_storage")
    public void colonyMembershipIsStableAcrossUpdates(final GameTestHelper helper)
    {
        final IColonyManagerCapability index = new IColonyManagerCapability.Impl();
        final ColonyView high = ColonyView.createFromNetwork(19);
        final ColonyView low = ColonyView.createFromNetwork(4);
        index.addColony(high);
        final List<IColony> original = index.getColonySnapshot();
        index.addColony(high);
        index.deleteColony(300);
        helper.assertTrue(index.getColonySnapshot() == original, "No-op edits must not rebuild colony membership");
        index.addColony(low);
        helper.assertTrue(index.getTopID() == 19 && original.equals(List.of(high)), "Out-of-order insertion lost a colony");
        final List<IColony> ordered = index.getColonySnapshot();
        index.getColonies().clear();
        helper.assertTrue(ordered.equals(List.of(low, high)) && index.getColonySnapshot() == ordered, "Mutable copy leaked into a tick");
        index.deleteColony(19);
        index.deleteColony(19);
        helper.assertTrue(index.getColonySnapshot().equals(List.of(low)) && ordered.size() == 2, "Removal changed an active snapshot");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_claim_storage")
    public void blueprintAreaCoversPartialChunksAndThinPlans(final GameTestHelper helper)
    {
        final ServerLevel world = helper.getLevel();
        final BlockPos left = new BlockPos(-18, 1, 14);
        final BlockPos right = new BlockPos(-15, 1, 17);
        final LevelChunk[] chunks = {world.getChunkAt(left), world.getChunkAt(right), world.getChunk(-2, 1), world.getChunk(-1, 0)};
        final int[] old = new int[chunks.length];
        for (int i = 0; i < chunks.length; i++)
        {
            old[i] = CapabilityHooks.getOwningColony(chunks[i]);
            claims(chunks[i]).setOwningColony(97, chunks[i]);
        }
        try
        {
            helper.assertTrue(ColonyUtils.ownsBlueprintArea(world, 97, right, left), "Reversed corners lost the interior");
            for (final LevelChunk chunk : chunks)
            {
                claims(chunk).setOwningColony(98, chunk);
                helper.assertTrue(!ColonyUtils.ownsBlueprintArea(world, 97, left, right), "Skipped corner " + chunk.getPos());
                claims(chunk).setOwningColony(97, chunk);
            }
            claims(chunks[1]).setOwningColony(98, chunks[1]);
            helper.assertTrue(ColonyUtils.ownsBlueprintArea(world, 97, left, right.north()), "Margin was treated as interior");
            helper.assertTrue(!ColonyUtils.ownsBlueprintArea(world, 97, right, right), "Single-block plan skipped claim checks");
            helper.assertTrue(!ColonyUtils.ownsBlueprintArea(world, 97, left.south(2), right.north()), "Thin plan skipped a chunk");
        }
        finally
        {
            for (int i = 0; i < chunks.length; i++) claims(chunks[i]).setOwningColony(old[i], chunks[i]);
        }
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_claim_storage")
    public void queuedChangesPreserveOrderAndFullIds(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final var dimension = level.dimension().location();
        final LevelChunk target = new LevelChunk(level, MANUAL);
        final long pos = MANUAL.toLong();
        final int id = 40001;
        final BlockPos.MutableBlockPos cursor = BUILDING_ANCHOR.mutable();
        final ChunkLoadStorage storage = new ChunkLoadStorage(id, pos, dimension, cursor, true);
        cursor.move(2, 0, 0);
        storage.merge(new ChunkLoadStorage(id, pos, false, dimension, false));
        for (int i = 0; i < 43; ++i)
        {
            storage.merge(new ChunkLoadStorage(id, pos, true, dimension, true));
        }
        final ChunkLoadStorage restored = new ChunkLoadStorage(storage.toNBT());
        helper.assertTrue(storage.equals(restored) && storage.hashCode() == restored.hashCode(), "Pending changes did not round trip");
        final IColonyTagCapability claims = claims(target);
        restored.applyToCap(claims, target);
        helper.assertTrue(claims.getOwningColony() == id && claims.getAllClaimingBuildings().isEmpty(),
          "Lost the new owner or resurrected the removed building");
        restored.merge(new ChunkLoadStorage(id, pos, dimension, cursor, true));
        restored.merge(new ChunkLoadStorage(id, pos, dimension, cursor, false));
        new ChunkLoadStorage(restored.toNBT()).applyToCap(claims, target);
        helper.assertTrue(claims.getAllClaimingBuildings().isEmpty(), "A later building removal must win");

        final CompoundTag old = new CompoundTag();
        old.putLong("pos", pos);
        old.putString("dimension", dimension.toString());
        old.putShort("id", (short) 9001);
        final ChunkLoadStorage legacy = new ChunkLoadStorage(old);
        helper.assertTrue(!legacy.isEmpty(), "Legacy owner-only record discarded");
        new ChunkLoadStorage(legacy.toNBT()).applyToCap(claims, target);
        helper.assertTrue(claims.getOwningColony() == 9001, "Legacy owner did not survive the new format");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_claim_storage")
    public void trackingSendsOnlyTheFinalVisibleClaim(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final LevelChunk chunk = level.getChunkAt(helper.absolutePos(new BlockPos(1, 1, 1)));
        final ChunkClaimBatch batch = ChunkClaimBatch.of(helper.makeMockServerPlayerInLevel());
        // Login may have queued nearby colonies from other test batches.
        batch.drain(level);
        batch.tracked(new LevelChunk(level, MANUAL));
        helper.assertTrue(batch.drain(level) == null, "Fresh wilderness sent a redundant claim");
        final IColonyTagCapability cap = claims(chunk);
        final CompoundTag saved = CapabilityHooks.writeChunkData(chunk);
        final FriendlyByteBuf bytes = new FriendlyByteBuf(Unpooled.buffer());
        try
        {
            cap.setOwningColony(40001, chunk);
            batch.tracked(chunk);
            cap.setOwningColony(40002, chunk);
            batch.queue(chunk);
            final var message = batch.drain(level);
            helper.assertTrue(message != null, "Missing initial claim");
            message.toBytes(bytes);
            helper.assertTrue(bytes.readInt() == 1 && ChunkCapData.fromBytes(bytes).owningColony == 40002
              && !bytes.isReadable() && batch.drain(level) == null, "Stale or duplicate chunk update");
            cap.reset(chunk);
            batch.queue(chunk);
            batch.drain(level).toBytes(bytes);
            helper.assertTrue(bytes.readInt() == 1 && ChunkCapData.fromBytes(bytes).owningColony == 0, "Lost final claim removal");
            batch.queue(chunk);
            batch.untracked(chunk.getPos());
            helper.assertTrue(batch.drain(level) == null, "Update outlived untrack");
            batch.queue(chunk);
            helper.assertTrue(batch.drain(level.getServer().getLevel(Level.NETHER)) == null, "Update crossed dimensions");
        }
        finally
        {
            bytes.release();
            cap.reset(chunk);
            if (saved != null) cap.readFromNBT(saved);
        }
        helper.succeed();
    }

    @GameTestGenerator
    public Collection<TestFunction> persistenceTests()
    {
        if (!Boolean.getBoolean("minecolonies.persistence-tests"))
        {
            return List.of();
        }
        return List.of(
          test("claims_prepare", this::prepare),
          test("claims_verify", this::verify),
          test("claims_remove", this::remove),
          test("claims_verify_removed", this::verifyRemoved),
          test("claims_mixed_roundtrip", this::mixedRoundTrip));
    }

    private TestFunction test(final String name, final java.util.function.Consumer<GameTestHelper> action)
    {
        return new TestFunction("minecolonies_persistence", name, FabricGameTest.EMPTY_STRUCTURE, 400, 0, true, helper ->
        {
            action.accept(helper);
            LoggerFactory.getLogger(MineColoniesPersistenceGameTests.class).info("Persistence phase {} passed all assertions", name);
        });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_claim_snapshot", timeoutTicks = 120)
    public void workerClaimsAreStableUntilTheNextOrder(final GameTestHelper helper)
    {
        final ServerLevel world = helper.getLevel();
        final BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(WorldUtil.isEntityBlockLoaded(world, at), "Waiting for the origin"))
          .thenExecute(() ->
          {
              final LevelChunk chunk = world.getChunkAt(at);
              final CompoundTag original = CapabilityHooks.writeChunkData(chunk);
              final IColonyTagCapability live = claims(chunk);
              try
              {
                  live.reset(chunk);
                  live.setOwningColony(71, chunk);
                  live.getAllClaimingBuildings().put(71, java.util.Set.of(at));
                  final ChunkCache captured = new ChunkCache(world, at, at, 0, world.dimensionType());
                  captured.captureClaims(71);
                  live.reset(chunk);
                  live.setOwningColony(72, chunk);
                  final ChunkCache later = new ChunkCache(world, at, at, 0, world.dimensionType());
                  later.captureClaims(71);
                  helper.assertTrue(captured.claimWeight(at) == 2 && later.claimWeight(at) == 0
                    && captured.claimWeight(at.east(1000)) == 0, "An in-flight job read new or unloaded claims");
              }
              finally
              {
                  live.reset(chunk);
                  if (original != null) CapabilityHooks.readChunkData(chunk, original);
              }
          }).thenSucceed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_claim_storage")
    public void fisherKeepsOneSpotAndItsBankAcrossSaveAndLoad(final GameTestHelper helper)
    {
        final JobFisherman job = new JobFisherman(null);
        job.setRegistryEntry(ModJobs.fisherman.get());
        final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos(3, -10, 7);
        final BlockPos pond = cursor.immutable();
        final BlockPos bank = pond.east().above();
        job.setWater(new Tuple<>(cursor, bank));
        job.addToPonds(cursor, bank);
        cursor.move(1, 0, 0);
        job.addToPonds(pond, bank);
        final JobFisherman loaded = new JobFisherman(null);
        loaded.deserializeNBT(job.serializeNBT());
        helper.assertTrue(loaded.getPondCount() == 1 && new Tuple<>(pond, bank).equals(loaded.getWater())
          && loaded.getPond(0).equals(loaded.getWater()), "Duplicate bank or lost fishing spot after save");
        loaded.deserializeNBT(new CompoundTag());
        helper.assertTrue(loaded.getWater() == null && loaded.getPondCount() == 0, "Legacy job retained a stale fishing spot");
        helper.succeed();
    }

    private static IColonyTagCapability claims(final LevelChunk chunk)
    {
        return CapabilityHooks.getCapability(chunk, IColony.CLOSE_COLONY_CAP, null).resolve().orElseThrow();
    }

    private static IChunkmanagerCapability queue(final ServerLevel level)
    {
        return CapabilityHooks.getCapability(level, MineColonies.CHUNK_STORAGE_UPDATE_CAP, null).resolve().orElseThrow();
    }

    private static LevelChunk chunk(final ServerLevel level, final ChunkPos pos)
    {
        return level.getChunk(pos.x, pos.z);
    }

    private void verifyTickets(final Colony colony, final ServerPlayer owner, final LevelChunk chunk, final GameTestHelper helper)
    {
        final var config = MineColonies.getConfig().getServer();
        final boolean enabled = config.forceLoadColony.get();
        final int threshold = config.colonyLoadStrictness.get();
        final long key = chunk.getPos().toLong();
        final BlockPos second = BUILDING_ANCHOR.east();
        try
        {
            config.forceLoadColony.set(true);
            config.colonyLoadStrictness.set(2);
            colony.getPackageManager().addCloseSubscriber(owner);
            final var timer = Colony.class.getDeclaredMethod("updateChunkLoadTimer");
            timer.setAccessible(true);
            timer.invoke(colony);
            helper.assertTrue(!colony.getTicketedChunks().contains(key), "Held a ticket below the building threshold");
            claims(chunk).addBuildingClaim(colony.getID(), second, chunk);
            helper.assertTrue(colony.getTicketedChunks().contains(key), "Missing ticket after crossing the threshold");
            claims(chunk).removeBuildingClaim(colony.getID(), second, chunk);
            helper.assertTrue(!colony.getTicketedChunks().contains(key), "Removed building retained its ticket");
            claims(chunk).addBuildingClaim(colony.getID(), second, chunk);
            claims(chunk).setOwningColony(0, chunk);
            helper.assertTrue(!colony.getLoadedChunks().contains(key) && !colony.getTicketedChunks().contains(key),
              "Old owner retained the chunk");
            claims(chunk).setOwningColony(colony.getID(), chunk);
            config.forceLoadColony.set(false);
            timer.invoke(colony);
            helper.assertTrue(colony.getTicketedChunks().isEmpty(), "Disabling forced loading retained tickets");
        }
        catch (final ReflectiveOperationException failure)
        {
            throw new AssertionError(failure);
        }
        finally
        {
            config.forceLoadColony.set(enabled);
            config.colonyLoadStrictness.set(threshold);
            claims(chunk).removeBuildingClaim(colony.getID(), second, chunk);
            colony.getPackageManager().removeCloseSubscriber(owner);
        }
    }

    private void prepare(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Pack loading interrupted");
        level.setChunkForced(CENTER.getX() >> 4, CENTER.getZ() >> 4, true);
        level.setBlockAndUpdate(CENTER, ModBlocks.blockHutTownHall.defaultBlockState());
        final ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        final IColony colony = IColonyManager.getInstance().createColony(
          level, CENTER, owner, "Claims restart latest", Constants.DEFAULT_STYLE);
        helper.assertTrue(colony != null && colony.getID() == 1, "Use a fresh isolated probe world");
        final TileEntityColonyBuilding hut = (TileEntityColonyBuilding) level.getBlockEntity(CENTER);
        hut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        hut.setBlueprintPath("fundamentals/townhall1.blueprint");
        colony.getBuildingManager().addNewBuilding(hut, level);
        level.setChunkForced(CENTER.getX() >> 4, CENTER.getZ() >> 4, true);

        final LevelChunk manual = chunk(level, MANUAL);
        claims(manual).addColony(1, manual);
        claims(manual).setOwningColony(1, manual);
        final LevelChunk building = chunk(level, BUILDING);
        claims(building).addBuildingClaim(1, BUILDING_ANCHOR, building);

        verifyTickets((Colony) colony, owner, building, helper);

        // Exercises BOTH serializer injections, independent of the live provider/cache.
        final CompoundTag chunkTag = ChunkSerializer.write(level, manual);
        helper.assertTrue(chunkTag.contains("minecolonies:claims"), "ChunkSerializer did not write claim NBT");
        final LevelChunk reloaded = ((ImposterProtoChunk) ChunkSerializer.read(level, level.getPoiManager(), MANUAL, chunkTag)).getWrapped();
        helper.assertTrue(claims(reloaded).getOwningColony() == 1, "ChunkSerializer did not restore claim NBT");
        helper.assertTrue(claims(reloaded).getStaticClaimColonies().contains(1), "Static claim list lost in chunk reload");

        helper.assertTrue(!level.hasChunk(QUEUED.x, QUEUED.z), "Queued fixture unexpectedly loaded");
        queue(level).addChunkStorage(QUEUED.x, QUEUED.z,
          new ChunkLoadStorage(1, QUEUED.toLong(), true, level.dimension().location(), true));
        queue(level).addChunkStorage(QUEUED_BUILDING.x, QUEUED_BUILDING.z,
          new ChunkLoadStorage(1, QUEUED_BUILDING.toLong(), level.dimension().location(), BUILDING_ANCHOR, true));
        helper.assertTrue(MinecoloniesChunkUpdateSavedData.get(level).isDirty(), "Queue insertion did not mark SavedData dirty");
        final ServerLevel nether = level.getServer().getLevel(Level.NETHER);
        queue(nether).addChunkStorage(QUEUED.x, QUEUED.z,
          new ChunkLoadStorage(9, QUEUED.toLong(), true, nether.dimension().location(), true));
        level.getServer().saveEverything(true, true, true);
        helper.succeed();
    }

    private void verify(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        helper.assertTrue(MinecoloniesColonySavedData.get(level).wasLoadedFromDisk(), "Colony loaded from legacy recovery, not native disk data");
        final IColony colony = IColonyManager.getInstance().getColonyByWorld(1, level);
        helper.assertTrue(colony != null && colony.getName().equals("Claims restart latest"), "Latest colony state lost on restart");
        helper.assertTrue(colony.hasTownHall(), "Town Hall lost on restart");
        helper.assertTrue(claims(chunk(level, MANUAL)).getOwningColony() == 1, "Manual claim lost on restart");
        helper.assertTrue(claims(chunk(level, MANUAL)).getStaticClaimColonies().contains(1), "Static claim lost on restart");
        helper.assertTrue(claims(chunk(level, BUILDING)).getAllClaimingBuildings().getOrDefault(1, java.util.Set.of()).contains(BUILDING_ANCHOR),
          "Building claim lost on restart");

        helper.assertTrue(queue(level).getAllChunkStorages().containsKey(QUEUED), "Unloaded static claim missing from disk");
        helper.assertTrue(queue(level).getAllChunkStorages().containsKey(QUEUED_BUILDING), "Unloaded building claim missing from disk");
        final ServerLevel nether = level.getServer().getLevel(Level.NETHER);
        helper.assertTrue(queue(nether).getAllChunkStorages().containsKey(QUEUED), "Other dimension's queue lost");
        helper.assertTrue(queue(nether).getAllChunkStorages().get(QUEUED).getDimension().equals(Level.NETHER.location()), "Dimension queues mixed");

        // Force the normal chunk-load callback to consume queued updates.
        final LevelChunk queued = chunk(level, QUEUED);
        ChunkDataHelper.loadChunk(queued, level);
        final LevelChunk queuedBuilding = chunk(level, QUEUED_BUILDING);
        ChunkDataHelper.loadChunk(queuedBuilding, level);
        helper.assertTrue(claims(queued).getOwningColony() == 1, "Pending static claim failed to apply");
        helper.assertTrue(claims(queuedBuilding).getAllClaimingBuildings().getOrDefault(1, java.util.Set.of()).contains(BUILDING_ANCHOR),
          "Pending building claim failed to apply (NBT key mismatch)");
        helper.assertTrue(!queue(level).getAllChunkStorages().containsKey(QUEUED), "Applied queue entry not removed");
        helper.assertTrue(MinecoloniesChunkUpdateSavedData.get(level).isDirty(), "Queue consumption did not mark SavedData dirty");
        level.getServer().saveEverything(true, true, true);
        helper.succeed();
    }

    private void remove(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        helper.assertTrue(!queue(level).getAllChunkStorages().containsKey(QUEUED), "Consumed claim replayed on restart");
        helper.assertTrue(claims(chunk(level, QUEUED)).getOwningColony() == 1, "Applied claim not written back to chunk disk NBT");
        helper.assertTrue(claims(chunk(level, QUEUED_BUILDING)).getAllClaimingBuildings().getOrDefault(1, java.util.Set.of()).contains(BUILDING_ANCHOR),
          "Applied building claim not written back to disk");
        final LevelChunk manual = chunk(level, MANUAL);
        claims(manual).removeColony(1, manual);
        final LevelChunk building = chunk(level, BUILDING);
        claims(building).removeBuildingClaim(1, BUILDING_ANCHOR, building);
        // An unloaded removal must survive shutdown as well, without resurrecting a previous claim.
        final ChunkPos removeLater = new ChunkPos(242, 240);
        queue(level).addChunkStorage(removeLater.x, removeLater.z,
          new ChunkLoadStorage(1, removeLater.toLong(), level.dimension().location(), BUILDING_ANCHOR, false));
        IColonyManager.getInstance().getColonyByWorld(1, level).setName("Claims restart newest");
        level.getServer().saveEverything(true, true, true);
        helper.succeed();
    }

    private void verifyRemoved(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        helper.assertTrue(claims(chunk(level, MANUAL)).getOwningColony() == 0, "Unclaim lost, old owner resurrected");
        helper.assertTrue(!claims(chunk(level, MANUAL)).getStaticClaimColonies().contains(1), "Removed static claim resurrected");
        helper.assertTrue(claims(chunk(level, BUILDING)).getAllClaimingBuildings().isEmpty(), "Removed building claim resurrected");
        helper.assertTrue(IColonyManager.getInstance().getColonyByWorld(1, level).getName().equals("Claims restart newest"), "Latest mutation reverted to old backup");
        final ChunkPos removeLater = new ChunkPos(242, 240);
        final ChunkLoadStorage pending = queue(level).getAllChunkStorages().get(removeLater);
        helper.assertTrue(pending != null, "Unloaded building removal lost");
        final LevelChunk target = chunk(level, removeLater);
        claims(target).addBuildingClaim(1, BUILDING_ANCHOR, target);
        pending.applyToCap(claims(target), target);
        helper.assertTrue(claims(target).getAllClaimingBuildings().isEmpty(), "Pending building removal failed to deserialize");
        helper.succeed();
    }

    private void mixedRoundTrip(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final ChunkPos pos = new ChunkPos(245, 240);
        final LevelChunk target = chunk(level, pos);
        claims(target).reset(target);
        final ChunkLoadStorage mixed = new ChunkLoadStorage(1, pos.toLong(), true, level.dimension().location(), true);
        mixed.merge(new ChunkLoadStorage(1, pos.toLong(), level.dimension().location(), BUILDING_ANCHOR, true));
        final ChunkLoadStorage restored = new ChunkLoadStorage(mixed.toNBT());
        restored.applyToCap(claims(target), target);
        helper.assertTrue(claims(target).getStaticClaimColonies().contains(1), "Mixed queue lost static claim");
        helper.assertTrue(claims(target).getAllClaimingBuildings().getOrDefault(1, java.util.Set.of()).contains(BUILDING_ANCHOR),
          "Mixed queue lost building claim");
        restored.merge(new ChunkLoadStorage(1, pos.toLong(), level.dimension().location(), BUILDING_ANCHOR, false));
        new ChunkLoadStorage(restored.toNBT()).applyToCap(claims(target), target);
        helper.assertTrue(claims(target).getAllClaimingBuildings().isEmpty(), "Latest merged unclaim lost in round-trip");
        helper.succeed();
    }
}
