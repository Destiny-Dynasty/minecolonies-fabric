package probe;

import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.GameType;
import net.minecraft.world.entity.MoverType;
import com.minecolonies.api.entity.ModEntities;
import com.minecolonies.coremod.colony.requestsystem.resolvers.BuildingRequestResolver;
import com.minecolonies.fabric.capability.ForgeCapabilities;
import com.minecolonies.coremod.blocks.BlockMinecoloniesRack;
import com.minecolonies.api.tileentities.TileEntityRack;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.EntityType;
import com.minecolonies.fabric.compat.FabricVanillaCompat;
import com.minecolonies.api.util.WorldUtil;
import com.minecolonies.coremod.colony.crafting.CustomRecipeManager;
import com.minecolonies.api.crafting.IRecipeStorage;
import com.minecolonies.api.crafting.ItemStorage;
import com.minecolonies.coremod.colony.requestsystem.management.manager.StandardRecipeManager;
import com.minecolonies.api.util.constant.NbtTagConstants;
import com.minecolonies.fabric.capability.MinecoloniesColonySavedData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.registries.BuiltInRegistries;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import com.minecolonies.coremod.colony.buildings.modules.WorkerBuildingModule;
import com.minecolonies.coremod.colony.buildings.modules.BuildingResourcesModule;
import com.minecolonies.fabric.event.level.BlockEvent;
import com.minecolonies.fabric.common.util.BlockSnapshot;
import com.minecolonies.fabric.common.MinecraftForge;
import com.minecolonies.coremod.colony.Colony;
import com.minecolonies.api.colony.buildings.ModBuildings;
import com.minecolonies.api.colony.buildings.modules.ITickingModule;
import com.minecolonies.api.colony.buildings.modules.ISettingsModule;
import com.minecolonies.api.colony.buildings.modules.IBuildingModule;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.requestsystem.data.IRequestResolverRequestAssignmentDataStore;
import net.minecraft.world.level.block.Block;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import com.minecolonies.fabric.inventory.ContainerUpdateHooks;
import java.util.Collection;
import java.util.HashSet;
import com.minecolonies.api.util.constant.TypeConstants;
import com.minecolonies.api.colony.requestsystem.StandardFactoryController;
import com.minecolonies.api.colony.requestsystem.requester.IRequester;
import com.minecolonies.api.colony.requestsystem.requestable.IRequestable;
import com.minecolonies.api.colony.requestsystem.request.IRequest;
import com.minecolonies.api.colony.requestsystem.manager.IRequestManager;
import com.minecolonies.coremod.colony.requestsystem.resolvers.StandardPlayerRequestResolver;
import com.minecolonies.coremod.colony.requestsystem.data.StandardRequestResolverRequestAssignmentDataStore;
import com.minecolonies.coremod.colony.requestsystem.management.manager.StandardRequestManager;
import com.minecolonies.fabric.inventory.ItemStackHandler;
import com.minecolonies.api.util.InventoryUtils;
import com.minecolonies.api.inventory.api.CombinedItemHandler;
import java.util.Map;
import java.util.HashMap;
import com.minecolonies.api.colony.requestsystem.token.IToken;
import com.minecolonies.coremod.colony.requestsystem.resolvers.StandardRetryingRequestResolver;
import java.util.Arrays;
import java.lang.management.ManagementFactory;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import com.minecolonies.coremod.colony.requestsystem.locations.StaticLocation;
import com.minecolonies.coremod.colony.jobs.JobDeliveryman;
import com.minecolonies.api.colony.requestsystem.requestable.deliveryman.Delivery;
import com.minecolonies.api.colony.requestsystem.request.RequestState;
import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.tileentities.TileEntityColonyBuilding;
import com.minecolonies.api.util.constant.Constants;
import com.minecolonies.coremod.entity.citizen.EntityCitizen;
import com.mojang.authlib.GameProfile;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Local-only Fabric test fixture. Requires a disposable, explicitly marked
 * loopback server. It is never registered by the MineColonies distribution.
 */
public final class ColonyLoadProbe implements ModInitializer
{
    private static final boolean INTEGRATED = Boolean.getBoolean("probe.integrated");
    private static final BlockPos CENTER = INTEGRATED ? new BlockPos(0, 65, 0) : new BlockPos(6400, 65, 6400);
    private static final Path ORDER = Path.of("probe-order");
    private static final UUID OWNER = UUID.fromString("61473a5b-c788-49bc-9e27-23a9e76b7403");
    private final List<ICitizenData> citizens = new ArrayList<>();
    private final Vec3[] previous = new Vec3[100];
    private final BlockPos[] goals = new BlockPos[100];
    private IColony colony;
    private ServerPlayer player;
    private int target, phase, ticks, issued, reached, startTick;
    private boolean moving, ready, failed;
    private double distance;
    private boolean trips;
    private final int[] departure = new int[100];
    private final int[] leg = new int[100];
    private final int[] travel = new int[300];
    private int timeouts, completed;
    private ColonyScenarioProbe.Construction construction;
    private ColonyScenarioProbe.Raid raid;

    @Override
    public void onInitialize()
    {
        if (Boolean.getBoolean("probe.colony")) ServerTickEvents.END_SERVER_TICK.register(this::tick);
    }

    private void create(MinecraftServer server) throws Exception
    {
        final ServerLevel level = server.overworld();
        if (!IColonyManager.getInstance().getAllColonies().isEmpty() || !level.isPositionEntityTicking(CENTER)
              || !StructurePacks.waitUntilFinishedLoading())
            throw new IllegalStateException("Expected an empty test world with the player near the colony");
        if (INTEGRATED)
        {
            final Path root = server.getWorldPath(LevelResource.ROOT).toRealPath();
            if (server.isDedicatedServer() || server.getPlayerCount() != 1
                  || !root.equals(Path.of("saves", "Probe").toAbsolutePath().normalize())
                  || !Files.readString(root.resolve("datapacks/probe/pack.mcmeta")).contains("Destiny offline test"))
                throw new IllegalStateException("Expected a disposable single-player test scene");
            player = server.getPlayerList().getPlayers().get(0);
            if (!"PackProbe".equals(player.getGameProfile().getName()) || player.level() != level)
                throw new IllegalStateException("Unexpected observer");
            player.setGameMode(GameType.CREATIVE);
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
            player.teleportTo(level, 0.5, 84.5, 43.5, 180, 24);
        }
        else
        {
            if (!server.isDedicatedServer() || !"127.0.0.1".equals(server.getLocalIp()) || server.getPlayerCount() != 0)
                throw new IllegalStateException("Expected empty loopback laboratory");
            player = new ServerPlayer(server, level, new GameProfile(OWNER, "BenchColony"));
            // A test observer has no socket. Never queue vanilla packets while ramping up.
            server.getPlayerList().placeNewPlayer(new Connection(PacketFlow.SERVERBOUND)
            {
                @Override public void send(Packet<?> packet, PacketSendListener listener) { }
            }, player);
            player.teleportTo(level, CENTER.getX() + 0.5, CENTER.getY(), CENTER.getZ() + 1.5, 0, 0);
        }
        player.setInvulnerable(true);
        level.setBlockAndUpdate(CENTER, ModBlocks.blockHutTownHall.defaultBlockState());
        colony = IColonyManager.getInstance().createColony(level, CENTER, player, "Load Probe", Constants.DEFAULT_STYLE);
        colony.setMoveIn(false);
        final TileEntityColonyBuilding hut = (TileEntityColonyBuilding) level.getBlockEntity(CENTER);
        hut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        hut.setBlueprintPath("fundamentals/townhall1.blueprint");
        hut.setSchematicName("townhall1");
        if (colony.getBuildingManager().addNewBuilding(hut, level) == null || !colony.hasTownHall())
            throw new IllegalStateException("Missing town hall");
        System.out.println("LOAD_CREATED " + colony.getID());
    }

    /** A bounded synchronous microbenchmark on a disposable server. No timers wrap request construction. */
    private static void walk(final ServerLevel level)
    {
        final var counter = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
        final long thread = Thread.currentThread().getId();
        final var citizen = new EntityCitizen(ModEntities.CITIZEN, level);
        citizen.setMaxUpStep(0);
        citizen.setSilent(true);
        final Vec3 forward = new Vec3(0.24, -0.0784, 0);
        final Vec3 backward = new Vec3(-0.24, -0.0784, 0);
        final Vec3 down = new Vec3(0, -0.0784, 0);
        final BlockPos pos = new BlockPos(6422, 65, 6422);
        for (final String kind : List.of("walk", "edge", "wall", "rest"))
        {
            final BlockPos at = kind.equals("edge") ? pos.east(9) : pos;
            final boolean wall = kind.equals("wall");
            final boolean still = kind.equals("rest");
            if (wall) level.setBlockAndUpdate(at.east(), Blocks.STONE.defaultBlockState());
            final long[] elapsed = new long[61];
            final long[] allocated = new long[61];
            long checksum = 0;
            long cpuStart = 0;
            for (int rep = -45; rep < elapsed.length; ++rep)
            {
                citizen.setPos(Vec3.atBottomCenterOf(at));
                citizen.setOnGround(true);
                long digest = 0;
                if (rep == 0) cpuStart = counter.getCurrentThreadCpuTime();
                final long a = counter.getThreadAllocatedBytes(thread);
                final long t = System.nanoTime();
                for (int i = 0; i < 512; ++i)
                {
                    citizen.move(MoverType.SELF, still ? down : (i & 7) < 4 ? forward : backward);
                    if (!citizen.onGround() || citizen.getY() != 65) throw new IllegalStateException("Lost ground");
                    digest += Math.round(citizen.getX() * 1000);
                }
                final long time = System.nanoTime() - t;
                final long bytes = counter.getThreadAllocatedBytes(thread) - a;
                if (rep == -45) checksum = digest;
                if (checksum != digest) throw new IllegalStateException("Walk varied " + kind);
                if (rep >= 0)
                {
                    elapsed[rep] = time;
                    allocated[rep] = bytes;
                }
            }
            final long cpu = (counter.getCurrentThreadCpuTime() - cpuStart) / elapsed.length;
            if (wall) level.setBlockAndUpdate(at.east(), Blocks.AIR.defaultBlockState());
            java.util.Arrays.sort(elapsed);
            java.util.Arrays.sort(allocated);
            System.out.println("WALK_REPORT " + kind + " 512 " + checksum + " " + allocated[30] + " " + elapsed[30]
              + " " + elapsed[57] + " " + cpu);
        }
        System.out.println("WALK_DONE");
    }

    private void queue(final ServerLevel level) throws Exception
    {
        if (colony.getCitizenManager().getCurrentCitizenCount() != 0) throw new IllegalStateException("Not an empty fixture");
        final ICitizenData citizen = colony.getCitizenManager().spawnOrCreateCivilian(null, level, CENTER.east(2), true);
        citizen.getEntity().orElseThrow().setPos(6402.5, 65.0, 6400.5);
        final JobDeliveryman courier = new JobDeliveryman(citizen);
        final var manager = colony.getRequestManager();
        final var requester = colony.getBuildingManager().getBuilding(CENTER).getRequester();
        final var choose = JobDeliveryman.class.getDeclaredMethod("prioritizeNextTask");
        choose.setAccessible(true);
        final var counter = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
        final long thread = Thread.currentThread().getId();
        final StaticLocation source = new StaticLocation(CENTER.east(4), level.dimension());
        int count = 0;
        for (final int length : new int[]{2, 8, 32, 96})
        {
            while (count < length)
            {
                final StaticLocation target = new StaticLocation(CENTER.east(6 + 2 * (count % 7)), level.dimension());
                final Delivery item = new Delivery(source, target, new ItemStack(Items.STONE, 4), 2);
                final var token = manager.createRequest(requester, item);
                manager.updateRequestState(token, RequestState.IN_PROGRESS);
                courier.addRequest(token, count++);
            }
            final var head = courier.getCurrentTask();
            final long[] scoreBytes = new long[31], chooseBytes = new long[31], scoreNanos = new long[31], chooseNanos = new long[31];
            int position = -1;
            for (int i = -15; i < scoreBytes.length; ++i)
            {
                final long a = counter.getThreadAllocatedBytes(thread);
                final long t0 = System.nanoTime();
                final var score = courier.getScoreForDelivery(head);
                final long t1 = System.nanoTime();
                final long b = counter.getThreadAllocatedBytes(thread);
                choose.invoke(courier);
                final long t2 = System.nanoTime();
                final long c = counter.getThreadAllocatedBytes(thread);
                if (courier.getCurrentTask() != head || !Double.isFinite(score.getA()) ||
                      (position != -1 && score.getB() != position)) throw new IllegalStateException("Unstable dispatch");
                position = score.getB();
                if (i >= 0)
                {
                    scoreBytes[i] = b - a;
                    scoreNanos[i] = t1 - t0;
                    chooseBytes[i] = c - b;
                    chooseNanos[i] = t2 - t1;
                }
            }
            for (long[] samples : new long[][] {scoreBytes, chooseBytes, scoreNanos, chooseNanos}) Arrays.sort(samples);
            System.out.println("QUEUE_REPORT " + length + " " + position + " " + scoreBytes[15] + " " + chooseBytes[15]
              + " " + scoreNanos[15] + " " + chooseNanos[15]);
        }
        assignment(source, requester, counter, thread);
        colonyUpdates(level, counter, thread);
        containers(level, counter, thread);
        // Include the real resolver countdown but do not dispatch the synthetic tokens.
        final var retry = new StandardRetryingRequestResolver(courier.getCurrentTask().getId(), source);
        retry.updateManager(manager);
        final Map<IToken<?>, Integer> schedule = new HashMap<>();
        final List<IToken<?>> tokens = courier.getTaskQueue();
        final Map<IToken<?>, Integer> attempts = new HashMap<>();
        for (int length : new int[]{0, 1, 10, 96})
        {
            for (int i = 0; i < length; ++i)
            {
                schedule.put(tokens.get(i), 1200);
                attempts.put(tokens.get(i), 1);
            }
            retry.updateData(attempts, schedule);
            for (int i = 0; i < 100; ++i) retry.tick();
            final long a = counter.getThreadAllocatedBytes(thread);
            final long t0 = System.nanoTime();
            for (int i = 0; i < 400; ++i) retry.tick();
            final long t1 = System.nanoTime();
            final long b = counter.getThreadAllocatedBytes(thread);
            final Map<IToken<?>, Integer> left = retry.getDelays();
            if (left.size() != length || left.values().stream().anyMatch(t -> t != 700))
                throw new IllegalStateException("Unexpected retry countdown");
            System.out.println("RETRY_REPORT " + length + " " + (b - a) / 400 + " " + (t1 - t0) / 400);
        }
        for (int length : new int[]{1, 8, 32, 96})
        {
            final ItemStackHandler[] racks = new ItemStackHandler[length];
            for (int i = 0; i < length; i++)
            {
                racks[i] = new ItemStackHandler(27);
                for (int j = 0; j < 27; j += 3)
                {
                    racks[i].setStackInSlot(j, new ItemStack(j % 2 == 0 ? Items.STONE : Items.DIRT, 12));
                }
            }
            final CombinedItemHandler storage = new CombinedItemHandler("Queue", racks);
            final long[] bytes = new long[51], nanos = new long[51];
            for (int i = -80; i < bytes.length; ++i)
            {
                final long a = counter.getThreadAllocatedBytes(thread);
                final long t0 = System.nanoTime();
                final int stone = InventoryUtils.getItemCountInItemHandler(storage, Items.STONE);
                final int stacks = InventoryUtils.getAmountOfStacksInItemHandler(storage);
                final long free = InventoryUtils.openSlotCount(storage);
                final long t1 = System.nanoTime();
                final long b = counter.getThreadAllocatedBytes(thread);
                if (stone != length * 60 || stacks != length * 9 || free != length * 18)
                    throw new IllegalStateException("Unexpected rack contents");
                if (i >= 0)
                {
                    bytes[i] = b - a;
                    nanos[i] = t1 - t0;
                }
            }
            Arrays.sort(bytes);
            Arrays.sort(nanos);
            System.out.println("RACK_REPORT " + length + " " + bytes[25] + " " + nanos[25]);
        }
        modules(ModBuildings.guardTower.get().produceBuilding(CENTER.west(8), colony));
        claims(level);
        materials(level, citizen, counter, thread);
        savedState(level, counter, thread);
        recipeLookup(counter, thread);
        workerRecipes(counter, thread);
        placement(level, counter, thread);
        rackContents(level, counter, thread);
        hutInventories(level, counter, thread);
        System.out.println("QUEUE_DONE");
    }

    /** Resolve after ordinary hut ticks and check both the live view and a real storage replacement. */
    private void hutInventories(final ServerLevel level, final com.sun.management.ThreadMXBean counter, final long thread)
    {
        final var building = colony.getBuildingManager().getBuilding(CENTER);
        final var hut = (TileEntityColonyBuilding) level.getBlockEntity(CENTER);
        final var capability = ForgeCapabilities.ITEM_HANDLER;
        final BlockPos start = CENTER.offset(-39, 0, -39);
        int placed = 0;
        for (final int length : new int[]{0, 1, 12, 48})
        {
            while (placed < length)
            {
                final BlockPos pos = start.offset(placed % 8, 0, placed / 8);
                level.setBlockAndUpdate(pos, Blocks.BARREL.defaultBlockState());
                building.addContainerPosition(pos);
                ++placed;
            }
            final int expected = 27 * (length + 1);
            final long[] bytes = new long[31], nanos = new long[31];
            int changes = 0;
            var previous = building.getCapability(capability, null).orElseThrow();
            for (int i = -15; i < bytes.length; ++i)
            {
                int slots = 0;
                final long a = counter.getThreadAllocatedBytes(thread);
                final long t0 = System.nanoTime();
                for (int op = 0; op < 16; ++op)
                {
                    hut.tick();
                    final var handler = building.getCapability(capability, null).orElseThrow();
                    if (handler != previous && i >= 0) ++changes;
                    previous = handler;
                    slots += handler.getSlots();
                }
                final long t1 = System.nanoTime();
                final long b = counter.getThreadAllocatedBytes(thread);
                if (slots != 16 * expected) throw new IllegalStateException("Unexpected hut inventory " + slots + " instead of " + 16 * expected);
                if (i >= 0)
                {
                    bytes[i] = b - a;
                    nanos[i] = t1 - t0;
                }
            }
            Arrays.sort(bytes);
            Arrays.sort(nanos);
            System.out.println("HUT_VIEWS " + length + " " + changes + " " + bytes[15] + " " + nanos[15]);
        }
        level.setBlockAndUpdate(start, Blocks.CHEST.defaultBlockState());
        ((ChestBlockEntity) level.getBlockEntity(start)).setItem(2, new ItemStack(Items.IRON_INGOT, 3));
        hut.tick();
        if (InventoryUtils.getItemCountInItemHandler(building.getCapability(capability, null).orElseThrow(), Items.IRON_INGOT) != 3)
            throw new IllegalStateException("Stale container view");

        final var stack = new ItemStack(Items.CLAY_BALL, 2);
        final long[] bytes = new long[31], nanos = new long[31];
        for (int i = -15; i < bytes.length; ++i)
        {
            final long a = counter.getThreadAllocatedBytes(thread);
            final long t0 = System.nanoTime();
            for (int j = 0; j < 32; ++j) building.overruleNextOpenRequestWithStack(stack);
            final long t1 = System.nanoTime();
            final long b = counter.getThreadAllocatedBytes(thread);
            if (i >= 0)
            {
                bytes[i] = b - a;
                nanos[i] = t1 - t0;
            }
        }
        Arrays.sort(bytes);
        Arrays.sort(nanos);
        System.out.println("HUT_REQUEST " + 32 + " " + bytes[15] + " " + nanos[15]);
    }

    /** Real rack in a loaded chunk. The mutation benchmark consumes no items overall. */
    private static void rackContents(final ServerLevel level, final com.sun.management.ThreadMXBean counter, final long thread) throws Exception
    {
        final BlockPos pos = CENTER.offset(32, 0, -40);
        level.setBlockAndUpdate(pos, ModBlocks.blockRack.defaultBlockState());
        final TileEntityRack rack = (TileEntityRack) level.getBlockEntity(pos);
        final int slots = rack.getInventory().getSlots();
        // Measure the exact same block-entity update NBT used for chunk and delta sync.
        final var wire = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer(4096));
        try
        {
            for (final int last : new int[] {-1, 0, 4, 26})
            {
                if (last >= 0) rack.getInventory().setStackInSlot(last, new ItemStack(Items.STONE, last + 1));
                final long[] bytes = new long[31], nanos = new long[31];
                for (int i = -15; i < bytes.length; ++i)
                {
                    wire.clear();
                    final long a = counter.getThreadAllocatedBytes(thread);
                    final long t0 = System.nanoTime();
                    for (int j = 0; j < 32; ++j)
                    {
                        wire.clear();
                        wire.writeNbt(rack.getUpdateTag());
                    }
                    final long t1 = System.nanoTime();
                    final long b = counter.getThreadAllocatedBytes(thread);
                    if (i >= 0)
                    {
                        bytes[i] = b - a;
                        nanos[i] = t1 - t0;
                    }
                }
                Arrays.sort(bytes);
                Arrays.sort(nanos);
                final int length = wire.readableBytes();
                final var tag = wire.readNbt();
                final var test = new TileEntityRack(pos, rack.getBlockState());
                test.load(tag);
                for (int slot = 0; slot < slots; ++slot)
                {
                    if (!ItemStack.matches(test.getInventory().getStackInSlot(slot), rack.getInventory().getStackInSlot(slot)))
                        throw new IllegalStateException("Shifted slot " + slot);
                }
                // Also exercise earlier releases' readers with compact empty compounds.
                final var inventory = tag.getList("inventory", net.minecraft.nbt.Tag.TAG_COMPOUND);
                for (int i = 0; i < inventory.size(); i++)
                    if (rack.getInventory().getStackInSlot(i).isEmpty()) inventory.set(i, new net.minecraft.nbt.CompoundTag());
                test.load(tag);
                for (int i = 0; i < slots; i++)
                    if (!ItemStack.matches(test.getInventory().getStackInSlot(i), rack.getInventory().getStackInSlot(i)))
                        throw new IllegalStateException("Bad empty rack entry at " + i);
                System.out.println("RACK_WIRE " + last + " " + length + " " + bytes[15] + " " + nanos[15]);
            }
        }
        finally
        {
            wire.release();
        }
        for (int slot = 0; slot < slots; ++slot) rack.getInventory().setStackInSlot(slot, ItemStack.EMPTY);
        // The built-in compatibility rules ignore extra tags on stone but distinguish Potion on arrows.
        final ItemStack plain = new ItemStack(Items.STONE, 16);
        final ItemStack tagged = plain.copy();
        tagged.getOrCreateTag().putInt("Probe", 1);
        rack.getInventory().setStackInSlot(0, plain);
        rack.getInventory().setStackInSlot(1, tagged);
        if (rack.getCount(plain, false, false) != 32 || rack.getAllContent().size() != 1
          || !ItemStack.isSameItemSameTags(tagged, rack.getInventory().getStackInSlot(1)))
            throw new IllegalStateException("Compatibility rule or physical NBT mismatch");
        final var potions = net.minecraft.core.registries.BuiltInRegistries.POTION.keySet().stream().sorted().limit(slots).toList();
        for (int i = 0; i < slots; ++i)
        {
            final ItemStack stack = new ItemStack(Items.TIPPED_ARROW, 16);
            stack.getOrCreateTag().putString("Potion", potions.get(i).toString());
            rack.getInventory().setStackInSlot(i, stack);
        }
        final var saved = rack.saveWithFullMetadata();
        final ItemStack sample = rack.getInventory().getStackInSlot(0).copy();
        for (int mode = 0; mode < 2; ++mode)
        {
            final long[] bytes = new long[31], nanos = new long[31];
            for (int i = -15; i < bytes.length; ++i)
            {
                final long a = counter.getThreadAllocatedBytes(thread);
                final long t0 = System.nanoTime();
                if (mode == 0)
                {
                    final var inv = rack.getInventory();
                    for (int j = 0; j < 16; ++j)
                    {
                        final ItemStack moved = inv.extractItem(0, 1, false);
                        if (!ItemStack.isSameItemSameTags(sample, moved) || rack.getCount(sample, false, false) != 15
                          || !inv.insertItem(0, moved, false).isEmpty()) throw new IllegalStateException("Incorrect rack delta " + rack.getCount(sample, false, false));
                    }
                }
                else rack.load(saved);
                final long t1 = System.nanoTime();
                final long b = counter.getThreadAllocatedBytes(thread);
                if (rack.getFreeSlots() != 0 || rack.getAllContent().size() != slots
                  || rack.getCount(sample, false, false) != 16 || rack.getCount(sample, true, true) != slots * 16)
                    throw new IllegalStateException("Wrong live rack index");
                if (i >= 0)
                {
                    bytes[i] = b - a;
                    nanos[i] = t1 - t0;
                }
            }
            Arrays.sort(bytes);
            Arrays.sort(nanos);
            System.out.println("RACK_INDEX " + mode + " " + slots + " " + bytes[15] + " " + nanos[15]);
        }
        final var chunk = level.getChunkAt(pos.south(16));
        java.lang.reflect.Method optimized;
        try
        {
            optimized = BlockMinecoloniesRack.class.getMethod("scheduleLoadedRacks", ServerLevel.class, net.minecraft.world.level.chunk.LevelChunk.class);
        }
        catch (NoSuchMethodException baseline)
        {
            optimized = null;
        }
        for (int size : new int[]{0, 96})
        {
            final var origin = chunk.getPos().getBlockAt(0, 65, 0);
            for (int i = 0; i < size; ++i) level.setBlockAndUpdate(origin.offset(i % 12, 0, i / 12), Blocks.BARREL.defaultBlockState());
            if (chunk.getBlockEntitiesPos().size() != size) throw new IllegalStateException("Occupied rack scan fixture");
            final long[] bytes = new long[31], nanos = new long[31];
            for (int i = -15; i < bytes.length; ++i)
            {
                final long a = counter.getThreadAllocatedBytes(thread);
                final long t0 = System.nanoTime();
                for (int j = 0; j < 32; ++j)
                {
                    if (optimized != null) optimized.invoke(null, level, chunk);
                    else
                    {
                        for (final BlockPos spot : chunk.getBlockEntitiesPos())
                        {
                            if (chunk.getBlockState(spot).getBlock() instanceof BlockMinecoloniesRack block)
                                level.scheduleTick(spot, block, 1);
                        }
                    }
                }
                final long t1 = System.nanoTime();
                final long b = counter.getThreadAllocatedBytes(thread);
                if (i >= 0)
                {
                    bytes[i] = b - a;
                    nanos[i] = t1 - t0;
                }
            }
            Arrays.sort(bytes);
            Arrays.sort(nanos);
            System.out.println("RACK_SCAN " + size + " " + (optimized != null) + " " + bytes[15] + " " + nanos[15]);
        }
    }

    /** Two identical sequences using the mod helper and the vanilla update path in the same world. */
    private static void placement(final ServerLevel level, final com.sun.management.ThreadMXBean counter, final long thread)
    {
        final BlockPos pos = CENTER.above(4).west(6);
        final var before = level.getBlockState(pos);
        final var navigators = FabricVanillaCompat.navigatingMobs(level);
        final int startCount = navigators.size();
        final List<Mob> herd = new ArrayList<>();
        try
        {
            for (final int extra : new int[]{0, 16, 64, 128})
            {
                while (herd.size() < extra)
                {
                    final Mob cow = EntityType.COW.create(level);
                    cow.moveTo(CENTER.getX() + 12.5 + herd.size() % 16, CENTER.getY(), CENTER.getZ() + 12.5 + herd.size() / 16);
                    cow.setNoAi(true);
                    if (!level.addFreshEntity(cow)) throw new IllegalStateException("Could not add local navigator");
                    herd.add(cow);
                }
                if (!navigators.containsAll(herd)) throw new IllegalStateException("Mobs missing from world navigation set");
                for (int shape = 0; shape < 2; ++shape)
                {
                    final var stateA = Blocks.STONE.defaultBlockState();
                    final var stateB = (shape == 0 ? Blocks.DIRT : Blocks.AIR).defaultBlockState();
                    level.setBlock(pos, stateB, Block.UPDATE_ALL);
                    final long[][] bytes = new long[2][25], nanos = new long[2][25];
                    for (int round = -10; round < bytes[0].length; ++round)
                    {
                        for (int variant = 0; variant < 2; ++variant)
                        {
                            final int mode = (round + variant) & 1;
                            final long start = counter.getThreadAllocatedBytes(thread);
                            final long beforeTime = System.nanoTime();
                            for (int i = 0; i < 16; ++i)
                            {
                                final var state = (i & 1) == 0 ? stateA : stateB;
                                final boolean ok = mode == 0 ? WorldUtil.setBlockState(level, pos, state) : level.setBlock(pos, state, Block.UPDATE_ALL);
                                if (!ok) throw new AssertionError("Block update did not take effect");
                            }
                            final long elapsed = System.nanoTime() - beforeTime;
                            final long delta = counter.getThreadAllocatedBytes(thread) - start;
                            if (level.getBlockState(pos) != stateB || navigators.size() != startCount + extra || !navigators.containsAll(herd))
                                throw new AssertionError("Different world after placement");
                            if (round >= 0)
                            {
                                bytes[mode][round] = delta;
                                nanos[mode][round] = elapsed;
                            }
                        }
                    }
                    for (int mode = 0; mode < 2; ++mode)
                    {
                        Arrays.sort(bytes[mode]);
                        Arrays.sort(nanos[mode]);
                        System.out.println("PLACEMENT_REPORT " + navigators.size() + " " + shape + " " + mode + " " + bytes[mode][12] + " " + nanos[mode][12]);
                    }
                }
            }
        }
        finally
        {
            for (final Mob animal : herd) animal.discard();
            level.setBlock(pos, before, Block.UPDATE_ALL);
        }
    }

    private static void workerRecipes(final com.sun.management.ThreadMXBean counter, final long thread)
    {
        final var registry = CustomRecipeManager.getInstance();
        final String key = registry.getAllRecipes().entrySet().stream()
          .max(java.util.Comparator.comparingInt(e -> e.getValue().size())).orElseThrow().getKey();
        final int expected = registry.getRecipes(key).size();
        final long[] bytes = new long[31], nanos = new long[31];
        for (int round = -13; round < bytes.length; ++round)
        {
            int total = 0;
            final long start = counter.getThreadAllocatedBytes(thread);
            final long before = System.nanoTime();
            for (int i = 0; i < 16; ++i)
            {
                total += registry.getRecipes(key).size();
            }
            final long elapsed = System.nanoTime() - before;
            final long delta = counter.getThreadAllocatedBytes(thread) - start;
            if (total != expected * 16 || total == 0) throw new AssertionError("Unstable worker recipes");
            if (round >= 0)
            {
                bytes[round] = delta;
                nanos[round] = elapsed;
            }
        }
        Arrays.sort(bytes);
        Arrays.sort(nanos);
        System.out.println("WORKER_RECIPES " + key + " " + expected + " " + bytes[15] + " " + nanos[15]);
    }

    /** Adding a batch of worker recipes, checking each token before learning the next one. */
    private static void recipeLookup(final com.sun.management.ThreadMXBean counter, final long thread)
    {
        final var manager = new StandardRecipeManager();
        final var factory = StandardFactoryController.getInstance();
        final IRecipeStorage[] inputs = new IRecipeStorage[128];
        final var outputs = BuiltInRegistries.ITEM.stream().filter(i -> i instanceof net.minecraft.world.item.BlockItem)
          .map(ItemStack::new).filter(s -> !s.isEmpty()).limit(inputs.length).toList();
        for (int i = 0; i < inputs.length; ++i)
        {
            final IToken<?> token = factory.getNewInstance(TypeConstants.ITOKEN);
            inputs[i] = factory.getNewInstance(TypeConstants.RECIPE, token,
              List.of(new ItemStorage(new ItemStack(Items.COBBLESTONE))), 1, outputs.get(i), Blocks.FURNACE);
        }
        for (final int length : new int[]{1, 16, 64, 128})
        {
            final long[][] bytes = new long[2][31], nanos = new long[2][31];
            for (int round = -13; round < bytes[0].length; ++round)
            {
                for (int variant = 0; variant < 2; ++variant)
                {
                    final int mode = (round + variant) & 1;
                    manager.reset();
                    final long start = counter.getThreadAllocatedBytes(thread);
                    final long before = System.nanoTime();
                    for (int i = 0; i < length; ++i)
                    {
                        final IToken<?> id = manager.checkOrAddRecipe(inputs[i]);
                        final var result = mode == 0 ? manager.getRecipes().get(id) : manager.getRecipe(id);
                        if (result != inputs[i]) throw new AssertionError("Wrong recipe at " + i);
                    }
                    final long elapsed = System.nanoTime() - before;
                    final long delta = counter.getThreadAllocatedBytes(thread) - start;
                    if (round >= 0)
                    {
                        bytes[mode][round] = delta;
                        nanos[mode][round] = elapsed;
                    }
                }
            }
            for (int mode = 0; mode < 2; ++mode)
            {
                Arrays.sort(bytes[mode]);
                Arrays.sort(nanos[mode]);
                System.out.println("RECIPE_REPORT " + length + " " + mode + " " + bytes[mode][15] + " " + nanos[mode][15]);
            }
        }
    }

    /** CPU and allocation cost of building a save snapshot. Does not include compression or disk I/O. */
    private void savedState(final ServerLevel level, final com.sun.management.ThreadMXBean counter, final long thread)
    {
        final var owner = MinecoloniesColonySavedData.get(level);
        for (int changed = 0; changed < 2; ++changed)
        {
            final long[] bytes = new long[21], nanos = new long[21];
            for (int i = -8; i < bytes.length; ++i)
            {
                if (changed == 1) colony.markDirty();
                final long start = counter.getThreadAllocatedBytes(thread);
                final long before = System.nanoTime();
                final var payload = owner.save(new CompoundTag());
                final long elapsed = System.nanoTime() - before;
                final long delta = counter.getThreadAllocatedBytes(thread) - start;
                if (i >= 0)
                {
                    nanos[i] = elapsed;
                    bytes[i] = delta;
                }
                final var saved = payload.getList(NbtTagConstants.TAG_COLONIES, 10);
                if (saved.size() != 1 || !saved.getCompound(0).equals(colony.getColonyTag())) throw new AssertionError("Save omitted colony");
            }
            Arrays.sort(bytes);
            Arrays.sort(nanos);
            System.out.println("SAVED_STATE " + changed + " " + bytes[10] + " " + nanos[10]);
        }
    }

    /** Other loaded colonies, without simulating their chunks or their citizens. */
    private static final class OtherColony extends Colony
    {
        OtherColony(final int id, final ServerLevel level)
        {
            super(id, level);
        }
    }

    private void claims(final ServerLevel level)
    {
        final var counter = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
        final long thread = Thread.currentThread().getId();
        final List<OtherColony> others = new ArrayList<>();
        final var placement = new BlockEvent.EntityPlaceEvent(BlockSnapshot.create(level.dimension(), level, CENTER.east(3)),
          Blocks.DIRT.defaultBlockState(), player);
        try
        {
            for (final int count : new int[] {1, 10, 50, 1})
            {
                if (count == 1)
                {
                    for (final var other : others) other.onWorldUnload(level);
                    others.clear();
                }
                while (others.size() + 1 < count) others.add(new OtherColony(10000 + others.size(), level));
                final long[] bytes = new long[31], nanos = new long[31];
                final int calls = 128;
                for (int sample = -19; sample < bytes.length; ++sample)
                {
                    final long start = counter.getThreadAllocatedBytes(thread);
                    final long before = System.nanoTime();
                    for (int i = 0; i < calls; ++i)
                    {
                        if (MinecraftForge.EVENT_BUS.post(placement)) throw new AssertionError("Owner denied");
                    }
                    final long elapsed = System.nanoTime() - before;
                    final long delta = counter.getThreadAllocatedBytes(thread) - start;
                    if (sample >= 0)
                    {
                        nanos[sample] = elapsed;
                        bytes[sample] = delta;
                    }
                }
                Arrays.sort(bytes);
                Arrays.sort(nanos);
                System.out.println("PROTECTION_REPORT " + count + " " + calls + " " + bytes[15] + " " + nanos[15]);
            }
        }
        finally
        {
            for (final var other : others) other.onWorldUnload(level);
        }
    }

    private static boolean hasSnapshots()
    {
        try
        {
            IBuilding.class.getMethod("getAssignedCitizenSnapshot");
            return true;
        }
        catch (final NoSuchMethodException olderVersion)
        {
            return false;
        }
    }

    private static volatile Object result;
    private static void modules(final IBuilding building)
    {
        final var counter = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
        final long thread = Thread.currentThread().getId();
        if (!building.hasModule(ISettingsModule.class)) throw new IllegalStateException("Missing settings module");
        final int last = hasSnapshots() ? 6 : 4;
        for (int kind = 0; kind <= last; ++kind)
        {
            final long[] bytes = new long[31], nanos = new long[31];
            final int calls = 128;
            for (int sample = -19; sample < bytes.length; ++sample)
            {
                final long start = counter.getThreadAllocatedBytes(thread);
                final long before = System.nanoTime();
                for (int i = 0; i < calls; ++i)
                {
                    result = switch (kind)
                    {
                        case 0 -> building.getFirstModuleOccurance(ISettingsModule.class);
                        case 1 -> building.getModuleMatching(IBuildingModule.class, module -> module instanceof ISettingsModule);
                        case 2 -> building.getModulesByType(ITickingModule.class);
                        case 3 -> building.getAllAssignedCitizen();
                        case 4 -> building.hasModule(ISettingsModule.class);
                        case 5 -> building.getModuleSnapshot(ITickingModule.class);
                        default -> building.getAssignedCitizenSnapshot();
                    };
                }
                final long elapsed = System.nanoTime() - before;
                final long delta = counter.getThreadAllocatedBytes(thread) - start;
                if (sample >= 0)
                {
                    nanos[sample] = elapsed;
                    bytes[sample] = delta;
                }
            }
            Arrays.sort(bytes);
            Arrays.sort(nanos);
            System.out.println("MODULE_REPORT " + kind + " " + calls + " " + bytes[15] + " " + nanos[15]);
        }
        result = null;
    }

    private void materials(final ServerLevel level, final ICitizenData worker,
      final com.sun.management.ThreadMXBean counter, final long thread)
    {
        final BlockPos at = CENTER.south(5);
        level.setBlockAndUpdate(at, ModBlocks.blockHutBuilder.defaultBlockState());
        final var hut = (TileEntityColonyBuilding) level.getBlockEntity(at);
        hut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        hut.setBlueprintPath("fundamentals/builder1.blueprint");
        hut.setSchematicName("builder1");
        final var building = colony.getBuildingManager().addNewBuilding(hut, level);
        final var assignment = building.getFirstModuleOccurance(WorkerBuildingModule.class);
        if (worker.getJob() != null) worker.setJob(null);
        if (!assignment.assignCitizen(worker)) throw new IllegalStateException("No active builder");
        final var resources = building.getFirstModuleOccurance(BuildingResourcesModule.class);
        final var chest = new CountingChest(at.east(2));
        for (int slot = 0; slot < 27; ++slot) chest.setItem(slot, new ItemStack(Items.STONE, 24));
        level.setBlockAndUpdate(chest.getBlockPos(), Blocks.CHEST.defaultBlockState());
        level.setBlockEntity(chest);
        building.addContainerPosition(chest.getBlockPos());
        worker.getInventory().setStackInSlot(0, new ItemStack(Items.STONE, 7));
        final var types = BuiltInRegistries.ITEM.stream()
          .filter(i -> i instanceof net.minecraft.world.item.BlockItem && i != Items.STONE)
          .map(ItemStack::new).filter(s -> !s.isEmpty() && s.getMaxStackSize() == 64)
          .limit(95).toList();
        final var packet = new FriendlyByteBuf(Unpooled.buffer());
        try
        {
            for (final int length : new int[]{1, 8, 32, 96})
            {
                resources.resetNeededResources();
                resources.addNeededResource(new ItemStack(Items.STONE), 656);
                for (int i = 1; i < length; ++i) resources.addNeededResource(types.get(i - 1), i);
                final long[] bytes = new long[31], nanos = new long[31];
                for (int i = -19; i < bytes.length; ++i)
                {
                    packet.clear();
                    chest.reads = 0;
                    final long start = counter.getThreadAllocatedBytes(thread);
                    final long before = System.nanoTime();
                    resources.serializeToView(packet);
                    final long elapsed = System.nanoTime() - before;
                    final long delta = counter.getThreadAllocatedBytes(thread) - start;
                    if (i >= 0)
                    {
                        nanos[i] = elapsed;
                        bytes[i] = delta;
                    }
                }
                final int available = resources.getNeededResources().values().stream()
                  .filter(res -> res.getItemStack().is(Items.STONE)).findFirst().orElseThrow().getAvailable();
                if (available != 655 || chest.reads < 27) throw new AssertionError("Wrong count " + available + " after " + chest.reads + " reads");
                // 1.0.22 switched from LinkedHashMap to HashMap after reset, so test both payload and ordering.
                final int digest = packet.hashCode();
                final int rows = packet.readInt();
                if (rows != length) throw new AssertionError("Wrong packet size " + rows);
                final Map<String, Integer> oldOrder = new HashMap<>();
                final ItemStack[] expected = new ItemStack[rows];
                final boolean[] seen = new boolean[rows];
                final var oldLayout = new FriendlyByteBuf(Unpooled.buffer());
                try
                {
                    for (int i = 0; i < rows; ++i)
                    {
                        expected[i] = i == 0 ? new ItemStack(Items.STONE) : types.get(i - 1);
                        oldOrder.put(expected[i].getDescriptionId() + "-0", i);
                    }
                    for (int i = 0; i < rows; ++i)
                    {
                        final var decoded = packet.readItem();
                        final int inStock = packet.readInt();
                        final int needed = packet.readInt();
                        final Integer index = oldOrder.get(decoded.getDescriptionId() + "-0");
                        if (index == null || seen[index] || !ItemStack.matches(expected[index], decoded)
                              || inStock != (index == 0 ? 655 : 0) || needed != (index == 0 ? 656 : index))
                            throw new AssertionError("Unexpected builder row " + decoded + " " + inStock + "/" + needed);
                        seen[index] = true;
                    }
                    oldLayout.writeInt(rows);
                    for (final int index : oldOrder.values())
                    {
                        oldLayout.writeItem(expected[index]);
                        oldLayout.writeInt(index == 0 ? 655 : 0);
                        oldLayout.writeInt(index == 0 ? 656 : index);
                    }
                    oldLayout.writeBytes(packet, packet.readerIndex(), packet.readableBytes());
                    System.out.println("MATERIALS_LEGACY_ORDER " + length + " " + oldLayout.hashCode());
                    if (!packet.readComponent().getString().isEmpty() || packet.readDouble() != 0 || packet.readInt() != 0
                          || packet.readInt() != 0 || packet.isReadable()) throw new AssertionError("Wrong work order footer");
                }
                finally
                {
                    oldLayout.release();
                }
                Arrays.sort(bytes);
                Arrays.sort(nanos);
                System.out.println("MATERIALS_REPORT " + length + " " + chest.reads + " " + available + " " + digest + " " + bytes[15] + " " + nanos[15]);
            }
        }
        finally
        {
            packet.release();
            assignment.removeCitizen(worker);
        }
    }

    private static final class CountingChest extends ChestBlockEntity
    {
        private int reads;
        private CountingChest(final BlockPos pos)
        {
            super(pos, Blocks.CHEST.defaultBlockState());
        }

        @Override
        public ItemStack getItem(final int slot)
        {
            ++reads;
            return super.getItem(slot);
        }
    }

    /** The legacy version processed writes inline. Resolve that difference outside the measured sections. */
    private static Runnable flushAction(final ServerLevel level)
    {
        try
        {
            final ContainerUpdateHooks index = ContainerUpdateHooks.of(level);
            return () -> index.flush(level);
        }
        catch (final NoSuchMethodError olderVersion)
        {
            return () -> { };
        }
    }

    /** Separate callback cost from full ticks with one or sixteen notifications and a final flush. */
    private void containers(final ServerLevel level, final com.sun.management.ThreadMXBean counter, final long thread)
    {
        final var building = colony.getBuildingManager().getBuilding(CENTER);
        final var chest = new CountingChest(CENTER.west(3));
        for (int slot = 0; slot < 27; ++slot) chest.setItem(slot, new ItemStack(Items.STONE, 24));
        level.setBlockAndUpdate(chest.getBlockPos(), Blocks.CHEST.defaultBlockState());
        level.setBlockEntity(chest);
        if (level.getBlockEntity(chest.getBlockPos()) != chest) throw new AssertionError("Counting chest missing");
        final Runnable flush = flushAction(level);
        for (int registered : new int[] {0, 1, 2})
        {
            if (registered == 1) building.addContainerPosition(chest.getBlockPos());
            if (registered == 2) building.removeContainerPosition(chest.getBlockPos());
            final long[] bytes = new long[51], nanos = new long[51];
            for (int i = -20; i < bytes.length; i++)
            {
                chest.reads = 0;
                final long a = counter.getThreadAllocatedBytes(thread);
                final long t0 = System.nanoTime();
                ContainerUpdateHooks.notifyRegisteredContainerChanged(chest);
                final long t1 = System.nanoTime();
                final long b = counter.getThreadAllocatedBytes(thread);
                if (i >= 0)
                {
                    bytes[i] = b - a;
                    nanos[i] = t1 - t0;
                }
            }
            Arrays.sort(bytes);
            Arrays.sort(nanos);
            System.out.println("CHEST_REPORT " + registered + " " + chest.reads + " " + bytes[25] + " " + nanos[25]);
            flush.run();
            for (final int writes : new int[]{1, 16})
            {
                for (int i = -20; i < bytes.length; i++)
                {
                    chest.reads = 0;
                    final long a = counter.getThreadAllocatedBytes(thread);
                    final long t0 = System.nanoTime();
                    for (int n = 0; n < writes; ++n) ContainerUpdateHooks.notifyRegisteredContainerChanged(chest);
                    flush.run();
                    final long t1 = System.nanoTime();
                    final long b = counter.getThreadAllocatedBytes(thread);
                    if (i >= 0)
                    {
                        bytes[i] = b - a;
                        nanos[i] = t1 - t0;
                    }
                }
                Arrays.sort(bytes);
                Arrays.sort(nanos);
                System.out.println("BATCH_REPORT " + registered + " " + writes + " " + chest.reads + " " + bytes[25] + " " + nanos[25]);
            }
        }
        chest.clearContent();
        level.removeBlock(chest.getBlockPos(), false);
    }

    private void colonyUpdates(final ServerLevel level, final com.sun.management.ThreadMXBean counter, final long thread)
    {
        final var manager = new StandardRequestManager(colony);
        final var factory = StandardFactoryController.getInstance();
        final var handlers = manager.getResolverHandler();
        int buildings = 0;
        final java.util.function.Predicate<IRequest<?>> predicate = request -> false;
        for (final int total : new int[]{0, 16, 96, 512})
        {
            while (buildings < total)
            {
                final var location = new StaticLocation(CENTER.east(++buildings), level.dimension());
                handlers.registerResolver(new BuildingRequestResolver(location, factory.getNewInstance(TypeConstants.ITOKEN)));
            }
            final long[] bytes = new long[31], nanos = new long[31];
            for (int i = -16; i < bytes.length; i++)
            {
                final long a = counter.getThreadAllocatedBytes(thread);
                final long start = System.nanoTime();
                for (int n = 0; n < 128; n++) manager.onColonyUpdate(predicate);
                final long finish = System.nanoTime();
                final long b = counter.getThreadAllocatedBytes(thread);
                if (i >= 0)
                {
                    bytes[i] = b - a;
                    nanos[i] = finish - start;
                }
            }
            Arrays.sort(bytes);
            Arrays.sort(nanos);
            System.out.println("UPDATE_REPORT " + total + " " + bytes[15] + " " + nanos[15]);
        }
    }

    private static final class Candidate extends StandardPlayerRequestResolver
    {
        private final int distance;
        private int attempts;

        private Candidate(final StaticLocation location, final IToken<?> token, final int distance)
        {
            super(location, token);
            this.distance = distance;
        }

        @Override public int getPriority() { return 1_000_000; }
        @Override public int getSuitabilityMetric(final IRequest<? extends IRequestable> request) { return distance; }
        @Override public boolean canResolveRequest(final IRequestManager manager, final IRequest<?> request) { return true; }
        @Override public List<IToken<?>> attemptResolveRequest(final IRequestManager manager, final IRequest<?> request)
        {
            ++attempts;
            return List.of();
        }
        @Override public void resolveRequest(final IRequestManager manager, final IRequest<?> request) {}
    }

    /** Independent registry. Prefer the nearest supplier even when it was registered last. */
    private void assignment(final StaticLocation location, final IRequester requester,
      final com.sun.management.ThreadMXBean counter, final long thread)
    {
        final var factory = StandardFactoryController.getInstance();
        for (final int length : new int[]{1, 8, 32, 96})
        {
            final StandardRequestManager manager = new StandardRequestManager(colony);
            final List<Candidate> suppliers = new ArrayList<>();
            final Map<IToken<?>, Collection<IToken<?>>> assigned = new HashMap<>();
            final IToken<?>[] lookup = new IToken[length];
            for (int i = 0; i < length; ++i)
            {
                final IToken<?> resolver = factory.getNewInstance(TypeConstants.ITOKEN, 4100 + i);
                final Candidate candidate = new Candidate(location, resolver, length - i);
                manager.getResolverHandler().registerResolver(candidate);
                suppliers.add(candidate);
                final Collection<IToken<?>> requests = new HashSet<>();
                for (int j = 0; j < 8; ++j)
                {
                    lookup[i] = factory.getNewInstance(TypeConstants.ITOKEN, 5100 + i * 8 + j);
                    requests.add(lookup[i]);
                }
                assigned.put(resolver, requests);
            }
            final IRequestResolverRequestAssignmentDataStore store =
              new StandardRequestResolverRequestAssignmentDataStore(factory.getNewInstance(TypeConstants.ITOKEN), assigned);
            final long[] allocated = new long[51], elapsed = new long[51];
            final long[] searchBytes = new long[51], searchNs = new long[51];
            int attemptCount = 0;
            for (int i = -20; i < allocated.length; ++i)
            {
                final IToken<?> request = manager.createRequest(requester, new Delivery(location, location,
                  new ItemStack(Items.STONE, 4), 2));
                final long a = counter.getThreadAllocatedBytes(thread);
                final long t0 = System.nanoTime();
                manager.assignRequest(request);
                final long t1 = System.nanoTime();
                final long b = counter.getThreadAllocatedBytes(thread);
                if (manager.getResolverForRequest(request) != suppliers.get(length - 1))
                    throw new IllegalStateException("A more distant supplier displaced the nearest");
                manager.getRequestHandler().cleanRequestData(request);
                int seen = 0;
                for (final Candidate supplier : suppliers)
                {
                    seen += supplier.attempts;
                    supplier.attempts = 0;
                }
                if (i >= 0 && attemptCount != 0 && attemptCount != seen) throw new IllegalStateException("Unstable selection");
                attemptCount = seen;
                final long c = counter.getThreadAllocatedBytes(thread);
                final long t2 = System.nanoTime();
                for (int j = 0; j < 128; ++j)
                {
                    final int slot = j % length;
                    if (!suppliers.get(slot).getId().equals(store.getAssignmentForValue(lookup[slot])))
                        throw new IllegalStateException("Missing registered request");
                }
                final long t3 = System.nanoTime();
                final long d = counter.getThreadAllocatedBytes(thread);
                if (i >= 0)
                {
                    allocated[i] = b - a;
                    elapsed[i] = t1 - t0;
                    searchBytes[i] = (d - c) / 128;
                    searchNs[i] = (t3 - t2) / 128;
                }
            }
            for (final long[] list : new long[][]{allocated, elapsed, searchBytes, searchNs}) Arrays.sort(list);
            System.out.println("ASSIGN_REPORT " + length + " " + attemptCount + " " + allocated[25]
                + " " + elapsed[25] + " " + searchBytes[25] + " " + searchNs[25]);
        }
    }

    private static BlockPos station(int i, boolean east)
    {
        return CENTER.offset((east ? 6 : -26) + (i % 10) * 2, 0, -14 + 3 * (i / 10));
    }

    /** Cold anchor lookup and two full passes on the same, otherwise untouched, in-memory plan. */
    private static void measurePlans()
    {
        final var counter = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
        final long thread = Thread.currentThread().getId();
        for (String name : List.of("fundamentals/builder1", "craftsmanship/storage/warehouse5", "fundamentals/townhall5"))
        {
            final long[][] times = new long[4][11];
            final long[][] bytes = new long[4][11];
            long checksum = Long.MIN_VALUE;
            int volume = 0;
            for (int i = -6; i < 11; i++)
            {
                final long a0 = counter.getThreadAllocatedBytes(thread);
                final long t0 = System.nanoTime();
                final Blueprint plan = StructurePacks.getBlueprint("Colonial", name + ".blueprint");
                final long t1 = System.nanoTime();
                final long a1 = counter.getThreadAllocatedBytes(thread);
                if (plan == null) throw new IllegalStateException(name);
                final BlockPos anchor = plan.getPrimaryBlockOffset();
                final int hut = Block.getId(plan.getBlockState(anchor));
                final long t2 = System.nanoTime();
                final long a2 = counter.getThreadAllocatedBytes(thread);
                final long first = scan(plan, hut);
                final long t3 = System.nanoTime();
                final long a3 = counter.getThreadAllocatedBytes(thread);
                final long second = scan(plan, hut);
                final long t4 = System.nanoTime();
                final long a4 = counter.getThreadAllocatedBytes(thread);
                if (first != second || (checksum != Long.MIN_VALUE && checksum != first)) throw new AssertionError(name);
                checksum = first;
                volume = plan.getSizeX() * plan.getSizeY() * plan.getSizeZ();
                if (i < 0) continue;
                times[0][i] = t1 - t0;
                times[1][i] = t2 - t1;
                times[2][i] = t3 - t2;
                times[3][i] = t4 - t3;
                bytes[0][i] = a1 - a0;
                bytes[1][i] = a2 - a1;
                bytes[2][i] = a3 - a2;
                bytes[3][i] = a4 - a3;
            }
            for (int stage = 0; stage < times.length; ++stage)
            {
                Arrays.sort(times[stage]);
                Arrays.sort(bytes[stage]);
                System.out.println("PLAN_REPORT " + name + " " + volume + " " + checksum + " " + stage + " " + bytes[stage][5] + " " + times[stage][5]);
            }
        }
        System.out.println("PLANS_DONE");
    }

    private static long scan(final Blueprint plan, final int seed)
    {
        long digest = seed;
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = 0; y < plan.getSizeY(); y++)
        {
            for (int z = 0; z < plan.getSizeZ(); z++)
            {
                for (int x = 0; x < plan.getSizeX(); x++)
                {
                    final var info = plan.getBluePrintPositionInfo(pos.set(x, y, z), true);
                    if (!info.getBlockInfo().getPos().equals(pos)) throw new AssertionError("Wrong coordinate");
                    digest = 31 * digest + Block.getId(info.getBlockInfo().getState());
                    digest = 31 * digest + info.getEntities().length;
                    digest = 31 * digest + (info.getBlockInfo().hasTileEntityData() ? 1 : 0);
                }
            }
        }
        return digest;
    }

    public static void stuck(final com.minecolonies.api.entity.pathfinding.AbstractAdvancedPathNavigate navigator,
      final int stage, final boolean recovery)
    {
        final var mob = navigator.getOurEntity();
        final var pos = mob.blockPosition();
        final var goal = navigator.getDestination();
        final var path = navigator.getPath();
        TickRecorder.navigation(mob.getId(), pos.asLong(), goal == null ? Long.MIN_VALUE : goal.asLong(), stage, recovery,
            path == null ? -1 : path.getNextNodeIndex(), mob.getClass().getSimpleName());
    }

    private void tick(MinecraftServer server)
    {
        if (failed) return;
        try
        {
            ticks++;
            if (ticks % 10 == 0 && Files.exists(ORDER))
            {
                if (!Files.readString(Path.of("codex-perf-temporary")).equals(Path.of("").toAbsolutePath().toString()))
                    throw new IllegalStateException("Expected a marked lab instance");
                final String order = Files.readString(ORDER).trim();
                if (INTEGRATED && !"report".equals(order) && !order.matches("(0|10|50|100) (walk|idle)"))
                    throw new IllegalArgumentException("Only population probes are supported in single player");
                Files.delete(ORDER);
                if (order.equals("report"))
                {
                    report();
                    return;
                }
                if (order.equals("plans"))
                {
                    measurePlans();
                    return;
                }
                if (colony == null) create(server);
                if (order.equals("guard"))
                {
                    raid = new ColonyScenarioProbe.Raid(server.overworld(), colony);
                    return;
                }
                if (order.equals("raid"))
                {
                    raid.start(server.overworld());
                    return;
                }
                if (order.equals("construct"))
                {
                    construction = new ColonyScenarioProbe.Construction(server.overworld(), colony);
                    return;
                }
                if (order.equals("build"))
                {
                    construction.start();
                    return;
                }
                if (order.equals("steps"))
                {
                    walk(server.overworld());
                    return;
                }
                if (order.equals("queue"))
                {
                    queue(server.overworld());
                    return;
                }
                final String[] parts = order.split(" ");
                target = Integer.parseInt(parts[0]);
                if (target < citizens.size() || target > 100) throw new IllegalArgumentException(order);
                moving = parts[1].equals("walk");
                trips = parts[1].equals("trips");
                if (trips)
                {
                    if (INTEGRATED || !citizens.isEmpty()) throw new IllegalStateException("Trips require a fresh dedicated fixture");
                }
                ready = false;
                phase = trips ? -40 : 0;
                startTick = ticks;
            }
            if (colony == null) return;
            final ServerLevel level = server.overworld();
            if (raid != null)
            {
                raid.tick();
                return;
            }
            if (construction != null)
            {
                construction.tick(level);
                return;
            }
            if (citizens.size() < target)
            {
                // Maximum two spawns per tick, outside timed intervals.
                for (int n = 0; n < 2 && citizens.size() < target; ++n)
                {
                    final int i = citizens.size();
                    final ICitizenData data = colony.getCitizenManager().spawnOrCreateCivilian(null, level, station(i, false), true);
                    if (data == null || data.getEntity().isEmpty()) throw new IllegalStateException("Spawn " + i);
                    final EntityCitizen citizen = (EntityCitizen) data.getEntity().orElseThrow();
                    final BlockPos pos = station(i, false);
                    citizen.setPos(pos.getX() + 0.5, pos.getY() + 0.01, pos.getZ() + 0.5);
                    citizen.getRandom().setSeed(41217L + i);
                    citizens.add(data);
                }
                return;
            }
            if (trips && ready && ++phase >= 0) travel();
            if (moving)
            {
                // Stagger orders deterministically. No direct movement, teleports,
                // task disabling, or manipulation of entity tick rate in a window.
                for (int i = phase % 120; i < target; i += 120)
                {
                    final EntityCitizen citizen = (EntityCitizen) citizens.get(i).getEntity().orElseThrow();
                    goals[i] = station(i, phase / 120 % 2 == 0);
                    final BlockPos end = goals[i];
                    citizen.getNavigation().moveToXYZ(end.getX(), end.getY(), end.getZ(), 1.0);
                    ++issued;
                }
                ++phase;
            }
            if (ticks % 10 == 0)
            {
                for (int i = 0; i < target; ++i)
                {
                    final EntityCitizen mob = (EntityCitizen) citizens.get(i).getEntity().orElseThrow();
                    final Vec3 at = mob.position();
                    if (previous[i] != null) distance += at.distanceTo(previous[i]);
                    previous[i] = at;
                    if (!trips && goals[i] != null && goals[i].closerToCenterThan(at, 1.5))
                    {
                        ++reached;
                        goals[i] = null;
                    }
                }
            }
            if (!ready && ticks - startTick >= 140 && colony.isActive())
            {
                ready = true;
                report();
                System.out.println("LOAD_READY " + target + " " + moving);
            }
            if (!ready && ticks - startTick >= 500) throw new IllegalStateException("Colony inactive " + colony.getState());
        }
        catch (Throwable ex)
        {
            failed = true;
            ex.printStackTrace();
            System.out.println("LOAD_FAILURE " + ex);
        }
    }

    /** Three 32-block trips per resident. The next trip only starts after reaching the goal or timing out. */
    private void travel()
    {
        for (int i = 0; i < target && i <= phase; ++i)
        {
            final EntityCitizen mob = (EntityCitizen) citizens.get(i).getEntity().orElseThrow();
            if (goals[i] != null)
            {
                final int elapsed = ticks - departure[i];
                if (goals[i].closerToCenterThan(mob.position(), 1.5))
                {
                    travel[completed++] = elapsed;
                    ++reached;
                }
                else if (elapsed >= 320)
                {
                    if (++timeouts <= 8) System.out.println("LOAD_TIMEOUT " + i + " " + leg[i] + " " + mob.blockPosition() + " " + goals[i]);
                }
                else continue;
                goals[i] = null;
            }
            if (leg[i] >= 3) continue;
            final BlockPos end = station(i, leg[i]++ % 2 == 0);
            goals[i] = end;
            departure[i] = ticks;
            mob.getNavigation().moveToXYZ(end.getX(), end.getY(), end.getZ(), 1.0);
            ++issued;
        }
    }

    private void report()
    {
        if (trips && completed > 0)
        {
            final int[] sorted = java.util.Arrays.copyOf(travel, completed);
            java.util.Arrays.sort(sorted);
            System.out.println("LOAD_TRIPS " + completed + " " + timeouts + " " + sorted[completed / 2] + " "
              + sorted[completed * 95 / 100] + " " + sorted[completed * 99 / 100] + " " + sorted[completed - 1]);
        }
        int alive = 0;
        for (final ICitizenData citizen : citizens)
        {
            if (citizen.getEntity().isPresent() && citizen.getEntity().get().isAlive()) ++alive;
        }
        System.out.println("LOAD_REPORT " + ticks + " " + colony.getState() + " " + colony.getCitizenManager().getCurrentCitizenCount()
          + " " + alive + " " + issued + " " + reached + " " + Math.round(distance) + " " + colony.getPackageManager().getCloseSubscribers().size());
        distance = 0;
        issued = reached = 0;
    }
}
