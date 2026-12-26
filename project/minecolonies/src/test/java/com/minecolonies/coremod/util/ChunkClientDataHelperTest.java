package com.minecolonies.coremod.util;

import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ChunkClientDataHelperTest
{
    @Test
    void anUpdateSupersedesOnlyTheSameWorldAndChunkAndIsConsumedOnce()
    {
        final var pending = new ChunkClientDataHelper.Pending<>();
        final Object first = new Object();
        final Object second = new Object();
        final ChunkPos pos = new ChunkPos(-41, 19);
        final var old = new ChunkCapData(pos.x, pos.z, 1, List.of(1));
        final var fresh = new ChunkCapData(pos.x, pos.z, 1, List.of(1, 4));
        pending.put(first, old);
        pending.put(first, fresh);
        pending.put(second, old);
        assertNull(pending.take(first, new ChunkPos(pos.z, pos.x)));
        assertSame(fresh, pending.take(first, pos));
        assertNull(pending.take(first, pos));
        assertSame(old, pending.take(second, pos));
    }

    @Test
    void unclaimsAndDisconnectDiscardStalePendingClaims()
    {
        final var pending = new ChunkClientDataHelper.Pending<>();
        final Object world = new Object();
        final var data = new ChunkCapData(0, 0, 0, List.of(2));
        pending.put(world, data);
        pending.put(world, new ChunkCapData(0, 0, 0, List.of()));
        assertNull(pending.take(world, new ChunkPos(0, 0)));
        pending.put(world, data);
        pending.clear();
        assertNull(pending.take(world, new ChunkPos(0, 0)));
    }
}
