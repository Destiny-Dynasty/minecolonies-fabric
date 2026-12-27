package com.minecolonies.coremod.network;

import com.minecolonies.fabric.network.simple.SimpleChannel;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SessionDeliveryTest
{
    @Test
    void disconnectMayDiscardAnEnvelopeBeforeItTouchesTheNextSession()
    {
        final SimpleChannel channel = new SimpleChannel(new ResourceLocation("minecolonies", "test"));
        final ArrayDeque<Runnable> session = new ArrayDeque<>();
        final List<Integer> accepted = new ArrayList<>();
        channel.registerMessage(0, Integer.class, (i, buffer) -> buffer.writeInt(i), FriendlyByteBuf::readInt,
          (i, ctx) -> ctx.get().enqueueWork(() -> accepted.add(i)));

        for (int i = 0; i < 3; ++i)
        {
            final FriendlyByteBuf input = new FriendlyByteBuf(Unpooled.buffer());
            input.writeInt(i);
            channel.handleClient(input, session::add);
            input.release();
            assertEquals(0, input.refCnt());
            if (i == 0) session.clear();
        }
        assertEquals(List.of(), accepted);
        while (!session.isEmpty()) session.remove().run();
        assertEquals(List.of(1, 2), accepted);
    }
}
