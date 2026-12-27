package com.minecolonies.coremod.colony.buildings.moduleviews;

import org.jetbrains.annotations.Nullable;
import com.minecolonies.fabric.inventory.IItemHandler;
import com.minecolonies.coremod.colony.buildings.utils.BuilderMaterials;
import com.ldtteam.blockui.views.BOWindow;
import com.minecolonies.api.colony.buildings.modules.AbstractBuildingModuleView;
import com.minecolonies.api.util.constant.Constants;
import com.minecolonies.coremod.client.gui.modules.WindowBuilderResModule;
import com.minecolonies.coremod.colony.buildings.utils.BuildingBuilderResource;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import com.minecolonies.fabric.dist.Dist;
import com.minecolonies.fabric.dist.OnlyIn;
import org.jetbrains.annotations.NotNull;

import java.util.HashMap;
import java.util.Map;

public class BuildingResourcesModuleView extends AbstractBuildingModuleView
{
    /**
     * The resources he has to keep.
     */
    private final BuilderMaterials resources = new BuilderMaterials();
    private int revision;

    public int getRevision()
    {
        return revision;
    }

    @Nullable
    public BuildingBuilderResource find(final ItemStack stack)
    {
        return resources.find(stack);
    }

    public void countPlayerItems(final IItemHandler inventory, final boolean creative)
    {
        for (final var material : resources.view().values())
        {
            material.setPlayerAmount(creative ? material.getAmount() : 0);
            material.setAmountInDelivery(0);
        }
        if (!creative) resources.count(inventory, true);
    }

    public void addDelivery(final ItemStack stack)
    {
        resources.addDelivery(stack);
    }

    /**
     * The building he is working on.
     */
    private Component constructionName;

    /**
     * Building progress.
     */
    private double progress;

    /**
     * Information on the phases.
     */
    private int finishedStages = 0;
    private int totalStages    = 1;

    @Override
    public void deserialize(@NotNull final FriendlyByteBuf buf)
    {
        final int size = buf.readInt();
        resources.clear();

        for (int i = 0; i < size; i++)
        {
            final ItemStack itemStack = buf.readItem();
            final int amountAvailable = buf.readInt();
            final int amountNeeded = buf.readInt();
            resources.add(itemStack, amountNeeded, amountAvailable);
        }

        constructionName = buf.readComponent();
        progress = buf.readDouble();
        totalStages = buf.readInt();
        finishedStages = buf.readInt();
        ++revision;
    }

    /**
     * Get the construction name he is working at.
     *
     * @return a string describing it.
     */
    public Component getConstructionName()
    {
        return constructionName;
    }

    /**
     * Getter for the needed resources.
     *
     * @return a copy of the HashMap(String, Object).
     */

    public Map<String, BuildingBuilderResource> getResources()
    {
        return resources.view();
    }

    /**
     * Get the building progress (relative to items used)
     *
     * @return the progress.
     */
    public int getProgress()
    {
        int localProgress = Math.max(100 - (int) (progress * 100), 0);
        if (finishedStages == 0)
        {
            if (totalStages == finishedStages)
            {
                return 0;
            }
        }
        return localProgress;
    }

    /**
     * Get the current stage status.
     * @return the stage.
     */
    public int getCurrentStage()
    {
        return finishedStages;
    }

    /**
     * Get the total number of stages,
     * @return all stages.
     */
    public int getTotalStages()
    {
        return totalStages;
    }

    @OnlyIn(Dist.CLIENT)
    @Override
    public BOWindow getWindow()
    {
        return new WindowBuilderResModule(Constants.MOD_ID + ":gui/layouthuts/layoutbuilderres.xml", buildingView, this);
    }

    @Override
    public String getIcon()
    {
        return "inventory";
    }

    @Override
    public String getDesc()
    {
        return "com.minecolonies.coremod.gui.workerhuts.resourcelist";
    }
}
