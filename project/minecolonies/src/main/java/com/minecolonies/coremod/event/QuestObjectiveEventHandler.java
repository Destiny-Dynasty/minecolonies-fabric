package com.minecolonies.coremod.event;

import java.util.ArrayList;
import java.util.List;
import com.minecolonies.api.quests.IQuestInstance;
import com.minecolonies.api.quests.IQuestManager;
import com.minecolonies.api.quests.IQuestObjectiveTemplate;
import com.minecolonies.api.util.constant.Constants;
import com.minecolonies.coremod.quests.objectives.IBreakBlockObjectiveTemplate;
import com.minecolonies.coremod.quests.objectives.IKillEntityObjectiveTemplate;
import com.minecolonies.coremod.quests.objectives.IPlaceBlockObjectiveTemplate;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import com.minecolonies.fabric.event.entity.living.LivingDeathEvent;
import com.minecolonies.fabric.event.EventPriority;
import com.minecolonies.fabric.event.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * This class handles all permission checks on events and cancels them if needed.
 */
@Mod.EventBusSubscriber(modid = Constants.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class QuestObjectiveEventHandler
{
    private static final Targets<Block> MINED = new Targets<>();
    private static final Targets<Block> PLACED = new Targets<>();
    private static final Targets<EntityType<?>> KILLED = new Targets<>();

    /** Registration is rare. Publish an immutable list so completing a quest may change its subscriptions. */
    private static final class Targets<T>
    {
        private final Map<T, Map<UUID, List<IQuestInstance>>> byTarget = new HashMap<>();

        private void add(final T target, final UUID player, final IQuestInstance quest)
        {
            if (player == null) return;
            final var byPlayer = byTarget.computeIfAbsent(target, ignored -> new HashMap<>());
            final var active = byPlayer.getOrDefault(player, List.of());
            for (final var current : active) if (current == quest) return;
            final var next = new ArrayList<>(active);
            next.add(quest);
            byPlayer.put(player, List.copyOf(next));
        }

        private void remove(final T target, final UUID player, final IQuestInstance quest)
        {
            final var byPlayer = byTarget.get(target);
            if (byPlayer == null) return;
            final var active = byPlayer.get(player);
            if (active == null) return;
            final var next = new ArrayList<>(active);
            if (!next.removeIf(current -> current == quest)) return;
            if (next.isEmpty()) byPlayer.remove(player);
            else byPlayer.put(player, List.copyOf(next));
            if (byPlayer.isEmpty()) byTarget.remove(target);
        }

        private void dispatch(final T target, final Player player, final Progress progress)
        {
            final var byPlayer = byTarget.get(target);
            if (byPlayer == null || player.level().isClientSide) return;
            final UUID id = player.getUUID();
            final var active = byPlayer.get(id);
            if (active == null) return;
            for (int i = 0; i < active.size(); ++i)
            {
                final var quest = active.get(i);
                final var colony = quest.getColony();
                final var objective = IQuestManager.getObjective(quest.getId(), quest.getObjectiveIndex());
                if (colony.getWorld() == null || player.getServer() != colony.getWorld().getServer() || !id.equals(quest.getAssignedPlayer())
                      || colony.getQuestManager().getAvailableOrInProgressQuest(quest.getId()) != quest
                      || quest.getCurrentObjectiveInstance() == null || !progress.apply(objective, quest, player))
                {
                    remove(target, id, quest);
                }
            }
        }
    }

    @FunctionalInterface
    private interface Progress
    {
        boolean apply(IQuestObjectiveTemplate objective, IQuestInstance quest, Player player);
    }

    public static void onBlockBroken(final Block block, final Player player)
    {
        MINED.dispatch(block, player, (objective, quest, actor) -> {
            if (!(objective instanceof IBreakBlockObjectiveTemplate mining)) return false;
            mining.onBlockBreak(quest.getCurrentObjectiveInstance(), quest, actor);
            return true;
        });
    }

    public static void onBlockPlaced(final Block block, final Player player)
    {
        PLACED.dispatch(block, player, (objective, quest, actor) -> {
            if (!(objective instanceof IPlaceBlockObjectiveTemplate placement)) return false;
            placement.onBlockPlace(quest.getCurrentObjectiveInstance(), quest, actor);
            return true;
        });
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void on(final LivingDeathEvent event)
    {
        if (!(event.getSource().getEntity() instanceof Player player) || event.getEntity().level().isClientSide) return;
        KILLED.dispatch(event.getEntity().getType(), player, (objective, quest, actor) -> {
            if (!(objective instanceof IKillEntityObjectiveTemplate kill)) return false;
            kill.onEntityKill(quest.getCurrentObjectiveInstance(), quest, actor);
            return true;
        });
    }

    /**
     * Add an objective listener for block mining to this event handler.
     *
     * @param blockToMine    the block that we listen for.
     * @param assignedPlayer the player we check for.
     * @param colonyQuest    the colony quest it is related to.
     */
    public static void addQuestMineObjectiveListener(final Block blockToMine, final UUID assignedPlayer, final IQuestInstance colonyQuest)
    {
        MINED.add(blockToMine, assignedPlayer, colonyQuest);
    }

    /**
     * Remove an objective listener to this event handler.
     *
     * @param blockToMine    the block that we listen for.
     * @param assignedPlayer the player we check for.
     * @param colonyQuest    the colony quest it is related to.
     */
    public static void removeQuestMineObjectiveListener(final Block blockToMine, final UUID assignedPlayer, final IQuestInstance colonyQuest)
    {
        MINED.remove(blockToMine, assignedPlayer, colonyQuest);
    }

    /**
     * Add an objective listener for block placement to this event handler.
     *
     * @param blockToPlace    the block that we listen for.
     * @param assignedPlayer the player we check for.
     * @param colonyQuest    the colony quest it is related to.
     */
    public static void addQuestPlaceObjectiveListener(final Block blockToPlace, final UUID assignedPlayer, final IQuestInstance colonyQuest)
    {
        PLACED.add(blockToPlace, assignedPlayer, colonyQuest);
    }

    /**
     * Remove an objective listener for block placement to this event handler.
     *
     * @param blockToPlace    the block that we listen for.
     * @param assignedPlayer the player we check for.
     * @param colonyQuest    the colony quest it is related to.
     */
    public static void removeQuestPlaceBlockObjectiveListener(final Block blockToPlace, final UUID assignedPlayer, final IQuestInstance colonyQuest)
    {
        PLACED.remove(blockToPlace, assignedPlayer, colonyQuest);
    }

    /**
     * Add an objective listener to this event handler.
     *
     * @param entityToKill   the entity type that we listen for.
     * @param assignedPlayer the player we check for.
     * @param colonyQuest    the colony quest it is related to.
     */
    public static void addKillQuestObjectiveListener(final EntityType<?> entityToKill, final UUID assignedPlayer, final IQuestInstance colonyQuest)
    {
        KILLED.add(entityToKill, assignedPlayer, colonyQuest);
    }

    /**
     * Remove an objective listener to this event handler.
     *
     * @param entityToKill   the entity type that we listen for.
     * @param assignedPlayer the player we check for.
     * @param colonyQuest    the colony quest it is related to.
     */
    public static void removeKillQuestObjectiveListener(final EntityType<?> entityToKill, final UUID assignedPlayer, final IQuestInstance colonyQuest)
    {
        KILLED.remove(entityToKill, assignedPlayer, colonyQuest);
    }
}
