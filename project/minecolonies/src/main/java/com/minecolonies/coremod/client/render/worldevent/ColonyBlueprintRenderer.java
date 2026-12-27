package com.minecolonies.coremod.client.render.worldevent;

import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.client.BlueprintHandler;
import com.ldtteam.structurize.storage.StructurePacks;
import com.ldtteam.structurize.storage.rendering.RenderingCache;
import com.ldtteam.structurize.storage.rendering.types.BlueprintPreviewData;
import com.minecolonies.api.MinecoloniesAPIProxy;
import com.minecolonies.api.colony.buildings.ModBuildings;
import com.minecolonies.api.colony.buildings.views.IBuildingView;
import com.minecolonies.api.colony.workorders.IWorkOrderView;
import com.minecolonies.api.colony.workorders.WorkOrderType;
import com.minecolonies.api.items.ModItems;
import com.minecolonies.api.tileentities.TileEntityColonyBuilding;
import com.minecolonies.api.util.BlockPosUtil;
import com.minecolonies.api.util.Log;
import com.minecolonies.api.util.MathUtils;
import com.minecolonies.coremod.colony.ColonyView;
import com.minecolonies.coremod.colony.workorders.view.WorkOrderBuildingView;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Tuple;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;

import static com.ldtteam.structurize.items.ModItems.buildTool;

/**
 * Renders blueprints in the colony area.
 */
public class ColonyBlueprintRenderer
{
    private static final double CACHE_RESET_RANGE = 12.5;
    private static final NearBuildPreview NEIGHBORS = new NearBuildPreview();
    private static final BuildGoggles GOGGLES = new BuildGoggles();
    private static final Map<BlockPos, Preview> previews = new LinkedHashMap<>();
    private static BlockPos lastPlayer;
    private static BlockPos lastAnchor;
    private static Blueprint lastBlueprint;
    private static int lastOrientation;
    private static int lastColony;
    private static long lastRevision;
    private static long lastRefresh;
    private static long lastPoll = Long.MIN_VALUE;
    private static boolean lastGoggles;

    private record Request(@Nullable String pack, @Nullable String path, int rotation, boolean mirror, boolean boxOnly, boolean anchor)
    {
    }

    /** Keep the asynchronous result and its render data together. Dropping a request also
     * drops its future, so a result from a previous world can never replace a new preview. */
    private static final class Preview
    {
        private final Request request;
        private final BlockPos position;
        private final AABB anchor;
        @Nullable private Future<Blueprint> pending;
        @Nullable private BlueprintPreviewData data;
        @Nullable private AABB bounds;

        private Preview(final BlockPos position, final Request request)
        {
            this.position = position.immutable();
            this.request = request;
            anchor = request.anchor ? new AABB(position) : null;
            if (request.pack != null && request.path != null && !request.path.isBlank())
            {
                pending = StructurePacks.getBlueprintFuture(request.pack, request.path);
            }
        }

        private boolean finishIfReady()
        {
            if (pending == null || !pending.isDone()) return false;
            try
            {
                final Blueprint blueprint = pending.get();
                if (blueprint == null) return false;
                final LocalBlueprintPreview preview = new LocalBlueprintPreview(blueprint, position,
                  BlockPosUtil.getRotationFromRotations(request.rotation), request.mirror);
                final BlockPos min = position.subtract(blueprint.getPrimaryBlockOffset());
                bounds = new AABB(min, min.offset(blueprint.getSizeX(), blueprint.getSizeY(), blueprint.getSizeZ()));
                if (!request.boxOnly) data = preview;
                return true;
            }
            catch (final InterruptedException interrupted)
            {
                Thread.currentThread().interrupt();
            }
            catch (final ExecutionException | CancellationException failure)
            {
                Log.getLogger().warn("Could not load preview {} at {}", request.path, position, failure);
            }
            finally
            {
                pending = null;
            }
            return false;
        }
    }

    static void cleanup()
    {
        previews.clear();
        lastPlayer = null;
        lastAnchor = null;
        lastBlueprint = null;
        lastPoll = Long.MIN_VALUE;
    }

    static boolean hasBoxes()
    {
        return !previews.isEmpty();
    }

    static void renderBlueprints(final WorldEventContext ctx)
    {
        final boolean neighbors = NEIGHBORS.isEnabled(ctx);
        final boolean goggles = GOGGLES.isEnabled(ctx);
        if ((!neighbors && !goggles) || !ctx.hasNearestColony())
        {
            if (lastPlayer != null) cleanup();
            return;
        }
        final long tick = ctx.clientLevel.getGameTime();
        final long revision = ctx.nearestColony instanceof ColonyView view ? view.getPreviewRevision() : 0L;
        final BlockPos player = ctx.clientPlayer.blockPosition();
        final BlueprintPreviewData tool = neighbors ? RenderingCache.getOrCreateBlueprintPreviewData("blueprint") : null;
        final Blueprint blueprint = tool == null ? null : tool.getBlueprint();
        final BlockPos anchor = tool == null ? null : tool.getPos();
        final int orientation = tool == null ? 0 : 4 * tool.getMirror().ordinal() + tool.getRotation().ordinal();
        if (lastPlayer == null || lastColony != ctx.nearestColony.getID() || lastGoggles != goggles || lastBlueprint != blueprint
              || lastOrientation != orientation || !Objects.equals(lastAnchor, anchor) || !lastPlayer.closerThan(player, CACHE_RESET_RANGE)
              || tick < lastRefresh || tick - lastRefresh >= 100 || (revision != lastRevision && tick - lastRefresh >= 5))
        {
            final Map<BlockPos, Request> desired = goggles ? GOGGLES.getDesiredBlueprints(ctx) : new HashMap<>();
            if (neighbors) desired.putAll(NEIGHBORS.getDesiredBlueprints(ctx));
            previews.keySet().retainAll(desired.keySet());
            desired.forEach((pos, request) ->
            {
                final Preview old = previews.get(pos);
                if (old == null || !request.equals(old.request)) previews.put(pos.immutable(), new Preview(pos, request));
            });
            lastPlayer = player;
            lastAnchor = anchor == null ? null : anchor.immutable();
            lastBlueprint = blueprint;
            lastOrientation = orientation;
            lastColony = ctx.nearestColony.getID();
            lastRevision = revision;
            lastRefresh = tick;
            lastGoggles = goggles;
        }

        // Never wait for I/O on the render thread or let a slow first request block the rest.
        boolean poll = tick != lastPoll;
        lastPoll = tick;
        for (final Preview preview : previews.values())
        {
            if (poll && preview.finishIfReady()) poll = false;
            if (preview.data != null) BlueprintHandler.getInstance().draw(preview.data, preview.position, ctx.renderContext);
        }
    }

    static void renderBoxes(final WorldEventContext ctx)
    {
        if (previews.isEmpty()) return;
        final boolean anchors = ctx.clientPlayer.isShiftKeyDown();
        for (final Preview preview : previews.values())
        {
            if (preview.bounds != null)
            {
                ColonyWorldRenderMacros.renderLineBox(ctx.poseStack, ctx.bufferSource, preview.bounds, 0.08f, 0xFF0000FF, false);
            }
            if (anchors && preview.anchor != null)
            {
                ColonyWorldRenderMacros.renderLineBox(ctx.poseStack, ctx.bufferSource, preview.anchor, 0.02f, 0xFFFF0000, true);
            }
        }
        ColonyWorldRenderMacros.endRenderLineBox(ctx.bufferSource);
    }

    private interface IRenderBlueprintRule
    {
        boolean isEnabled(WorldEventContext ctx);
        Map<BlockPos, Request> getDesiredBlueprints(WorldEventContext ctx);
    }

    /**
     * Render buildings at max level adjacent to the current build tool preview.
     */
    private static class NearBuildPreview implements IRenderBlueprintRule
    {
        @Override
        public boolean isEnabled(final WorldEventContext ctx)
        {
            return ctx.mainHandItem.getItem() == buildTool.get()
              && MinecoloniesAPIProxy.getInstance().getConfig().getClient().neighborbuildingrendering.get()
              && RenderingCache.getOrCreateBlueprintPreviewData("blueprint").getBlueprint() != null;
        }

        @Override
        public Map<BlockPos, Request> getDesiredBlueprints(final WorldEventContext ctx)
        {
            final Map<BlockPos, Request> desired = new HashMap<>();
            final BlockPos activePosition = RenderingCache.getOrCreateBlueprintPreviewData("blueprint").getPos();
            final Blueprint blueprint = RenderingCache.getOrCreateBlueprintPreviewData("blueprint").getBlueprint();
            final BlockPos zeroPos = activePosition.subtract(blueprint.getPrimaryBlockOffset());
            final AABB blueprintAABB = new AABB(zeroPos, zeroPos.offset(blueprint.getSizeX(), blueprint.getSizeY(), blueprint.getSizeZ()))
                    .inflate(2 + MinecoloniesAPIProxy.getInstance().getConfig().getClient().neighborbuildingrange.get());

            for (final IBuildingView buildingView : ctx.nearestColony.getBuildings())
            {
                if (buildingView.getBuildingType() == ModBuildings.postBox.get() || buildingView.getBuildingType() == ModBuildings.stash.get())
                {
                    continue;
                }
                final BlockPos currentPosition = buildingView.getPosition();

                if (ctx.clientLevel.getBlockEntity(currentPosition) instanceof TileEntityColonyBuilding tileEntityColonyBuilding)
                {
                    final Tuple<BlockPos, BlockPos> corners = tileEntityColonyBuilding.getInWorldCorners();
                    BlockPos cornerA = corners.getA();
                    BlockPos cornerB = corners.getB();

                    if (blueprintAABB.intersects(new AABB(cornerA, cornerB).expandTowards(1, 1, 1)))
                    {
                        final String schemPath = getStructurePathAtMaxLevel(
                            buildingView.getStructurePath(), buildingView.getBuildingMaxLevel());
                        if (schemPath == null)
                        {
                            continue;
                        }

                        desired.put(currentPosition, new Request(buildingView.getStructurePack(), schemPath,
                          buildingView.getRotation(), buildingView.isMirrored(), buildingView.getBuildingLevel() >= buildingView.getBuildingMaxLevel(), true));
                    }
                }
            }

            return desired;
        }

        /**
         * Gets the path for a building's maximum-level blueprint. Some incomplete or
         * newly-created building views have no structure path; ignore those instead of
         * aborting the whole world-render event.
         */
        @Nullable
        private static String getStructurePathAtMaxLevel(final String structurePath, final int maxLevel)
        {
            if (structurePath == null || structurePath.isBlank() || maxLevel < 1
                    || !structurePath.endsWith(".blueprint"))
            {
                return null;
            }

            final int extensionStart = structurePath.length() - ".blueprint".length();
            int levelStart = extensionStart;
            while (levelStart > 0 && Character.isDigit(structurePath.charAt(levelStart - 1)))
            {
                levelStart--;
            }
            if (levelStart == extensionStart)
            {
                return null;
            }
            return structurePath.substring(0, levelStart) + maxLevel + ".blueprint";
        }
    }

    /**
     * Render work orders near the player wearing build goggles.
     */
    private static class BuildGoggles implements IRenderBlueprintRule
    {
        @Override
        public boolean isEnabled(final WorldEventContext ctx)
        {
            return ctx.clientPlayer.getItemBySlot(EquipmentSlot.HEAD).is(ModItems.buildGoggles);
        }

        @Override
        public Map<BlockPos, Request> getDesiredBlueprints(final WorldEventContext ctx)
        {
            // ideally we'd check based on the bounding box, but we don't know that until we load the blueprints
            final double range = MathUtils.square(MinecoloniesAPIProxy.getInstance().getConfig().getClient().buildgogglerange.get());

            // show work orders
            final Map<BlockPos, Request> desired = new HashMap<>();
            for (final IWorkOrderView workOrder : ctx.nearestColony.getWorkOrders())
            {
                if (workOrder.getLocation().distSqr(ctx.clientPlayer.blockPosition()) < range)
                {
                    desired.put(workOrder.getLocation(), new Request(workOrder.getPackName(), workOrder.getStructurePath(),
                      workOrder.getRotation(), workOrder.isMirrored(), workOrder.getWorkOrderType() == WorkOrderType.REMOVE,
                      workOrder instanceof WorkOrderBuildingView));
                }
            }

            // and also just the anchor pos for unbuilt non-work-orders, to help find lost huts
            for (final IBuildingView building : ctx.nearestColony.getBuildings())
            {
                if (!desired.containsKey(building.getPosition()) &&
                        building.getBuildingLevel() == 0 &&
                        building.getBuildingMaxLevel() > 0 &&
                        building.getPosition().distSqr(ctx.clientPlayer.blockPosition()) < range)
                {
                    desired.put(building.getPosition(), new Request(null, null, 0, false, true, true));
                }
            }

            return desired;
        }
    }
}
