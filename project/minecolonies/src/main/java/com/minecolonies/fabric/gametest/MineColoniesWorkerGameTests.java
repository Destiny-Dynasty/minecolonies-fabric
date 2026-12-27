package com.minecolonies.fabric.gametest;

import com.minecolonies.coremod.colony.CitizenData;
import com.minecolonies.api.colony.CitizenNameFile;
import com.minecolonies.api.entity.citizen.VisibleCitizenStatus;
import com.minecolonies.api.util.Tuple;
import com.minecolonies.coremod.colony.buildings.modules.GraveyardManagementModule;
import com.minecolonies.coremod.colony.buildings.workerbuildings.BuildingGraveyard;
import com.minecolonies.api.tileentities.TileEntityNamedGrave;
import com.minecolonies.api.tileentities.TileEntityGrave;
import com.minecolonies.api.colony.GraveData;
import net.minecraft.server.level.ServerPlayer;
import com.minecolonies.api.colony.IVisitorData;
import com.minecolonies.coremod.MineColonies;
import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.jobs.ModJobs;
import com.minecolonies.api.colony.jobs.registry.JobEntry;
import com.minecolonies.api.entity.ai.statemachine.AIOneTimeEventTarget;
import com.minecolonies.api.entity.ai.statemachine.states.AIWorkerState;
import com.minecolonies.api.items.ModItems;
import com.minecolonies.api.tileentities.TileEntityColonyBuilding;
import com.minecolonies.api.util.InventoryUtils;
import com.minecolonies.api.util.constant.Constants;
import com.minecolonies.api.util.constant.NbtTagConstants;
import com.minecolonies.api.util.constant.SchematicTagConstants;
import com.minecolonies.coremod.colony.buildings.AbstractBuildingContainer;
import com.minecolonies.coremod.colony.buildings.modules.ExpeditionLogModule;
import com.minecolonies.coremod.colony.buildings.modules.FieldsModule;
import com.minecolonies.coremod.colony.buildings.modules.WorkerBuildingModule;
import com.minecolonies.coremod.colony.buildings.workerbuildings.BuildingCook;
import com.minecolonies.coremod.colony.buildings.workerbuildings.BuildingNetherWorker;
import com.minecolonies.coremod.colony.fields.FarmField;
import com.minecolonies.coremod.colony.jobs.JobNetherWorker;
import com.minecolonies.coremod.entity.ai.citizen.farmer.EntityAIWorkFarmer;
import com.minecolonies.coremod.entity.ai.citizen.netherworker.EntityAIWorkNether;
import com.minecolonies.coremod.entity.ai.minimal.EntityAIEatTask;
import com.minecolonies.coremod.entity.citizen.EntityCitizen;
import com.minecolonies.coremod.tileentities.TileEntityBarrel;
import com.minecolonies.fabric.inventory.ItemStackHandler;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

public final class MineColoniesWorkerGameTests implements FabricGameTest
{
    @GameTest(template = EMPTY_STRUCTURE, batch = "minecolonies_family", timeoutTicks = 180)
    public void resurrectedWorkerDoesNotAdoptAReusedSlot(final GameTestHelper helper)
    {
        final var hut = hut(helper, ModBlocks.blockHutFarmer, "agriculture/horticulture/farm1.blueprint");
        final var roster = hut.getColony().getCitizenManager();
        final var original = (CitizenData) roster.createAndRegisterCivilianData();
        final var parent = roster.createAndRegisterCivilianData();
        final var sibling = roster.createAndRegisterCivilianData();
        final var partner = roster.createAndRegisterCivilianData();
        final var child = roster.createAndRegisterCivilianData();
        parent.addChildren(original.getId(), sibling.getId());
        original.setParents(parent.getName(), "");
        original.addSiblings(sibling.getId());
        sibling.addSiblings(original.getId());
        original.addChildren(child.getId());
        child.setParents(original.getName(), partner.getName());
        original.setPartner(partner.getId());
        partner.setPartner(original.getId());

        final CompoundTag grave = original.serializeForGrave();
        final CompoundTag partnerSave = partner.serializeNBT();
        roster.removeCivilian(original);
        helper.assertTrue(partner.getPartner() == null && !parent.getChildren().contains(original.getId())
            && !sibling.getSiblings().contains(original.getId()), "Roster removal did not unlink relatives");
        final var replacement = roster.createAndRegisterCivilianData();
        helper.assertTrue(replacement.getId() == original.getId(), "Expected reuse of the vacant slot");
        roster.removeCivilian(child);
        final var stranger = roster.createAndRegisterCivilianData();
        stranger.setName(child.getName());
        helper.assertTrue(stranger.getId() == child.getId(), "Test requires reuse of both name and slot");
        partner.setName("New partner name");
        final var revived = roster.resurrectCivilianData(grave.copy(), true, helper.getLevel(), hut.getID().above());
        helper.assertTrue(revived.getId() != original.getId() && revived.getPartner() == partner
            && partner.getPartner() == revived && parent.getChildren().contains(revived.getId())
            && sibling.getSiblings().contains(revived.getId()) && revived.getSiblings().contains(sibling.getId()),
          "Resurrection did not restore both sides of the surviving relationships");
        helper.assertTrue(revived.getChildren().isEmpty() && !revived.isRelatedTo(stranger)
            && !partner.isRelatedTo(replacement), "A new roster member inherited a family");
        helper.assertTrue(partnerSave.hasUUID("familyIdentity")
            && partnerSave.getUUID("familyIdentity").equals(partner.serializeNBT().getUUID("familyIdentity")),
          "Surviving relative identity was not persisted");

        final var legacy = revived.serializeNBT();
        final var reusedId = revived.getId();
        revived.getEntity().ifPresent(mob -> mob.discard());
        roster.removeCivilian(revived);
        final var old = roster.resurrectCivilianData(legacy, false, helper.getLevel(), hut.getID().above());
        helper.assertTrue(old.getId() == reusedId && old.getPartner() == null && old.getChildren().isEmpty()
            && parent.getChildren().contains(old.getId()), "Legacy grave attached a guessed partner or lost a known parent");
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "minecolonies_names")
    public void exhaustedNamesAndSingleWordParentsRemainFinite(final GameTestHelper helper)
    {
        final var colony = hut(helper, ModBlocks.blockHutFarmer, "agriculture/horticulture/farm1.blueprint").getColony();
        final var roster = colony.getCitizenManager();
        final var first = roster.createAndRegisterCivilianData();
        final var second = roster.createAndRegisterCivilianData();
        final var child = roster.createAndRegisterCivilianData();
        final Random rand = new Random(218);
        final var single = new CitizenNameFile(1, CitizenNameFile.NameOrder.WESTERN, List.of("Sol"), List.of("Sol"), List.of());
        first.setName("Sol");
        second.setName("Sol 2");
        helper.assertTrue(CitizenData.generateName(rand, true, colony, single).equals("Sol 3"), "Exhausted one-name pack");
        child.generateName(rand, "Sol", "Luna", single);
        helper.assertTrue(child.getName().equals("Sol 3"), "One-part parents caused duplicate names");
        final var western = new CitizenNameFile(2, CitizenNameFile.NameOrder.WESTERN, List.of("Luz"), List.of("Luz"), List.of("Rio"));
        child.generateName(rand, "Ana de Ana", "  Bea de Ana  ", western);
        helper.assertTrue(child.getName().equals("Luz de Ana"), "Compound family name lost part of its text");
        final var eastern = new CitizenNameFile(2, CitizenNameFile.NameOrder.EASTERN, List.of("Ren"), List.of("Ren"), List.of("Yi"));
        child.generateName(rand, "Lin Jin", "Lin Hui", eastern);
        helper.assertTrue(child.getName().equals("Lin Ren"), "Family name order changed");
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "minecolonies_barrel", timeoutTicks = 300)
    public void barrelConsumesFinalFractionOnceAndResumesFromDisk(final GameTestHelper helper)
    {
        final var world = helper.getLevel();
        final var recipes = IColonyManager.getInstance().getCompatibilityManager().getCopyOfCompostRecipes();
        final var input = recipes.entrySet().stream().filter(e -> e.getValue().getStrength() > 1 && e.getKey().getMaxStackSize() > 1).findFirst().orElseThrow();
        final BlockPos pos = helper.absolutePos(new BlockPos(1, 1, 1));
        world.setBlockAndUpdate(pos, ModBlocks.blockBarrel.defaultBlockState());
        final TileEntityBarrel barrel = (TileEntityBarrel) world.getBlockEntity(pos);
        helper.assertTrue(barrel.getBlockState().getTicker(world, barrel.getType()) == null, "Idle barrel ticker");
        final CompoundTag tag = barrel.saveWithoutMetadata();
        tag.putInt("items", 63);
        barrel.load(tag);
        final ItemStack remaining = new ItemStack(input.getKey(), 2);
        helper.assertTrue(barrel.addItem(remaining) && remaining.getCount() == 1 && barrel.checkIfWorking(), "Fractional input was free");
        helper.assertTrue(!barrel.addItem(remaining) && remaining.getCount() == 1, "Consumed an item while full");
        helper.assertTrue(barrel.getBlockState().getTicker(world, barrel.getType()) != null, "Working barrel has no ticker");

        final var halfway = barrel.saveWithoutMetadata();
        halfway.putInt("timer", 1198);
        barrel.load(halfway);
        final Random random = new Random(0);
        barrel.updateTick(world, pos, barrel.getBlockState(), random);
        helper.assertFalse(barrel.isDone(), "Finished a cycle early");
        barrel.load(barrel.saveWithoutMetadata());
        barrel.updateTick(world, pos, barrel.getBlockState(), random);
        helper.assertTrue(barrel.isDone() && !barrel.addItem(remaining), "Full output was overwritten");
        helper.assertTrue(barrel.getBlockState().getTicker(world, barrel.getType()) == null, "Completed barrel kept a server ticker");
        helper.assertTrue(barrel.retrieveCompost(1).getCount() == 6 && barrel.retrieveCompost(1).isEmpty(), "Collected a batch twice");
        helper.assertTrue(barrel.getBlockState().getTicker(world, barrel.getType()) == null, "Empty barrel kept ticking");

        final var player = helper.makeMockServerPlayerInLevel();
        final var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(input.getKey(), 64));
        helper.assertTrue(barrel.getBlockState().use(world, player, InteractionHand.MAIN_HAND, hit) == InteractionResult.PASS,
          "Non-compostable main hand blocked the other hand");
        helper.assertTrue(barrel.getBlockState().use(world, player, InteractionHand.OFF_HAND, hit).consumesAction() && barrel.checkIfWorking(),
          "Offhand compost was ignored");
        final var almostDone = barrel.saveWithoutMetadata();
        almostDone.putInt("timer", 1199);
        barrel.load(almostDone);
        helper.succeedWhen(() -> helper.assertTrue(barrel.isDone(), "Server did not reattach the working ticker"));
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "minecolonies_farm_travel")
    public void farmerOnlyFertilizesOnArrivalAndReleasesOldFields(final GameTestHelper helper)
    {
        final var world = helper.getLevel();
        final IBuilding hut = hut(helper, ModBlocks.blockHutFarmer, "agriculture/horticulture/farm1.blueprint");
        final var fields = hut.getFirstModuleOccurance(FieldsModule.class);
        final var manager = hut.getColony().getBuildingManager();
        final BlockPos center = hut.getID().east(3);
        final BlockPos plot = center.south();
        world.setBlockAndUpdate(center, ModBlocks.blockScarecrow.defaultBlockState());
        world.setBlockAndUpdate(plot.below(), Blocks.FARMLAND.defaultBlockState());
        world.setBlockAndUpdate(plot, Blocks.WHEAT.defaultBlockState());
        final FarmField farm = FarmField.create(center);
        farm.setFieldStage(FarmField.Stage.PLANTED);
        farm.setSeed(new ItemStack(Items.WHEAT_SEEDS, 9));
        farm.setRadius(Direction.NORTH, -1);
        farm.setRadius(Direction.EAST, 0);
        farm.setRadius(Direction.WEST, 0);
        farm.setRadius(Direction.SOUTH, 1);
        helper.assertTrue(farm.getRadius(Direction.NORTH) == 0 && farm.getSeed().getCount() == 1, "Invalid bounds or seed count");
        helper.assertTrue(manager.addField(farm), "Missing farm");
        final EntityCitizen farmer = hire(helper, hut, ModJobs.farmer.get());
        final var bag = farmer.getInventoryCitizen();
        bag.setStackInSlot(0, new ItemStack(Items.STONE_HOE));
        bag.setStackInSlot(1, new ItemStack(Items.BONE_MEAL, 8));
        farmer.getCitizenItemHandler().setMainHeldItem(0);
        farmer.setPos(plot.getX() - 12.5, plot.getY(), plot.getZ() + 0.5);
        final EntityAIWorkFarmer ai = (EntityAIWorkFarmer) farmer.getCitizenData().getJob().getWorkerAI();
        ai.resetAI();
        ai.registerTarget(new AIOneTimeEventTarget<>(AIWorkerState.PREPARING));
        for (int t = 0; t < 200; ++t) ai.tick();
        helper.assertTrue(ai.getState() == AIWorkerState.FARMER_HARVEST && fields.getCurrentField() == farm, "Failed to target crop " + ai.getState());
        helper.assertTrue(bag.getStackInSlot(1).getCount() == 8 && world.getBlockState(plot).getValue(CropBlock.AGE) == 0, "Fertilized remotely");
        farmer.setPos(plot.getX() + 0.5, plot.getY(), plot.getZ() + 0.5);
        for (int t = 0; t < 200 && bag.getStackInSlot(1).getCount() == 8; ++t) ai.tick();
        helper.assertTrue(bag.getStackInSlot(1).getCount() == 7 && world.getBlockState(plot).getValue(CropBlock.AGE) > 0, "Failed to fertilize on arrival");
        manager.removeField(f -> f == farm);
        helper.assertTrue(!farm.isTaken() && fields.getCurrentField() == null, "Removed field stayed active");

        final FarmField replacement = FarmField.create(center);
        replacement.setSeed(new ItemStack(Items.CARROT));
        manager.addField(replacement);
        replacement.setBuilding(center.north(4));
        fields.freeField(replacement);
        fields.assignField(replacement);
        helper.assertTrue(center.north(4).equals(replacement.getBuildingId()), "Stale message stole another farm");
        replacement.resetOwningBuilding();
        fields.claimFields();
        helper.assertTrue(fields.getFieldToWorkOnNearestTo(center) == replacement, "New field inherited stale cooldown");
        manager.removeBuilding(hut, Set.of());
        helper.assertTrue(!replacement.isTaken() && fields.getCurrentField() == null, "Demolished hut still owned the field");
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "minecolonies_restaurant")
    public void hungryCitizenCanEatWithoutASeatAndReplaceDiningTags(final GameTestHelper helper)
    {
        final BuildingCook restaurant = (BuildingCook) hut(helper, ModBlocks.blockHutCook, "fundamentals/restaurant1.blueprint");
        final var be = (TileEntityColonyBuilding) helper.getLevel().getBlockEntity(restaurant.getID());
        final String sitting = SchematicTagConstants.TAG_SITTING;
        be.setPositionedTags(Map.of());
        helper.assertTrue(restaurant.getNextSittingPosition() == null, "Empty restaurant reported a seat");
        be.setPositionedTags(Map.of(BlockPos.ZERO.west(), List.of(sitting, sitting, "other"), BlockPos.ZERO.north(), List.of(sitting),
          BlockPos.ZERO.east(), List.of("other")));
        final var vanilla = new ArrayList<>(be.getWorldTagNamePosMap().get(sitting));
        helper.assertTrue(cyclesThroughSeats(restaurant, vanilla) && vanilla.equals(AbstractBuildingContainer.worldPositionsForTag(be, sitting)),
          "Seat lookup changed the order, ignored new tags or duplicated a tag");
        be.setPositionedTags(Map.of());
        helper.assertTrue(restaurant.getNextSittingPosition() == null, "Seat survived a replacement blueprint");

        final var data = restaurant.getColony().getCitizenManager().spawnOrCreateCitizen(null, helper.getLevel(), restaurant.getID().above());
        final EntityCitizen guest = (EntityCitizen) data.getEntity().orElseThrow();
        for (int step = 0; step < 100 && !guest.isActive(); ++step) guest.tick();
        helper.assertTrue(guest.isActive(), "Restaurant guest did not initialize");
        guest.setPos(Vec3.atBottomCenterOf(restaurant.getID().above()));
        final var bag = guest.getInventoryCitizen();
        for (int i = 0; i < bag.getSlots(); ++i) bag.setStackInSlot(i, ItemStack.EMPTY);
        data.setSaturation(1);
        data.setJustAte(false);
        helper.assertTrue(InventoryUtils.addItemStackToItemHandler(be.getInventory(), new ItemStack(Items.BREAD)), "Could not stock restaurant");
        final var brain = guest.getCitizenAI();
        boolean waited = false;
        boolean collected = false;
        for (int tick = 0; tick < 3500 && !data.justAte(); ++tick)
        {
            brain.tick();
            waited |= brain.getState() == EntityAIEatTask.EatingState.WAIT_FOR_FOOD;
            collected |= brain.getState() == EntityAIEatTask.EatingState.GET_FOOD_YOURSELF;
        }
        helper.assertTrue(waited && collected && data.justAte() && data.getSaturation() > 1 && !guest.isPassenger() && bag.isEmpty()
            && !InventoryUtils.hasItemInItemHandler(be.getInventory(), stack -> stack.is(Items.BREAD)),
          "Empty dining room blocked eating: " + brain.getState() + " waited=" + waited + " collected=" + collected + " sat=" + data.getSaturation());
        helper.succeed();
    }

    private static boolean cyclesThroughSeats(final BuildingCook restaurant, final List<BlockPos> seats)
    {
        return seats.size() == 2 && seats.get(0).equals(restaurant.getNextSittingPosition()) && seats.get(1).equals(restaurant.getNextSittingPosition())
            && seats.get(0).equals(restaurant.getNextSittingPosition());
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "minecolonies_meals")
    public void partialFoodTransfersKeepContainersAndTools(final GameTestHelper helper)
    {
        final IBuilding hut = hut(helper, ModBlocks.blockHutFarmer, "agriculture/horticulture/farm1.blueprint");
        final EntityCitizen worker = hire(helper, hut, ModJobs.farmer.get());
        final var bag = worker.getInventoryCitizen();
        bag.setStackInSlot(0, new ItemStack(Items.BREAD, 8));
        for (int i = 1; i < bag.getSlots(); ++i) bag.setStackInSlot(i, new ItemStack(Items.STONE));
        helper.assertTrue(bag.isFull(), "Full bag reported space");
        bag.getStackInSlot(1).shrink(1);
        helper.assertTrue(bag.hasSpace() && !bag.isFull(), "In-place tool consumption did not release a slot");
        bag.insertItem(1, new ItemStack(Items.DIRT), false);
        helper.assertTrue(bag.isFull(), "A re-used slot was counted twice");
        for (int i = 1; i < bag.getSlots(); ++i) bag.setStackInSlot(i, ItemStack.EMPTY);
        final var target = new ItemStackHandler(2);
        target.setStackInSlot(0, new ItemStack(Items.IRON_PICKAXE));
        target.setStackInSlot(1, new ItemStack(Items.BREAD, 63));
        final int first = InventoryUtils.transferFoodUpToSaturation(worker, target, 30, ItemStack::isEdible);
        final int second = InventoryUtils.transferFoodUpToSaturation(worker, target, 30, ItemStack::isEdible);
        helper.assertTrue(first == 1 && second == 0 && target.getStackInSlot(1).getCount() == 64 &&
          bag.getStackInSlot(0).getCount() == 7 && target.getStackInSlot(0).is(Items.IRON_PICKAXE), "Removed a tool or counted rejected food");
        bag.setStackInSlot(1, new ItemStack(Items.MUSHROOM_STEW));
        helper.assertTrue(InventoryUtils.consumeServing(bag, 1, worker).is(Items.MUSHROOM_STEW) && bag.getStackInSlot(1).is(Items.BOWL),
          "Missing serving or bowl");
        helper.assertTrue(InventoryUtils.consumeServing(bag, 1, worker).isEmpty() && bag.getStackInSlot(1).is(Items.BOWL), "A bowl counted as food");
        bag.getStackInSlot(0).shrink(7);
        bag.getStackInSlot(1).shrink(1);
        helper.assertTrue(bag.isEmpty(), "In-place use left phantom cargo");
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "minecolonies_nether_loot")
    public void netherWorkerMinesQuartzAndUsesActualGear(final GameTestHelper helper)
    {
        final var hut = (BuildingNetherWorker) hut(helper, ModBlocks.blockHutNetherWorker, "mystic/nethermine1.blueprint");
        hut.setBuildingLevel(3);
        final var worker = hire(helper, hut, ModJobs.netherworker.get());
        final var trip = (JobNetherWorker) worker.getCitizenData().getJob();
        final var bag = worker.getInventoryCitizen();
        final var log = hut.getFirstModuleOccurance(ExpeditionLogModule.class).getLog();
        final var ai = new EntityAIWorkNether(trip)
        {
            void process() { stayInNether(); }
        };

        worker.getRandom().setSeed(23);
        worker.setInvisible(true);
        worker.setSilent(true);
        trip.setInNether(true);
        bag.setStackInSlot(0, new ItemStack(Items.STONE_PICKAXE));
        bag.setStackInSlot(1, new ItemStack(Items.STONE_SWORD));
        bag.setStackInSlot(2, new ItemStack(Items.LEATHER_HELMET));
        bag.setStackInSlot(3, new ItemStack(Items.IRON_HELMET));

        final ItemStack token = new ItemStack(ModItems.adventureToken);
        token.getOrCreateTag().putString(NbtTagConstants.TAG_ENTITY_TYPE, "minecraft:zombified_piglin");
        token.getOrCreateTag().putFloat(NbtTagConstants.TAG_DAMAGE, 1);
        trip.addCraftedResultsList(List.of(new ItemStack(Items.NETHER_QUARTZ_ORE, 2), token));
        final var saved = trip.serializeNBT();
        trip.deserializeNBT(saved);
        trip.deserializeNBT(saved);
        helper.assertTrue(trip.getCraftedResults().size() == 2, "Reload repeated or lost an encounter");
        ai.process();
        helper.assertTrue(trip.getProcessedResults().stream().filter(stack -> stack.is(Items.QUARTZ)).mapToInt(ItemStack::getCount).sum() == 2,
          "Quartz ore did not produce exactly two drops with the worker's pickaxe");
        helper.assertTrue(bag.getStackInSlot(0).getDamageValue() == 2, "Pickaxe durability was not charged once per block");
        ai.process();
        helper.assertTrue(trip.getCraftedResults().isEmpty() && log.getMobs().size() == 1
          && log.getMobs().get(0).getA() == EntityType.ZOMBIFIED_PIGLIN && log.getMobs().get(0).getB() == 1, "Encounter was lost or counted twice");
        helper.assertTrue(bag.getStackInSlot(1).getDamageValue() > 0 && worker.getMainHandItem().isEmpty(), "Sword not used or still equipped");
        helper.assertTrue(log.getEquipment().get(1).is(Items.IRON_HELMET) && bag.getArmorInSlot(EquipmentSlot.HEAD).isEmpty(),
          "Nether worker used weaker equipment or left the temporary equipment on");
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "minecolonies_nether_period")
    public void netherTripPeriodSurvivesReloadAndFrozenSun(final GameTestHelper helper)
    {
        final var hut = (BuildingNetherWorker) hut(helper, ModBlocks.blockHutNetherWorker, "mystic/nethermine1.blueprint");
        helper.assertTrue(hut.isReadyForTrip(), "Fresh hut had no trips");
        hut.recordTrip();
        final var saved = hut.serializeNBT();
        hut.deserializeNBT(saved);
        for (int wake = 0; wake < 4; ++wake) hut.onWakeUp();
        helper.assertTrue(!hut.isReadyForTrip(), "Repeated wakeup or reload reset the quota");
        final long days = BuildingNetherWorker.getPeriodDays();
        saved.putLong("last_trip_tick", helper.getLevel().getGameTime() - (days * 24000L - 1));
        hut.deserializeNBT(saved);
        helper.assertTrue(!hut.isReadyForTrip(), "Frozen sun reset the quota early");
        saved.putLong("last_trip_tick", helper.getLevel().getGameTime() - days * 24000L);
        hut.deserializeNBT(saved);
        helper.assertTrue(hut.isReadyForTrip(), "Trip quota never refreshed with a frozen sun");
        hut.recordTrip();
        final var elapsed = hut.serializeNBT();
        elapsed.putLong("last_trip_day", Math.floorDiv(helper.getLevel().getDayTime(), 24000L) - days);
        hut.deserializeNBT(elapsed);
        helper.assertTrue(hut.isReadyForTrip(), "Skipped days did not advance the quota");
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "minecolonies_nether_return")
    public void netherWorkerReturnsWithFullInventoryAndNoPortal(final GameTestHelper helper)
    {
        final var hut = (BuildingNetherWorker) hut(helper, ModBlocks.blockHutNetherWorker, "mystic/nethermine1.blueprint");
        final var worker = hire(helper, hut, ModJobs.netherworker.get());
        final JobNetherWorker job = (JobNetherWorker) worker.getCitizenData().getJob();
        final var bag = worker.getInventoryCitizen();
        for (int i = 0; i < bag.getSlots(); ++i) bag.setStackInSlot(i, new ItemStack(Items.STONE, 64));
        final class Trip extends EntityAIWorkNether
        {
            Trip(final JobNetherWorker trip) { super(trip); }
            void process() { stayInNether(); }
            void comeBack() { returnFromNether(); }
        }
        final var ai = new Trip(job);
        worker.setInvisible(true);
        worker.setSilent(true);
        job.setInNether(true);
        job.addProcessedResultsList(List.of(new ItemStack(Items.QUARTZ, 7)));
        ai.process();
        helper.assertTrue(job.isReturning() && job.getProcessedResults().size() == 1, "Full bag lost the loot");
        final var saved = job.serializeNBT();
        job.deserializeNBT(saved);
        job.deserializeNBT(saved);
        helper.assertTrue(job.isReturning() && job.getProcessedResults().size() == 1, "Reload duplicated or lost the pending return");
        bag.setStackInSlot(0, ItemStack.EMPTY);
        for (int tick = 0; tick < 4 && job.isInNether(); tick++) ai.comeBack();
        helper.assertTrue(!worker.isInvisible() && !worker.isSilent() && !job.isInNether(), "Worker stuck in the vault after portal removal");
        helper.assertTrue(job.getProcessedResults().isEmpty() && bag.getStackInSlot(0).is(Items.QUARTZ)
          && bag.getStackInSlot(0).getCount() == 7, "Failed to deliver the pending loot once");
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "minecolonies_swimming", timeoutTicks = 140)
    public void disabledAndSubmergedWorkersStayInsideThePool(final GameTestHelper helper)
    {
        final IBuilding hut = hut(helper, ModBlocks.blockHutFarmer, "agriculture/horticulture/farm1.blueprint");
        final EntityCitizen swimmer = hire(helper, hut, ModJobs.farmer.get());
        final var level = helper.getLevel();
        final BlockPos bottom = hut.getID().east(3);
        for (int y = -1; y <= 2; y++)
        {
            for (int x = -1; x <= 1; x++)
            {
                for (int z = -1; z <= 1; z++)
                {
                    final boolean water = x == 0 && z == 0 && (y == 0 || y == 1);
                    level.setBlockAndUpdate(bottom.offset(x, y, z), (water ? Blocks.WATER : Blocks.STONE).defaultBlockState());
                }
            }
        }
        swimmer.setPos(Vec3.atBottomCenterOf(bottom));
        swimmer.setNoAi(true);
        final CompoundTag saved = new CompoundTag();
        swimmer.addAdditionalSaveData(saved);
        helper.assertTrue(swimmer.isNoAi() && saved.getBoolean("NoAI"), "Ignored the persisted vanilla NoAI flag");
        final var state = swimmer.getEntityStateController();
        for (int i = 0; i < 60 && !swimmer.isActive(); ++i) state.tick();
        helper.assertTrue(swimmer.isActive(), "Paused worker lost its registration");
        helper.runAfterDelay(6, () -> {
            helper.assertTrue(swimmer.isEyeInFluid(net.minecraft.tags.FluidTags.WATER), "Invalid submerged fixture");
            swimmer.setNoAi(false);
            helper.assertTrue(!swimmer.isNoAi(), "Worker could not resume");
        });
        helper.runAfterDelay(87, () -> {
            helper.assertTrue(swimmer.blockPosition().equals(bottom) && swimmer.isAlive() && !swimmer.isInWall(),
              "Submerged worker was relocated into a wall");
            for (int y = 0; y <= 2; ++y) level.setBlockAndUpdate(bottom.above(y), Blocks.AIR.defaultBlockState());
            helper.succeed();
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "minecolonies_reactivation")
    public void reactivationKeepsSingleTaskGraphAndClearsDebugData(final GameTestHelper helper)
    {
        final IBuilding hut = hut(helper, ModBlocks.blockHutFarmer, "agriculture/horticulture/farm1.blueprint");
        final EntityCitizen farmer = hire(helper, hut, ModJobs.farmer.get());
        final var state = farmer.getEntityStateController();
        for (int i = 0; i < 60 && !farmer.isActive(); ++i) state.tick();
        helper.assertTrue(farmer.isActive(), "Farmer never activated");
        final int initialGoals = farmer.getTasks().getAvailableGoals().size();
        helper.assertTrue(initialGoals >= 5, "Server AI is missing goals");
        for (int round = 0; round < 3; ++round)
        {
            state.reset();
            for (int i = 0; i < 60 && !farmer.isActive(); ++i) state.tick();
            helper.assertTrue(farmer.isActive() && initialGoals == farmer.getTasks().getAvailableGoals().size(),
              "Reactivation installed duplicate goals");
        }
        final var overlay = MineColonies.getConfig().getServer().citizenAiDebugOverlay;
        final boolean saved = overlay.get();
        try
        {
            overlay.set(true);
            for (int i = 0; i < 20; ++i)
            {
                ++farmer.tickCount;
                state.tick();
            }
            final List<String> summary = farmer.getAIDebugLines();
            helper.assertTrue(summary.size() == 4 && summary == farmer.getAIDebugLines(), "Debug text did not stabilize");
            overlay.set(false);
            ++farmer.tickCount;
            state.tick();
            helper.assertTrue(farmer.getAIDebugLines().isEmpty() && farmer.getAIDebugSummary().isEmpty()
              && farmer.getAIDebugPath().isEmpty() && !farmer.hasAIDebugTarget(), "Disabled overlay retained previous data");
        }
        finally
        {
            overlay.set(saved);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "minecolonies_offered_food")
    public void lastServingAndRefusedFoodKeepPlayerInventoryConsistent(final GameTestHelper helper)
    {
        final var world = helper.getLevel();
        final var owner = helper.makeMockServerPlayerInLevel();
        owner.getAbilities().instabuild = false;
        final var hut = hut(helper, ModBlocks.blockHutFarmer, "agriculture/horticulture/farm1.blueprint", owner);
        final var colony = hut.getColony();
        final BlockPos pos = hut.getID().west(4);
        final IVisitorData guest = colony.getVisitorManager().spawnOrCreateCivilian(null, world, pos, true);
        final var visitor = guest.getEntity().orElseThrow();
        guest.setSaturation(1);
        owner.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.MUSHROOM_STEW));
        helper.assertTrue(visitor.interact(owner, InteractionHand.OFF_HAND).consumesAction()
          && owner.getOffhandItem().is(Items.BOWL) && guest.getSaturation() > 1, "Last serving lost a bowl or visitor nutrition");
        owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BREAD, 3));
        visitor.interact(owner, InteractionHand.MAIN_HAND);
        helper.assertTrue(owner.getMainHandItem().getCount() == 2, "Visitor ate more than one serving");
        owner.getAbilities().instabuild = true;
        visitor.interact(owner, InteractionHand.MAIN_HAND);
        helper.assertTrue(owner.getMainHandItem().getCount() == 2, "Creative feeding consumed food");
        owner.getAbilities().instabuild = false;

        final var child = colony.getCitizenManager().spawnOrCreateCitizen(null, world, pos.east(2));
        child.setIsChild(true);
        final EntityCitizen entity = (EntityCitizen) child.getEntity().orElseThrow();
        child.setSaturation(1);
        entity.interact(owner, InteractionHand.MAIN_HAND);
        helper.assertTrue(owner.getMainHandItem().getCount() == 2 && child.getSaturation() == 1, "Refused stack was dropped");
        owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.COOKIE));
        entity.interact(owner, InteractionHand.MAIN_HAND);
        helper.assertTrue(owner.getMainHandItem().isEmpty() && child.getSaturation() > 1, "Last cookie did not feed the child");
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "minecolonies_mourning")
    public void daytimeDecisionsKeepPendingMourningUntilWakeUp(final GameTestHelper helper)
    {
        final var world = helper.getLevel();
        final var hut = hut(helper, ModBlocks.blockHutGraveyard, "mystic/graveyard1.blueprint");
        final var roster = hut.getColony().getCitizenManager();
        final var citizen = roster.spawnOrCreateCitizen(null, world, hut.getID().west(2));
        citizen.setSaturation(20);
        final EntityCitizen living = (EntityCitizen) citizen.getEntity().orElseThrow();
        for (int i = 0; i < 70 && !living.isActive(); ++i) living.getEntityStateController().tick();
        final var mourning = citizen.getCitizenMournHandler();
        final long now = world.getDayTime();
        try
        {
            world.setDayTime(3000);
            mourning.addDeceasedCitizen("[Eve] Rivers");
            for (int i = 0; i < 100; ++i) living.getCitizenAI().tick();
            helper.assertTrue(mourning.shouldMourn() && !mourning.isMourning(), "Ordinary decisions erased a daytime death");
            helper.assertTrue(citizen.getStatus() == VisibleCitizenStatus.HOUSE, "Idle decisions cleared the visible status");
            final CompoundTag pending = new CompoundTag();
            mourning.write(pending);
            mourning.addDeceasedCitizen("Temporary");
            mourning.read(pending);
            helper.assertTrue(mourning.getDeceasedCitizens().size() == 1, "Reload kept a stale name");
            roster.onWakeUp();
            for (int i = 0; i < 80; ++i) living.getCitizenAI().tick();
            helper.assertTrue(mourning.isMourning() && citizen.getStatus() == VisibleCitizenStatus.MOURNING,
              "Wake-up did not start mourning");
            roster.onWakeUp();
            for (int i = 0; i < 50; ++i) living.getCitizenAI().tick();
            helper.assertTrue(!mourning.shouldMourn() && !mourning.isMourning() && citizen.getStatus() != VisibleCitizenStatus.MOURNING,
              "Mourning continued into a second day");
        }
        finally
        {
            world.setDayTime(now);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "minecolonies_markers")
    public void graveReservationsAndPendingMarkersSurviveInterruptions(final GameTestHelper helper)
    {
        final var world = helper.getLevel();
        final var yard = (BuildingGraveyard) hut(helper, ModBlocks.blockHutGraveyard, "mystic/graveyard1.blueprint");
        final var manager = yard.getColony().getGraveManager();
        final var module = yard.getFirstModuleOccurance(GraveyardManagementModule.class);
        final BlockPos source = yard.getID().west(2);
        final BlockPos other = source.west();
        final GraveData record = new GraveData();
        record.setCitizenName("[Luna]? Reyes");
        record.setCitizenDataNBT(new CompoundTag());
        world.setBlockAndUpdate(source, ModBlocks.blockGrave.defaultBlockState());
        final var grave = (TileEntityGrave) world.getBlockEntity(source);
        grave.setGraveData(record);
        helper.assertTrue(manager.addNewGrave(source) && source.equals(yard.getGraveToWorkOn()), "Could not reserve an existing grave");
        world.setBlockAndUpdate(other, ModBlocks.blockGrave.defaultBlockState());
        helper.assertTrue(manager.addNewGrave(other), "Second reservation fixture missing");
        grave.getInventory().setStackInSlot(0, new ItemStack(Items.APPLE));
        helper.assertFalse(grave.beginResurrection(), "Resurrection allowed before collecting the contents");
        grave.getInventory().extractItem(0, 1, false);
        helper.assertTrue(grave.beginResurrection() && !grave.beginResurrection(), "Resurrection rolled twice");
        final var reloaded = new TileEntityGrave(source, grave.getBlockState());
        reloaded.load(grave.saveWithoutMetadata());
        helper.assertTrue(reloaded.hasAttemptedResurrection() && !reloaded.beginResurrection(), "Reload allowed another resurrection roll");
        world.setBlockAndUpdate(source, Blocks.AIR.defaultBlockState());
        helper.assertTrue(yard.getReservedGrave() == null && Boolean.FALSE.equals(manager.getGraves().get(other)),
          "Stale work acquired a different grave");
        helper.assertTrue(other.equals(yard.getGraveToWorkOn()), "No new assignment after clearing the old one");
        yard.ClearCurrentGrave();
        helper.assertTrue(Boolean.FALSE.equals(manager.getGraves().get(other)), "Reservation leaked");

        module.queueBurial(record);
        record.setCitizenName("Second");
        module.queueBurial(record);
        final CompoundTag saved = new CompoundTag();
        module.serializeNBT(saved);
        module.deserializeNBT(saved);
        final Tuple<BlockPos, Direction> slot = new Tuple<>(source, Direction.UP);
        world.setBlockAndUpdate(source, Blocks.STONE.defaultBlockState());
        helper.assertTrue(!module.tryBuryCitizenHere(slot) && world.getBlockState(source).is(Blocks.STONE)
          && module.getLastGraveData().getCitizenDataNBT() == null, "Occupied marker was overwritten or retained citizen data");
        world.setBlockAndUpdate(source, Blocks.AIR.defaultBlockState());
        helper.assertTrue(module.tryBuryCitizenHere(slot) && world.getBlockEntity(source) instanceof TileEntityNamedGrave marker
          && marker.getTextLines().equals(List.of("[Luna]?", " Reyes")) && !module.tryBuryCitizenHere(slot), "Marker name, count or placement changed");
        helper.assertTrue("Second".equals(module.getLastGraveData().getCitizenName())
          && module.tryBuryCitizenHere(new Tuple<>(source.east(), Direction.WEST)) && module.getLastGraveData() == null, "Second marker was lost");
        helper.succeed();
    }

    private static IBuilding hut(final GameTestHelper helper, final Block hutBlock, final String blueprint)
    {
        return hut(helper, hutBlock, blueprint, helper.makeMockServerPlayerInLevel());
    }

    private static IBuilding hut(final GameTestHelper helper, final Block hutBlock, final String blueprint, final ServerPlayer owner)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure packs not ready");
        final var world = helper.getLevel();
        final BlockPos hall = helper.absolutePos(new BlockPos(2, 1, 2));
        final BlockPos workplace = hall.east(7);
        for (final BlockPos floor : BlockPos.betweenClosed(hall.below().north().west(3), workplace.below().south(3).east(5)))
        {
            world.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
        }
        world.setBlockAndUpdate(hall, ModBlocks.blockHutTownHall.defaultBlockState());
        world.setBlockAndUpdate(workplace, hutBlock.defaultBlockState());
        final var colony = IColonyManager.getInstance().createColony(world, hall, owner, "Work", Constants.DEFAULT_STYLE);
        final TileEntityColonyBuilding townHall = (TileEntityColonyBuilding) world.getBlockEntity(hall);
        townHall.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        townHall.setBlueprintPath("fundamentals/townhall1.blueprint");
        colony.getBuildingManager().addNewBuilding(townHall, world);
        final TileEntityColonyBuilding hut = (TileEntityColonyBuilding) world.getBlockEntity(workplace);
        hut.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        hut.setBlueprintPath(blueprint);
        final IBuilding building = colony.getBuildingManager().addNewBuilding(hut, world);
        building.setBuildingLevel(1);
        return building;
    }

    private static EntityCitizen hire(final GameTestHelper helper, final IBuilding hut, final JobEntry job)
    {
        final var module = hut.getModuleMatching(WorkerBuildingModule.class, m -> m.getJobEntry() == job);
        final BlockPos start = helper.absolutePos(new BlockPos(2, 2, 2));
        final var data = hut.getColony().getCitizenManager().spawnOrCreateCitizen(null, helper.getLevel(), start);
        helper.assertTrue(data != null && data.getEntity().isPresent(), "Missing worker at " + start);
        data.getEntity().orElseThrow().setPos(Vec3.atBottomCenterOf(hut.getID().above()));
        helper.assertTrue(module != null && module.assignCitizen(data),
          "Failed to hire " + job + " in " + hut.getID() + " level " + hut.getBuildingLevel() + " previous " + data.getJob());
        final var bag = data.getInventory();
        for (int i = 0; i < bag.getSlots(); i++) bag.setStackInSlot(i, ItemStack.EMPTY);
        return (EntityCitizen) data.getEntity().orElseThrow();
    }
}
