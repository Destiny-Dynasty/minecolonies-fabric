package com.ldtteam.structurize.placement;

import com.ldtteam.structurize.placement.structure.IStructureHandler;
import net.minecraft.core.BlockPos;
import org.jetbrains.annotations.NotNull;

/**
 * A Hilbert space-filling curve, generalised to any dimensions.
 */
public class BlueprintIteratorHilbert extends AbstractBlueprintIterator
{
    private final BlueprintLayer layer;
    private int index;

    public BlueprintIteratorHilbert(@NotNull final IStructureHandler handler)
    {
        super(handler);
        layer = new BlueprintLayer(size);
        if (layer.size() > 0) generateLayerPattern();
        index = 0;
    }

    BlueprintIteratorHilbert(final IStructureHandler handler, final BlueprintIteratorHilbert source)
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
    public void setProgressPos(@NotNull final BlockPos localPosition)
    {
        super.setProgressPos(localPosition);
        index = progressPos.equals(NULL_POS) ? 0 : layer.index(progressPos);
    }

    private Result iterate(final boolean up)
    {
        if (layer.size() == 0 || size.getY() == 0) return Result.AT_END;
        if (progressPos.equals(NULL_POS))
        {
            final int y = up ? 0 : size.getY() - 1;
            index = (y & 1) == 0 ? 0 : layer.size() - 1;
            layer.move(progressPos, index, y);
            return Result.NEW_BLOCK;
        }

        final int y = progressPos.getY();
        final int next = index + ((y & 1) == 0 ? 1 : -1);
        if (next >= 0 && next < layer.size())
        {
            index = next;
            layer.move(progressPos, index, y);
        }
        else
        {
            final int nextY = y + (up ? 1 : -1);
            if (nextY < 0 || nextY >= size.getY()) return Result.AT_END;
            progressPos.setY(nextY);
        }
        return Result.NEW_BLOCK;
    }

    private void generateLayerPattern()
    {
        if (this.size.getX() >= this.size.getZ())
        {
            generateHilbert(0, 0, this.size.getX(), 0, 0, this.size.getZ());
        }
        else
        {
            generateHilbert(0, 0, 0, this.size.getZ(), this.size.getX(), 0);
        }
    }

    // Based on https://stackoverflow.com/a/58603668/43534
    private void generateHilbert(int x, int z, final int ax, final int az, final int bx, final int bz)
    {
        final int width = Math.abs(ax + az);
        final int height = Math.abs(bx + bz);
        final int dax = Integer.compare(ax, 0), daz = Integer.compare(az, 0);
        final int dbx = Integer.compare(bx, 0), dbz = Integer.compare(bz, 0);

        // trivial row fill
        if (height == 1)
        {
            for (int i = 0; i < width; ++i, x += dax, z += daz)
            {
                layer.put(index++, x, z);
            }
            return;
        }

        // trivial column fill
        if (width == 1)
        {
            for (int i = 0; i < height; ++i, x += dbx, z += dbz)
            {
                layer.put(index++, x, z);
            }
            return;
        }

        int ax2 = ax / 2, az2 = az / 2;
        int bx2 = bx / 2, bz2 = bz / 2;
        final int width2 = Math.abs(ax2 + az2);
        final int height2 = Math.abs(bx2 + bz2);

        if (2 * width > 3 * height)
        {
            if ((width2 & 1) != 0 && width > 2)
            {
                // prefer even steps
                ax2 += dax;
                az2 += daz;
            }

            // long case: split in two parts only
            generateHilbert(x, z, ax2, az2, bx, bz);
            generateHilbert(x + ax2, z + az2, ax - ax2, az - az2, bx, bz);
        }
        else
        {
            if ((height2 & 1) != 0 && height > 2)
            {
                // prefer even steps
                bx2 += dbx;
                bz2 += dbz;
            }

            // standard case: one step up, one long horizontal, one step down
            generateHilbert(x, z, bx2, bz2, ax2, az2);
            generateHilbert(x + bx2, z + bz2, ax, az, bx - bx2, bz - bz2);
            generateHilbert(x + (ax - dax) + (bx2 - dbx), z + (az - daz) + (bz2 - dbz),
                    -bx2, -bz2, -(ax - ax2), -(az - az2));
        }
    }
}
