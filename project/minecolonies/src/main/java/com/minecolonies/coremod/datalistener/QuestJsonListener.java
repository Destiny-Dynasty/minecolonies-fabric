package com.minecolonies.coremod.datalistener;

import java.nio.charset.StandardCharsets;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.minecolonies.api.IMinecoloniesAPI;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.quests.*;
import com.minecolonies.api.util.Log;
import com.minecolonies.coremod.Network;
import com.minecolonies.coremod.network.messages.client.GlobalQuestSyncMessage;
import com.minecolonies.coremod.quests.*;
import com.minecolonies.api.quests.IQuestTriggerTemplate;
import com.minecolonies.api.quests.ITriggerReturnData;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import org.jetbrains.annotations.NotNull;

import java.util.*;
import java.util.function.Function;

import static com.minecolonies.coremod.quests.QuestParsingConstants.*;
import static com.minecolonies.coremod.quests.QuestParsingConstants.BRACE_CLOSE;
import static org.apache.commons.lang3.StringUtils.EMPTY;

/**
 * Loader for Json based quest data.
 */
public class QuestJsonListener extends SimpleJsonResourceReloadListener
{
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    /**
     * Only the wire payload survives parsing. Reuse it across logins until data packs reload.
     */
    private static volatile GlobalQuestSyncMessage snapshot;

    /**
     * Set up the core loading, with the directory in the datapack that contains this data Directory is: <namespace>/quests/<path>
     */
    public QuestJsonListener()
    {
        super(GSON, "quests");
    }

    /**
     * Sync to client.
     * @param player to send it to.
     */
    public static void sendGlobalQuestPackets(final ServerPlayer player)
    {
        sendGlobalQuestPackets(List.of(player));
    }

    public static void sendGlobalQuestPackets(final Collection<ServerPlayer> recipients)
    {
        final var packet = snapshot;
        if (packet != null && !recipients.isEmpty()) Network.getNetwork().sendToPlayers(packet, recipients);
    }

    /**
     * Read the data from the packet and parse it.
     * @param byteBuf pck.
     */
    public static void readGlobalQuestPackets(final FriendlyByteBuf byteBuf)
    {
        final Map<ResourceLocation, JsonElement> received = new LinkedHashMap<>();
        final int count = byteBuf.readInt();
        if (count < 0 || count > byteBuf.readableBytes() / 3) throw new IllegalArgumentException("Invalid quest count");
        for (int i = 0; i < count; i++)
        {
            final var id = byteBuf.readResourceLocation();
            final byte[] bytes = byteBuf.readByteArray();
            received.put(id, GSON.fromJson(new String(bytes, StandardCharsets.UTF_8), JsonObject.class));
        }
        apply(received);
    }

    @Override
    protected void apply(final Map<ResourceLocation, JsonElement> jsonElementMap, final @NotNull ResourceManager resourceManager, final @NotNull ProfilerFiller profiler)
    {
        apply(jsonElementMap);
        snapshot = new GlobalQuestSyncMessage(buffer -> {
            buffer.writeInt(IQuestManager.GLOBAL_SERVER_QUESTS.size());
            for (final var entry : jsonElementMap.entrySet())
            {
                if (!IQuestManager.GLOBAL_SERVER_QUESTS.containsKey(entry.getKey())) continue;
                buffer.writeResourceLocation(entry.getKey());
                buffer.writeByteArray(entry.getValue().toString().getBytes(StandardCharsets.UTF_8));
            }
        });
    }

    /**
     * Our universal apply.
     * @param jsonElementMap the map.
     */
    private static void apply(final Map<ResourceLocation, JsonElement> jsonElementMap)
    {
        final Map<ResourceLocation, IQuestTemplate> parsed = new LinkedHashMap<>();
        for (final var entry : jsonElementMap.entrySet())
        {
            try
            {
                final var template = loadDataFromJson(entry.getKey(), entry.getValue().getAsJsonObject());
                if (template.getObjectiveCount() == 0) throw new IllegalArgumentException("Quest has no objectives");
                parsed.put(entry.getKey(), template);
            }
            catch (final Exception e)
            {
                Log.getLogger().error("Skipping quest {} due to a parsing error", entry.getKey(), e);
            }
        }
        IQuestManager.GLOBAL_SERVER_QUESTS.putAll(parsed);
        IQuestManager.GLOBAL_SERVER_QUESTS.keySet().retainAll(parsed.keySet());
        Log.getLogger().info("Loaded {} quests", parsed.size());
    }

    public static IQuestTemplate loadDataFromJson(final ResourceLocation questId, final JsonObject jsonObject) throws Exception
    {
        final List<IQuestTriggerTemplate> questTriggers = new ArrayList<>();
        // Read quest triggers
        for (final JsonElement triggerJson : jsonObject.get(QUEST_TRIGGERS).getAsJsonArray())
        {
            final JsonObject triggerObj = triggerJson.getAsJsonObject();
            final String type = triggerObj.get(TYPE).getAsString();

            try
            {
                questTriggers.add(IMinecoloniesAPI.getInstance().getQuestTriggerRegistry().getValue(new ResourceLocation(type)).produce(triggerObj));
            }
            catch (final Exception ex)
            {
                throw new Exception("Failed loading triggers for type: " + type, ex);
            }
        }

        final List<IQuestObjectiveTemplate> questObjectives = new ArrayList<>();
        for (final JsonElement objectivesJson : jsonObject.get(QUEST_OBJECTIVES).getAsJsonArray())
        {
            final JsonObject objectiveObj = objectivesJson.getAsJsonObject();
            final String type = objectiveObj.get(TYPE).getAsString();
            try
            {
                questObjectives.add(IMinecoloniesAPI.getInstance().getQuestObjectiveRegistry().getValue(new ResourceLocation(type)).produce(objectiveObj));
            }
            catch (final Exception ex)
            {
                throw new Exception("Failed loading objectives for type: " + type, ex);
            }
        }

        String order = "";
        if (jsonObject.has(TRIGGER_ORDER))
        {
            order = jsonObject.get(TRIGGER_ORDER).getAsString();
        }

        final int maxOccurrences;
        if (jsonObject.has(MAX_OCC))
        {
            maxOccurrences = jsonObject.get(MAX_OCC).getAsInt();
        }
        else
        {
            maxOccurrences = 1;
        }

        final int questTimeout;
        if (jsonObject.has(TIMEOUT))
        {
            questTimeout = jsonObject.get(TIMEOUT).getAsInt();
        }
        else
        {
            questTimeout = 10;
        }

        final Component questName = Component.translatable(jsonObject.get(NAME).getAsString());

        final List<IQuestRewardTemplate> questRewards = new ArrayList<>();
        for (final JsonElement objectivesJson : jsonObject.get(QUEST_REWARDS).getAsJsonArray())
        {
            final JsonObject objectiveObj = objectivesJson.getAsJsonObject();
            final String type = objectiveObj.get(TYPE).getAsString();
            try
            {
                questRewards.add(IMinecoloniesAPI.getInstance().getQuestRewardRegistry().getValue(new ResourceLocation(type)).produce(objectiveObj));
            }
            catch (final Exception ex)
            {
                throw new Exception("Failed loading rewards for type: " + type, ex);
            }
        }

        final List<ResourceLocation> parents = new ArrayList<>();
        for (final JsonElement objectivesJson : jsonObject.get(QUEST_PARENTS).getAsJsonArray())
        {
            try
            {
                parents.add(new ResourceLocation(objectivesJson.getAsString()));
            }
            catch (final Exception ex)
            {
                throw new Exception("Failed loading parents: ", ex);
            }
        }

        return new QuestTemplate(questId, questName, parents, maxOccurrences, parseTriggerOrder(questId, order, questTriggers), questObjectives, questTimeout, questRewards);

        /*


        // Read effect ID's and save data for creating them

        if (!jsonObject.has(QUEST_EFFECTS))
        {
            throw new Exception("Parsing failure: Missing effects for quest");
        }

        effectData = new HashMap<>();
        for (final JsonElement effectJson : jsonObject.get(QUEST_EFFECTS).getAsJsonArray())
        {
            // List of complex objects
            final JsonObject effectJsonObj = effectJson.getAsJsonObject();

            if (!effectJsonObj.has(ID))
            {
                throw new Exception("Missing ID for " + QUEST_EFFECTS + " in quest type: ");
            }

            final ResourceLocation effectID = getResourceLocation(effectJsonObj.get(ID).getAsString());
            if (!effectRegistry.containsKey(effectID))
            {
                throw new Exception("Unkown/unregistered quest effect: for " + effectID);
            }

            effectData.put(effectID, effectJsonObj);
        }*/
    }

    // Unused yet
    private static Function<IColony, List<ITriggerReturnData<?>>> parseTriggerOrder(final ResourceLocation questId, final String order, final List<IQuestTriggerTemplate> triggers)
    {
        // Default and.
        if (order.isEmpty())
        {
            return colony -> {
                final List<ITriggerReturnData<?>> returnList = new ArrayList<>();

                for (final IQuestTriggerTemplate trigger: triggers)
                {
                    ITriggerReturnData<?> returnData = trigger.canTriggerQuest(questId, colony);
                    if (returnData.isPositive())
                    {
                        returnList.add(returnData);
                    }
                    else
                    {
                        return null;
                    }
                }
                return returnList;
            };
        }

        // Test
        //order = "(2 && (1 || 3)) && ((1 && 2) || 3)";
        // Replace whitespaces
        //order = order.replaceAll("\\s+", "");

        // Split by words and braces, but keep the chars
        final List<String> values = Arrays.asList(order.replaceAll("\\s+","").split("((?<=\\w)|(?=\\w)|(?<=[)(])|(?=[)(]))"));

        final List<String> types = new ArrayList<>();
        for (String value : values)
        {
            try
            {
                // Try parsing to number. We only allow numbers.
                Integer.parseInt(value);
                if (!types.contains(value))
                {
                    types.add(value);
                }
            }
            catch (final Exception ex)
            {
                //ignore
            }
        }

        if (types.size() != triggers.size())
        {
            Log.getLogger().error("Failed to Parse Quest Triggers. Mismatch number of triggers in order for quest: " + questId.toString());
            return null;
        }

        final Map<String, IQuestTriggerTemplate> triggerMap = new HashMap<>();
        for (int i = 0; i < triggers.size(); i++)
        {
            triggerMap.put(String.valueOf(i+1), triggers.get(i));
        }

        return colony -> evaluate(colony, triggerMap, new ArrayList<>(values), new ArrayList<>(), true);
    }

    /**
     * Recursively parses a string condition to a predicate
     *
     * @param colony the colony.
     * @param data split string data
     * @return predicate from data
     */
    private static List<ITriggerReturnData<?>> evaluate(final IColony colony, final Map<String, IQuestTriggerTemplate> triggerMap, final List<String> data, final List<ITriggerReturnData<?>> lastReturnData, final boolean recursive)
    {
        // first we evaluate all and handle negation
        // then find deepest brace open, solve deepest brace open
        // then recursive until they are gone
        // substitute deepest brace open with its result
        if (data.isEmpty())
        {
            return lastReturnData;
        }

        final String current = data.get(0);
        data.remove(0);
        switch (current)
        {
            case OR:
                //
                return lastReturnData != null ? lastReturnData : evaluate(colony, triggerMap, data, lastReturnData, recursive);
            case AND:
                return lastReturnData == null ? null : evaluate(colony, triggerMap, data, lastReturnData, recursive);
            case NOT:
                return evaluate(colony, triggerMap, data, lastReturnData, false) == null ? evaluate(colony, triggerMap, data, lastReturnData, true) : null;
            case BRACE_OPEN:
                List<ITriggerReturnData<?>> currentReturnData = lastReturnData;
                List<ITriggerReturnData<?>> result = evaluate(colony, triggerMap, data, new ArrayList<>(), recursive);
                if (result == null)
                {
                    return evaluate(colony, triggerMap, data, null, recursive);
                }

                result.addAll(currentReturnData);
                return evaluate(colony, triggerMap, data, result, recursive);
            case BRACE_CLOSE:
                return lastReturnData;
            case EMPTY:
                return evaluate(colony, triggerMap, data, lastReturnData, recursive);
            default:
            {
                final IQuestTriggerTemplate trigger = triggerMap.get(current);
                final ITriggerReturnData<?> returnData = trigger.canTriggerQuest(colony);
                if (returnData.isPositive())
                {
                    if (lastReturnData == null)
                    {
                        final List<ITriggerReturnData<?>> newReturnData = new ArrayList<>();
                        newReturnData.add(returnData);
                        return recursive ? evaluate(colony, triggerMap, data, newReturnData, recursive) : newReturnData;
                    }
                    else
                    {
                        lastReturnData.add(returnData);
                        return recursive ? evaluate(colony, triggerMap, data, lastReturnData, recursive) : lastReturnData;
                    }
                }
                return recursive ? evaluate(colony, triggerMap, data, null, recursive) : null;
            }
        }
    }
}