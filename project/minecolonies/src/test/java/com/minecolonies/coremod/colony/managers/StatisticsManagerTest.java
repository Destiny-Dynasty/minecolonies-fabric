package com.minecolonies.coremod.colony.managers;

import io.netty.buffer.Unpooled;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class StatisticsManagerTest
{
    @Test
    void sparsePeriodsRetainTotalsAndExactPacketBoundaries()
    {
        final StatisticsManager data = new StatisticsManager(null);
        final FriendlyByteBuf source = new FriendlyByteBuf(Unpooled.buffer());
        final FriendlyByteBuf copy = new FriendlyByteBuf(Unpooled.buffer());
        try
        {
            source.writeVarInt(1).writeUtf("placed").writeVarInt(4);
            source.writeVarInt(8).writeVarInt(3);
            source.writeVarInt(10).writeVarInt(70);
            source.writeVarInt(11).writeVarInt(900);
            source.writeVarInt(Integer.MAX_VALUE).writeVarInt(4);
            final int size = source.readableBytes();
            source.writeInt(49);
            data.deserialize(source);
            assertEquals(size, source.readerIndex());
            assertEquals(49, source.readInt());
            assertEquals(977, data.getStatTotal("placed"));
            assertEquals(970, data.getStatsInPeriod("placed", 10, 11));
            assertEquals(0, data.getStatsInPeriod("placed", 11, 10));
            assertEquals(0, data.getStatsInPeriod("missing", Integer.MIN_VALUE, Integer.MAX_VALUE));
            assertEquals(4, data.getStatsInPeriod("placed", Integer.MAX_VALUE, Integer.MAX_VALUE));
            assertEquals(977, data.getStatsInPeriod("placed", Integer.MIN_VALUE, Integer.MAX_VALUE));
            final CompoundTag save = new CompoundTag();
            data.writeToNBT(save);
            final StatisticsManager loaded = new StatisticsManager(null);
            loaded.readFromNBT(save);
            assertEquals(977, loaded.getStatTotal("placed"));
            loaded.serialize(copy);
            assertEquals(size, copy.readableBytes());
            assertTrue(io.netty.buffer.ByteBufUtil.equals(source, 0, copy, 0, size));

            source.clear();
            source.writeVarInt(1).writeUtf("placed").writeVarInt(2);
            source.writeVarInt(4).writeVarInt(128);
            source.writeVarInt(4).writeVarInt(13);
            data.deserialize(source);
            assertEquals(13, data.getStatTotal("placed"));
            assertEquals(0, data.getStatsInPeriod("placed", 8, 11));
            source.clear();
            source.writeVarInt(0);
            data.deserialize(source);
            assertEquals(0, data.getStatTotal("placed"));
            assertTrue(data.getStatTypes().isEmpty());
        }
        finally
        {
            source.release();
            copy.release();
        }
    }
}
