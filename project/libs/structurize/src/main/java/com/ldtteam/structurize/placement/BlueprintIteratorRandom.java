package com.ldtteam.structurize.placement;

import com.ldtteam.structurize.placement.structure.IStructureHandler;
import net.minecraft.core.BlockPos;

/**
 * Random blueprint iterator.
 * Uses the same deterministic shuffle for every layer and both directions.
 */
public class BlueprintIteratorRandom extends AbstractBlueprintIterator
{
    private final BlueprintLayer layer;
    private int index;

    public BlueprintIteratorRandom(final IStructureHandler handler)
    {
        super(handler);
        layer = BlueprintLayer.shuffled(size);
    }

    BlueprintIteratorRandom(final IStructureHandler handler, final BlueprintIteratorRandom source)
    {
        super(handler);
        layer = source.layer;
    }

    @Override
    public Result increment()
    {
        return iterate(true);
    }

    @Override
    public Result decrement()
    {
        return iterate(false);
    }

    @Override
    public void setProgressPos(final BlockPos localPosition)
    {
        super.setProgressPos(localPosition);
        index = progressPos.equals(NULL_POS) ? 0 : layer.index(progressPos);
    }

    private Result iterate(final boolean up)
    {
        if (layer.size() == 0 || size.getY() == 0) return Result.AT_END;
        int y = progressPos.getY();
        if (progressPos.equals(NULL_POS))
        {
            index = 0;
            y = up ? 0 : size.getY() - 1;
        }
        else if (++index == layer.size())
        {
            index = 0;
            y += up ? 1 : -1;
            if (y < 0 || y >= size.getY())
            {
                reset();
                return Result.AT_END;
            }
        }
        layer.move(progressPos, index, y);
        return Result.NEW_BLOCK;
    }
}
