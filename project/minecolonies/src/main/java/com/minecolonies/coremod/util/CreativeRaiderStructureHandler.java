package com.minecolonies.coremod.util;

import java.util.HashMap;
import net.minecraft.world.entity.EntityType;
import com.ldtteam.structurize.api.util.Log;
import com.ldtteam.structurize.blockentities.interfaces.IBlueprintDataProviderBE;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.management.Manager;
import com.ldtteam.structurize.placement.StructurePlacer;
import com.ldtteam.structurize.placement.structure.CreativeStructureHandler;
import com.ldtteam.structurize.placement.structure.IStructureHandler;
import com.ldtteam.structurize.util.BlockInfo;
import com.ldtteam.structurize.util.PlacementSettings;
import com.ldtteam.structurize.util.TickedWorldOperation;
import com.minecolonies.api.colony.colonyEvents.IColonyRaidEvent;
import com.minecolonies.coremod.colony.colonyEvents.raidEvents.pirateEvent.ShipBasedRaiderUtils;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.concurrent.Future;

import static com.ldtteam.structurize.blockentities.interfaces.IBlueprintDataProviderBE.TAG_BLUEPRINTDATA;
import static com.minecolonies.api.util.constant.SchematicTagConstants.*;

/**
 * Raider specific creative structure handler. Will correctly place spawners
 */
public final class CreativeRaiderStructureHandler extends CreativeStructureHandler
{
    /**
     * Map for the spawner positions.
     */
    private Map<BlockPos, EntityType<?>> spawners;

    /**
     * The raid event associated to this.
     */
    private final IColonyRaidEvent event;

    /**
     * The colony id.
     */
    private final int colonyId;

    /**
     * The minecolonies specific creative structure placer.
     *
     * @param world          the world.
     * @param pos            the pos it is placed at.
     * @param blueprintFuture  the blueprint future of the structure.
     * @param settings       the placement settings.
     * @param fancyPlacement if fancy or complete.
     * @param event          the raid event.
     * @param colonyId       the colony id.
     */
    public CreativeRaiderStructureHandler(
      final Level world,
      final BlockPos pos,
      final Future<Blueprint> blueprintFuture,
      final PlacementSettings settings,
      final boolean fancyPlacement,
      final IColonyRaidEvent event,
      final int colonyId)
    {
        super(world, pos, blueprintFuture, settings, fancyPlacement);

        this.event = event;
        this.colonyId = colonyId;
    }

    /**
     * The minecolonies specific creative structure placer.
     *
     * @param world          the world.
     * @param pos            the pos it is placed at.
     * @param blueprint      the blueprint of the structure.
     * @param settings       the placement settings.
     * @param fancyPlacement if fancy or complete.
     * @param event          the raid event.
     * @param colonyId       the colony id.
     */
    public CreativeRaiderStructureHandler(
      final Level world,
      final BlockPos pos,
      final Blueprint blueprint,
      final PlacementSettings settings,
      final boolean fancyPlacement,
      final IColonyRaidEvent event,
      final int colonyId)
    {
        super(world, pos, blueprint, settings, fancyPlacement);

        this.event = event;
        this.colonyId = colonyId;
    }

    /** Read the relative marker tags once. A blueprint future may still be pending in the constructor. */
    public boolean hasSpawnerLocations()
    {
        if (spawners != null) return !spawners.isEmpty();
        final Blueprint plan = getBluePrint();
        if (plan == null) return false;
        spawners = new HashMap<>();
        final BlockPos origin = plan.getPrimaryBlockOffset();
        final BlockInfo info = plan.getBlockInfo(origin);
        if (info == null || !info.hasTileEntityData()) return false;
        final CompoundTag data = info.getTileEntityData().getCompound(TAG_BLUEPRINTDATA);
        IBlueprintDataProviderBE.readTagPosMapFrom(data).forEach((offset, tags) -> {
            final BlockPos local = origin.offset(offset);
            final var state = plan.getRawBlockState(local);
            if (state == null || !state.is(Blocks.GOLD_BLOCK)) return;
            for (final String tag : tags)
            {
                final EntityType<?> mob = switch (tag)
                {
                    case NORMAL_RAIDER -> event.getNormalRaiderType();
                    case ARCHER_RAIDER -> event.getArcherRaiderType();
                    case BOSS_RAIDER -> event.getBossRaiderType();
                    default -> null;
                };
                if (mob != null)
                {
                    spawners.put(local, mob);
                    break;
                }
            }
        });
        return !spawners.isEmpty();
    }

    @Override
    public void triggerSuccess(final BlockPos pos, final List<ItemStack> list, final boolean placement)
    {
        super.triggerSuccess(pos, list, placement);
        if (!placement || !hasSpawnerLocations()) return;
        final EntityType<?> mob = spawners.get(pos);
        if (mob == null) return;
        final BlockPos worldPos = getProgressPosInWorld(pos);
        if (getWorld().getBlockState(worldPos).is(Blocks.GOLD_BLOCK))
        {
            ShipBasedRaiderUtils.setupSpawner(worldPos, getWorld(), mob, event, colonyId);
        }
    }

    /**
     * Load a structure into this world and place it in the right position and rotation.
     *
     * @param worldObj       the world to load it in
     * @param blueprintFuture the blueprint future
     * @param pos            coordinates
     * @param fancyPlacement if fancy or complete.
     * @param colonyId       the colony id.
     * @param event          the raid event.
     * @param player         the placing player.
     */
    public static void loadAndPlaceStructure(
      final Level worldObj, @NotNull final Future<Blueprint> blueprintFuture,
      @NotNull final BlockPos pos,
      final boolean fancyPlacement, final int colonyId, final IColonyRaidEvent event,
      @Nullable final ServerPlayer player)
    {
        try
        {
            @NotNull final IStructureHandler structure = new CreativeRaiderStructureHandler(worldObj, pos, blueprintFuture, new PlacementSettings(Mirror.NONE, Rotation.NONE), fancyPlacement, event, colonyId);
            Manager.addToQueue(new TickedWorldOperation(new StructurePlacer(structure), player));
        }
        catch (final IllegalStateException e)
        {
            Log.getLogger().warn("Could not load structure!", e);
        }
    }

    /**
     * Load a structure into this world and place it in the right position and rotation.
     *
     * @param worldObj       the world to load it in
     * @param blueprint the blueprint
     * @param pos            coordinates
     * @param fancyPlacement if fancy or complete.
     * @param colonyId       the colony id.
     * @param event          the raid event.
     * @param player         the placing player.
     */
    public static void loadAndPlaceStructure(
      final Level worldObj, @NotNull final Blueprint blueprint,
      @NotNull final BlockPos pos,
      final boolean fancyPlacement, final int colonyId, final IColonyRaidEvent event,
      @Nullable final ServerPlayer player)
    {
        try
        {
            @NotNull final IStructureHandler structure = new CreativeRaiderStructureHandler(worldObj, pos, blueprint, new PlacementSettings(Mirror.NONE, Rotation.NONE), fancyPlacement, event, colonyId);
            Manager.addToQueue(new TickedWorldOperation(new StructurePlacer(structure), player));
        }
        catch (final IllegalStateException e)
        {
            Log.getLogger().warn("Could not load structure!", e);
        }
    }
}
