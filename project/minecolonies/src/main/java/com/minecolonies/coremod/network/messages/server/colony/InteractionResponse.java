package com.minecolonies.coremod.network.messages.server.colony;

import net.minecraft.resources.ResourceLocation;
import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.coremod.network.messages.server.AbstractColonyServerMessage;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceKey;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import com.minecolonies.fabric.network.NetworkEvent;
import org.jetbrains.annotations.NotNull;

/**
 * Message to trigger a response handler on the server side.
 */
public class InteractionResponse extends AbstractColonyServerMessage
{
    /**
     * Id of the citizen.
     */
    private int citizenId;

    /**
     * The key of the handler to trigger.
     */
    private Component key;

    /**
     * The chosen response.
     */
    private int responseId;
    private int questObjective = -1;

    /**
     * Empty public constructor.
     */
    public InteractionResponse()
    {
        super();
    }

    /**
     * Trigger the server response handler.
     *
     * @param colonyId   the colony id.
     * @param citizenId  the citizen id.
     * @param dimension  the dimension the colony and citizen are in.
     * @param key        the key of the handler.
     * @param responseId the response to trigger.
     */
    public InteractionResponse(
      final int colonyId,
      final int citizenId,
      final ResourceKey<Level> dimension,
      @NotNull final Component key,
      final int responseId)
    {
        super(dimension, colonyId);
        this.citizenId = citizenId;
        this.key = key;
        this.responseId = responseId;
    }

    /** Quest keys are reused across objectives. Do not apply an old choice to a new task. */
    public InteractionResponse(final int colonyId, final int citizenId, final ResourceKey<Level> dimension,
      final ResourceLocation quest, final int objective, final int responseId)
    {
        this(colonyId, citizenId, dimension, Component.literal(quest.toString()), responseId);
        this.questObjective = objective;
    }

    /**
     * Transformation from a byteStream to the variables.
     *
     * @param buf the used byteBuffer.
     */
    @Override
    public void fromBytesOverride(@NotNull final FriendlyByteBuf buf)
    {
        this.citizenId = buf.readInt();
        this.key = buf.readComponent();
        this.responseId = buf.readInt();
        this.questObjective = buf.isReadable() ? buf.readVarInt() : -1;
    }

    /**
     * Transformation to a byteStream.
     *
     * @param buf the used byteBuffer.
     */
    @Override
    public void toBytesOverride(@NotNull final FriendlyByteBuf buf)
    {
        buf.writeInt(this.citizenId);
        buf.writeComponent(key);
        buf.writeInt(responseId);
        if (questObjective >= 0) buf.writeVarInt(questObjective);
    }

    @Override
    protected void onExecute(final NetworkEvent.Context ctxIn, final boolean isLogicalServer, final IColony colony)
    {
        if (questObjective >= 0)
        {
            final ResourceLocation id = ResourceLocation.tryParse(key.getString());
            if (id == null) return;
            final var quest = colony.getQuestManager().getAvailableOrInProgressQuest(id);
            if (quest == null || quest.getObjectiveIndex() != questObjective) return;
        }
        ICitizenData citizenData = colony.getCitizenManager().getCivilian(citizenId);
        if (citizenData == null)
        {
            citizenData = colony.getVisitorManager().getVisitor(citizenId);
        }

        if (citizenData != null && ctxIn.getSender() != null)
        {
            citizenData.onResponseTriggered(key, responseId, ctxIn.getSender());
        }
    }
}


