package com.minecolonies.fabric.gametest;

import com.minecolonies.coremod.quests.objectives.BuildBuildingObjectiveTemplate;
import java.util.List;
import net.minecraft.network.chat.Component;
import com.minecolonies.coremod.quests.QuestTemplate;
import com.minecolonies.api.colony.buildings.ModBuildings;
import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.quests.IQuestManager;
import com.minecolonies.api.quests.IQuestInstance;
import com.minecolonies.api.tileentities.TileEntityColonyBuilding;
import com.minecolonies.api.util.constant.Constants;
import com.minecolonies.fabric.common.MinecraftForge;
import com.minecolonies.fabric.event.SubscribeEvent;
import com.minecolonies.fabric.event.entity.living.LivingDeathEvent;
import com.minecolonies.fabric.event.level.BlockEvent;
import com.ldtteam.structurize.storage.StructurePacks;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import static com.minecolonies.api.util.constant.NbtTagConstants.*;

public final class MineColoniesQuestGameTests implements FabricGameTest
{
    private static final ResourceLocation SAMPLE = new ResourceLocation(Constants.MOD_ID, "template/questtemplate");
    private static final ResourceLocation RALLY = new ResourceLocation(Constants.MOD_ID, "guides/rallybanner");

    private static IColony create(final GameTestHelper helper, final ServerPlayer player, final int x)
    {
        final var at = helper.absolutePos(new BlockPos(x, 1, 2));
        final var colony = IColonyManager.getInstance().createColony(helper.getLevel(), at, player, "Objectives " + x, Constants.DEFAULT_STYLE);
        colony.getCitizenManager().createAndRegisterCivilianData();
        colony.getCitizenManager().createAndRegisterCivilianData();
        return colony;
    }

    private static CompoundTag task(final IColony colony, final ServerPlayer player, final ResourceLocation id, final int index)
    {
        final var tag = new CompoundTag();
        tag.putString(TAG_ID, id.toString());
        tag.putInt(TAG_ASSIGN_START, colony.getDay());
        tag.putInt(TAG_PROGRESS, index);
        tag.putUUID(TAG_PLAYER, player.getUUID());
        final var residents = colony.getCitizenManager().getCitizenSnapshot();
        tag.putInt(TAG_QUEST_GIVER, residents.get(0).getId());
        final var participants = new ListTag();
        participants.add(IntTag.valueOf(residents.get(1).getId()));
        tag.put(TAG_PARTICIPANTS, participants);
        tag.put(TAG_OBJECTIVE, new CompoundTag());
        return tag;
    }

    private static void restore(final IColony colony, final CompoundTag... tasks)
    {
        final var progress = new ListTag();
        for (final var task : tasks) progress.add(task);
        final var tag = new CompoundTag();
        tag.put(TAG_IN_PROGRESS, progress);
        final var quests = colony.getQuestManager();
        quests.deserializeNBT(tag);
        quests.onWorldLoad();
        quests.onWorldLoad();
    }

    private static int progress(final IQuestInstance quest)
    {
        return quest.getCurrentObjectiveInstance().serializeNBT().getInt(TAG_QUANTITY);
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_quest_kills")
    public void simultaneousQuestsDetachIndependentlyAcrossReloads(final GameTestHelper helper)
    {
        final var level = helper.getLevel();
        final var player = helper.makeMockServerPlayerInLevel();
        final var colony = create(helper, player, 2);
        final var manager = colony.getQuestManager();
        restore(colony, task(colony, player, SAMPLE, 5), task(colony, player, RALLY, 1));
        final var skeleton = EntityType.SKELETON.create(level);
        final var event = new LivingDeathEvent(skeleton, level.damageSources().playerAttack(player));
        MinecraftForge.EVENT_BUS.post(event);
        final var sample = manager.getAvailableOrInProgressQuest(SAMPLE);
        final var rally = manager.getAvailableOrInProgressQuest(RALLY);
        helper.assertTrue(progress(sample) == 1 && progress(rally) == 1, "A second quest replaced an active kill objective or counted twice");
        final var snapshot = manager.serializeNBT();
        manager.onWorldUnload();
        MinecraftForge.EVENT_BUS.post(event);
        helper.assertTrue(progress(sample) == 1 && progress(rally) == 1, "An unloaded colony still received kills");
        manager.deserializeNBT(snapshot);
        manager.onWorldLoad();
        manager.deserializeNBT(snapshot);
        manager.onWorldLoad();
        helper.assertTrue(sample.getParticipants().size() == 1 && rally.getParticipants().size() == 1, "Repeated sync duplicated participants");
        sample.onDeletion();
        MinecraftForge.EVENT_BUS.post(event);
        helper.assertTrue(progress(rally) == 2 && manager.getAvailableOrInProgressQuest(SAMPLE) == null,
          "Removing one objective unregistered another for the same player");
        manager.onWorldUnload();
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_quest_blocks")
    public void placementAndMiningCountOnlyCommittedPlayerActions(final GameTestHelper helper)
    {
        final var level = helper.getLevel();
        final var player = helper.makeMockServerPlayerInLevel();
        // Keep the block out of the claims and entities of the other test colonies.
        final var floor = helper.absolutePos(new BlockPos(196608, 1, 2));
        level.getChunkAt(floor);
        final var colony = create(helper, player, 196608);
        final var pos = floor.above();
        level.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        player.setPos(pos.getX() + 3.5, pos.getY(), pos.getZ() + 0.5);
        final var hit = new BlockHitResult(Vec3.atCenterOf(floor), Direction.UP, floor, false);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIRT, 4));
        final var stack = player.getMainHandItem();
        final var block = (BlockItem) stack.getItem();
        restore(colony, task(colony, player, SAMPLE, 4));
        final var quest = colony.getQuestManager().getAvailableOrInProgressQuest(SAMPLE);
        final var denied = new Object()
        {
            @SubscribeEvent
            public void deny(final BlockEvent.EntityPlaceEvent event)
            {
                if (event.getPlayer() == player && event.getPos().equals(pos)) event.setCanceled(true);
            }
        };
        MinecraftForge.EVENT_BUS.register(denied);
        try
        {
            block.place(new BlockPlaceContext(player, InteractionHand.MAIN_HAND, stack, hit));
            helper.assertTrue(level.getBlockState(pos).isAir() && progress(quest) == 0, "A denied placement changed the world or the counter");
        }
        finally
        {
            MinecraftForge.EVENT_BUS.unregister(denied);
        }
        final var placed = block.place(new BlockPlaceContext(player, InteractionHand.MAIN_HAND, stack, hit));
        helper.assertTrue(level.getBlockState(pos).is(Blocks.DIRT) && progress(quest) == 1,
          "Expected a single placement, got " + placed + ", " + level.getBlockState(pos) + ", count=" + progress(quest));
        restore(colony, task(colony, player, SAMPLE, 3));
        helper.assertTrue(player.gameMode.destroyBlock(pos) && level.getBlockState(pos).isAir() && progress(quest) == 1, "A real break did not count once");
        colony.getQuestManager().onWorldUnload();
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_quest_buildings")
    public void existingAndUpgradedHutsCountOnceAndOnlyForTheirColony(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure packs not loaded");
        final var player = helper.makeMockServerPlayerInLevel();
        final var colony = create(helper, player, 2);
        final var other = create(helper, helper.makeMockServerPlayerInLevel(), 34);
        final var manager = colony.getQuestManager();
        final var level = helper.getLevel();
        final var at = helper.absolutePos(new BlockPos(3, 1, 2));
        level.setBlockAndUpdate(at, ModBlocks.blockHutBuilder.defaultBlockState());
        final var tile = (TileEntityColonyBuilding) level.getBlockEntity(at);
        tile.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
        tile.setBlueprintPath("fundamentals/builder1.blueprint");
        final var builder = colony.getBuildingManager().addNewBuilding(tile, level);
        builder.setBuildingLevel(1);

        final var id = new ResourceLocation(Constants.MOD_ID, "test_existing_buildings");
        final var kind = ModBuildings.builder.get();
        final var target = new BuildBuildingObjectiveTemplate(0, kind, 1, 2, true, 2, List.of());
        final var intro = IQuestManager.getObjective(SAMPLE, 0);
        final var template = new QuestTemplate(id, Component.literal("Construction"), List.of(), 1, ignored -> List.of(),
          List.of(intro, target, intro), 40, List.of());
        helper.assertTrue(IQuestManager.GLOBAL_SERVER_QUESTS.putIfAbsent(id, template) == null, "Conflicting test quest");
        try
        {
            restore(colony, task(colony, player, id, 0));
            final var quest = manager.getAvailableOrInProgressQuest(id);
            quest.advanceObjective(player, 1);
            helper.assertTrue(progress(quest) == 1, "Existing builder was counted on the previous objective");
            final var snapshot = manager.serializeNBT();
            manager.onWorldUnload();
            IQuestManager.GLOBAL_SERVER_QUESTS.remove(id, template);
            manager.deserializeNBT(snapshot);
            manager.onWorldLoad();
            final var missing = manager.serializeNBT();
            IQuestManager.GLOBAL_SERVER_QUESTS.put(id, template);
            manager.deserializeNBT(missing);
            manager.onWorldLoad();
            final var foreign = kind.produceBuilding(at.east(32), other);
            other.getBuildingManager().onBuildingUpgradeComplete(foreign, 1);
            colony.getBuildingManager().onBuildingUpgradeComplete(builder, 2);
            helper.assertTrue(quest.getObjectiveIndex() == 1 && progress(quest) == 1, "Foreign or repeated upgrades counted again");
            final var second = kind.produceBuilding(at.north(7), colony);
            colony.getBuildingManager().onBuildingUpgradeComplete(second, 1);
            helper.assertTrue(quest.getObjectiveIndex() == 2, "The second builder did not complete the objective");
        }
        finally
        {
            manager.onWorldUnload();
            IQuestManager.GLOBAL_SERVER_QUESTS.remove(id, template);
        }
        helper.succeed();
    }
}
