package com.minecolonies.coremod.colony.workorders;

import com.minecolonies.coremod.colony.buildings.modules.QuarryModule;
import com.minecolonies.coremod.colony.jobs.JobQuarrier;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.storage.StructurePacks;
import com.ldtteam.structurize.util.IOPool;
import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.jobs.IJob;
import com.minecolonies.api.colony.workorders.IWorkManager;
import com.minecolonies.api.colony.workorders.WorkOrderType;
import com.minecolonies.api.util.BlockPosUtil;
import com.minecolonies.coremod.colony.jobs.JobMiner;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.BlockPos;
import org.jetbrains.annotations.NotNull;

import java.util.concurrent.Future;

import static com.minecolonies.api.util.constant.Constants.STORAGE_STYLE;
import static com.minecolonies.api.util.constant.NbtTagConstants.TAG_POS;

/**
 * A work order that the build can take to build mine.
 */
public class WorkOrderMiner extends AbstractWorkOrder
{
    /**
     * Position of the issuer of the order.
     */
    private static final String TAG_QUARRY_ORDER = "quarryOrder";
    private BlockPos minerBuilding;
    private boolean quarry;

    /**
     * Unused constructor for reflection.
     */
    public WorkOrderMiner()
    {
        super();
    }

    /**
     * Create a new work order telling the miner to build a mine.
     *
     * @param packName      The name of the pack.
     * @param structureName The path of the blueprint.
     * @param workOrderName The user friendly name of the mine.
     * @param rotation      The number of times the mine was rotated.
     * @param location      The location where the mine should be built.
     * @param mirror        Is the mine mirrored?
     * @param minerBuilding The id of the building of the miner.
     */
    public WorkOrderMiner(
      final String packName,
      final String structureName,
      final String workOrderName,
      final int rotation,
      final BlockPos location,
      final boolean mirror,
      final BlockPos minerBuilding)
    {
        this(packName, structureName, workOrderName, rotation, location, mirror, minerBuilding, false);
    }

    public WorkOrderMiner(final String packName, final String structureName, final String workOrderName, final int rotation,
      final BlockPos location, final boolean mirror, final BlockPos minerBuilding, final boolean quarry)
    {
        super(packName, structureName, workOrderName, WorkOrderType.BUILD, location, rotation, mirror, 0, 1);
        this.quarry = quarry;
        this.minerBuilding = minerBuilding;
    }

    @Override
    public Future<Blueprint> getBlueprintFuture()
    {
        final String pack = getStructurePack();
        final String path = getStructurePath();
        return IOPool.submit(() -> {
            final Blueprint blueprint = StructurePacks.getBlueprint(pack, path, true);
            return blueprint == null && !STORAGE_STYLE.equals(pack) ? StructurePacks.getBlueprint(STORAGE_STYLE, path) : blueprint;
        });
    }

    /** Apply a fallback style only on the server thread after checking the live order. */
    public void resolvedBlueprint(final Blueprint blueprint)
    {
        if (!STORAGE_STYLE.equals(packName) && STORAGE_STYLE.equals(blueprint.getPackName()))
        {
            packName = STORAGE_STYLE;
            changed = true;
        }
    }

    public boolean belongsToMine(final BlockPos position)
    {
        return !quarry && position.equals(minerBuilding);
    }

    @Override
    public boolean canBuild(@NotNull ICitizenData citizen)
    {
        return citizen.getWorkBuilding() != null && citizen.getWorkBuilding().getID().equals(minerBuilding);
    }

    @Override
    public boolean canBeMadeBy(final IJob<?> job)
    {
        return (quarry ? job instanceof JobQuarrier : job instanceof JobMiner) && canBuild(job.getCitizen());
    }

    @Override
    public boolean isValid(final IColony colony)
    {
        return super.isValid(colony) && colony.getBuildingManager().getBuilding(minerBuilding) != null;
    }

    /**
     * Read the WorkOrder data from the CompoundTag.
     *
     * @param compound NBT Tag compound.
     * @param manager  the work manager.
     */
    @Override
    public void read(@NotNull final CompoundTag compound, final IWorkManager manager)
    {
        super.read(compound, manager);
        minerBuilding = BlockPosUtil.read(compound, TAG_POS);
        if (compound.contains(TAG_QUARRY_ORDER))
        {
            quarry = compound.getBoolean(TAG_QUARRY_ORDER);
        }
        else
        {
            // Pre-1.0.23 shafts had no type marker and custom packs may name the file arbitrarily.
            final var station = manager.getColony().getBuildingManager().getBuilding(getLocation().above(2));
            quarry = station != null && station.hasModule(QuarryModule.class);
        }
    }

    /**
     * Save the Work Order to an CompoundTag.
     *
     * @param compound NBT tag compound.
     */
    @Override
    public void write(@NotNull final CompoundTag compound)
    {
        super.write(compound);
        BlockPosUtil.write(compound, TAG_POS, minerBuilding);
        compound.putBoolean(TAG_QUARRY_ORDER, quarry);
    }

    /**
     * Get the miner building position assigned to this request.
     *
     * @return the BlockPos.
     */
    public BlockPos getMinerBuilding()
    {
        return minerBuilding;
    }
}
