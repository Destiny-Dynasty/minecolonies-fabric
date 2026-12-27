package com.minecolonies.coremod.client.render.worldevent;

import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.client.BlueprintHandler;
import com.ldtteam.structurize.storage.rendering.RenderingCache;
import com.ldtteam.structurize.storage.rendering.types.BlueprintPreviewData;
import com.minecolonies.api.colony.IColonyView;
import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.List;

import static com.minecolonies.api.util.constant.CitizenConstants.WAYPOINT_STRING;

public class ColonyWaypointRenderer
{
    private static final MarkerTemplate TEMPLATE = new MarkerTemplate("infrastructure/misc/waypoint.blueprint");
    private static final List<BlockPos> points = new ArrayList<>();
    private static IColonyView colony;
    private static long lastTick;

    static void cleanup()
    {
        TEMPLATE.clear();
        colony = null;
        points.clear();
    }

    static void render(final WorldEventContext ctx)
    {
        final BlueprintPreviewData active = RenderingCache.getOrCreateBlueprintPreviewData("blueprint");
        final Blueprint structure = active.getBlueprint();
        if (structure == null || structure.getFilePath() == null || !structure.getFilePath().toString().contains(WAYPOINT_STRING)
              || !ctx.hasNearestColony() || ctx.nearestColony.getWayPoints().isEmpty())
        {
            if (colony != null)
            {
                colony = null;
                points.clear();
            }
            return;
        }

        final BlueprintPreviewData marker = TEMPLATE.get();
        if (marker == null) return;
        final long tick = ctx.clientLevel.getGameTime();
        if (colony != ctx.nearestColony || lastTick != tick)
        {
            points.clear();
            colony = ctx.nearestColony;
            points.addAll(colony.getWayPoints().keySet());
            lastTick = tick;
        }
        // Structurize reuses its renderer by blueprint hash. Share the actively edited rotation in that case.
        BlueprintHandler.getInstance().drawAtListOfPositions(structure.hashCode() == marker.getBlueprint().hashCode() ? active : marker,
          points, ctx.renderContext);
    }
}
