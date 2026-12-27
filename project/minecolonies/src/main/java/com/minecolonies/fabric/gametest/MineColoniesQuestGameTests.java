package com.minecolonies.fabric.gametest;

import net.minecraft.network.chat.Style;
import net.minecraft.network.FriendlyByteBuf;
import io.netty.buffer.Unpooled;
import com.minecolonies.fabric.LogicalSide;
import com.minecolonies.fabric.network.NetworkEvent;
import com.minecolonies.coremod.network.messages.server.colony.InteractionResponse;
import com.minecolonies.coremod.colony.CitizenData;
import com.minecolonies.api.quests.IQuestDialogueAnswer;
import com.minecolonies.api.quests.IDialogueObjectiveTemplate.AnswerElement;
import com.minecolonies.api.quests.IDialogueObjectiveTemplate.DialogueElement;
import com.minecolonies.coremod.quests.objectives.DeliveryObjectiveTemplateTemplate;
import com.minecolonies.coremod.quests.objectives.DialogueObjectiveTemplateTemplate;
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

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_quest_conversations")
    public void questChoicesBelongToOnePlayerAndOneObjective(final GameTestHelper helper)
    {
        final var owner = helper.makeMockServerPlayerInLevel();
        final var other = helper.makeMockServerPlayerInLevel();
        final var colony = create(helper, owner, 2);
        final var participant = colony.getCitizenManager().getCitizenSnapshot().get(1);
        final var manager = colony.getQuestManager();
        final var id = new ResourceLocation(Constants.MOD_ID, "test_shared_conversation");
        final var key = Component.literal(id.toString());
        final var next = new DialogueElement(Component.literal("Confirm?"),
          List.of(new AnswerElement(Component.literal("Yes"), new IQuestDialogueAnswer.NextObjectiveDialogueAnswer(1))));
        final var start = new DialogueElement(Component.literal("Welcome"),
          List.of(new AnswerElement(Component.literal("Continue"), next)));
        final var talk = new DialogueObjectiveTemplateTemplate(1, start, List.of());
        final var delivery = new DeliveryObjectiveTemplateTemplate(1, new ItemStack(Items.DIRT), 2, 2, List.of(), "");
        final var template = new QuestTemplate(id, key, List.of(), 1, ignored -> List.of(), List.of(talk, delivery, talk), 40, List.of());
        helper.assertTrue(IQuestManager.GLOBAL_SERVER_QUESTS.putIfAbsent(id, template) == null, "Conflicting test quest");
        try
        {
            final var unassigned = task(colony, owner, id, 0);
            unassigned.remove(TAG_PLAYER);
            final var list = new ListTag();
            list.add(unassigned);
            final var state = new CompoundTag();
            state.put(TAG_AVAILABLE, list);
            manager.deserializeNBT(state);
            manager.onWorldLoad();
            final var quest = manager.getAvailableOrInProgressQuest(id);
            participant.addQuestParticipation(quest);
            participant.openDialogue(quest, 0);
            helper.assertTrue(talk.getTargetCitizenId(quest) == participant.getId()
              && !talk.getProgressText(quest, Style.EMPTY).getString().isEmpty(), "Wrong journal participant");

            final var saved = participant.serializeNBT();
            final var restored = new CitizenData(participant.getId(), colony);
            restored.deserializeNBT(saved);
            restored.deserializeNBT(saved);
            restored.onQuestDeletion(id);
            helper.assertTrue(!restored.isParticipantOfQuest(id) && !restored.hasInteraction(key), "Reload duplicated the conversation");

            participant.onResponseTriggered(key, 0, owner);
            participant.onResponseTriggered(key, 0, other);
            helper.assertTrue(quest.getObjectiveIndex() == 0 && quest.getAssignedPlayer() == null, "Second player advanced the first player's branch");
            participant.onInteractionClosed(key, other);
            participant.onResponseTriggered(key, 0, other);
            helper.assertTrue(quest.getObjectiveIndex() == 0, "Close did not reset this player");
            participant.onResponseTriggered(key, 0, owner);
            helper.assertTrue(quest.getObjectiveIndex() == 1 && owner.getUUID().equals(quest.getAssignedPlayer()), "Close reset a different player");

            owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIRT, 3));
            other.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIRT, 3));
            participant.onResponseTriggered(key, 0, other);
            helper.assertTrue(other.getMainHandItem().getCount() == 3 && quest.getObjectiveIndex() == 1, "Wrong player paid for a quest");
            for (int step : new int[] {0, 1, 1})
            {
                final var wire = new FriendlyByteBuf(Unpooled.buffer());
                try
                {
                    new InteractionResponse(colony.getID(), participant.getId(), colony.getDimension(), id, step, 0).toBytes(wire);
                    final var received = new InteractionResponse();
                    received.fromBytes(wire);
                    helper.assertTrue(!wire.isReadable(), "Quest packet left unread bytes");
                    received.onExecute(new NetworkEvent.Context(owner, LogicalSide.CLIENT), true);
                    final int expected = step == 0 ? 1 : 2;
                    helper.assertTrue(quest.getObjectiveIndex() == expected && owner.getMainHandItem().getCount() == (step == 0 ? 3 : 1),
                      "Stale or repeated choice paid for the wrong objective, step=" + step + " objective=" + quest.getObjectiveIndex());
                }
                finally
                {
                    wire.release();
                }
            }
        }
        finally
        {
            manager.onWorldUnload();
            IQuestManager.GLOBAL_SERVER_QUESTS.remove(id, template);
        }
        helper.succeed();
    }
}
