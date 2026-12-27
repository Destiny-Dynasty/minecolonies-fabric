package probe;

import com.minecolonies.api.blocks.types.RackType;
import com.minecolonies.api.blocks.AbstractBlockMinecoloniesRack;
import net.minecraft.core.Direction;
import com.minecolonies.coremod.colony.colonyEvents.raidEvents.barbarianEvent.Horde;
import com.minecolonies.coremod.colony.colonyEvents.raidEvents.barbarianEvent.BarbarianRaidEvent;
import com.minecolonies.api.entity.ModEntities;
import com.minecolonies.api.entity.mobs.AbstractEntityRaiderMob;
import com.minecolonies.api.colony.colonyEvents.EventStatus;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.event.ColonyInformationChangedEvent;
import com.minecolonies.api.colony.jobs.ModJobs;
import com.minecolonies.api.colony.requestsystem.request.IRequest;
import com.minecolonies.api.colony.requestsystem.request.RequestState;
import com.minecolonies.api.colony.requestsystem.requestable.Stack;
import com.minecolonies.api.colony.workorders.WorkOrderType;
import com.minecolonies.api.tileentities.TileEntityColonyBuilding;
import com.minecolonies.api.tileentities.TileEntityRack;
import com.minecolonies.api.util.Tuple;
import com.minecolonies.api.util.constant.Constants;
import com.minecolonies.coremod.colony.buildings.modules.CourierAssignmentModule;
import com.minecolonies.coremod.colony.buildings.modules.GuardBuildingModule;
import com.minecolonies.coremod.colony.buildings.modules.WorkerBuildingModule;
import com.minecolonies.coremod.colony.buildings.workerbuildings.BuildingBuilder;
import com.minecolonies.coremod.colony.buildings.workerbuildings.BuildingWareHouse;
import com.minecolonies.coremod.colony.jobs.JobBuilder;
import com.minecolonies.coremod.colony.jobs.JobDeliveryman;
import com.minecolonies.coremod.colony.workorders.AbstractWorkOrder;
import com.minecolonies.coremod.colony.workorders.WorkOrderBuilding;
import com.minecolonies.coremod.colony.workorders.view.WorkOrderBuildingView;
import com.minecolonies.coremod.entity.citizen.EntityCitizen;
import com.minecolonies.coremod.util.ChunkDataHelper;
import com.minecolonies.fabric.common.MinecraftForge;
import com.minecolonies.fabric.event.SubscribeEvent;
import com.minecolonies.fabric.event.TickEvent;
import com.minecolonies.fabric.event.entity.EntityJoinLevelEvent;
import com.minecolonies.fabric.event.entity.player.PlayerEvent;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * A short real builder and courier job, two observers, server-bound rename and combat.
 * Load in a separate test mod on the loopback server and clients. No game ticks are simulated.
 */
public final class ColonyScenarioProbe implements ModInitializer
{
    // An item delivered and collected in one server tick has already passed COMPLETED at sample time.
    private static boolean arrived(final IRequest<?> request)
    {
        return request != null && (request.getState() == RequestState.COMPLETED || request.getState() == RequestState.RECEIVED);
    }

    private static final BlockPos HALL = new BlockPos(6400, 65, 6400);
    private static final BlockPos SITE = HALL.east(8);
    private static final BlockPos STORE = HALL.south(8);
    private static final BlockPos POST = HALL.north(9);
    private static final Path CONTROL = Path.of("scenario-order");

    private IColony colony;
    private BuildingBuilder builder;
    private ICitizenData carpenter, courier, knight;
    private ProbeOrder order;
    private IRequest<?> stone, cobble;
    private Zombie enemy;
    private int changes, tick, started, requested, delivered, completed, hits, combatStart;
    private float lastHealth;
    private boolean failed, claimed, deliveredStone, deliveredCobble, carriedStone, carriedCobble;
    private String lastRequests = "";
    private int sampleSlot = -1;

    @Override
    public void onInitialize()
    {
        if (!Boolean.getBoolean("probe.scenario")) return;
        registerOrder();
        MinecraftForge.EVENT_BUS.register(this);
        ServerTickEvents.END_SERVER_TICK.register(this::step);
        if (Boolean.getBoolean("probe.audit")) new DispatchAudit().attach();
    }

    /** Compare direct Fabric callbacks with the actual port listeners in the three-world fixture. */
    public static final class DispatchAudit
    {
        private final long[] fabric = new long[12];
        private final long[] port = new long[12];
        private boolean open;
        private int started, ended, errors;

        private static int slot(final Level level)
        {
            if (level.dimension() == Level.OVERWORLD) return 2;
            if (level.dimension() == Level.NETHER) return 4;
            if (level.dimension() == Level.END) return 6;
            throw new IllegalArgumentException("Unexpected dimension in audit");
        }

        private void attach()
        {
            MinecraftForge.EVENT_BUS.register(this);
            ServerTickEvents.START_SERVER_TICK.register(server -> ++fabric[0]);
            ServerTickEvents.END_SERVER_TICK.register(server -> {
                ++fabric[1];
                fabric[8] += server.getPlayerCount();
            });
            ServerTickEvents.START_WORLD_TICK.register(level -> ++fabric[slot(level)]);
            ServerTickEvents.END_WORLD_TICK.register(level -> ++fabric[slot(level) + 1]);
            ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> ++fabric[9]);
            ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> ++fabric[10]);
            ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> ++fabric[11]);
            ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
                if (open) ++errors;
                System.out.println("SCENARIO_AUDIT " + errors + " " + java.util.Arrays.toString(fabric) + " "
                  + java.util.Arrays.toString(port));
                MinecraftForge.EVENT_BUS.unregister(this);
            });
        }

        @SubscribeEvent
        public void serverTick(final TickEvent.ServerTickEvent event)
        {
            if (event.phase == TickEvent.Phase.START)
            {
                if (open) ++errors;
                open = true;
                started = ended = 0;
                ++port[0];
            }
            else
            {
                if (!open || started != 7 || ended != 7) ++errors;
                open = false;
                ++port[1];
            }
        }

        @SubscribeEvent
        public void worldTick(final TickEvent.LevelTickEvent event)
        {
            final int index = slot(event.level);
            final int bit = 1 << (index / 2 - 1);
            if (!open) ++errors;
            if (event.phase == TickEvent.Phase.START)
            {
                if ((started & bit) != 0) ++errors;
                started |= bit;
                ++port[index];
            }
            else
            {
                if ((started & bit) == 0 || (ended & bit) != 0) ++errors;
                ended |= bit;
                ++port[index + 1];
            }
        }

        @SubscribeEvent
        public void playerTick(final TickEvent.PlayerTickEvent event)
        {
            if (event.phase != TickEvent.Phase.END) ++errors;
            ++port[8];
        }

        @SubscribeEvent
        public void load(final EntityJoinLevelEvent event)
        {
            ++port[9];
        }

        @SubscribeEvent
        public void connect(final PlayerEvent.PlayerLoggedInEvent event)
        {
            ++port[10];
        }

        @SubscribeEvent
        public void disconnect(final PlayerEvent.PlayerLoggedOutEvent event)
        {
            ++port[11];
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void registerOrder()
    {
        try
        {
            if (!Files.readString(Path.of("codex-perf-temporary")).equals(Path.of("").toAbsolutePath().toString()))
                throw new IllegalStateException("Expected an isolated game directory");
            // The test order has a tiny deterministic blueprint, just like the project's
            // end-to-end builder GameTest. Register its view on both network endpoints.
            final var mapping = AbstractWorkOrder.class.getDeclaredField("nameToClassBiMap");
            mapping.setAccessible(true);
            ((Map) mapping.get(null)).putIfAbsent("probe_order", new Tuple<>(ProbeOrder.class, WorkOrderBuildingView.class));
        }
        catch (final Exception problem)
        {
            throw new IllegalStateException(problem);
        }
    }

    @SubscribeEvent
    public void renamed(ColonyInformationChangedEvent event)
    {
        if (event.getType() == ColonyInformationChangedEvent.Type.NAME) ++changes;
    }

    public static final class ProbeOrder extends WorkOrderBuilding
    {
        @Override
        public CompletableFuture<Blueprint> getBlueprintFuture()
        {
            final Blueprint blueprint = new Blueprint((short) 30, (short) 1, (short) 1);
            blueprint.setName("colony-probe");
            blueprint.addBlockState(new BlockPos(13, 0, 0), Blocks.STONE.defaultBlockState());
            blueprint.addBlockState(new BlockPos(14, 0, 0), Blocks.COBBLESTONE.defaultBlockState());
            for (int x = 15; x < 30; x++)
                blueprint.addBlockState(new BlockPos(x, 0, 0), Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true));
            blueprint.setCachePrimaryOffset(BlockPos.ZERO);
            return CompletableFuture.completedFuture(blueprint);
        }
    }

    private IBuilding hut(ServerLevel world, BlockPos pos, Block block, String blueprint)
    {
        world.setBlockAndUpdate(pos, block.defaultBlockState());
        final var tile = (TileEntityColonyBuilding) world.getBlockEntity(pos);
        tile.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        tile.setBlueprintPath(blueprint + ".blueprint");
        tile.setSchematicName(blueprint.substring(blueprint.lastIndexOf('/') + 1));
        return colony.getBuildingManager().addNewBuilding(tile, world);
    }

    private void rack(ServerLevel world, BuildingWareHouse store, BlockPos pos, Item item)
    {
        world.setBlockAndUpdate(pos, ModBlocks.blockRack.defaultBlockState());
        store.registerBlockPosition(ModBlocks.blockRack, pos, world);
        final var tile = (TileEntityRack) world.getBlockEntity(pos);
        tile.getInventory().setStackInSlot(0, new ItemStack(item, 16));
        tile.updateItemStorage();
        if (tile.getCount(new ItemStack(item), true, false) != 16) throw new IllegalStateException("Rack setup failed");
    }

    private ICitizenData hire(ServerLevel world, BlockPos site, WorkerBuildingModule module)
    {
        final ICitizenData citizen = colony.getCitizenManager().spawnOrCreateCivilian(null, world, site.above(), true);
        if (citizen == null || citizen.getEntity().isEmpty() || !module.assignCitizen(citizen))
            throw new IllegalStateException("Could not hire " + module);
        citizen.setWorking(true);
        return citizen;
    }

    private void build(MinecraftServer server)
    {
        final ServerLevel world = server.overworld();
        final ServerPlayer owner = server.getPlayerList().getPlayerByName("ProbeOwner");
        if (owner == null || owner.level() != world || owner.distanceToSqr(6400, 65, 6400) > 512
              || !IColonyManager.getInstance().getAllColonies().isEmpty()
              || !world.isPositionEntityTicking(HALL) || !StructurePacks.waitUntilFinishedLoading())
            throw new IllegalStateException("Expected a ready, empty loopback world");
        world.setBlockAndUpdate(HALL, ModBlocks.blockHutTownHall.defaultBlockState());
        colony = IColonyManager.getInstance().createColony(world, HALL, owner, "Probe", Constants.DEFAULT_STYLE);
        colony.setMoveIn(false);
        hut(world, HALL, ModBlocks.blockHutTownHall, "fundamentals/townhall1");
        builder = (BuildingBuilder) hut(world, SITE, ModBlocks.blockHutBuilder, "fundamentals/builder1");
        final BuildingWareHouse store = (BuildingWareHouse) hut(world, STORE, ModBlocks.blockHutWareHouse, "craftsmanship/storage/warehouse1");
        final IBuilding delivery = hut(world, STORE.east(8), ModBlocks.blockHutDeliveryman, "craftsmanship/storage/courier1");
        rack(world, store, STORE.east(2), Items.STONE);
        rack(world, store, STORE.east(5), Items.COBBLESTONE);
        ChunkDataHelper.staticClaimInRange(colony.getID(), true, HALL, 6, world, true);
        carpenter = hire(world, SITE, builder.getModuleMatching(WorkerBuildingModule.class, m -> m.getJobEntry() == ModJobs.builder.get()));
        courier = hire(world, STORE.east(8), delivery.getModuleMatching(WorkerBuildingModule.class, m -> m.getJobEntry() == ModJobs.delivery.get()));
        if (!store.getFirstModuleOccurance(CourierAssignmentModule.class).assignCitizen(courier))
            throw new IllegalStateException("Courier not registered");
        final CompoundTag tag = new CompoundTag();
        WorkOrderBuilding.create(WorkOrderType.BUILD, builder).write(tag);
        order = new ProbeOrder();
        order.read(tag, colony.getWorkManager());
        colony.getWorkManager().addWorkOrder(order, false);
        if (order.getID() < 1 || !order.canBeMadeBy(carpenter.getJob(JobBuilder.class)))
            throw new IllegalStateException("Order not available");
        started = tick;
        System.out.println("SCENARIO_BUILD " + tick);
    }

    private void arm(ServerLevel world)
    {
        final IBuilding tower = hut(world, POST, ModBlocks.blockHutGuardTower, "military/guardtower1");
        knight = hire(world, POST, tower.getModuleMatching(GuardBuildingModule.class, m -> m.getJobEntry() == ModJobs.knight.get()));
        final var inv = knight.getEntity().orElseThrow().getInventoryCitizen();
        inv.setStackInSlot(0, new ItemStack(Items.STONE_SWORD));
        inv.setStackInSlot(1, new ItemStack(Items.LEATHER_BOOTS));
        inv.setStackInSlot(2, new ItemStack(Items.LEATHER_CHESTPLATE));
        inv.setStackInSlot(3, new ItemStack(Items.LEATHER_LEGGINGS));
        inv.setStackInSlot(4, new ItemStack(Items.LEATHER_HELMET));
        System.out.println("SCENARIO_GUARD " + tick);
    }

    private void combat(ServerLevel world)
    {
        final EntityCitizen defender = (EntityCitizen) knight.getEntity().orElseThrow();
        enemy = EntityType.ZOMBIE.create(world);
        enemy.setPos(defender.position().add(1.25, 0, 0));
        enemy.setNoAi(true);
        enemy.setPersistenceRequired();
        enemy.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        if (!world.addFreshEntity(enemy)) throw new IllegalStateException("Combat fixture");
        lastHealth = enemy.getHealth();
        combatStart = tick;
        defender.setLastHurtByMob(enemy);
        defender.getThreatTable().addThreat(enemy, 90);
        System.out.println("SCENARIO_FIGHT " + tick);
    }

    private int blocks(ServerLevel world)
    {
        int count = 0;
        for (int i = 13; i < 30; i++)
            if (world.getBlockState(SITE.east(i)).is(i == 13 ? Blocks.STONE : i == 14 ? Blocks.COBBLESTONE : Blocks.OAK_LEAVES)) count++;
        return count;
    }

    private void progress(ServerLevel world)
    {
        claimed |= order.isClaimedBy(carpenter);
        if (requested == 0 && builder.requiresResourceForBuilding(new ItemStack(Items.STONE)))
        {
            builder.checkOrRequestBucket(builder.getRequiredResources(), carpenter, true);
            requested = tick;
            System.out.println("SCENARIO_REQUEST " + tick);
        }
        if (requested > 0 && delivered == 0)
        {
            final var inventory = courier.getEntity().orElseThrow().getInventoryCitizen();
            for (int slot = 0; slot < inventory.getSlots(); ++slot)
            {
                final ItemStack held = inventory.getStackInSlot(slot);
                carriedStone |= held.is(Items.STONE);
                carriedCobble |= held.is(Items.COBBLESTONE);
            }
            for (final IRequest<?> request : builder.getOpenRequests(carpenter.getId()))
            {
                if (request.getRequest() instanceof Stack stack)
                {
                    if (stack.getStack().is(Items.STONE)) stone = request;
                    if (stack.getStack().is(Items.COBBLESTONE)) cobble = request;
                }
            }
            // A builder can collect the first delivery before the second is dropped off.
            deliveredStone |= arrived(stone);
            deliveredCobble |= arrived(cobble);
            final String requests = (stone == null ? "-" : stone.getState()) + " " + (cobble == null ? "-" : cobble.getState())
              + " " + carriedStone + " " + carriedCobble + " " + courier.getJob().getWorkerAI().getState();
            if (!requests.equals(lastRequests))
            {
                lastRequests = requests;
                System.out.println("SCENARIO_DELIVERY " + (tick - requested) + " " + requests);
            }
            if (deliveredStone && deliveredCobble && carriedStone && carriedCobble)
            {
                delivered = tick;
                System.out.println("SCENARIO_DELIVERED " + (tick - requested));
            }
        }
        if (delivered == 0 && claimed && blocks(world) == 17 && !carpenter.getJob(JobBuilder.class).hasWorkOrder())
            throw new IllegalStateException("No complete delivery evidence " + lastRequests + " " + deliveredStone + " " + deliveredCobble);
        if (claimed && delivered > 0 && !carpenter.getJob(JobBuilder.class).hasWorkOrder()
              && colony.getWorkManager().getWorkOrder(order.getID()) == null && blocks(world) == 17)
        {
            completed = tick;
            System.out.println("SCENARIO_COMPLETE " + (tick - started) + " " + (delivered - requested));
        }
        if (tick % 200 == 0)
            System.out.println("SCENARIO_PROGRESS " + (tick - started) + " " + claimed + " " + blocks(world)
              + " " + carpenter.getJob().getWorkerAI().getState() + " " + courier.getJob().getWorkerAI().getState()
              + " " + courier.getJob(JobDeliveryman.class).getTaskQueue().size());
    }

    /** Open platform with eight staffed towers and 24 mobile melee raiders. */
    static final class Raid
    {
        private final EntityCitizen[] defenders = new EntityCitizen[8];
        private final AbstractEntityRaiderMob[] attackers = new AbstractEntityRaiderMob[24];
        private final float[] previous = new float[attackers.length + defenders.length];
        private final IColony colony;
        private int elapsed, firstStrike, hits, counterHits, engaged;
        private float damage, counterDamage;
        private boolean started;

        Raid(final ServerLevel level, final IColony colony)
        {
            this.colony = colony;
            final var shared = new ColonyScenarioProbe();
            shared.colony = colony;
            ChunkDataHelper.staticClaimInRange(colony.getID(), true, HALL, 6, level, true);
            for (int i = 0; i < defenders.length; ++i)
            {
                final BlockPos post = at(i, 9);
                final IBuilding tower = shared.hut(level, post, ModBlocks.blockHutGuardTower, "military/guardtower1");
                final var worker = shared.hire(level, post,
                    tower.getModuleMatching(GuardBuildingModule.class, m -> m.getJobEntry() == ModJobs.knight.get()));
                final var defender = defenders[i] = (EntityCitizen) worker.getEntity().orElseThrow();
                defender.getRandom().setSeed(9800L + i);
                final var inv = defender.getInventoryCitizen();
                inv.setStackInSlot(0, new ItemStack(Items.STONE_SWORD));
                inv.setStackInSlot(1, new ItemStack(Items.LEATHER_BOOTS));
                inv.setStackInSlot(2, new ItemStack(Items.LEATHER_CHESTPLATE));
                inv.setStackInSlot(3, new ItemStack(Items.LEATHER_LEGGINGS));
                inv.setStackInSlot(4, new ItemStack(Items.LEATHER_HELMET));
            }
            System.out.println("RAID_READY " + defenders.length);
        }

        private static BlockPos at(final int index, final int distance)
        {
            final double angle = (index % 8) * Math.PI / 4;
            return HALL.offset((int) Math.round(distance * Math.cos(angle)), 0, (int) Math.round(distance * Math.sin(angle)));
        }

        void start(final ServerLevel level)
        {
            if (started) throw new IllegalStateException("Already running");
            final BarbarianRaidEvent raid = new BarbarianRaidEvent(colony);
            final Horde horde = new Horde(3);
            horde.numberOfBosses = 0;
            horde.numberOfArchers = 0;
            horde.numberOfRaiders = horde.hordeSize = attackers.length;
            raid.setHorde(horde);
            raid.setSpawnPoint(at(0, 24));
            raid.setStatus(EventStatus.PROGRESSING);
            colony.getEventManager().addEvent(raid);
            for (int i = 0; i < defenders.length; ++i)
            {
                final BlockPos start = at(i, 11);
                defenders[i].setPos(start.getX() + 0.5, start.getY(), start.getZ() + 0.5);
                previous[i] = defenders[i].getHealth();
            }
            for (int i = 0; i < attackers.length; ++i)
            {
                final BlockPos start = at(i, 17 + 4 * (i / 8));
                final var raider = attackers[i] = ModEntities.BARBARIAN.create(level);
                raider.setPos(start.getX() + 0.5, start.getY(), start.getZ() + 0.5);
                raider.getRandom().setSeed(51212L + i);
                if (!level.addFreshEntity(raider)) throw new IllegalStateException("Missing attacker " + i);
                raider.setColony(colony);
                raider.setEventID(raid.getID());
                raider.registerWithColony();
                raider.setInvulnerable(false);
                previous[i + defenders.length] = raider.getHealth();
            }
            started = true;
            System.out.println("RAID_STARTED " + raid.getID());
        }

        void tick()
        {
            if (!started) return;
            ++elapsed;
            int active = 0, alive = 0, guards = 0;
            for (int i = 0; i < attackers.length + defenders.length; ++i)
            {
                final boolean defender = i < defenders.length;
                final var entity = defender ? defenders[i] : attackers[i - defenders.length];
                if (entity.isAlive())
                {
                    if (defender) ++guards;
                    else ++alive;
                    if (entity.getTarget() != null) ++active;
                }
                final float health = entity.getHealth();
                final float delta = previous[i] - health;
                previous[i] = health;
                if (delta <= 0.001f) continue;
                if (defender)
                {
                    ++counterHits;
                    counterDamage += delta;
                }
                else
                {
                    if (firstStrike == 0) firstStrike = elapsed;
                    ++hits;
                    damage += delta;
                }
            }
            engaged = Math.max(engaged, active);
            if (elapsed % 50 == 0)
            {
                System.out.println("RAID_PROGRESS " + elapsed + " " + guards + " " + alive + " " + active + " " + engaged
                    + " " + hits + " " + counterHits + " " + Math.round(damage) + " " + Math.round(counterDamage) + " " + firstStrike);
            }
        }
    }

    /**
     * Four independent 17-block projects in one colony. Two couriers share one warehouse.
     * Sample the actual work orders and delivery tokens, with no AI or navigation shortcuts.
     */
    static final class Construction
    {
        private final ColonyScenarioProbe shared = new ColonyScenarioProbe();
        private final ICitizenData[] couriers = new ICitizenData[2];
        private final Lane[] lanes = new Lane[4];
        private int elapsed;
        private boolean started, complete;

        Construction(final ServerLevel level, final IColony colony)
        {
            registerOrder();
            shared.colony = colony;
            final BlockPos storage = HALL.west(19);
            final BuildingWareHouse store = (BuildingWareHouse) shared.hut(level, storage, ModBlocks.blockHutWareHouse, "craftsmanship/storage/warehouse1");
            shared.rack(level, store, storage.north(2), Items.STONE);
            shared.rack(level, store, storage.south(2), Items.COBBLESTONE);
            ChunkDataHelper.staticClaimInRange(colony.getID(), true, HALL, 6, level, true);
            for (int i = 0; i < couriers.length; ++i)
            {
                final BlockPos home = storage.offset(-6, 0, i == 0 ? -6 : 6);
                final IBuilding delivery = shared.hut(level, home, ModBlocks.blockHutDeliveryman, "craftsmanship/storage/courier1");
                couriers[i] = shared.hire(level, home, delivery.getModuleMatching(WorkerBuildingModule.class, m -> m.getJobEntry() == ModJobs.delivery.get()));
                couriers[i].getEntity().orElseThrow().getRandom().setSeed(1700L + i);
                if (!store.getFirstModuleOccurance(CourierAssignmentModule.class).assignCitizen(couriers[i]))
                    throw new IllegalStateException("Courier not registered " + i);
            }
            for (int i = 0; i < lanes.length; ++i) lanes[i] = new Lane(level, i);
            System.out.println("WORK_READY " + colony.getID());
        }

        void start()
        {
            if (started) throw new IllegalStateException("Already running");
            for (final Lane lane : lanes) lane.start();
            started = true;
            System.out.println("WORK_STARTED");
        }

        void tick(final ServerLevel level)
        {
            if (!started || complete) return;
            ++elapsed;
            int done = 0;
            for (final Lane lane : lanes)
            {
                lane.sample(level);
                if (lane.done > 0) ++done;
            }
            if (elapsed % 100 == 0 || done == lanes.length)
            {
                int queue = 0;
                for (final ICitizenData courier : couriers) queue += courier.getJob(JobDeliveryman.class).getTaskQueue().size();
                System.out.println("WORK_PROGRESS " + elapsed + " " + done + " " + queue + " " + java.util.Arrays.toString(lanes));
            }
            if (done == lanes.length)
            {
                complete = true;
                System.out.println("WORK_COMPLETE " + elapsed);
            }
            else if (elapsed == 4200)
            {
                throw new IllegalStateException("4 builders did not finish " + java.util.Arrays.toString(lanes));
            }
        }

        private final class Lane
        {
            private final int index;
            private final BlockPos pos;
            private final BuildingBuilder hut;
            private final ICitizenData worker;
            private final ProbeOrder task = new ProbeOrder();
            private IRequest<?> stone, cobble;
            private int requested, stoneAt, cobbleAt, done, placed;
            private boolean claimed;

            Lane(final ServerLevel level, final int index)
            {
                this.index = index;
                pos = HALL.offset(-8, 0, -18 + 12 * index);
                hut = (BuildingBuilder) shared.hut(level, pos, ModBlocks.blockHutBuilder, "fundamentals/builder1");
                worker = shared.hire(level, pos, hut.getModuleMatching(WorkerBuildingModule.class, m -> m.getJobEntry() == ModJobs.builder.get()));
                worker.getEntity().orElseThrow().getRandom().setSeed(1810L + index);
            }

            void start()
            {
                final CompoundTag tag = new CompoundTag();
                WorkOrderBuilding.create(WorkOrderType.BUILD, hut).write(tag);
                task.read(tag, shared.colony.getWorkManager());
                shared.colony.getWorkManager().addWorkOrder(task, false);
                if (task.getID() < 1 || !task.canBeMadeBy(worker.getJob(JobBuilder.class)))
                    throw new IllegalStateException("Order not available " + index);
            }

            void sample(final ServerLevel level)
            {
                if (done != 0) return;
                claimed |= task.isClaimedBy(worker);
                if (requested == 0 && hut.requiresResourceForBuilding(new ItemStack(Items.STONE)))
                {
                    hut.checkOrRequestBucket(hut.getRequiredResources(), worker, true);
                    requested = elapsed;
                }
                if (requested > 0 && (stone == null || cobble == null))
                {
                    for (final IRequest<?> request : hut.getOpenRequests(worker.getId()))
                    {
                        if (request.getRequest() instanceof Stack stack)
                        {
                            if (stack.getStack().is(Items.STONE)) stone = request;
                            if (stack.getStack().is(Items.COBBLESTONE)) cobble = request;
                        }
                    }
                }
                if (stoneAt == 0 && arrived(stone)) stoneAt = elapsed;
                if (cobbleAt == 0 && arrived(cobble)) cobbleAt = elapsed;
                if (elapsed % 100 != 0 && (!claimed || worker.getJob(JobBuilder.class).hasWorkOrder())) return;
                placed = 0;
                for (int i = 13; i < 30; i++)
                    if (level.getBlockState(pos.east(i)).is(i == 13 ? Blocks.STONE : i == 14 ? Blocks.COBBLESTONE : Blocks.OAK_LEAVES)) ++placed;
                if (placed == 17 && claimed && !worker.getJob(JobBuilder.class).hasWorkOrder()
                  && shared.colony.getWorkManager().getWorkOrder(task.getID()) == null)
                {
                    if (stoneAt == 0 || cobbleAt == 0) throw new IllegalStateException("Missing deliveries " + this
                      + " stone=" + (stone == null ? "-" : stone.getState()) + " cobble=" + (cobble == null ? "-" : cobble.getState()));
                    done = elapsed;
                    System.out.println("WORK_DONE " + index + " " + requested + " " + stoneAt + " " + cobbleAt + " " + done + " " + placed);
                }
            }

            @Override public String toString()
            {
                return index + "/" + (claimed ? 1 : 0) + "/" + placed + "/" + requested + "/" + stoneAt + "/" + cobbleAt + "/" + done
                  + "/" + worker.getJob().getWorkerAI().getState();
            }
        }
    }

    /** Exercise the actual inventory invalidation path without forcing a colony update. */
    private void inventorySample(final String command)
    {
        if (knight == null || knight.getEntity().isEmpty()) throw new IllegalStateException("No guard for inventory sample");
        final var inventory = knight.getInventory();
        if (command.equals("sample-begin"))
        {
            if (sampleSlot != -1) throw new IllegalStateException("Existing inventory sample");
            for (int slot = 0; slot < inventory.getSlots(); ++slot)
            {
                if (!inventory.getStackInSlot(slot).isEmpty()) continue;
                final ItemStack marker = new ItemStack(Items.AMETHYST_SHARD, 7);
                if (inventory.insertItem(slot, marker, true).isEmpty() && inventory.insertItem(slot, marker, false).isEmpty())
                {
                    sampleSlot = slot;
                    break;
                }
            }
            if (sampleSlot == -1) throw new IllegalStateException("No free inventory slot");
        }
        else
        {
            final int remove = command.equals("sample-partial") ? 4 : 3;
            if (sampleSlot == -1 || !inventory.getStackInSlot(sampleSlot).is(Items.AMETHYST_SHARD)
                || inventory.getStackInSlot(sampleSlot).getCount() != (remove == 4 ? 7 : 3)
                || inventory.extractItem(sampleSlot, remove, false).getCount() != remove)
                throw new IllegalStateException("Unexpected contents of inventory sample");
        }
        System.out.println("SCENARIO_INVENTORY " + command + " " + knight.getId() + " " + sampleSlot + " "
          + inventory.getStackInSlot(sampleSlot).getCount() + " " + tick);
        if (command.equals("sample-end")) sampleSlot = -1;
    }

    private void step(MinecraftServer server)
    {
        if (failed) return;
        try
        {
            tick++;
            if (tick % 5 == 0 && Files.exists(CONTROL))
            {
                if (!server.isDedicatedServer() || !"127.0.0.1".equals(server.getLocalIp()))
                    throw new IllegalStateException("Expected loopback");
                final String command = Files.readString(CONTROL).trim();
                Files.delete(CONTROL);
                switch (command)
                {
                    case "start" -> build(server);
                    case "sample-begin", "sample-partial", "sample-end" -> inventorySample(command);
                    case "maps", "unmap" ->
                    {
                        final var level = server.overworld();
                        final var hall = colony.getBuildingManager().getBuilding(HALL);
                        final var inv = hall.getTileEntity().getInventory();
                        for (int i = 0; i < 4; i++)
                        {
                            final int slot = inv.getSlots() - 1 - i;
                            if (command.equals("maps"))
                            {
                                if (!inv.getStackInSlot(slot).isEmpty()) throw new IllegalStateException("Occupied map slot");
                                final ItemStack map = net.minecraft.world.item.MapItem.create(level,
                                  HALL.getX() + (i % 2) * 128, HALL.getZ() + (i / 2) * 128, (byte) 0, true, false);
                                final var data = net.minecraft.world.item.MapItem.getSavedData(map, level);
                                java.util.Arrays.fill(data.colors, (byte) (20 + 4 * i));
                                inv.setStackInSlot(slot, map);
                            }
                            else
                            {
                                if (!inv.getStackInSlot(slot).is(Items.FILLED_MAP)) throw new IllegalStateException("Missing temp map");
                                inv.setStackInSlot(slot, ItemStack.EMPTY);
                            }
                        }
                        hall.markDirty();
                        System.out.println("SCENARIO_MAP " + command);
                    }
                    case "shelves", "change" ->
                    {
                        final var level = server.overworld();
                        final BlockPos pos = HALL.offset(12, 0, 12);
                        if (command.equals("shelves"))
                        {
                            if (!level.isEmptyBlock(pos) || !level.isEmptyBlock(pos.east()) || !level.isEmptyBlock(pos.west(3)))
                                throw new IllegalStateException("Reserved shelf area is occupied");
                            level.setBlockAndUpdate(pos, ModBlocks.blockRack.defaultBlockState());
                            level.setBlockAndUpdate(pos.east(), ModBlocks.blockRack.defaultBlockState()
                                .setValue(AbstractBlockMinecoloniesRack.FACING, Direction.WEST)
                                .setValue(AbstractBlockMinecoloniesRack.VARIANT, RackType.EMPTYAIR));
                            level.setBlockAndUpdate(pos.west(3), ModBlocks.blockRack.defaultBlockState());
                            ((TileEntityRack) level.getBlockEntity(pos.west(3))).getInventory()
                                .setStackInSlot(2, new ItemStack(Items.DIAMOND_BLOCK, 64));
                        }
                        final var rack = (TileEntityRack) level.getBlockEntity(pos);
                        final var other = (TileEntityRack) level.getBlockEntity(pos.east());
                        if (rack.getOtherChest() != other) throw new IllegalStateException("Split shelf");
                        final var hidden = rack.getBlockState().getValue(AbstractBlockMinecoloniesRack.VARIANT) == RackType.EMPTYAIR ? rack : other;
                        hidden.getInventory().setStackInSlot(26, new ItemStack(command.equals("shelves") ? Items.GOLD_BLOCK : Items.EMERALD_BLOCK, 64));
                        System.out.println("SCENARIO_RACK " + command);
                    }
                    case "guard" -> arm(server.overworld());
                    case "combat" -> combat(server.overworld());
                    case "gear", "restore" ->
                    {
                        final boolean show = command.equals("gear");
                        final ServerPlayer owner = server.getPlayerList().getPlayerByName("ProbeOwner");
                        if (owner == null || colony == null) throw new IllegalStateException("Missing synthetic owner");
                        owner.setItemSlot(EquipmentSlot.MAINHAND, show
                          ? new ItemStack(com.ldtteam.structurize.items.ModItems.buildTool.get()) : ItemStack.EMPTY);
                        owner.setItemSlot(EquipmentSlot.HEAD, show
                          ? new ItemStack(com.minecolonies.api.items.ModItems.buildGoggles) : ItemStack.EMPTY);
                        ChunkDataHelper.staticClaimInRange(colony.getID(), !show, HALL.west(), 0, server.overworld(), true);
                        System.out.println("SCENARIO_GEAR " + show + " " + tick);
                    }
                    case "report" ->
                    {
                        final IColony live = IColonyManager.getInstance().getColonyByDimension(1, Level.OVERWORLD);
                        System.out.println("SCENARIO_REPORT " + tick + " " + live.getName() + " " + live.getCitizenManager().getCurrentCitizenCount()
                          + " " + live.getBuildingManager().getBuildings().size() + " " + live.getWorkManager().getWorkOrders().size()
                          + " " + live.getPackageManager().getCloseSubscribers().size() + " " + changes + " " + blocks(server.overworld()) + " " + hits);
                    }
                    default -> throw new IllegalArgumentException(command);
                }
            }
            if (order != null && completed == 0) progress(server.overworld());
            if (enemy != null && lastHealth > enemy.getHealth())
            {
                ++hits;
                lastHealth = enemy.getHealth();
                System.out.println("SCENARIO_HIT " + hits + " " + lastHealth + " " + (tick - combatStart));
            }
        }
        catch (Throwable error)
        {
            failed = true;
            error.printStackTrace();
            System.out.println("SCENARIO_FAILURE " + error);
        }
    }
}
