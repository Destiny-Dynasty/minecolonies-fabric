package com.minecolonies.coremod.colony.buildings.modules;

import net.minecraft.nbt.Tag;
import com.minecolonies.api.blocks.AbstractBlockMinecoloniesNamedGrave;
import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.colony.GraveData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.modules.AbstractBuildingModule;
import com.minecolonies.api.colony.buildings.modules.IBuildingEventsModule;
import com.minecolonies.api.colony.buildings.modules.IBuildingModule;
import com.minecolonies.api.colony.buildings.modules.IPersistentModule;
import com.minecolonies.api.tileentities.TileEntityGrave;
import com.minecolonies.api.tileentities.TileEntityNamedGrave;
import com.minecolonies.api.util.Tuple;
import com.minecolonies.api.util.WorldUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.*;

import static com.minecolonies.api.util.constant.Constants.TAG_STRING;

/**
 * The graveyard list module.
 */
public class GraveyardManagementModule extends AbstractBuildingModule implements IBuildingModule, IPersistentModule, IBuildingEventsModule
{
    /**
     * The tag to store the list of resting citizen in this graveyard
     */
    private static final String TAG_RIP_CITIZEN_LIST = "ripCitizenList";

    /**
     * NBTTag to store grave data.
     */
    private static final String TAG_GRAVE_DATA = "gravedata";

    /**
     * The list of resting citizen in this graveyard.
     */
    private final List<String> restingCitizen = new ArrayList<>();

    /**
     * The data of the last grave dug by the undertaker.
     */
    @Nullable
    private GraveData lastGraveData;
    private static final String TAG_PENDING = "pendingBurials";
    private final Deque<GraveData> pendingBurials = new ArrayDeque<>();

    @Override
    public void deserializeNBT(final CompoundTag compound)
    {
        restingCitizen.clear();
        if (compound.contains(TAG_RIP_CITIZEN_LIST))
        {
            final ListTag ripCitizen = compound.getList(TAG_RIP_CITIZEN_LIST, TAG_STRING);
            for (int i = 0; i < ripCitizen.size(); i++)
            {
                final String citizenName = ripCitizen.getString(i);
                restingCitizen.add(citizenName);
            }
        }

        if (compound.contains(TAG_GRAVE_DATA))
        {
            lastGraveData = new GraveData();
            lastGraveData.read(compound.getCompound(TAG_GRAVE_DATA));
        }
        else lastGraveData = null;

        pendingBurials.clear();
        final ListTag waiting = compound.getList(TAG_PENDING, Tag.TAG_COMPOUND);
        for (int i = 0; i < waiting.size(); ++i)
        {
            final GraveData marker = new GraveData();
            marker.read(waiting.getCompound(i));
            if (marker.getCitizenName() != null) pendingBurials.addLast(marker);
        }
        if (lastGraveData == null || lastGraveData.getCitizenName() == null) lastGraveData = pendingBurials.pollFirst();
    }

    @Override
    public void serializeNBT(final CompoundTag compound)
    {
        @NotNull final ListTag ripCitizen = new ListTag();
        for (@NotNull final String citizenName : restingCitizen)
        {
            ripCitizen.add(StringTag.valueOf(citizenName));
        }
        compound.put(TAG_RIP_CITIZEN_LIST, ripCitizen);

        if(lastGraveData != null)
        {
            compound.put(TAG_GRAVE_DATA, lastGraveData.write());
        }
        else compound.remove(TAG_GRAVE_DATA);
        if (!pendingBurials.isEmpty())
        {
            final ListTag waiting = new ListTag();
            for (final GraveData grave : pendingBurials) waiting.add(grave.writeSummary());
            compound.put(TAG_PENDING, waiting);
        }
        else compound.remove(TAG_PENDING);
    }

    @Override
    public void serializeToView(@NotNull final FriendlyByteBuf buf)
    {
        final IColony colony = building.getColony();
        final Set<BlockPos> graves = colony.getGraveManager().getGraves().keySet();
        final List<BlockPos> cleanList = new ArrayList<>(graves.size());

        for (@NotNull final BlockPos grave : graves)
        {
            if (WorldUtil.isBlockLoaded(colony.getWorld(), grave))
            {
                final BlockEntity tileEntity = colony.getWorld().getBlockEntity(grave);
                if (tileEntity instanceof TileEntityGrave)
                {
                    cleanList.add(grave);
                }
            }
        }

        // grave list
        buf.writeInt(cleanList.size());
        for (@NotNull final BlockPos grave : cleanList)
        {
            buf.writeBlockPos(grave);
        }

        //resting citizen list
        buf.writeInt(restingCitizen.size());
        for (@NotNull final String citizenName : restingCitizen)
        {
            buf.writeUtf(citizenName);
        }
    }

    /**
     * Setter for the last grave data.
     * @param graveData the last grave the worker has dug.
     */
    public void setLastGraveData(final GraveData graveData)
    {
        this.lastGraveData = graveData == null ? pendingBurials.pollFirst() : graveData;
        markDirty();
    }

    /**
     * Get for the last grave.
     * @return the last grave the worker has dug.
     */
    public GraveData getLastGraveData()
    {
        return this.lastGraveData;
    }

    /**
     * Check if one of the citizens in the list is resting.
     * @param citizens the citizens to check.
     * @return true if so.
     */
    public boolean hasRestingCitizen(final Set<String> citizens)
    {
        for (final String citizen : citizens)
        {
            if (restingCitizen.contains(citizen))
            {
                return true;
            }
        }
        return false;
    }

    /** Keep a name and profession only. A marker never needs a second copy of the citizen inventory. */
    public void queueBurial(final GraveData grave)
    {
        final String name = grave.getCitizenName();
        if (name == null || name.isBlank() || restingCitizen.contains(name)
              || lastGraveData != null && name.equals(lastGraveData.getCitizenName())) return;
        for (final GraveData queued : pendingBurials)
        {
            if (name.equals(queued.getCitizenName())) return;
        }
        final GraveData marker = new GraveData();
        marker.setCitizenName(name);
        marker.setCitizenJobName(grave.getCitizenJobName());
        if (lastGraveData == null) lastGraveData = marker;
        else pendingBurials.addLast(marker);
        markDirty();
    }

    public void buryCitizenHere(final Tuple<BlockPos, Direction> positionAndDirection)
    {
        tryBuryCitizenHere(positionAndDirection);
    }

    /** Consume the pending marker only after the named grave has actually been placed. */
    public boolean tryBuryCitizenHere(final Tuple<BlockPos, Direction> positionAndDirection)
    {
        if (lastGraveData == null || positionAndDirection == null) return false;
        final String name = lastGraveData.getCitizenName();
        if (name == null || name.isBlank() || restingCitizen.contains(name))
        {
            setLastGraveData(null);
            return false;
        }
        final var world = building.getColony().getWorld();
        final BlockPos pos = positionAndDirection.getA();
        if (pos == null || !WorldUtil.isBlockLoaded(world, pos) || !world.getBlockState(pos).isAir()) return false;

        Direction facing = positionAndDirection.getB();
        if (facing == null || facing.getAxis().isVertical()) facing = Direction.NORTH;
        if (!world.setBlockAndUpdate(pos, ModBlocks.blockNamedGrave.defaultBlockState().setValue(AbstractBlockMinecoloniesNamedGrave.FACING, facing))
              || !(world.getBlockEntity(pos) instanceof TileEntityNamedGrave marker)) return false;

        // Keep the separator at the start of the second line as in existing saves.
        int split = 0;
        while (split < name.length() && !Character.isWhitespace(name.charAt(split))) ++split;
        final ArrayList<String> lines = new ArrayList<>(3);
        lines.add(name.substring(0, split));
        lines.add(name.substring(split));
        if (lastGraveData.getCitizenJobName() != null) lines.add(lastGraveData.getCitizenJobName());
        marker.setTextLines(lines);
        restingCitizen.add(name);
        setLastGraveData(null);
        return true;
    }
}
