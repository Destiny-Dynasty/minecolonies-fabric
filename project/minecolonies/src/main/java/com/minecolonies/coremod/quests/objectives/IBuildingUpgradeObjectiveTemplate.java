package com.minecolonies.coremod.quests.objectives;

import net.minecraft.core.BlockPos;
import com.minecolonies.api.quests.IObjectiveInstance;
import com.minecolonies.api.quests.IQuestInstance;

/**
 * Specific objective for building upgrade.
 */
public interface IBuildingUpgradeObjectiveTemplate
{
    /**
     * Callback for block upgrade event
     *
     * @param progressData the objective data.
     * @param colonyQuest  the quest.
     * @param level        reached lvl.
     */
    void onBuildingUpgrade(IObjectiveInstance progressData, final IQuestInstance colonyQuest, final int level);

    default void onBuildingUpgrade(final IObjectiveInstance progressData, final IQuestInstance quest, final BlockPos building, final int level)
    {
        onBuildingUpgrade(progressData, quest, level);
    }
}
