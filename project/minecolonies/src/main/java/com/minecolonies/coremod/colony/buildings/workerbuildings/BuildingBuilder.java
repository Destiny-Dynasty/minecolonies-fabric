package com.minecolonies.coremod.colony.buildings.workerbuildings;

import com.ldtteam.blockui.views.BOWindow;
import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyView;
import com.minecolonies.api.colony.buildings.modules.settings.ISettingKey;
import com.minecolonies.api.colony.workorders.IWorkOrder;
import com.minecolonies.api.colony.workorders.WorkOrderType;
import com.minecolonies.api.util.ItemStackUtils;
import com.minecolonies.api.util.constant.Constants;
import com.minecolonies.api.util.constant.ToolType;
import com.minecolonies.coremod.client.gui.huts.WindowHutBuilderModule;
import com.minecolonies.coremod.colony.buildings.AbstractBuildingStructureBuilder;
import com.minecolonies.coremod.colony.buildings.modules.WorkerBuildingModule;
import com.minecolonies.coremod.colony.buildings.modules.settings.BuilderModeSetting;
import com.minecolonies.coremod.colony.buildings.modules.settings.SettingKey;
import com.minecolonies.coremod.colony.buildings.modules.settings.StringSetting;
import com.minecolonies.coremod.colony.buildings.views.AbstractBuildingBuilderView;
import com.minecolonies.coremod.colony.jobs.JobBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import com.minecolonies.coremod.colony.workorders.*;
import net.minecraft.util.Tuple;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;


import static com.minecolonies.api.util.constant.NbtTagConstants.TAG_PURGED_MOBS;
import static com.minecolonies.api.util.constant.ToolLevelConstants.TOOL_LEVEL_WOOD_OR_GOLD;

/**
 * The builders building.
 */
public class BuildingBuilder extends AbstractBuildingStructureBuilder
{
    /**
     * Settings key for the building mode.
     */
    public static final ISettingKey<StringSetting> MODE = new SettingKey<>(StringSetting.class, new ResourceLocation(Constants.MOD_ID, "mode"));
    public static final ISettingKey<BuilderModeSetting> BUILDING_MODE = new SettingKey<>(BuilderModeSetting.class, new ResourceLocation(Constants.MOD_ID, "buildmode"));

    /**
     * Both setting options.
     */
    public static final String MANUAL_SETTING = "com.minecolonies.core.builder.setting.manual";
    public static final String AUTO_SETTING = "com.minecolonies.core.builder.setting.automatic";

    /**
     * The job description.
     */
    private static final String BUILDER = "builder";

    /**
     * Check if the builder purged mobs already at this day.
     */
    private boolean purgedMobsToday = false;

    /**
     * Public constructor of the building, creates an object of the building.
     *
     * @param c the colony.
     * @param l the position.
     */
    public BuildingBuilder(final IColony c, final BlockPos l)
    {
        super(c, l);

        keepX.put(itemStack -> ItemStackUtils.hasToolLevel(itemStack, ToolType.PICKAXE, TOOL_LEVEL_WOOD_OR_GOLD, getMaxToolLevel()), new Tuple<>(1, true));
        keepX.put(itemStack -> ItemStackUtils.hasToolLevel(itemStack, ToolType.SHOVEL, TOOL_LEVEL_WOOD_OR_GOLD, getMaxToolLevel()), new Tuple<>(1, true));
        keepX.put(itemStack -> ItemStackUtils.hasToolLevel(itemStack, ToolType.AXE, TOOL_LEVEL_WOOD_OR_GOLD, getMaxToolLevel()), new Tuple<>(1, true));
        keepX.put(itemStack -> ItemStackUtils.hasToolLevel(itemStack, ToolType.HOE, TOOL_LEVEL_WOOD_OR_GOLD, getMaxToolLevel()), new Tuple<>(1, true));
        keepX.put(itemStack -> ItemStackUtils.hasToolLevel(itemStack, ToolType.SHEARS, TOOL_LEVEL_WOOD_OR_GOLD, getMaxToolLevel()), new Tuple<>(1, true));
    }

    /**
     * Getter of the schematic name.
     *
     * @return the schematic name.
     */
    @NotNull
    @Override
    public String getSchematicName()
    {
        return BUILDER;
    }

    @Override
    public void onWakeUp()
    {
        this.purgedMobsToday = false;
    }

    @Override
    public void deserializeNBT(final CompoundTag compound)
    {
        super.deserializeNBT(compound);
        this.purgedMobsToday = compound.getBoolean(TAG_PURGED_MOBS);
    }

    @Override
    public CompoundTag serializeNBT()
    {
        final CompoundTag compound = super.serializeNBT();
        compound.putBoolean(TAG_PURGED_MOBS, this.purgedMobsToday);
        return compound;
    }

    /**
     * Set if mobs have been purged by this builder at his hut already today.
     *
     * @param purgedMobsToday true if so.
     */
    public void setPurgedMobsToday(final boolean purgedMobsToday)
    {
        this.purgedMobsToday = purgedMobsToday;
    }

    /**
     * Check if the builder has purged the mobs already.
     *
     * @return true if so.
     */
    public boolean hasPurgedMobsToday()
    {
        return purgedMobsToday;
    }

    /**
     * Checks whether the builder should automatically accept build orders.
     *
     * @return false if he should.
     */
    public boolean getManualMode()
    {
        return getSetting(MODE).getValue().equals(MANUAL_SETTING);
    }

    @Override
    public void searchWorkOrder()
    {
        final ICitizenData citizen = getFirstModuleOccurance(WorkerBuildingModule.class).getFirstCitizen();
        if (citizen == null || citizen.isPaused() || !(citizen.getJob() instanceof JobBuilder job) || job.hasWorkOrder()) return;

        final var orders = getColony().getWorkManager().getWorkOrders().values();
        if (orders.isEmpty()) return;

        // Keep insertion order on equal priority. Explicit reservations always take precedence.
        IWorkOrder best = null;
        for (final IWorkOrder order : orders)
        {
            if (getPosition().equals(order.getClaimedBy()) && preferred(order, best) && order.canBeMadeBy(job))
            {
                best = order;
            }
        }
        if (best == null && !getManualMode())
        {
            for (final IWorkOrder order : orders)
            {
                if (order.isClaimed() || !preferred(order, best) || !order.canBeMadeBy(job)) continue;
                if (order instanceof WorkOrderBuilding)
                {
                    if (order.getWorkOrderType() != WorkOrderType.REMOVE && !order.canBuild(citizen)) continue;
                    if (hasCloserBuilder(citizen, order)) continue;
                }
                best = order;
            }
        }
        if (best != null)
        {
            job.setWorkOrder(best);
            best.setClaimedBy(citizen);
        }
    }

    private static boolean preferred(final IWorkOrder next, final IWorkOrder best)
    {
        if (best == null) return true;
        final boolean remove = next.getWorkOrderType() == WorkOrderType.REMOVE;
        if (remove != (best.getWorkOrderType() == WorkOrderType.REMOVE)) return remove;
        return next.getPriority() > best.getPriority();
    }

    private boolean hasCloserBuilder(final ICitizenData citizen, final IWorkOrder order)
    {
        final double distance = getID().distSqr(order.getLocation());
        if (distance == 0) return false;
        final var citizens = getColony().getCitizenManager().getCitizenSnapshot();
        for (int i = 0; i < citizens.size(); ++i)
        {
            final ICitizenData other = citizens.get(i);
            if (other == citizen || !(other.getJob() instanceof JobBuilder job) || job.hasWorkOrder()
                  || !(other.getWorkBuilding() instanceof BuildingBuilder hut) || other.isPaused() || !other.isWorking()) continue;
            final double otherDistance = hut.getID().distSqr(order.getLocation());
            if (otherDistance > distance || (otherDistance == distance && other.getId() >= citizen.getId())) continue;
            if (!hut.getManualMode() && order.canBuild(other) && other.getEntity().filter(entity -> entity.isAlive()).isPresent()) return true;
        }
        return false;
    }

    /**
     * Sets the work order with the given id as the work order for this buildings citizen.
     *
     * @param orderId the id of the work order to select.
     */
    public void setWorkOrder(int orderId)
    {
        final ICitizenData citizen = getFirstModuleOccurance(WorkerBuildingModule.class).getFirstCitizen();
        if (citizen == null)
        {
            return;
        }

        final IWorkOrder wo = getColony().getWorkManager().getWorkOrder(orderId);
        if (wo == null || !(citizen.getJob() instanceof JobBuilder job) || !wo.canBeMadeBy(job)
              || (wo.isClaimed() && !getPosition().equals(wo.getClaimedBy())))
        {
            return;
        }

        if (!job.hasWorkOrder()) job.setWorkOrder(wo);
        wo.setClaimedBy(citizen);
        getColony().getWorkManager().setDirty(true);
        markDirty();
    }

    @Override
    public boolean canBeBuiltByBuilder(final int newLevel)
    {
        return getBuildingLevel() + 1 == newLevel;
    }

    @Override
    public boolean canEat(final ItemStack stack)
    {
        if (requiresResourceForBuilding(stack))
        {
            return false;
        }
        return super.canEat(stack);
    }

    /**
     * Provides a view of the miner building class.
     */
    public static class View extends AbstractBuildingBuilderView
    {
        /**
         * Public constructor of the view, creates an instance of it.
         *
         * @param c the colony.
         * @param l the position.
         */
        public View(final IColonyView c, final BlockPos l)
        {
            super(c, l);
        }

        @NotNull
        @Override
        public BOWindow getWindow()
        {
            return new WindowHutBuilderModule(this);
        }

        @Override
        public boolean allowsAssignment()
        {
            return true;
        }
    }
}
