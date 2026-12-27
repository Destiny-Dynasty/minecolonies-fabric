package com.minecolonies.coremod.entity.ai.citizen.builder;

import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.util.WorldUtil;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;

import java.util.HashSet;
import java.util.Set;

/** Dimension-owned cleanup for borders that straddle unloaded chunks. Does not hold chunks or request tickets. */
public final class PendingTapeRemovals
{
    private static final String KEY = "minecolonies:pending_tape";
    private static final int CHUNKS_PER_TICK = 4;
    private final Long2ObjectOpenHashMap<Set<Column>> pending = new Long2ObjectOpenHashMap<>(2);
    private final LongLinkedOpenHashSet ready = new LongLinkedOpenHashSet(2);

    private record Column(long base, int top) {}

    public void defer(final BlockPos pos, final int minY, final int maxY)
    {
        if (maxY < minY) return;
        final long key = ChunkPos.asLong(pos.getX() >> 4, pos.getZ() >> 4);
        pending.computeIfAbsent(key, ignored -> new HashSet<>()).add(new Column(BlockPos.asLong(pos.getX(), minY, pos.getZ()), maxY));
    }

    public void onLoad(final long chunk)
    {
        if (pending.containsKey(chunk)) ready.add(chunk);
    }

    public void flush(final ServerLevel world)
    {
        for (int i = 0; i < CHUNKS_PER_TICK && !ready.isEmpty(); ++i)
        {
            final long key = ready.removeFirstLong();
            if (!WorldUtil.isChunkLoaded(world, ChunkPos.getX(key), ChunkPos.getZ(key))) continue;
            remove(world, key);
        }
    }

    /** Resolve an old boundary before placing a new one in the same loaded chunk. */
    public void beforePlacement(final ServerLevel world, final BlockPos pos)
    {
        if (pending.isEmpty()) return;
        final long chunk = ChunkPos.asLong(pos.getX() >> 4, pos.getZ() >> 4);
        if (pending.containsKey(chunk) && WorldUtil.isBlockLoaded(world, pos)) remove(world, chunk);
    }

    private void remove(final ServerLevel world, final long chunk)
    {
        ready.remove(chunk);
        final Set<Column> columns = pending.remove(chunk);
        if (columns == null) return;
        for (final Column column : columns)
        {
            final BlockPos pos = BlockPos.of(column.base());
            ConstructionTapeHelper.removeTapeIfNecessary(world, pos, ModBlocks.blockConstructionTape, pos.getY(), column.top());
        }
    }

    public void read(final CompoundTag tag)
    {
        pending.clear();
        ready.clear();
        final long[] data = tag.getLongArray(KEY);
        for (int i = 0; i + 1 < data.length; i += 2)
        {
            final BlockPos pos = BlockPos.of(data[i]);
            defer(pos, pos.getY(), (int) data[i + 1]);
        }
    }

    public void write(final CompoundTag tag)
    {
        if (pending.isEmpty())
        {
            tag.remove(KEY);
            return;
        }
        int count = 0;
        for (final Set<Column> columns : pending.values()) count += columns.size();
        final long[] data = new long[2 * count];
        int index = 0;
        for (final Set<Column> columns : pending.values())
        {
            for (final Column column : columns)
            {
                data[index++] = column.base();
                data[index++] = column.top();
            }
        }
        tag.putLongArray(KEY, data);
    }
}
