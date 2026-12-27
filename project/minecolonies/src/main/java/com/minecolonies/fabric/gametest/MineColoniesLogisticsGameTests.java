package com.minecolonies.fabric.gametest;

import com.minecolonies.coremod.colony.requestsystem.resolvers.BuildingRequestResolver;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import com.minecolonies.coremod.util.ChunkDataHelper;
import com.minecolonies.fabric.capability.ForgeCapabilities;
import com.minecolonies.coremod.blocks.BlockMinecoloniesRack;
import com.minecolonies.api.inventory.container.ContainerRack;
import com.minecolonies.api.tileentities.TileEntityRack;
import com.minecolonies.api.blocks.types.RackType;
import com.minecolonies.api.blocks.AbstractBlockMinecoloniesRack;
import com.minecolonies.api.blocks.ModBlocks;
import net.minecraft.tags.ItemTags;
import com.minecolonies.api.colony.requestsystem.requestable.crafting.PublicCrafting;
import com.minecolonies.api.colony.requestsystem.requestable.StackList;
import com.minecolonies.api.colony.requestsystem.requestable.RequestTag;
import com.minecolonies.api.colony.requestsystem.requestable.Food;
import com.minecolonies.api.colony.requestsystem.requestable.Stack;
import com.minecolonies.api.util.CraftingUtils;
import com.minecolonies.coremod.colony.buildings.workerbuildings.BuildingCrusher;
import com.minecolonies.api.crafting.RecipeStorage;
import com.minecolonies.api.util.constant.ToolType;
import net.minecraft.resources.ResourceLocation;
import com.minecolonies.coremod.colony.crafting.CustomRecipe;
import com.minecolonies.coremod.colony.crafting.CustomRecipeManager;
import com.minecolonies.coremod.colony.requestsystem.data.StandardRequestSystemCrafterJobDataStore;
import net.minecraft.world.level.block.Blocks;
import com.minecolonies.api.crafting.IRecipeStorage;
import com.minecolonies.api.crafting.ItemStorage;
import com.minecolonies.coremod.colony.requestsystem.management.manager.StandardRecipeManager;
import com.minecolonies.coremod.entity.ai.util.BuildingStructureHandler;
import com.minecolonies.coremod.colony.buildings.utils.BuilderMaterials;
import com.minecolonies.coremod.colony.buildings.modules.BuildingResourcesModule;
import com.minecolonies.coremod.colony.buildings.AbstractBuildingStructureBuilder;
import com.minecolonies.api.util.constant.Constants;
import com.minecolonies.api.colony.buildings.ModBuildings;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.jobs.ModJobs;
import com.minecolonies.coremod.colony.jobs.JobBaker;
import java.util.HashSet;
import net.minecraft.core.BlockPos;
import com.minecolonies.coremod.colony.IColonyManagerCapability;
import com.minecolonies.api.colony.requestsystem.requestable.deliveryman.Delivery;
import com.minecolonies.api.colony.requestsystem.requestable.IRequestable;
import com.minecolonies.api.colony.requestsystem.request.RequestState;
import com.minecolonies.api.colony.requestsystem.request.IRequest;
import com.minecolonies.coremod.colony.requestsystem.resolvers.StandardPlayerRequestResolver;
import com.minecolonies.coremod.colony.requestsystem.data.StandardRequestResolverRequestAssignmentDataStore;
import com.minecolonies.coremod.colony.requestsystem.management.manager.StandardRequestManager;
import net.minecraft.core.Direction;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.WorldlyContainer;
import com.minecolonies.fabric.inventory.SidedInvWrapper;
import com.minecolonies.api.util.ItemStackUtils;
import com.minecolonies.api.inventory.api.CombinedItemHandler;
import com.minecolonies.coremod.colony.requestsystem.resolvers.StandardRetryingRequestResolver;
import com.minecolonies.coremod.colony.requestsystem.locations.StaticLocation;
import com.minecolonies.api.colony.requestsystem.manager.IRequestManager;
import java.util.function.BiFunction;
import java.util.Map;
import java.util.Collection;
import java.util.ArrayList;
import java.lang.reflect.Proxy;
import com.minecolonies.api.colony.requestsystem.StandardFactoryController;
import com.minecolonies.api.colony.requestsystem.data.IRequestSystemDeliveryManJobDataStore;
import com.minecolonies.api.colony.requestsystem.token.IToken;
import com.minecolonies.api.inventory.InventoryCitizen;
import com.minecolonies.api.util.InventoryUtils;
import com.minecolonies.api.util.constant.TypeConstants;
import com.minecolonies.coremod.colony.requestsystem.data.StandardRequestSystemDeliveryManJobDataStore;
import com.minecolonies.fabric.inventory.ItemStackHandler;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.Set;

public final class MineColoniesLogisticsGameTests implements FabricGameTest
{
    private static final String BATCH = "minecolonies_logistics";

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = BATCH)
    public void rackTracksSlotChangesSimulationsAndLoadedStacks(final GameTestHelper helper)
    {
        final var level = helper.getLevel();
        final BlockPos pos = helper.absolutePos(new BlockPos(2, 1, 2));
        level.setBlockAndUpdate(pos, ModBlocks.blockRack.defaultBlockState());
        final TileEntityRack rack = (TileEntityRack) level.getBlockEntity(pos);
        final var inv = rack.getInventory();
        final ItemStack first = new ItemStack(Items.TIPPED_ARROW, 16);
        first.getOrCreateTag().putString("Potion", "minecraft:healing");
        final ItemStack second = first.copy();
        second.getOrCreateTag().putString("Potion", "minecraft:poison");
        inv.setStackInSlot(0, first);
        inv.setStackInSlot(5, second);
        inv.setStackInSlot(10, first);
        helper.assertTrue(inv.insertItem(0, first, true).isEmpty() && inv.extractItem(5, 16, true).getCount() == 16
          && rack.getFreeSlots() == 24 && rack.getCount(first, false, false) == 32 && rack.getCount(second, false, false) == 16
          && rack.getCount(first, true, true) == 48, "Simulation or compatibility key changed rack contents");
        final CompoundTag saved = rack.saveWithFullMetadata();
        helper.assertTrue(saved.getList("inventory", net.minecraft.nbt.Tag.TAG_COMPOUND).size() == 11
            && saved.getList("inventory", net.minecraft.nbt.Tag.TAG_COMPOUND).getCompound(9).isEmpty(),
          "Rack did not preserve interior holes and omit just the empty suffix");
        inv.extractItem(0, 16, false);
        inv.extractItem(10, 3, false);
        inv.insertItem(5, second, false);
        helper.assertTrue(rack.getFreeSlots() == 25 && rack.getCount(first, false, false) == 13 && rack.getCount(second, false, false) == 32,
          "Partial transfer broke duplicate storage keys");
        inv.getStackInSlot(10).getOrCreateTag().putString("Potion", "minecraft:poison");
        inv.setStackInSlot(10, inv.getStackInSlot(10));
        helper.assertTrue(rack.getAllContent().size() == 1 && rack.getCount(second, false, false) == 45, "In-place NBT edits were lost");
        rack.load(saved);
        helper.assertTrue(inv == rack.getInventory() && rack.getFreeSlots() == 24 && rack.getCount(first, false, false) == 32
          && rack.getCount(second, false, false) == 16, "Loaded rack or slot identity mismatch");
        for (int slot = 0; slot < inv.getSlots(); ++slot) inv.extractItem(slot, 64, false);
        helper.assertTrue(rack.getFreeSlots() == 27 && rack.isEmpty()
          && rack.getBlockState().getValue(AbstractBlockMinecoloniesRack.VARIANT) == RackType.DEFAULT, "Empty rack retained contents");
        rack.expandTo(3);
        final CompoundTag empty = rack.getUpdateTag();
        helper.assertTrue(empty.getList("inventory", net.minecraft.nbt.Tag.TAG_COMPOUND).isEmpty(), "Sent redundant empty slots");
        rack.getInventory().setStackInSlot(53, first);
        final CompoundTag fullWidth = rack.getUpdateTag();
        final var positions = fullWidth.getList("inventory", net.minecraft.nbt.Tag.TAG_COMPOUND);
        helper.assertTrue(positions.size() == 54 && positions.getCompound(3).isEmpty(), "Interior holes kept redundant data");
        positions.getCompound(4).putBoolean("empty", true);
        rack.load(empty);
        helper.assertTrue(rack.getInventory().getSlots() == 54 && rack.getFreeSlots() == 54 && rack.isEmpty(), "Last slot was not cleared");
        rack.load(fullWidth);
        helper.assertTrue(rack.getInventory().getSlots() == 54 && ItemStack.matches(first, rack.getInventory().getStackInSlot(53)),
            "Last slot of expanded rack was lost");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_double_rack", setupTicks = 4)
    public void doubleRackRefreshesBothViewsAndRejectsStaleClicks(final GameTestHelper helper)
    {
        final var level = helper.getLevel();
        final BlockPos pos = helper.absolutePos(new BlockPos(2, 1, 2));
        final var player = helper.makeMockServerPlayerInLevel();
        player.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 2.5);
        final var colony = IColonyManager.getInstance().createColony(level, pos, player, "Rack menu", Constants.DEFAULT_STYLE);
        ChunkDataHelper.staticClaimInRange(colony.getID(), true, pos, 1, level, true);
        level.setBlockAndUpdate(pos, ModBlocks.blockRack.defaultBlockState());
        level.setBlockAndUpdate(pos.east(), ModBlocks.blockRack.defaultBlockState()
          .setValue(AbstractBlockMinecoloniesRack.FACING, Direction.WEST).setValue(AbstractBlockMinecoloniesRack.VARIANT, RackType.EMPTYAIR));
        final TileEntityRack rack = (TileEntityRack) level.getBlockEntity(pos);
        final TileEntityRack other = (TileEntityRack) level.getBlockEntity(pos.east());
        helper.assertTrue(rack.getOtherChest() == other && other.getOtherChest() == rack, "Racks failed to join");
        final var left = rack.getCapability(ForgeCapabilities.ITEM_HANDLER, null);
        final var right = other.getCapability(ForgeCapabilities.ITEM_HANDLER, null);
        helper.assertTrue(left.isPresent() && right.isPresent() && left.orElseThrow().getSlots() == 54
          && right.orElseThrow().getSlots() == 54, "Double rack returned a single inventory");
        final var inv = player.getInventory();
        inv.clearContent();
        final var menu = (ContainerRack) other.createMenu(1, inv, player);
        rack.getInventory().setStackInSlot(0, new ItemStack(Items.STONE, 60));
        inv.setItem(9, new ItemStack(Items.STONE, 12));
        helper.assertTrue(menu.getRackSlots() == 54 && menu.stillValid(player) && menu.quickMoveStack(player, 54).getCount() == 12
          && inv.getItem(9).isEmpty() && rack.getCount(new ItemStack(Items.STONE), false, false) == 72 && other.isEmpty()
          && rack.getFreeSlots() == 25 && left.isPresent() && right.isPresent(), "Shift-click missed a direct merge or reordered rack halves");
        for (int i = 0; i < 36; ++i) inv.setItem(i, new ItemStack(Items.DIRT, 64));
        inv.setItem(0, new ItemStack(Items.STONE, 61));
        helper.assertTrue(menu.quickMoveStack(player, 0).getCount() == 64 && inv.getItem(0).getCount() == 64
          && rack.getInventory().getStackInSlot(0).getCount() == 61 && rack.getCount(new ItemStack(Items.STONE), false, false) == 69,
          "Partial shift-click lost items");
        other.expandTo(3);
        helper.assertTrue(!left.isPresent() && !right.isPresent() && !menu.stillValid(player) && menu.quickMoveStack(player, 54).isEmpty(),
          "An open menu or capability survived a rack resize");
        final var resized = rack.getCapability(ForgeCapabilities.ITEM_HANDLER, null);
        final var reopened = (ContainerRack) rack.createMenu(2, inv, player);
        helper.assertTrue(resized.orElseThrow().getSlots() == 81 && reopened.getRackSlots() == 81 && reopened.stillValid(player),
          "Expanded rack did not expose the new capacity");
        level.removeBlock(pos.east(), false);
        helper.assertTrue(!reopened.stillValid(player) && !resized.isPresent() && rack.getOtherChest() == null
          && rack.getBlockState().getValue(AbstractBlockMinecoloniesRack.VARIANT) == RackType.FULL && rack.getFreeSlots() == 25,
          "Removing one rack lost the other rack or left a stale view");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = BATCH)
    public void chunkScanSchedulesActiveAndPendingRacksWithoutUnpacking(final GameTestHelper helper)
    {
        final var level = helper.getLevel();
        final BlockPos active = helper.absolutePos(new BlockPos(2, 1, 2));
        final BlockPos pending = (active.getX() & 15) == 15 ? active.west() : active.east();
        level.setBlockAndUpdate(active, ModBlocks.blockRack.defaultBlockState());
        level.setBlockAndUpdate(pending, ModBlocks.blockRack.defaultBlockState());
        final var chunk = level.getChunkAt(active);
        final CompoundTag saved = level.getBlockEntity(pending).saveWithFullMetadata();
        chunk.removeBlockEntity(pending);
        chunk.setBlockEntityNbt(saved);
        level.getBlockTicks().clearArea(BoundingBox.fromCorners(active, pending));
        helper.assertTrue(!level.getBlockTicks().hasScheduledTick(active, ModBlocks.blockRack)
          && !level.getBlockTicks().hasScheduledTick(pending, ModBlocks.blockRack), "Rack scan fixture already had ticks");
        BlockMinecoloniesRack.scheduleLoadedRacks(level, chunk);
        helper.assertTrue(level.getBlockTicks().hasScheduledTick(active, ModBlocks.blockRack)
          && level.getBlockTicks().hasScheduledTick(pending, ModBlocks.blockRack)
          && chunk.pendingBlockEntities.containsKey(pending) && !chunk.getBlockEntities().containsKey(pending),
          "Chunk scan lost a rack or instantiated pending data");
        helper.assertTrue(level.getBlockEntity(pending) instanceof TileEntityRack, "Scheduled rack could not be restored");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = BATCH)
    public void partialOrdersPreserveOptionsAndKeysAfterReload(final GameTestHelper helper)
    {
        final ItemStack oak = new ItemStack(Items.OAK_LOG);
        final ItemStack birch = new ItemStack(Items.BIRCH_LOG);
        final var tags = new RequestTag(ItemTags.LOGS, oak, 20, 10);
        final var partial = tags.copyWithCount(2);
        helper.assertTrue(partial.getMinimumCount() == 2 && partial.getResult() != oak
          && partial.matches(birch) && !partial.matches(new ItemStack(Items.STONE)), "A split tag request kept an impossible minimum");
        final var first = new StackList(List.of(oak, birch), "test", 20, 10, 2);
        final var reordered = new StackList(List.of(birch.copy(), oak.copy(), oak.copy()), "test", 20, 10, 2);
        helper.assertTrue(first.equals(reordered) && first.hashCode() == reordered.hashCode()
          && !first.hasSameOptions(new StackList(List.of(birch), "test", 20, 10, 2))
          && first.copyWithCount(2).getMinimumCount() == 2, "Alternative stacks depend on order or duplicates");
        final Food food = new Food(6, new ItemStack(Items.APPLE), List.of(new ItemStorage(new ItemStack(Items.CARROT))), 2);
        final var controller = StandardFactoryController.getInstance();
        final var copy = Food.deserialize(controller, Food.serialize(controller, food));
        helper.assertTrue(copy.equals(food) && copy.hashCode() == food.hashCode() && !copy.equals(new Food(6, 3))
          && copy.copyWithCount(3).getResult().is(Items.APPLE), "Food filters or results were lost across save and split");
        final StaticLocation origin = new StaticLocation(helper.absolutePos(BlockPos.ZERO), helper.getLevel().dimension());
        final var delivery = new Delivery(origin, origin, oak, 1);
        final var other = new Delivery(origin, origin, oak.copy(), 1);
        helper.assertTrue(delivery.equals(other) && delivery.hashCode() == other.hashCode(), "Delivery keys used stack identity");
        final IToken<?> id = controller.getNewInstance(TypeConstants.ITOKEN);
        final var task = new PublicCrafting(birch, 3, id);
        final var reloaded = new PublicCrafting(birch.copy(), 3, id);
        helper.assertTrue(task.equals(reloaded) && task.hashCode() == reloaded.hashCode()
          && !task.equals(new PublicCrafting(birch, 3, controller.getNewInstance(TypeConstants.ITOKEN))), "Workshop keys lost the recipe or used stack identity");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = BATCH)
    public void repeatedRequirementsNeverDoubleSpendTheSameSlot(final GameTestHelper helper)
    {
        final var inventory = new ItemStackHandler(2);
        final var requirements = List.of(new ItemStack(Items.STONE, 3), new ItemStack(Items.STONE, 3));
        inventory.setStackInSlot(0, new ItemStack(Items.STONE, 5));
        helper.assertTrue(!com.ldtteam.structurize.util.InventoryUtils.hasRequiredItems(inventory, requirements),
          "The same stone paid for both requirements");
        helper.assertTrue(!com.ldtteam.structurize.util.InventoryUtils.hasRequiredItems(inventory, List.of(new ItemStack(Items.STONE, 6))),
          "One entry with multiple items was treated as one unit");
        inventory.setStackInSlot(1, new ItemStack(Items.STONE));
        helper.assertTrue(com.ldtteam.structurize.util.InventoryUtils.hasRequiredItems(inventory, requirements)
            && inventory.getStackInSlot(0).getCount() == 5 && requirements.get(0).getCount() == 3, "Availability check consumed stock");
        com.ldtteam.structurize.util.InventoryUtils.consume(requirements, inventory, ItemStack::isSameItemSameTags, null);
        helper.assertTrue(inventory.getStackInSlot(0).isEmpty() && inventory.getStackInSlot(1).isEmpty(), "Payment did not span slots");

        final var locked = new ItemStackHandler(1)
        {
            @Override
            public ItemStack extractItem(final int slot, final int amount, final boolean simulate)
            {
                return ItemStack.EMPTY;
            }
        };
        locked.setStackInSlot(0, new ItemStack(Items.STONE, 20));
        helper.assertTrue(!com.ldtteam.structurize.util.InventoryUtils.hasRequiredItems(locked, requirements), "Locked stock was counted");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = BATCH)
    public void consumedBucketsReturnEmptyAndOverflowIsPreserved(final GameTestHelper helper)
    {
        final var inventory = new ItemStackHandler(1);
        for (final var tool : List.of(com.ldtteam.structurize.items.ModItems.buildTool.get(), com.ldtteam.structurize.items.ModItems.shapeTool.get()))
        {
            final ItemStack selected = new ItemStack(tool);
            selected.getOrCreateTag().putString("selection", "test");
            final ItemStack remaining = com.minecolonies.api.util.ItemStackUtils.getCraftingRemainingItem(selected);
            helper.assertTrue(ItemStack.matches(selected, remaining) && selected.getTag() != remaining.getTag(), "Worker lost the tool selection");
            inventory.setStackInSlot(0, selected.copy());
            com.ldtteam.structurize.util.InventoryUtils.consumeStack(selected, inventory);
            helper.assertTrue(ItemStack.matches(selected, inventory.getStackInSlot(0)), "Placement lost the reusable tool");
        }
        inventory.setStackInSlot(0, new ItemStack(Items.WATER_BUCKET));
        com.ldtteam.structurize.util.InventoryUtils.consumeStack(new ItemStack(Items.WATER_BUCKET), inventory);
        helper.assertTrue(inventory.getStackInSlot(0).is(Items.BUCKET), "Placed water returned a full bucket");
        inventory.setStackInSlot(0, new ItemStack(Items.HONEY_BOTTLE, 3));
        final List<ItemStack> overflow = new ArrayList<>();
        com.ldtteam.structurize.util.InventoryUtils.consume(List.of(new ItemStack(Items.HONEY_BOTTLE, 2)), inventory,
          ItemStack::isSameItemSameTags, overflow::add);
        helper.assertTrue(inventory.getStackInSlot(0).getCount() == 1 && overflow.size() == 1
          && overflow.get(0).is(Items.GLASS_BOTTLE) && overflow.get(0).getCount() == 2, "Full inventory lost crafting containers");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = BATCH)
    public void equalTagHashesDoNotMergeDifferentBuilderSupplies(final GameTestHelper helper)
    {
        final var a = new ItemStack(Items.STONE);
        final var b = new ItemStack(Items.STONE);
        a.getOrCreateTag().putString("material", "FB");
        b.getOrCreateTag().putString("material", "Ea");
        helper.assertTrue(a.getTag().hashCode() == b.getTag().hashCode() && !a.getTag().equals(b.getTag()), "Expected a tag hash collision");
        final var materials = new BuilderMaterials();
        final var first = materials.add(a, 10, 0);
        final var second = materials.add(b, 5, 0);
        helper.assertTrue(materials.view().size() == 2 && materials.find(a.copy()) == first && materials.find(b.copy()) == second,
          "Same hash merged two requirements");
        materials.remove(first);
        helper.assertTrue(materials.find(a) == null && materials.find(b) == second, "Removing a colliding requirement removed its neighbor");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = BATCH)
    public void materialBatchesRespectPartialStacksAndOutOfOrderUse(final GameTestHelper helper)
    {
        final var level = helper.getLevel();
        final var at = helper.absolutePos(new BlockPos(1, 1, 1));
        final var colony = IColonyManager.getInstance().createColony(level, at, helper.makeMockServerPlayerInLevel(), "Materials", Constants.DEFAULT_STYLE);
        final var builder = (AbstractBuildingStructureBuilder) ModBuildings.builder.get().produceBuilding(at.east(2), colony);
        final var module = builder.getFirstModuleOccurance(BuildingResourcesModule.class);
        final var stone = new ItemStack(Items.STONE);
        final var dirt = new ItemStack(Items.DIRT);
        builder.setProgressPos(BlockPos.ZERO, BuildingStructureHandler.Stage.BUILD_SOLID);
        builder.addNeededResource(stone, 17 * 64 + 1);
        builder.addNeededResource(stone, 63);
        helper.assertTrue(builder.getRequiredResources().getTotalStacks() == 18 && builder.getNextBucket() == null,
          "An empty job or partial stack created a spurious bucket");
        builder.addNeededResource(stone, 2);
        builder.addNeededResource(dirt, 64);
        builder.reduceNeededResource(dirt, 64);
        helper.assertTrue(!builder.requiresResourceForBuilding(dirt) && builder.getNextBucket().getTotalStacks() == 1,
          "Out-of-order material remained in a later bucket");
        builder.reduceNeededResource(stone, 18 * 64 + 1);
        helper.assertTrue(module.getRequiredInBucket(stone) == 1 && module.getTotalNeeded() == 1 && builder.getNextBucket() == null,
          "A multi-bucket placement was not accounted for");
        builder.reduceNeededResource(stone, 64);
        helper.assertTrue(builder.getRequiredResources() == null && module.getTotalNeeded() == 0 && builder.getNeededResources().isEmpty(),
          "The builder is still waiting for spent materials");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = BATCH)
    public void blockedCourierCannotSpinOrInventProgress(final GameTestHelper helper)
    {
        final ItemStackHandler source = new ItemStackHandler(2)
        {
            private int checks;

            @Override
            public ItemStack extractItem(final int slot, final int amount, final boolean simulate)
            {
                if (++checks > 12) throw new AssertionError("Repeatedly trying the same blocked slot");
                return slot == 0 ? ItemStack.EMPTY : super.extractItem(slot, amount, simulate);
            }
        };
        source.setStackInSlot(0, new ItemStack(Items.STONE, 5));
        source.setStackInSlot(1, new ItemStack(Items.STONE, 4));
        final ItemStackHandler destination = new ItemStackHandler(1);
        destination.setStackInSlot(0, new ItemStack(Items.STONE, 63));
        helper.assertTrue(!InventoryUtils.transferItemStackIntoNextFreeSlotFromItemHandler(source, s -> s.is(Items.STONE), 4, destination),
          "Reported extracting from a locked slot or adding to a nearly full destination");
        helper.assertTrue(destination.getStackInSlot(0).getCount() == 63 && source.getStackInSlot(1).getCount() == 4,
          "A rejected transfer moved part of a stack");
        destination.setStackInSlot(0, ItemStack.EMPTY);
        helper.assertTrue(InventoryUtils.transferItemStackIntoNextFreeSlotFromItemHandler(source, s -> s.is(Items.STONE), 4, destination)
          && destination.getStackInSlot(0).getCount() == 4 && source.getStackInSlot(0).getCount() == 5 && source.getStackInSlot(1).isEmpty(),
          "The first locked slot blocked a later accessible stack");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = BATCH)
    public void fullHutReturnsDisplacedCargoExactlyOnce(final GameTestHelper helper)
    {
        final ItemStackHandler courier = new ItemStackHandler(2);
        courier.setStackInSlot(0, new ItemStack(Items.STONE, 2));
        courier.setStackInSlot(1, new ItemStack(Items.STONE, 3));
        final ItemStackHandler hut = new ItemStackHandler(2);
        hut.setStackInSlot(0, new ItemStack(Items.STONE, 63));
        hut.setStackInSlot(1, new ItemStack(Items.DIRT, 53));
        final ItemStack order = new ItemStack(Items.STONE, 4);
        helper.assertTrue(!InventoryUtils.transferExactStack(courier, hut, order, s -> true)
            && InventoryUtils.getItemCountInItemHandler(courier, Items.STONE) == 5 && hut.getStackInSlot(0).getCount() == 63,
          "A protected hut accepted a partial order");
        helper.assertTrue(InventoryUtils.transferExactStack(courier, hut, order, s -> s.is(Items.STONE)),
          "A replaceable stack was not returned to the courier");
        helper.assertTrue(InventoryUtils.getItemCountInItemHandler(courier, Items.DIRT) == 53
            && InventoryUtils.getItemCountInItemHandler(courier, Items.STONE) == 1
            && InventoryUtils.getItemCountInItemHandler(hut, Items.STONE) == 67 && order.getCount() == 4,
          "Source, destination or request counts changed incorrectly during a swap");
        helper.assertTrue(!InventoryUtils.transferExactStack(courier, hut, order, s -> false),
          "A second delivery succeeded without the materials");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = BATCH)
    public void citizenInventoryRespectsTagsLimitsAndReplacementSnapshots(final GameTestHelper helper)
    {
        final InventoryCitizen worker = new InventoryCitizen("Inventory", false);
        final ItemStack large = new ItemStack(Items.ENDER_PEARL, 22);
        helper.assertTrue(worker.insertItem(0, large, true).getCount() == 6 && worker.isEmpty(), "Simulation changed real slots");
        helper.assertTrue(worker.insertItem(0, large, false).getCount() == 6 && worker.getStackInSlot(0).getCount() == 16
            && large.getCount() == 22, "Overstacked pearls or mutated caller input");
        worker.extractItem(0, 16, true).shrink(2);
        helper.assertTrue(worker.extractItem(0, -1, false).isEmpty() && worker.getStackInSlot(0).getCount() == 16,
          "A simulated or negative extraction changed inventory");
        final CompoundTag stored = new CompoundTag();
        worker.write(stored);
        final ItemStack tagged = new ItemStack(Items.STONE);
        tagged.getOrCreateTag().putInt("test", 12);
        worker.insertItem(1, tagged, false);
        helper.assertTrue(!worker.insertItem(1, new ItemStack(Items.STONE), false).isEmpty(), "Mixed different tags");
        worker.read(stored);
        helper.assertTrue(worker.getStackInSlot(1).isEmpty() && worker.extractItem(0, 16, false).getCount() == 16 && worker.isEmpty(),
          "Old slots survived a replacement snapshot");
        worker.insertItem(0, new ItemStack(Items.DIRT), false);
        helper.assertTrue(InventoryUtils.shrinkItemCountInItemHandler(worker, s -> true) && worker.isEmpty(),
          "Last consumed item left an occupied slot");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = BATCH)
    public void workerPicksUpEveryOrderAcrossInventories(final GameTestHelper helper)
    {
        final ItemStackHandler worker = new ItemStackHandler(2);
        final ItemStackHandler hut = new ItemStackHandler(2);
        final ItemStackHandler rack = new ItemStackHandler(2);
        worker.setStackInSlot(0, new ItemStack(Items.STONE, 2));
        hut.setStackInSlot(0, new ItemStack(Items.STONE, 3));
        rack.setStackInSlot(0, new ItemStack(Items.STONE, 8));
        rack.setStackInSlot(1, new ItemStack(Items.STICK, 20));
        final List<ItemStack> orders = List.of(new ItemStack(Items.STONE, 5), new ItemStack(Items.STICK, 9), new ItemStack(Items.STONE, 2));
        for (int retry = 0; retry < 2; ++retry)
        {
            helper.assertTrue(InventoryUtils.moveItemStacksWithPossibleSwap(worker, List.of(hut, rack), orders, s -> false),
              "Worker did not collect a multi-stack order");
            helper.assertTrue(InventoryUtils.getItemCountInItemHandler(worker, Items.STONE) == 7
                && InventoryUtils.getItemCountInItemHandler(worker, Items.STICK) == 9
                && rack.getStackInSlot(0).getCount() == 6 && rack.getStackInSlot(1).getCount() == 11 && hut.getStackInSlot(0).isEmpty(),
              "Already held items were requested again");
        }
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = BATCH)
    public void rejectedDamagedToolAndSmallSwapLoseNothing(final GameTestHelper helper)
    {
        final ItemStackHandler filtered = new ItemStackHandler(1)
        {
            @Override public boolean isItemValid(final int slot, final ItemStack stack) { return stack.is(Items.STONE) || stack.is(Items.DIRT); }
            @Override public int getSlotLimit(final int slot) { return 1; }
        };
        final ItemStack tool = new ItemStack(Items.IRON_PICKAXE);
        tool.setDamageValue(3);
        helper.assertTrue(!InventoryUtils.addItemStackToItemHandler(filtered, tool)
            && ItemStack.matches(tool, InventoryUtils.addItemStackToItemHandlerWithResult(filtered, tool)),
          "A damaged tool disappeared in a filtered slot");
        filtered.setStackInSlot(0, new ItemStack(Items.DIRT));
        final ItemStack rest = InventoryUtils.forceItemStackToItemHandler(filtered, new ItemStack(Items.STONE, 6), s -> false);
        helper.assertTrue(rest.is(Items.STONE) && rest.getCount() == 6 && filtered.getStackInSlot(0).is(Items.DIRT),
          "A partially accepted swap duplicated cargo or lost the original item");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = BATCH)
    public void carriedOrdersAreNotAppendedToTheQueueOnSync(final GameTestHelper helper)
    {
        final var factory = StandardFactoryController.getInstance();
        final var store = new StandardRequestSystemDeliveryManJobDataStore();
        final IToken<?> a = factory.getNewInstance(TypeConstants.ITOKEN);
        final IToken<?> b = factory.getNewInstance(TypeConstants.ITOKEN);
        store.getQueue().addAll(List.of(a, b));
        store.getOngoingDeliveries().add(a);
        final FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try
        {
            factory.serialize(buffer, store);
            final IRequestSystemDeliveryManJobDataStore network = factory.deserialize(buffer);
            final IRequestSystemDeliveryManJobDataStore saved = factory.deserialize(factory.serialize(store));
            for (final var restored : List.of(network, saved))
            {
                helper.assertTrue(restored.getQueue().equals(List.of(a, b)) && restored.getOngoingDeliveries().equals(Set.of(a))
                    && !buffer.isReadable(), "Carried tasks changed queue order, count or status");
            }
        }
        finally
        {
            buffer.release();
        }
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = BATCH)
    public void retriesPreserveColonyTimeAndAttemptLimits(final GameTestHelper helper)
    {
        final var factory = StandardFactoryController.getInstance();
        final IToken<?> id = factory.getNewInstance(TypeConstants.ITOKEN);
        final IToken<?> request = factory.getNewInstance(TypeConstants.ITOKEN);
        final IToken<?> other = factory.getNewInstance(TypeConstants.ITOKEN);
        final var retry = new StandardRetryingRequestResolver(id, new StaticLocation(helper.absolutePos(net.minecraft.core.BlockPos.ZERO),
          helper.getLevel().dimension()));
        final int last = retry.getMaximalTries();
        retry.updateData(Map.of(request, last), Map.of(request, 3, other, 40));
        retry.tick();
        final StandardRetryingRequestResolver restored = factory.deserialize(factory.serialize(retry));
        helper.assertTrue(restored.getDelays().equals(Map.of(request, 2)) && restored.getCurrentReassignmentAttempt() == -1,
          "Saving a retry reset its countdown or restored an orphan timer");
        final List<IToken<?>> attempts = new ArrayList<>();
        restored.updateManager(retryManager((token, excluded) -> {
            helper.assertTrue(restored.isReassigning() && restored.getCurrentReassignmentAttempt() == last
                && excluded.contains(id) && request.equals(token), "Final retry can select itself or lost its attempt number");
            attempts.add(token);
            return other;
        }));
        restored.tick();
        helper.assertTrue(attempts.isEmpty(), "A restored countdown fired early");
        restored.tick();
        restored.tick();
        helper.assertTrue(attempts.equals(List.of(request)) && restored.getDelays().isEmpty()
            && restored.getAllAssignedRequests().isEmpty() && restored.getCurrentReassignmentAttempt() == -1,
          "A reassigned request remained scheduled");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = BATCH)
    public void staleRetryCannotBlockAnotherOrSurviveReset(final GameTestHelper helper)
    {
        final var factory = StandardFactoryController.getInstance();
        final IToken<?> id = factory.getNewInstance(TypeConstants.ITOKEN);
        final IToken<?> missing = factory.getNewInstance(TypeConstants.ITOKEN);
        final IToken<?> valid = factory.getNewInstance(TypeConstants.ITOKEN);
        final var retry = new StandardRetryingRequestResolver(id, new StaticLocation(helper.absolutePos(net.minecraft.core.BlockPos.ZERO),
          helper.getLevel().dimension()));
        final List<IToken<?>> attempts = new ArrayList<>();
        retry.updateManager(retryManager((token, excluded) -> {
            attempts.add(token);
            if (missing.equals(token)) throw new IllegalArgumentException("Already removed");
            return id;
        }));
        retry.updateData(Map.of(missing, 1, valid, 1), Map.of(valid, 2));
        retry.tick();
        helper.assertTrue(attempts.equals(List.of(missing)) && !retry.isReassigning() && !retry.getDelays().containsKey(missing),
          "Missing request left a stuck reassignment");
        retry.tick();
        helper.assertTrue(attempts.equals(List.of(missing, valid))
            && retry.getDelays().equals(Map.of(valid, retry.getMaximalDelayBetweenRetriesInTicks()))
            && retry.getAssignedRequests().equals(Map.of(valid, 2)), "A valid request did not get its next timer");
        retry.onSystemReset();
        retry.tick();
        helper.assertTrue(retry.getDelays().isEmpty() && retry.getAllAssignedRequests().isEmpty() && attempts.size() == 2,
          "A cancelled retry survived reset");
        helper.succeed();
    }

    private static IRequestManager retryManager(final BiFunction<IToken<?>, Collection<?>, IToken<?>> reassign)
    {
        return (IRequestManager) Proxy.newProxyInstance(IRequestManager.class.getClassLoader(), new Class<?>[]{IRequestManager.class},
          (proxy, method, args) -> switch (method.getName())
          {
              case "reassignRequest" -> reassign.apply((IToken<?>) args[0], (Collection<?>) args[1]);
              case "getRequestForToken" -> null;
              default -> throw new AssertionError("Unexpected manager call " + method.getName());
          });
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = BATCH)
    public void combinedInventoryIndexesEmptyAndMixedComponents(final GameTestHelper helper)
    {
        final ItemStackHandler a = new ItemStackHandler(2);
        final ItemStackHandler b = new ItemStackHandler(3);
        final InventoryCitizen other = new InventoryCitizen("Worker", false);
        final CombinedItemHandler combined = new CombinedItemHandler("Storage", new ItemStackHandler(0), a,
          new ItemStackHandler(0), b, other);
        for (int i : new int[]{4, 0, 2, 3, 1, 5})
        {
            combined.setStackInSlot(i, new ItemStack(Items.STICK, 1 + i));
        }
        helper.assertTrue(combined.getLastIndex(0) == 2 && combined.getLastIndex(2) == 5
            && combined.getStackInSlot(-1).isEmpty() && combined.getStackInSlot(combined.getSlots()).isEmpty(),
          "Incorrect combined inventory boundaries");
        final CompoundTag stored = combined.serializeNBT();
        helper.assertTrue(combined.extractItem(2, 2, false).getCount() == 2 && b.getStackInSlot(0).getCount() == 1
            && combined.insertItem(4, new ItemStack(Items.STICK, 2), false).isEmpty() && b.getStackInSlot(2).getCount() == 7,
          "Read and write used different component offsets");
        combined.deserializeNBT(stored);
        for (int i = 0; i <= 5; ++i)
        {
            helper.assertTrue(combined.getStackInSlot(i).getCount() == i + 1, "Mixed inventory lost component " + i);
        }
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = BATCH)
    public void depositKeepsItemsRefusedByTheBuilding(final GameTestHelper helper)
    {
        final InventoryCitizen worker = new InventoryCitizen("Worker", false);
        final ItemStackHandler hut = new ItemStackHandler(1);
        worker.setStackInSlot(0, new ItemStack(Items.STONE, 16));
        hut.setStackInSlot(0, new ItemStack(Items.STONE, 61));
        helper.assertTrue(worker.deposit(0, 9, hut) == 3 && worker.getStackInSlot(0).getCount() == 13
            && hut.getStackInSlot(0).getCount() == 64, "A partial deposit destroyed the remainder");
        helper.assertTrue(worker.deposit(0, 13, hut) == 0 && worker.deposit(0, 13, null) == 0
            && worker.getStackInSlot(0).getCount() == 13, "A full or unloaded storage consumed a stack");
        hut.setStackInSlot(0, ItemStack.EMPTY);
        helper.assertTrue(worker.deposit(0, 7, hut) == 7 && worker.getStackInSlot(0).getCount() == 6
            && hut.getStackInSlot(0).getCount() == 7, "Deposit ignored the worker's reserved items");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = BATCH)
    public void exposedFacesAreNotExtraStockOrValidSwapDestinations(final GameTestHelper helper)
    {
        class Output extends SimpleContainer implements WorldlyContainer
        {
            Output() { super(1); }
            @Override public int[] getSlotsForFace(final Direction side) { return new int[]{0}; }
            @Override public boolean canPlaceItemThroughFace(final int slot, final ItemStack stack, final Direction side) { return false; }
            @Override public boolean canTakeItemThroughFace(final int slot, final ItemStack stack, final Direction side) { return true; }
        }
        final Output output = new Output();
        output.setItem(0, new ItemStack(Items.STONE, 3));
        helper.assertTrue(!InventoryUtils.areAllItemsInItemHandlerList(List.of(new ItemStack(Items.STONE, 4)),
          InventoryUtils.getItemHandlersFromProvider(output)), "One stack counted once per face");
        final SidedInvWrapper side = new SidedInvWrapper(output, Direction.DOWN);
        final ItemStackHandler full = new ItemStackHandler(1);
        full.setStackInSlot(0, new ItemStack(Items.STICK));
        helper.assertTrue(!InventoryUtils.transferExactStack(side, full, new ItemStack(Items.STONE, 3), s -> false)
          && output.getItem(0).getCount() == 3 && full.getStackInSlot(0).is(Items.STICK), "Swapped into an output-only face");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = BATCH)
    public void mergedOrdersRespectAmountsAndMetadata(final GameTestHelper helper)
    {
        final ItemStack a = new ItemStack(Items.STONE, 5);
        final ItemStack tagged = a.copy();
        tagged.getOrCreateTag().putInt("test", 1);
        final List<ItemStack> list = List.of(a, tagged, a.copyWithCount(3), ItemStack.EMPTY);
        final ItemStack tool = new ItemStack(Items.STONE_SWORD);
        final ItemStack worn = tool.copy();
        worn.setDamageValue(1);
        final Map<ItemStack, Integer> counts = InventoryUtils.getMergedCountedStacksFromList(List.of(tool, worn, tool.copy()));
        helper.assertTrue(counts.size() == 2 && counts.get(tool.copy()) == 2 && counts.get(worn) == 1, "Wrong tool grouping");
        helper.assertTrue(!ItemStackUtils.compareItemStacksIgnoreStackSize(a, a.copyWithCount(4), true, false, true)
            && ItemStackUtils.compareItemStacksIgnoreStackSize(a, a.copyWithCount(7), true, true, true),
          "The minimum stack size overload ignored its quantity");
        final ItemStackHandler store = new ItemStackHandler(2);
        store.setStackInSlot(0, tool);
        final List<ItemStack> held = InventoryUtils.getContainedFromItemHandler(List.of(tool, worn), store);
        helper.assertTrue(held.size() == 1 && held.get(0).getDamageValue() == 0, "Partial holdings included the wrong variant");
        final List<ItemStack> deliveries = InventoryUtils.processItemStackListAndMerge(list);
        helper.assertTrue(deliveries.size() == 2 && deliveries.get(0).getCount() == 8 && deliveries.get(1).getCount() == 5
            && ItemStack.isSameItemSameTags(deliveries.get(1), tagged), "Lost custom tags when merging deliveries");
        store.setStackInSlot(0, a.copyWithCount(13));
        helper.assertTrue(!InventoryUtils.containsDeliveries(deliveries, List.of(store)), "Replaced a named stack with plain stone");
        store.setStackInSlot(1, tagged);
        final ItemStackHandler target = new ItemStackHandler(2);
        helper.assertTrue(InventoryUtils.moveItemStacksWithPossibleSwap(target, List.of(store), deliveries, s -> false)
            && store.getStackInSlot(0).getCount() == 5 && store.getStackInSlot(1).isEmpty()
            && InventoryUtils.containsDeliveries(deliveries, List.of(target)), "Handed over the wrong tagged stack");
        helper.succeed();
    }

    private static final class Supplier extends StandardPlayerRequestResolver
    {
        private final int distance;
        private int attempts;
        private boolean eligible = true;
        private boolean deny;
        private boolean child;
        private boolean failRemoval;

        private Supplier(final StaticLocation location, final int distance)
        {
            super(location, StandardFactoryController.getInstance().getNewInstance(TypeConstants.ITOKEN));
            this.distance = distance;
        }

        @Override public int getPriority() { return 10000; }
        @Override public int getSuitabilityMetric(final IRequest<? extends IRequestable> request) { return distance; }
        @Override public boolean canResolveRequest(final IRequestManager manager, final IRequest<?> request)
        {
            return eligible && !(request.getRequester() instanceof Supplier);
        }

        @Override
        public List<IToken<?>> attemptResolveRequest(final IRequestManager manager, final IRequest<?> request)
        {
            ++attempts;
            if (deny) return null;
            if (!child) return List.of();
            return List.of(manager.createRequest(this, new Delivery(getLocation(), getLocation(), new ItemStack(Items.DIRT), 1)));
        }

        @Override public void resolveRequest(final IRequestManager manager, final IRequest<?> request) {}

        @Override
        public void onAssignedRequestBeingCancelled(final IRequestManager manager, final IRequest<?> request)
        {
            if (failRemoval) throw new IllegalStateException("Intentional removal failure");
            super.onAssignedRequestBeingCancelled(manager, request);
        }
    }

    private static StandardRequestManager isolatedManager(final GameTestHelper helper)
    {
        final var colony = new IColonyManagerCapability.Impl().createColony(helper.getLevel(), helper.absolutePos(BlockPos.ZERO));
        return (StandardRequestManager) colony.getRequestManager();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = BATCH)
    public void colonyUpdatesRespectInheritedResolversAndReplacement(final GameTestHelper helper)
    {
        final StandardRequestManager manager = isolatedManager(helper);
        final var handlers = manager.getResolverHandler();
        final StaticLocation origin = new StaticLocation(helper.absolutePos(BlockPos.ZERO), helper.getLevel().dimension());
        class Observer extends BuildingRequestResolver
        {
            private int updates;

            Observer()
            {
                super(origin, StandardFactoryController.getInstance().getNewInstance(TypeConstants.ITOKEN));
            }

            @Override
            public void onColonyUpdate(final IRequestManager source, final java.util.function.Predicate<IRequest<?>> trigger)
            {
                helper.assertTrue(source == manager, "Wrong manager for colony update");
                updates++;
            }
        }
        class Inherited extends Observer {}
        final Observer first = new Inherited();
        final Observer next = new Observer();
        manager.onColonyUpdate(request -> false);
        handlers.registerResolver(first);
        manager.onColonyUpdate(request -> true);
        manager.onColonyUpdate(request -> true);
        handlers.removeResolver(first);
        handlers.registerResolver(next);
        manager.onColonyUpdate(request -> true);
        helper.assertTrue(first.updates == 2 && next.updates == 1, "Stale listener after resolver replacement");
        manager.reset();
        manager.onColonyUpdate(request -> true);
        helper.assertTrue(next.updates == 1, "Reset manager retained an old listener");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = BATCH)
    public void onlySelectedSupplierCreatesChildOrders(final GameTestHelper helper)
    {
        final StandardRequestManager manager = isolatedManager(helper);
        final var handlers = manager.getResolverHandler();
        final StaticLocation origin = new StaticLocation(helper.absolutePos(BlockPos.ZERO), helper.getLevel().dimension());
        final Supplier far = new Supplier(origin, 10);
        final Supplier near = new Supplier(origin, 1);
        final Supplier equalDistance = new Supplier(origin, 1);
        far.child = near.child = equalDistance.child = true;
        handlers.registerResolvers(far, near, equalDistance);
        final var order = new Delivery(origin, origin, new ItemStack(Items.STONE), 1);
        final IToken<?> request = manager.createAndAssignRequest(manager.getPlayerResolver(), order);
        helper.assertTrue(manager.getResolverForRequest(request) == near && far.attempts == 0 && near.attempts == 1
            && equalDistance.attempts == 0, "A losing supplier tried to create child orders or a tie changed the winner");
        helper.assertTrue(manager.getRequestIdentitiesDataStore().getIdentities().size() == 2
            && manager.getRequestForToken(request).getChildren().size() == 1, "Losing supplier leaked a child order");
        manager.updateRequestState(request, RequestState.CANCELLED);
        helper.assertTrue(manager.getRequestIdentitiesDataStore().getIdentities().isEmpty()
            && manager.getRequestResolverRequestAssignmentDataStore().getAssignments().isEmpty(), "Cancellation left an orphan");

        near.deny = true;
        final IToken<?> next = manager.createAndAssignRequest(manager.getPlayerResolver(), order);
        helper.assertTrue(manager.getResolverForRequest(next) == equalDistance, "A failed attempt skipped the next eligible resolver");
        near.eligible = false;
        manager.updateRequestState(next, RequestState.CANCELLED);
        handlers.removeResolver(equalDistance);
        far.child = false;
        final IToken<?> last = manager.createAndAssignRequest(manager.getPlayerResolver(), order);
        helper.assertTrue(manager.getResolverForRequest(last) == far, "Removing a supplier left a stale assignment plan");
        final Supplier replacement = new Supplier(origin, 0);
        handlers.registerResolver(replacement);
        helper.assertTrue(manager.reassignRequest(last, List.of(replacement.getId())).equals(far.getId()), "Ignored exclusions");
        manager.updateRequestState(last, RequestState.CANCELLED);
        final IToken<?> newRequest = manager.createAndAssignRequest(manager.getPlayerResolver(), order);
        helper.assertTrue(manager.getResolverForRequest(newRequest) == replacement, "New supplier invisible to warm plan");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = BATCH)
    public void removingASupplierReleasesItsExclusionsAndStaleOrders(final GameTestHelper helper)
    {
        final StandardRequestManager manager = isolatedManager(helper);
        final var handlers = manager.getResolverHandler();
        final StaticLocation origin = new StaticLocation(helper.absolutePos(BlockPos.ZERO), helper.getLevel().dimension());
        final Supplier first = new Supplier(origin, 1);
        final Supplier second = new Supplier(origin, 2);
        handlers.registerResolvers(first, second);
        final var order = new Delivery(origin, origin, new ItemStack(Items.STONE), 1);
        final IToken<?> token = manager.createAndAssignRequest(manager.getPlayerResolver(), order);
        first.failRemoval = true;
        try
        {
            handlers.processResolverForRemoval(List.of(first.getId()), first.getId());
            helper.fail("Did not exercise the failing callback");
        }
        catch (final IllegalStateException expected)
        {
            helper.assertTrue("Intentional removal failure".equals(expected.getMessage()), "Unexpected exception " + expected);
        }
        helper.assertTrue(!handlers.isBeingRemoved(first.getId()) && manager.getResolverForRequest(token) == first,
          "Removal failure blacklisted a live supplier");
        first.failRemoval = false;
        final var assignments = manager.getRequestResolverRequestAssignmentDataStore();
        final IToken<?> stale = StandardFactoryController.getInstance().getNewInstance(TypeConstants.ITOKEN);
        assignments.assign(first.getId(), stale);
        handlers.processResolverForRemoval(List.of(first.getId()), first.getId());
        helper.assertTrue(assignments.getAssignmentForValue(stale) == null && manager.getResolverForRequest(token) == second
            && !handlers.isBeingRemoved(first.getId()), "Removal did not transfer the live order exactly once");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = BATCH)
    public void reverseAssignmentsFollowMutationsSaveAndNetwork(final GameTestHelper helper)
    {
        final var factory = StandardFactoryController.getInstance();
        final IToken<?> a = factory.getNewInstance(TypeConstants.ITOKEN);
        final IToken<?> b = factory.getNewInstance(TypeConstants.ITOKEN);
        final IToken<?> token = factory.getNewInstance(TypeConstants.ITOKEN);
        final var store = new StandardRequestResolverRequestAssignmentDataStore();
        store.assign(a, token);
        helper.assertTrue(a.equals(store.getAssignmentForValue(token)), "New owner missing");
        store.getAssignments().get(a).clear();
        store.getAssignments().put(b, new HashSet<>(List.of(token)));
        helper.assertTrue(b.equals(store.getAssignmentForValue(token)), "Legacy collection edit left a stale owner");
        final StandardRequestResolverRequestAssignmentDataStore restored = factory.deserialize(factory.serialize(store));
        helper.assertTrue(b.equals(restored.getAssignmentForValue(token)), "Assignment missing from saved data");
        final FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try
        {
            factory.serialize(buffer, restored);
            final StandardRequestResolverRequestAssignmentDataStore client = factory.deserialize(buffer);
            helper.assertTrue(b.equals(client.getAssignmentForValue(token)) && client.unassign(b, token)
                && client.getAssignmentForValue(token) == null && !buffer.isReadable(), "Stale owner in client view");
        }
        finally
        {
            buffer.release();
        }
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = BATCH)
    public void customRecipeRoundTripsAndLookupAfterReload(final GameTestHelper helper)
    {
        final var manager = new CustomRecipeManager();
        final var factory = StandardFactoryController.getInstance();
        final var id = new ResourceLocation("minecolonies", "test_crushing");
        final var recipe = new CustomRecipe("crushing", 2, 4, true, true, id,
          new ResourceLocation("minecolonies", "start"), new ResourceLocation("minecolonies", "stop"),
          new ResourceLocation("minecolonies", "bonus"), ToolType.PICKAXE,
          List.of(new ItemStorage(new ItemStack(Items.COBBLESTONE, 2))), new ItemStack(Items.GRAVEL),
          List.of(new ItemStack(Items.FLINT)), List.of(new ItemStack(Items.SAND, 2), new ItemStack(Items.SAND, 4)), Blocks.FURNACE);
        final CompoundTag saved = factory.serialize(recipe);
        final CustomRecipe restored = factory.deserialize(saved);
        final FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try
        {
            factory.serialize(buffer, restored);
            final CustomRecipe network = factory.deserialize(buffer);
            helper.assertTrue(network != null && !buffer.isReadable() && saved.equals(factory.serialize(network))
                && network.getRecipeId().equals(id) && network.getRequiredTool() == ToolType.PICKAXE
                && network.getSecondaryOutput().size() == 1 && network.getSecondaryOutput().get(0).is(Items.FLINT)
                && network.getAltOutputs().size() == 2 && network.getAltOutputs().get(1).getCount() == 4,
              "Recipe save and packet differed on outputs, research, tool, or loot table");
            manager.addRecipe(recipe);
            final var snapshot = manager.getRecipes("crushing");
            helper.assertTrue(snapshot.size() == 1 && snapshot == manager.getRecipes("crushing")
              && manager.getRecipeByOutput(Items.SAND).size() == 1 && manager.getRecipeByOutput(new ItemStack(Items.SAND, 2)).size() == 1
              && manager.getRecipeByOutput(new ItemStorage(new ItemStack(Items.SAND))).size() == 1
              && manager.getRecipeByOutput(new ItemStack(Items.DIRT)).isEmpty(), "Incorrect or duplicated recipe index");
            manager.addRecipe(network);
            helper.assertTrue(manager.getRecipeByOutput(Items.GRAVEL).size() == 1 && manager.getRecipeByOutput(Items.GRAVEL).get(0) == network
              && snapshot.iterator().next() == recipe, "Replacement leaked into old recipe view or retained old output");
            manager.removeRecipe(id);
            helper.assertTrue(manager.getRecipes("crushing").isEmpty() && manager.getRecipeByOutput(Items.SAND).isEmpty()
              && manager.getAllRecipes().get("crushing").isEmpty(), "Removed recipe still advertised");
            manager.reset();
            manager.addRecipe(recipe);
            helper.assertTrue(manager.getRecipes("crushing").size() == 1, "Removal survived datapack reload");
        }
        finally
        {
            buffer.release();
        }
        helper.succeed();
    }

    private static RecipeStorage testCraft(final ItemStack input, final ItemStack output, final ItemStack... returns)
    {
        final IToken<?> token = StandardFactoryController.getInstance().getNewInstance(TypeConstants.ITOKEN);
        return new RecipeStorage(token, List.of(new ItemStorage(input)), 1, output,
          Blocks.AIR, null, null, List.of(), List.of(returns), null, ToolType.NONE);
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = BATCH)
    public void craftingCommitsExactlyOnceOrRestoresSlots(final GameTestHelper helper)
    {
        final var world = helper.getLevel();
        final var recipe = testCraft(new ItemStack(Items.COBBLESTONE, 2), new ItemStack(Items.STONE, 3));
        final var limited = new ItemStackHandler(2)
        {
            @Override
            public ItemStack extractItem(final int slot, final int amount, final boolean simulate)
            {
                return super.extractItem(slot, Math.min(1, amount), simulate);
            }
        };
        limited.setStackInSlot(0, new ItemStack(Items.COBBLESTONE, 3));
        helper.assertTrue(!recipe.fullFillRecipe(world, limited) && limited.getStackInSlot(0).getCount() == 3
          && limited.getStackInSlot(1).isEmpty(), "Partial extraction paid for a full craft");
        final var remainder = new ItemStackHandler(1);
        remainder.setStackInSlot(0, new ItemStack(Items.COBBLESTONE, 1));
        limited.setStackInSlot(1, new ItemStack(Items.STONE, 63));
        helper.assertTrue(recipe.fullFillRecipe(world, limited, remainder) && limited.getStackInSlot(0).getCount() == 2
          && limited.getStackInSlot(1).getCount() == 64 && ItemStack.matches(remainder.getStackInSlot(0), new ItemStack(Items.STONE, 2)),
          "Merging a partial output across handlers duplicated or lost items");

        final var changed = new ItemStackHandler(2)
        {
            @Override
            public ItemStack insertItem(final int slot, final ItemStack stack, final boolean simulate)
            {
                if (slot == 0 && !simulate && stack.is(Items.STONE)) return stack;
                return super.insertItem(slot, stack, simulate);
            }
        };
        changed.setStackInSlot(0, new ItemStack(Items.COBBLESTONE, 2));
        changed.setStackInSlot(1, new ItemStack(Items.STONE, 63));
        helper.assertTrue(!recipe.fullFillRecipe(world, changed) && ItemStack.matches(changed.getStackInSlot(0), new ItemStack(Items.COBBLESTONE, 2))
          && changed.getStackInSlot(1).getCount() == 63, "A refused insertion leaked part of the craft");

        final var shortDebit = new ItemStackHandler(2)
        {
            @Override
            public ItemStack extractItem(final int slot, final int amount, final boolean simulate)
            {
                return super.extractItem(slot, simulate ? amount : 1, simulate);
            }
        };
        shortDebit.setStackInSlot(0, new ItemStack(Items.COBBLESTONE, 2));
        helper.assertTrue(!recipe.fullFillRecipe(world, shortDebit) && shortDebit.getStackInSlot(0).getCount() == 2
          && shortDebit.getStackInSlot(1).isEmpty(), "Inventory changed between extraction preview and commit");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = BATCH)
    public void craftingReturnsContainersToolsAndDeferredLoot(final GameTestHelper helper)
    {
        final var world = helper.getLevel();
        final var recipe = testCraft(new ItemStack(Items.WATER_BUCKET), new ItemStack(Items.CLAY));
        final var single = new ItemStackHandler(1);
        single.setStackInSlot(0, new ItemStack(Items.WATER_BUCKET));
        helper.assertTrue(!recipe.fullFillRecipe(world, single) && single.getStackInSlot(0).is(Items.WATER_BUCKET),
          "A full inventory consumed the bucket without room for both outputs");
        final var returned = recipe.fullfillRecipeAndCopy(world, List.of(single), false);
        helper.assertTrue(returned != null && returned.size() == 2 && returned.get(0).is(Items.CLAY)
          && returned.get(1).is(Items.BUCKET) && single.getStackInSlot(0).isEmpty(),
          "Deferred output required free slots or lost its container");
        final var two = new ItemStackHandler(2);
        two.setStackInSlot(0, new ItemStack(Items.WATER_BUCKET));
        helper.assertTrue(recipe.fullFillRecipe(world, two) && two.getStackInSlot(0).is(Items.CLAY)
          && two.getStackInSlot(1).is(Items.BUCKET), "Bucket not returned exactly once");
        final var toolRecipe = testCraft(new ItemStack(Items.IRON_AXE), new ItemStack(Items.OAK_PLANKS), new ItemStack(Items.IRON_AXE));
        two.setStackInSlot(0, new ItemStack(Items.IRON_AXE));
        two.setStackInSlot(1, ItemStack.EMPTY);
        helper.assertTrue(toolRecipe.fullFillRecipe(world, two) && two.getStackInSlot(0).is(Items.IRON_AXE)
          && two.getStackInSlot(0).getDamageValue() == 1 && two.getStackInSlot(1).is(Items.OAK_PLANKS),
          "Tool disappeared or skipped durability cost");
        helper.assertTrue(toolRecipe.getCraftingToolsAndSecondaryOutputs() == toolRecipe.getCraftingToolsAndSecondaryOutputs()
            && toolRecipe.canFullFillRecipe(1, Map.of(), two) && toolRecipe.fullFillRecipe(world, two)
            && two.getStackInSlot(0).getDamageValue() == 2 && two.getStackInSlot(1).getCount() == 2, "A tool could not be reused after one craft");
        final var lastUse = two.getStackInSlot(0).copy();
        lastUse.setDamageValue(lastUse.getMaxDamage() - 1);
        two.setStackInSlot(0, lastUse);
        helper.assertTrue(toolRecipe.fullFillRecipe(world, two) && two.getStackInSlot(0).isEmpty()
            && two.getStackInSlot(1).getCount() == 3 && !toolRecipe.fullFillRecipe(world, two), "Final durability duplicated a tool or skipped the last craft");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = BATCH)
    public void workshopBatchFitsAndRequestCopiesKeepRestrictions(final GameTestHelper helper)
    {
        final var recipe = testCraft(new ItemStack(Items.COBBLESTONE, 2), new ItemStack(Items.STONE, 3));
        helper.assertTrue(CraftingUtils.fittingBatch(recipe, 1, 1) == 0 && CraftingUtils.fittingBatch(recipe, 1, 2) == 1
          && CraftingUtils.fittingBatch(recipe, 32, 2) == 21 && CraftingUtils.fittingBatch(recipe, 33, 3) == 32
          && CraftingUtils.fittingBatch(recipe, Integer.MAX_VALUE, 5) == 64
          && CraftingUtils.fittingBatch(recipe, 0, 20) == 0, "Batch sizing overflowed, stalled, or exceeded worker capacity");
        final Stack first = new Stack(new ItemStack(Items.STONE), false, true, false, new ItemStack(Items.BUCKET), 45, 5, false);
        final Stack copy = (Stack) first.copyWithCount(3);
        final Stack other = new Stack(new ItemStack(Items.STONE), false, true, false, new ItemStack(Items.BUCKET), 3, 3);
        helper.assertTrue(copy.getCount() == 3 && copy.getMinimumCount() == 3 && !copy.canBeResolvedByBuilding()
          && first.equals(copy) && first.hashCode() == copy.hashCode() && other.getResult().is(Items.BUCKET)
          && copy.getResult().is(Items.BUCKET) && copy.getResult() != first.getResult(), "Request copy lost result or building restriction");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = BATCH)
    public void workshopRetainsOrderAndRestrictsMultiOutput(final GameTestHelper helper)
    {
        final var registry = com.minecolonies.api.colony.IColonyManager.getInstance().getRecipeManager();
        final var workshop = new BuildingCrusher.CraftingModule(ModJobs.crusher.get());
        final var recipe = new CustomRecipe("crushing", 1, 5, false, false,
          new ResourceLocation("minecolonies", "test_multi"), null, null, null, ToolType.NONE,
          List.of(new ItemStorage(new ItemStack(Items.COBBLESTONE))), new ItemStack(Items.GRAVEL), List.of(),
          List.of(new ItemStack(Items.SAND, 2)), Blocks.AIR).getRecipeStorage();
        final var multi = registry.checkOrAddRecipe(recipe);
        final var stone = registry.checkOrAddRecipe(stoneRecipe(1));
        final var other = registry.checkOrAddRecipe(stoneRecipe(2));
        workshop.addRecipeToList(stone, false);
        workshop.addRecipeToList(multi, false);
        workshop.removeRecipe(other);
        workshop.toggle(-1);
        workshop.toggle(Integer.MAX_VALUE);
        workshop.switchOrder(-1, 0, true);
        workshop.switchOrder(2, 1, true);
        helper.assertTrue(workshop.getRecipes().equals(List.of(stone, multi)), "Stale recipe action damaged unrelated recipes");
        workshop.clearDirty();
        workshop.switchOrder(1, 0, true);
        final var result = workshop.getFirstRecipe(stack -> stack.is(Items.SAND));
        helper.assertTrue(workshop.getRecipes().equals(List.of(multi, stone)) && workshop.checkDirty() && result != null
          && result.getPrimaryOutput().getCount() == 2 && workshop.holdsRecipe(result.getToken()),
          "Full reorder or valid multi-output selection failed");
        final var foreign = registry.checkOrAddRecipe(recipe.getClassicForMultiOutput(new ItemStack(Items.DIAMOND)));
        helper.assertTrue(!workshop.holdsRecipe(foreign), "Unlisted output matched a multi-output recipe");
        workshop.toggle(0);
        helper.assertTrue(!workshop.holdsRecipe(result.getToken()) && workshop.getFirstRecipe(s -> s.is(Items.SAND)) == null,
          "Disabled recipe still accepted alternative outputs");
        workshop.replaceRecipe(multi, other);
        final var tag = new CompoundTag();
        workshop.serializeNBT(tag);
        final var restored = new BuildingCrusher.CraftingModule(ModJobs.crusher.get());
        restored.deserializeNBT(tag);
        helper.assertTrue(restored.getRecipes().equals(List.of(other, stone)) && restored.isDisabled(other)
          && !restored.isDisabled(multi), "Replacement or reload lost the disabled state");
        restored.clearRecipes();
        helper.assertTrue(!restored.isDisabled(other) && restored.getRecipes().isEmpty(), "Clearing a recipe list retained disabled entries");
        helper.succeed();
    }

    private static IRecipeStorage stoneRecipe(final int count)
    {
        final var factory = StandardFactoryController.getInstance();
        final IToken<?> token = factory.getNewInstance(TypeConstants.ITOKEN);
        return factory.getNewInstance(TypeConstants.RECIPE, token, List.of(new ItemStorage(new ItemStack(Items.COBBLESTONE))),
          1, new ItemStack(Items.STONE, count), Blocks.FURNACE);
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = BATCH)
    public void recipeSnapshotsAcrossDimensionsAndWorlds(final GameTestHelper helper)
    {
        final var manager = new StandardRecipeManager();
        final IRecipeStorage first = stoneRecipe(1);
        final IRecipeStorage second = stoneRecipe(2);
        final IRecipeStorage alias = stoneRecipe(1);
        manager.addRecipe(first);
        final var snapshot = manager.getRecipes();
        helper.assertTrue(!first.equals(second) && first.equals(alias)
          && first.getToken().equals(manager.checkOrAddRecipe(alias)), "Recipe identity ignores output count or includes token");
        final CompoundTag one = new CompoundTag();
        manager.write(one);
        manager.reset();
        final CompoundTag empty = new CompoundTag();
        manager.write(empty);
        helper.assertTrue(manager.getRecipeId(first) == null && manager.getRecipes().isEmpty() && empty.getList("recipes", 10).isEmpty()
          && snapshot.size() == 1 && snapshot.get(first.getToken()) == first, "Recipe data escaped into another world");
        manager.addRecipe(second);
        manager.addRecipe(alias);
        final CompoundTag two = new CompoundTag();
        manager.write(two);
        manager.reset();
        manager.registerUse(first.getToken());
        manager.read(one);
        final var firstView = manager.getRecipes();
        manager.registerUse(second.getToken());
        manager.registerUse(alias.getToken());
        manager.read(two);
        manager.read(one);
        manager.read(empty);
        final CompoundTag both = new CompoundTag();
        manager.write(both);
        helper.assertTrue(firstView.size() == 1 && manager.getRecipes().size() == 3
          && both.getList("recipes", 10).size() == 3 && one.getList("recipes", 10).size() == 1
          && first.equals(manager.getRecipe(alias.getToken())) && second.equals(manager.getRecipe(second.getToken()))
          && first.getToken().equals(manager.getRecipeId(alias)), "A dimension discarded or duplicated a referenced recipe");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = BATCH)
    public void missingAndDuplicateWorkshopTasks(final GameTestHelper helper)
    {
        final var citizen = isolatedManager(helper).getColony().getCitizenManager().createAndRegisterCivilianData();
        final JobBaker job = (JobBaker) ModJobs.baker.get().produceJob(citizen);
        final var factory = StandardFactoryController.getInstance();
        final IToken<?> first = factory.getNewInstance(TypeConstants.ITOKEN);
        final IToken<?> second = factory.getNewInstance(TypeConstants.ITOKEN);
        job.onTaskBeingScheduled(first);
        job.onTaskBeingScheduled(first);
        helper.assertTrue(job.getPendingTaskCount() == 1 && job.ownsTask(first) && !job.hasTask(), "Duplicate reservation");
        job.onTaskBeingResolved(first);
        job.addRequest(second);
        job.onTaskBeingResolved(first);
        job.onTaskBeingScheduled(second);
        job.setProgress(12);
        helper.assertTrue(job.getTaskQueue().equals(List.of(first, second)) && job.getAssignedTasks().isEmpty(), "Repeated callback changed task order");
        job.finishRequest(false);
        helper.assertTrue(job.getPendingTasks().equals(List.of(second)) && job.getProgress() == 0, "Finishing stale work touched the next job");
        helper.assertTrue(job.getCurrentTask() == null && !job.hasTask(), "Missing last request stalled the queue");
        final var saved = new StandardRequestSystemCrafterJobDataStore();
        saved.getQueue().addAll(List.of(first, first));
        saved.getAssignedTasks().addAll(List.of(first, second, second));
        final StandardRequestSystemCrafterJobDataStore loaded = factory.deserialize(factory.serialize(saved));
        helper.assertTrue(loaded.getQueue().equals(List.of(first)) && loaded.getAssignedTasks().equals(List.of(second)),
          "Duplicate workshop assignments survived reload");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = BATCH)
    public void craftingProgressAndBatchCountersSurviveReload(final GameTestHelper helper)
    {
        final var citizen = isolatedManager(helper).getColony().getCitizenManager().createAndRegisterCivilianData();
        final JobBaker job = (JobBaker) ModJobs.baker.get().produceJob(citizen);
        job.setProgress(37);
        job.setMaxCraftingCount(12);
        job.setCraftCounter(4);
        final var saved = job.serializeNBT();
        final JobBaker loaded = (JobBaker) ModJobs.baker.get().produceJob(citizen);
        loaded.deserializeNBT(saved);
        helper.assertTrue(loaded.getProgress() == 37 && loaded.getMaxCraftingCount() == 12 && loaded.getCraftCounter() == 4,
          "A crafting counter overwrote another property after reload");
        helper.assertTrue(loaded.serializeNBT().equals(saved), "Reload changed the serialized recipe");
        helper.succeed();
    }
}
