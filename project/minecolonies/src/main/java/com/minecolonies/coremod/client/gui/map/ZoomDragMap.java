package com.minecolonies.coremod.client.gui.map;

import com.ldtteam.blockui.Pane;
import com.ldtteam.blockui.PaneParams;
import com.ldtteam.blockui.views.ZoomDragView;
import net.minecraft.util.Mth;

/**
 * Unbounded map viewport. Keep markers legible at very low zoom, with identical
 * transforms for rendering, mouse events and offscreen culling.
 */
public class ZoomDragMap extends ZoomDragView
{
    private double mapScale = 1.0;

    public ZoomDragMap()
    {
        minScale = 0.02;
        maxScale = 6.0;
    }

    public ZoomDragMap(final PaneParams params)
    {
        super(params);
        minScale = params.getDouble("minscale", 0.02);
        maxScale = params.getDouble("maxscale", 6.0);
    }

    public void addChildFirst(final Pane child)
    {
        addChild(child, 0);
    }

    @Override
    public void computeContentSize()
    {
        // Children may have negative coordinates, and the viewport never clamps to their bounding box.
        contentHeight = getInteriorHeight();
        contentWidth = getInteriorWidth();
    }

    @Override
    public void setScrollX(final double offset)
    {
        scrollX = offset;
    }

    @Override
    public void setScrollY(final double offset)
    {
        scrollY = offset;
    }

    @Override
    public boolean scrollInput(final double wheel, final double mx, final double my)
    {
        if (!zoomEnabled || wheel == 0) return false;

        final double old = mapScale;
        mapScale = Mth.clamp(wheel < 0 ? mapScale / zoomFactor : mapScale * zoomFactor, minScale, maxScale);
        if (mapScale == old) return true;

        final double previousScale = scale;
        scale = Math.max(0.3, mapScale);
        // World positions are relative to the viewport centre. Keep the location under the cursor fixed.
        final double dx = mx - x;
        final double dy = my - y;
        scrollX = (dx + scrollX - previousScale * width / 2.0) * mapScale / old + scale * width / 2.0 - dx;
        scrollY = (dy + scrollY - previousScale * height / 2.0) * mapScale / old + scale * height / 2.0 - dy;
        return true;
    }

    public double getMapScale()
    {
        return mapScale;
    }
}
