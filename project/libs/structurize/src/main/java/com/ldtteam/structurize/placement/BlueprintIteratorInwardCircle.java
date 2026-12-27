package com.ldtteam.structurize.placement;

import com.ldtteam.structurize.placement.structure.IStructureHandler;

/**
 * Visits one clockwise spiral per layer.
 */
public class BlueprintIteratorInwardCircle extends BlueprintIteratorInwardCircleHeight
{
    /**
     * The height-one iterator follows the same spiral without replaying the whole layer to
     * restore a cursor. The former shrinking bounds missed cells on rectangular layers and
     * could loop forever when resuming from such a cell.
     */
    public BlueprintIteratorInwardCircle(final IStructureHandler structureHandler)
    {
        super(structureHandler, 1);
    }

    public Result iterate(final boolean up)
    {
        return up ? increment() : decrement();
    }
}
