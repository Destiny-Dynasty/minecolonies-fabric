package com.minecolonies.coremod.colony.interactionhandling;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import com.minecolonies.api.quests.IDialogueObjectiveTemplate;
import com.ldtteam.blockui.views.BOWindow;
import com.minecolonies.api.colony.ICitizen;
import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.ICitizenDataView;
import com.minecolonies.api.colony.interactionhandling.IChatPriority;
import com.minecolonies.api.quests.IFinalQuestDialogueAnswer;
import com.minecolonies.api.quests.IQuestDialogueAnswer;
import com.minecolonies.api.quests.IQuestInstance;
import com.minecolonies.api.quests.IQuestManager;
import com.minecolonies.api.util.constant.Constants;
import com.minecolonies.coremod.Network;
import com.minecolonies.coremod.entity.ai.basic.AbstractEntityAIBasic;
import com.minecolonies.coremod.network.messages.server.colony.InteractionResponse;
import com.minecolonies.coremod.quests.objectives.DialogueObjectiveTemplateTemplate;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import com.minecolonies.fabric.dist.Dist;
import com.minecolonies.fabric.dist.OnlyIn;
import org.jetbrains.annotations.NotNull;

import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

import static com.minecolonies.api.colony.interactionhandling.ModInteractionResponseHandlers.QUEST;
import static com.minecolonies.api.util.constant.Constants.TICKS_SECOND;
import static com.minecolonies.api.util.constant.NbtTagConstants.*;

/**
 * A simple quest dialogue interaction that deals with different dialogue trees.
 */
public class QuestDialogueInteraction extends StandardInteraction
{
    /**
     * Three icon options.
     */
    private static final Pattern PARTICIPANT = Pattern.compile("\\$([0-9]{1,9})(?![0-9])");
    private static final ResourceLocation QUEST_START_ICON = new ResourceLocation(Constants.MOD_ID, "textures/icons/queststart.png");
    private static final ResourceLocation QUEST_NEXT_TASK_ICON = new ResourceLocation(Constants.MOD_ID, "textures/icons/nexttask.png");
    private static final ResourceLocation QUEST_WAITING_TASK_ICON = new ResourceLocation(Constants.MOD_ID, "textures/icons/opentask.png");

    /**
     * Currently open colony quest.
     */
    protected IQuestInstance colonyQuest;

    /**
     * The respective citizen.
     */
    protected final ICitizen citizen;

    /**
     * The quest resource location.
     */
    protected ResourceLocation questId;

    /**
     * Index in the quest.
     */
    protected int index;

    /**
     * The current dialogue element.
     */
    protected DialogueObjectiveTemplateTemplate.DialogueElement startElement = null;

    /**
     * The current dialogue element.
     */
    protected DialogueObjectiveTemplateTemplate.DialogueElement currentElement = null;

    /**
     * Some finished flag to make it disappear more quickly on the client side.
     */
    protected boolean finished = false;

    public QuestDialogueInteraction(final Component inquiry, final IChatPriority priority, final ResourceLocation location, final int index, final ICitizenData citizenData)
    {
        super(inquiry, null, priority);
        this.questId = location;
        this.index = index;
        this.currentElement = findDialogue();
        this.startElement = currentElement;
        this.colonyQuest = citizenData.getColony().getQuestManager().getAvailableOrInProgressQuest(questId);
        this.citizen = citizenData;
    }

    public QuestDialogueInteraction(final ICitizen data)
    {
        super(data);
        // The quest id is read in deserializeNBT, after this constructor.
        this.citizen = data;
    }

    @Override
    public void onServerResponseTriggered(final int responseId, final Player player, final ICitizenData data)
    {
        if (!resolveCurrentQuest(player, data)) return;
        if (currentElement != null && colonyQuest != null)
        {
            final IQuestDialogueAnswer result = this.currentElement.getOptionResult(responseId);
            if (result instanceof IFinalQuestDialogueAnswer)
            {
                ((IFinalQuestDialogueAnswer) result).applyToQuest(player, colonyQuest);
                if (!(result instanceof IQuestDialogueAnswer.CloseUIDialogueAnswer))
                {
                    finished = true;
                    currentElement = null;
                    data.getColony().markDirty();
                    return;
                }
                currentElement = startElement;
            }
            else if (result instanceof DialogueObjectiveTemplateTemplate.DialogueElement)
            {
                this.currentElement = (DialogueObjectiveTemplateTemplate.DialogueElement) result;
                if (data.getJob() != null && data.getJob().getWorkerAI() instanceof AbstractEntityAIBasic worker)
                {
                    worker.setDelay(TICKS_SECOND * 3);
                }
            }
        }
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public boolean onClientResponseTriggered(final int responseId, final Player player, final ICitizenDataView data, final BOWindow window)
    {
        if (colonyQuest == null)
        {
            colonyQuest = data.getColony().getQuestManager().getAvailableOrInProgressQuest(questId);
        }
        if (currentElement != null && colonyQuest != null)
        {
            final IQuestDialogueAnswer result = this.currentElement.getOptionResult(responseId);
            if (result instanceof IFinalQuestDialogueAnswer)
            {
                Network.getNetwork().sendToServer(new InteractionResponse(data.getColonyId(), data.getId(), player.level().dimension(), Component.literal(questId.toString()), responseId));
                this.currentElement = this.startElement;
                finished = !(result instanceof IQuestDialogueAnswer.CloseUIDialogueAnswer);
                return true;
            }
            else if (result instanceof DialogueObjectiveTemplateTemplate.DialogueElement)
            {
                Network.getNetwork().sendToServer(new InteractionResponse(data.getColonyId(), data.getId(), player.level().dimension(), Component.literal(questId.toString()), responseId));
                this.currentElement = (DialogueObjectiveTemplateTemplate.DialogueElement) result;
                return false;
            }
        }

        return true;
    }

    @Override
    public void onOpened(final Player player)
    {
        super.onOpened(player);
        if (citizen != null && citizen.getColony() != null)
        {
            colonyQuest = citizen.getColony().getQuestManager().getAvailableOrInProgressQuest(questId);
            startElement = findDialogue();
            currentElement = startElement;
        }
    }

    @Override
    public Component getId()
    {
        return Component.literal(this.questId.toString());
    }

    @Override
    public void onClosed()
    {
        this.currentElement = this.startElement;
    }

    @Override
    public Component getInquiry()
    {
        return currentElement == null ? getId() : processText(currentElement.getText());
    }

    /**
     * Process the text to include the participant names.
     * @return the processed text.
     */
    private Component processText(final Component text)
    {
        if (colonyQuest == null || citizen == null || citizen.getColony() == null) return text;
        final String original = text.getString();
        if (original.indexOf('$') < 0) return text;

        // A newly joined client can receive the speaker before the other participants.
        final Matcher references = PARTICIPANT.matcher(original);
        String resolved = references.replaceAll(match ->
        {
            final int index = Integer.parseInt(match.group(1));
            int id = colonyQuest.getQuestGiverId();
            if (index > 0)
            {
                int position = 0;
                for (final int participant : colonyQuest.getParticipants())
                {
                    if (++position == index)
                    {
                        id = participant;
                        break;
                    }
                }
                if (position < index) return Matcher.quoteReplacement(match.group());
            }
            final ICitizen participant = citizen.getColony().getCitizen(id);
            return Matcher.quoteReplacement(participant == null ? match.group() : participant.getName());
        });
        if (resolved.contains("$d") && colonyQuest.getCurrentObjectiveInstance() != null)
        {
            resolved = resolved.replace("$d", String.valueOf(colonyQuest.getCurrentObjectiveInstance().getMissingQuantity()));
        }
        return Component.literal(resolved).setStyle(text.getStyle());
    }

    @Override
    public boolean isVisible(final Level world)
    {
        return !finished && currentElement != null;
    }

    @Override
    public List<Component> getPossibleResponses()
    {
        return currentElement == null ? Collections.emptyList() : currentElement.getOptions().stream().map(this::processText).collect(Collectors.toList());
    }

    @Override
    public CompoundTag serializeNBT()
    {
        final CompoundTag tag = super.serializeNBT();
        tag.putString(TAG_QUEST_ID, questId.toString());
        tag.putInt(TAG_QUEST_INDEX, index);
        tag.putBoolean(TAG_FINISHED, finished);
        return tag;
    }

    @Override
    public void deserializeNBT(final @NotNull CompoundTag compoundNBT)
    {
        super.deserializeNBT(compoundNBT);
        this.questId = new ResourceLocation(compoundNBT.getString(TAG_QUEST_ID));
        this.index = compoundNBT.getInt(TAG_QUEST_INDEX);
        this.currentElement = findDialogue();
        this.startElement = currentElement;
        this.finished = compoundNBT.getBoolean(TAG_FINISHED);
    }

    protected boolean resolveCurrentQuest(final Player player, final ICitizenData data)
    {
        if (finished || data == null || player == null) return false;
        final var current = data.getColony().getQuestManager().getAvailableOrInProgressQuest(questId);
        if (current == null || current.getObjectiveIndex() != index || colonyQuest != null && colonyQuest != current
              || current.getAssignedPlayer() != null && !player.getUUID().equals(current.getAssignedPlayer())) return false;
        final var dialogue = findDialogue();
        if (dialogue == null) return false;
        if (dialogue != startElement)
        {
            startElement = dialogue;
            currentElement = dialogue;
        }
        colonyQuest = current;
        return true;
    }

    private IDialogueObjectiveTemplate.DialogueElement findDialogue()
    {
        return IQuestManager.getObjective(questId, index) instanceof IDialogueObjectiveTemplate dialogue ? dialogue.getDialogueTree() : null;
    }

    @Override
    public String getType()
    {
        return QUEST.getPath();
    }

    @Override
    public ResourceLocation getInteractionIcon()
    {
        if (colonyQuest == null)
        {
            colonyQuest = citizen.getColony().getQuestManager().getAvailableOrInProgressQuest(questId);
        }

        if (colonyQuest != null && colonyQuest.getCurrentObjectiveInstance() != null && !colonyQuest.getCurrentObjectiveInstance().isFulfilled())
        {
            return QUEST_WAITING_TASK_ICON;
        }
        return index == 0 ? QUEST_START_ICON : QUEST_NEXT_TASK_ICON;
    }

    @Override
    public boolean isValid(final ICitizenData citizen)
    {
        return currentElement != null && citizen.isParticipantOfQuest(questId) && citizen.getColony().getQuestManager().getAvailableOrInProgressQuest(questId) != null && citizen.getColony().getQuestManager().getAvailableOrInProgressQuest(questId).getObjectiveIndex() == index;
    }
}
