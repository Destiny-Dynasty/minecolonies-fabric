package com.minecolonies.coremod.network;

import com.ldtteam.structurize.network.PacketFragments;
import com.google.common.base.Ticker;
import org.junit.jupiter.api.Test;

import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class PacketFragmentsTest
{
    private static final UUID ALICE = new UUID(1, 2);
    private static final UUID BOB = new UUID(3, 4);
    private final PacketFragments fragments = new PacketFragments();

    @Test
    void aSinglePartNeverNeedsASecondArray()
    {
        for (final byte[] bytes : new byte[][] { {}, {1}, new byte[PacketFragments.TO_SERVER] })
        {
            assertSame(bytes, fragments.accept(true, ALICE, 42, 4, 0, true, bytes));
            assertSame(bytes, fragments.accept(false, null, 42, 4, 0, true, bytes));
            assertFalse(fragments.pending(42));
        }
    }

    @Test
    void twoConnectionsAndAnIntegratedServerCanShareASequenceNumber()
    {
        assertNull(fragments.accept(true, ALICE, 0, 1, 0, false, new byte[]{1}));
        assertNull(fragments.accept(true, BOB, 0, 1, 0, false, new byte[]{2}));
        assertNull(fragments.accept(false, null, 0, 2, 1, false, new byte[]{3}));
        assertTrue(fragments.pending(0));
        assertArrayEquals(new byte[]{2, 4}, fragments.accept(true, BOB, 0, 1, 1, true, new byte[]{4}));
        assertArrayEquals(new byte[]{5, 3}, fragments.accept(false, null, 0, 2, 0, true, new byte[]{5}));
        assertArrayEquals(new byte[]{1, 6}, fragments.accept(true, ALICE, 0, 1, 1, true, new byte[]{6}));
        assertFalse(fragments.pending(0));
    }

    @Test
    void invalidSequencesCannotDispatchPartialData()
    {
        for (final int index : new int[]{-1, 0, 2, Integer.MAX_VALUE})
        {
            assertNull(fragments.accept(true, ALICE, 3, 7, 0, false, new byte[]{1}));
            assertNull(fragments.accept(true, ALICE, 3, 7, index, true, new byte[]{2}));
            assertFalse(fragments.pending(3));
        }
        assertNull(fragments.accept(true, ALICE, 3, 7, 0, false, new byte[]{1}));
        assertNull(fragments.accept(true, ALICE, 3, 8, 1, true, new byte[]{2}));
        assertFalse(fragments.pending(3));
    }

    @Test
    void disconnectOnlyDropsThatConnection()
    {
        fragments.accept(true, ALICE, 9, 3, 0, false, new byte[]{1});
        fragments.accept(true, BOB, 9, 3, 0, false, new byte[]{2});
        fragments.accept(false, null, 9, 3, 0, false, new byte[]{3});
        fragments.disconnect(ALICE);
        assertNull(fragments.accept(true, ALICE, 9, 3, 1, true, new byte[]{4}));
        assertArrayEquals(new byte[]{2, 4}, fragments.accept(true, BOB, 9, 3, 1, true, new byte[]{4}));
        fragments.clearServer();
        assertTrue(fragments.pending(9));
        fragments.clearClient();
        assertFalse(fragments.pending(9));
    }

    @Test
    void partialDataExpiresAndIsReweighedWhenItGrows()
    {
        final long[] time = {0};
        final PacketFragments limited = new PacketFragments(new Ticker()
        {
            @Override public long read() { return time[0]; }
        }, 16 * 1024);
        assertNull(limited.accept(true, ALICE, 2, 3, 0, true, new byte[16 * 1024 + 1]));
        limited.accept(true, ALICE, 1, 3, 0, false, new byte[20]);
        assertTrue(limited.pending(1));
        time[0] = TimeUnit.SECONDS.toNanos(61);
        assertNull(limited.accept(true, ALICE, 1, 3, 1, true, new byte[100]));
        limited.accept(false, null, 1, 3, 0, false, new byte[2048]);
        limited.accept(false, null, 2, 3, 0, false, new byte[2048]);
        limited.accept(false, null, 2, 3, 1, false, new byte[4096]);
        assertFalse(limited.pending(1));
        assertTrue(limited.pending(2));
        assertNull(limited.accept(false, null, 2, 3, 2, true, new byte[12000]));
        assertFalse(limited.pending(2));
    }
}
