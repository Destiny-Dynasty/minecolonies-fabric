package com.ldtteam.structurize.placement;

import net.minecraft.core.BlockPos;

import java.util.Random;

/**
 * Local X/Z order and its inverse. A placer and its previews share this read-only
 * pattern and keep independent cursors. The pattern holds no reference to the world.
 */
final class BlueprintLayer
{
    private final int width;
    private final int[] positions;
    private final int[] inverse;

    BlueprintLayer(final BlockPos size)
    {
        width = size.getX();
        positions = new int[Math.multiplyExact(width, size.getZ())];
        inverse = new int[positions.length];
    }

    /** Used only while constructing the pattern. Blueprint dimensions fit in two shorts. */
    void put(final int index, final int x, final int z)
    {
        positions[index] = x | (z << 16);
        inverse[z * width + x] = index;
    }

    static BlueprintLayer shuffled(final BlockPos size)
    {
        final BlueprintLayer layer = new BlueprintLayer(size);
        final Random random = new Random(size.hashCode());
        int cursor = 0;
        for (int x = 0; x < size.getX(); x++)
        {
            for (int z = 0; z < size.getZ(); z++) layer.positions[cursor++] = x | (z << 16);
        }
        // Same input order and Fisher-Yates draws as Collections.shuffle in existing saves.
        for (int i = layer.size(); i > 1; --i)
        {
            final int index = random.nextInt(i);
            final int cell = layer.positions[index];
            layer.positions[index] = layer.positions[i - 1];
            layer.positions[i - 1] = cell;
        }
        for (int i = 0; i < layer.size(); ++i)
        {
            final int cell = layer.positions[i];
            layer.inverse[(cell >>> 16) * layer.width + (cell & 0xffff)] = i;
        }
        return layer;
    }

    int size()
    {
        return positions.length;
    }

    int index(final BlockPos pos)
    {
        return inverse[pos.getZ() * width + pos.getX()];
    }

    void move(final BlockPos.MutableBlockPos cursor, final int index, final int y)
    {
        final int pos = positions[index];
        cursor.set(pos & 0xffff, y, pos >>> 16);
    }
}
