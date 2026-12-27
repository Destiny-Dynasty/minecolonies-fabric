package com.minecolonies.coremod.colony.interactionhandling;

import com.minecolonies.api.quests.IDialogueObjectiveTemplate.DialogueElement;
import com.minecolonies.api.colony.ICitizen;
import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.interactionhandling.IChatPriority;
import com.minecolonies.api.quests.*;
import com.minecolonies.api.util.constant.Constants;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

import static com.minecolonies.api.colony.interactionhandling.ModInteractionResponseHandlers.QUEST_ACTION;

/**
 * More specific quest dialogue interaction that also tries to fulfill a deliver request.
 */
public class QuestDeliveryInteraction extends QuestDialogueInteraction
{
    /**
     * Two icon options.
     */
    private static final ResourceLocation QUEST_START_ICON = new ResourceLocation(Constants.MOD_ID, "textures/icons/queststart.png");
    private static final ResourceLocation QUEST_NEXT_TASK_ICON = new ResourceLocation(Constants.MOD_ID, "textures/icons/nexttask.png");

    public QuestDeliveryInteraction(final Component inquiry, final IChatPriority priority, final ResourceLocation location, final int index, final ICitizenData citizenData)
    {
        super(inquiry, priority, location, index, citizenData);
    }

    public QuestDeliveryInteraction(final ICitizen data)
    {
        super(data);
    }

    @Override
    protected DialogueElement getRootFor(final Player player)
    {
        if (colonyQuest == null || !(IQuestManager.getObjective(questId, index) instanceof IQuestDeliveryObjective delivery))
        {
            return null;
        }
        return delivery.hasItem(player, colonyQuest) ? delivery.getReadyDialogueTree() : delivery.getDialogueTree();
    }

    @Override
    protected boolean prepareAnswer(final Player player, final IFinalQuestDialogueAnswer answer)
    {
        return !(answer instanceof IQuestPositiveDialogueAnswer)
          || IQuestManager.getObjective(questId, index) instanceof IQuestDeliveryObjective delivery && delivery.tryDiscountItem(player, colonyQuest);
    }

    @Override
    public String getType()
    {
        return QUEST_ACTION.getPath();
    }

    @Override
    public ResourceLocation getInteractionIcon()
    {
        return index == 0 ? QUEST_START_ICON : QUEST_NEXT_TASK_ICON;
    }
}
