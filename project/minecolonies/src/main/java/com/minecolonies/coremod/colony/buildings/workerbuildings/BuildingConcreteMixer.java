package com.minecolonies.coremod.colony.buildings.workerbuildings;

import com.minecolonies.api.util.WorldUtil;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.jobs.registry.JobEntry;
import com.minecolonies.api.colony.requestsystem.token.IToken;
import com.minecolonies.api.items.ModTags;
import com.minecolonies.api.util.ItemStackUtils;
import com.minecolonies.api.util.constant.ToolType;
import com.minecolonies.coremod.colony.buildings.AbstractBuilding;
import com.minecolonies.coremod.colony.buildings.modules.AbstractCraftingBuildingModule;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.util.Tuple;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.*;

import static com.minecolonies.api.util.constant.BuildingConstants.CONST_DEFAULT_MAX_BUILDING_LEVEL;
import static com.minecolonies.api.util.constant.NbtTagConstants.TAG_LEVEL;
import static com.minecolonies.api.util.constant.NbtTagConstants.TAG_WATER;
import static com.minecolonies.api.util.constant.ToolLevelConstants.TOOL_LEVEL_WOOD_OR_GOLD;

/**
 * Class of the concrete mason building.
 */
public class BuildingConcreteMixer extends AbstractBuilding
{
    /**
     * Description string of the building.
     */
    private static final String CONCRETE_MIXER = "concretemixer";

    /**
     * How deep the water can max be to place concrete in it.
     */
    private static final int WATER_DEPTH_SUPPORT = 5;

    /** Original depths set placement order. The live block is always checked on use. */
    private final Map<BlockPos, Integer> waterPos = new LinkedHashMap<>();
    private BlockPos[] waterTargets;

    /**
     * Instantiates a new concrete mason building.
     *
     * @param c the colony.
     * @param l the location
     */
    public BuildingConcreteMixer(final IColony c, final BlockPos l)
    {
        super(c, l);
        keepX.put(itemStack -> ItemStackUtils.hasToolLevel(itemStack, ToolType.PICKAXE, TOOL_LEVEL_WOOD_OR_GOLD, getMaxToolLevel()), new Tuple<>(1, true));
    }

    @Override
    public void registerBlockPosition(@NotNull final BlockState blockState, @NotNull final BlockPos pos, @NotNull final Level world)
    {
        final int depth = flowDepth(blockState);
        if (depth > 0 && depth <= WATER_DEPTH_SUPPORT)
        {
            final Integer old = waterPos.put(pos.immutable(), depth);
            if (old == null || old != depth) waterTargets = null;
        }
        super.registerBlockPosition(blockState, pos, world);
    }

    private static int flowDepth(final BlockState state)
    {
        if (!state.is(Blocks.WATER)) return 0;
        final var fluid = state.getFluidState();
        return fluid.is(Fluids.FLOWING_WATER) && !fluid.isSource() ? fluid.getAmount() : 0;
    }

    private BlockPos[] targets()
    {
        if (waterTargets == null)
        {
            final BlockPos[] targets = waterPos.keySet().toArray(BlockPos[]::new);
            Arrays.sort(targets, Comparator.comparingInt(waterPos::get));
            waterTargets = targets;
        }
        return waterTargets;
    }

    @Override
    public CompoundTag serializeNBT()
    {
        final CompoundTag compound = super.serializeNBT();
        final ListTag waterMap = new ListTag();
        ListTag positions = null;
        int previous = 0;
        for (final BlockPos pos : targets())
        {
            final int depth = waterPos.get(pos);
            if (depth != previous)
            {
                final CompoundTag entry = new CompoundTag();
                entry.putInt(TAG_LEVEL, depth);
                positions = new ListTag();
                entry.put(TAG_WATER, positions);
                waterMap.add(entry);
                previous = depth;
            }
            positions.add(NbtUtils.writeBlockPos(pos));
        }
        compound.put(TAG_WATER, waterMap);
        return compound;
    }

    @Override
    public void deserializeNBT(final CompoundTag compound)
    {
        super.deserializeNBT(compound);
        waterPos.clear();
        waterTargets = null;
        final ListTag entries = compound.getList(TAG_WATER, Tag.TAG_COMPOUND);
        for (int i = 0; i < entries.size(); ++i)
        {
            final CompoundTag entry = entries.getCompound(i);
            final int depth = entry.getInt(TAG_LEVEL);
            if (depth < 1 || depth > WATER_DEPTH_SUPPORT) continue;
            final ListTag positions = entry.getList(TAG_WATER, Tag.TAG_COMPOUND);
            for (int j = 0; j < positions.size(); ++j)
            {
                final CompoundTag pos = positions.getCompound(j);
                if (pos.contains("X", Tag.TAG_ANY_NUMERIC) && pos.contains("Y", Tag.TAG_ANY_NUMERIC) && pos.contains("Z", Tag.TAG_ANY_NUMERIC))
                {
                    waterPos.merge(NbtUtils.readBlockPos(pos), depth, Math::min);
                }
            }
        }
    }

    @NotNull
    @Override
    public String getSchematicName()
    {
        return CONCRETE_MIXER;
    }

    @Override
    public int getMaxBuildingLevel()
    {
        return CONST_DEFAULT_MAX_BUILDING_LEVEL;
    }

    /**
     * Check if there are open positions to mine.
     *
     * @return the open position if so.
     */
    @Nullable
    public BlockPos getBlockToMine()
    {
        return getBlockToMine(null);
    }

    /** Null is used for idle cleanup only. A crafting task must mine the requested color. */
    @Nullable
    public BlockPos getBlockToMine(@Nullable final ItemStack expected)
    {
        if (expected != null && !(expected.getItem() instanceof BlockItem)) return null;
        final var block = expected == null ? null : ((BlockItem) expected.getItem()).getBlock();
        final Level level = colony.getWorld();
        if (level == null) return null;
        for (final BlockPos pos : targets())
        {
            if (!WorldUtil.isBlockLoaded(level, pos)) continue;
            final BlockState state = level.getBlockState(pos);
            if ((block == null || state.is(block)) && state.is(ModTags.concreteBlock)) return pos;
        }
        return null;
    }

    /**
     * Check if there are open positions to place.
     *
     * @return the open position if so.
     */
    @Nullable
    public BlockPos getBlockToPlace()
    {
        final Level level = colony.getWorld();
        if (level == null) return null;
        for (final BlockPos pos : targets())
        {
            if (!WorldUtil.isBlockLoaded(level, pos)) continue;
            final int depth = flowDepth(level.getBlockState(pos));
            if (depth > 0 && depth <= WATER_DEPTH_SUPPORT) return pos;
        }
        return null;
    }

    /**
     * Get how much of an itemStack we already placed in the world.
     *
     * @param primaryOutput the block to check for.
     * @return the total count.
     */
    public int outputBlockCountInWorld(final ItemStack primaryOutput)
    {
        final Level level = colony.getWorld();
        if (level == null || !(primaryOutput.getItem() instanceof BlockItem item)
              || !item.getBlock().defaultBlockState().is(ModTags.concreteBlock)) return 0;
        int count = 0;
        for (final BlockPos pos : targets())
        {
            if (WorldUtil.isBlockLoaded(level, pos) && level.getBlockState(pos).is(item.getBlock())) ++count;
        }
        return count;
    }

    public static class CraftingModule extends AbstractCraftingBuildingModule.Custom
    {
        /**
         * Create a new module.
         *
         * @param jobEntry the entry of the job.
         */
        public CraftingModule(final JobEntry jobEntry)
        {
            super(jobEntry);
        }

        @Override
        public boolean canRecipeBeAdded(@NotNull final IToken<?> token)
        {
            return false;
        }
    }
}
