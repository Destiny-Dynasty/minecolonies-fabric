package com.minecolonies.coremod.colony.jobs;

import com.ldtteam.structurize.blockentities.interfaces.IBlueprintDataProviderBE;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.workorders.IWorkOrder;
import com.minecolonies.api.util.Log;
import com.minecolonies.api.util.Utils;
import com.minecolonies.api.util.constant.NbtTagConstants;
import com.minecolonies.coremod.colony.buildings.AbstractBuildingStructureBuilder;
import com.minecolonies.coremod.entity.ai.basic.AbstractAISkeleton;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.Nullable;


import static com.ldtteam.structurize.blockentities.interfaces.IBlueprintDataProviderBE.TAG_BLUEPRINTDATA;
import static com.minecolonies.api.util.constant.NbtTagConstants.TAG_NAME;

/**
 * Common job object for all structure AIs.
 */
public abstract class AbstractJobStructure<AI extends AbstractAISkeleton<J>, J extends AbstractJobStructure<AI, J>> extends AbstractJob<AI, J>
{
    /**
     * Tag to store the workOrder id.
     */
    private static final String TAG_WORK_ORDER = "workorder";

    /**
     * The id of the current workOrder.
     */
    private int workOrderId;

    /**
     * The structure the job should build.
     */
    protected Blueprint blueprint;

    /**
     * Initialize citizen data.
     *
     * @param entity the citizen data.
     */
    public AbstractJobStructure(final ICitizenData entity)
    {
        super(entity);
    }

    /**
     * Does this job has a loaded StructureProxy?
     * <p>
     * if a structure is not null there exists a location for it
     *
     * @return true if there is a loaded structure for this Job
     */
    public boolean hasBlueprint()
    {
        return blueprint != null;
    }

    /**
     * Get the StructureProxy loaded by the Job.
     *
     * @return StructureProxy loaded by the Job
     */
    public Blueprint getBlueprint()
    {
        return blueprint;
    }

    /**
     * Set the structure of the structure job.
     *
     * @param blueprint {@link Blueprint} object
     */
    public void setBlueprint(final Blueprint blueprint)
    {
        this.blueprint = blueprint;
    }

    /**
     * Get the Work Order ID for this Job.
     *
     * @return UUID of the Work Order claimed by this Job, or null
     */
    public int getWorkOrderId()
    {
        return workOrderId;
    }

    /**
     * Does this job have a Work Order it has claimed?
     *
     * @return true if there is a Work Order claimed by this Job
     */
    public boolean hasWorkOrder()
    {
        return workOrderId != 0;
    }

    @Override
    public CompoundTag serializeNBT()
    {
        final CompoundTag compound = super.serializeNBT();
        if (workOrderId != 0)
        {
            compound.putInt(TAG_WORK_ORDER, workOrderId);
        }

        return compound;
    }

    @Override
    public void deserializeNBT(final CompoundTag compound)
    {
        super.deserializeNBT(compound);
        if (compound.contains(TAG_WORK_ORDER))
        {
            workOrderId = compound.getInt(TAG_WORK_ORDER);
        }
    }

    /**
     * Do final completion when the Job's current work is complete.
     */
    public void complete()
    {
        final IWorkOrder order = getWorkOrder();
        final Blueprint plan = blueprint;
        if (order != null)
        {
            order.onCompleted(getColony(), getCitizen());
            if (plan != null && getColony().getWorld() instanceof ServerLevel level)
            {
                applyBlueprintData(order, plan, level);
            }
            getColony().getWorkManager().removeWorkOrder(order);
        }
        if (order == null || workOrderId == order.getID())
        {
            setWorkOrder(null);
            setBlueprint(null);
        }
    }

    private static void applyBlueprintData(final IWorkOrder order, final Blueprint plan, final ServerLevel level)
    {
        final CompoundTag[][][] tiles = plan.getTileEntities();
        final BlockPos origin = order.getLocation().subtract(plan.getPrimaryBlockOffset());
        final var pack = StructurePacks.getStructurePack(plan.getPackName());
        for (int y = 0; y < tiles.length; y++)
        {
            final CompoundTag[][] plane = tiles[y];
            for (int z = 0; z < plane.length; z++)
            {
                final CompoundTag[] row = plane[z];
                for (int x = 0; x < row.length; x++)
                {
                    final CompoundTag source = row[x];
                    if (source == null || !source.contains(TAG_BLUEPRINTDATA, net.minecraft.nbt.Tag.TAG_COMPOUND)) continue;

                    final BlockPos pos = origin.offset(x, y, z);
                    final BlockEntity tile = level.getBlockEntity(pos);
                    if (!(tile instanceof IBlueprintDataProviderBE provider)) continue;
                    try
                    {
                        // These relative names belong to a reusable blueprint. Only resolve the data sent to this controller.
                        final CompoundTag copy = source.copy();
                        final CompoundTag data = copy.getCompound(TAG_BLUEPRINTDATA);
                        if (pack != null && plan.getFilePath() != null)
                        {
                            final String path = pack.getSubPath(Utils.resolvePath(plan.getFilePath(), data.getString(TAG_NAME)));
                            data.putString(TAG_NAME, path);
                        }
                        if (plan.getPackName() != null) data.putString(NbtTagConstants.TAG_PACK, plan.getPackName());
                        provider.readSchematicDataFromNBT(copy);
                        level.getChunkSource().blockChanged(pos);
                        tile.setChanged();
                    }
                    catch (final RuntimeException failure)
                    {
                        Log.getLogger().warn("Failed to apply blueprint data to {} at {}", plan.getName(), pos, failure);
                    }
                }
            }
        }
    }

    /**
     * Get the Work Order for the Job. Warning: WorkOrder is not cached
     *
     * @return WorkOrderBuildDecoration for the Build
     */
    public IWorkOrder getWorkOrder()
    {
        return getColony().getWorkManager().getWorkOrder(workOrderId, IWorkOrder.class);
    }

    /**
     * Reset the needed items list.
     */
    private void resetNeededItems()
    {
        final IBuilding workerBuilding = this.getCitizen().getWorkBuilding();
        if (workerBuilding instanceof AbstractBuildingStructureBuilder)
        {
            ((AbstractBuildingStructureBuilder) workerBuilding).resetNeededResources();
        }
    }

    /**
     * Set a Work Order for this Job.
     *
     * @param order Work Order to associate with this job, or null
     */
    public void setWorkOrder(@Nullable final IWorkOrder order)
    {
        if (order == null)
        {
            workOrderId = 0;
            resetNeededItems();
        }
        else
        {
            workOrderId = order.getID();
        }
    }
}
