package com.ldtteam.structurize.network;

import com.google.common.base.Ticker;
import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * A communication ID is local to its sender. An integrated server can receive
 * traffic in both directions and two clients can start their counters at zero.
 * Never retain a connection, player or world while waiting for a missing part.
 */
public final class PacketFragments
{
    // ServerboundCustomPayloadPacket allows 32767 bytes including the envelope.
    // Five varints and a flag fit in the 31 bytes of headroom.
    public static final int TO_SERVER = 32 * 1024 - 32;
    public static final int TO_CLIENT = 943718;
    private static final int MAX_PARTS = 4096;
    public static final int MAX_BYTES = 64 * 1024 * 1024;
    private final Inbox<Integer> clientbound;
    private final Inbox<Request> serverbound;

    public PacketFragments()
    {
        this(Ticker.systemTicker(), MAX_BYTES);
    }

    public PacketFragments(final Ticker clock, final int budget)
    {
        clientbound = new Inbox<>(clock, budget);
        serverbound = new Inbox<>(clock, budget);
    }

    private record Request(UUID sender, int id) { }

    /** The legacy cache inspector is used by the client packet integration tests. */
    public Cache<Integer, Map<Integer, byte[]>> clientCache()
    {
        return clientbound.open;
    }

    public void disconnect(final UUID sender)
    {
        synchronized (serverbound)
        {
            serverbound.open.asMap().keySet().removeIf(request -> sender.equals(request.sender));
        }
    }

    public void clearClient()
    {
        clientbound.clear();
    }

    public void clearServer()
    {
        serverbound.clear();
    }

    /** Used for diagnostics only, outside the packet path. */
    public boolean pending(final int id)
    {
        return clientbound.open.getIfPresent(id) != null || serverbound.open.asMap().keySet().stream().anyMatch(key -> key.id == id);
    }

    /**
     * A terminator closes a sequence, even if it carries part zero. Some
     * callers deliver the high indices first. Only decode contiguous data.
     */
    @Nullable
    public byte[] accept(final boolean toServer, @Nullable final UUID sender, final int id, final int type,
                         final int index, final boolean last, final byte[] payload)
    {
        // Normal messages, including empty ones, need no key, monitor or copy.
        if (last && index == 0 && (toServer ? serverbound : clientbound).open.size() == 0)
        {
            return payload.length <= (toServer ? serverbound : clientbound).budget ? payload : null;
        }
        return toServer
                 ? serverbound.accept(new Request(sender, id), type, index, last, payload)
                 : clientbound.accept(id, type, index, last, payload);
    }

    private static final class Parts extends HashMap<Integer, byte[]>
    {
        private final int type;
        private int bytes;

        private Parts(final int type)
        {
            this.type = type;
        }
    }

    private static final class Inbox<K>
    {
        private final Cache<K, Map<Integer, byte[]>> open;
        private final int budget;

        private Inbox(final Ticker clock, final int budget)
        {
            this.budget = budget;
            open = CacheBuilder.newBuilder()
                     .ticker(clock)
                     .expireAfterAccess(1, TimeUnit.MINUTES)
                     .concurrencyLevel(1)
                     .maximumWeight(budget)
                     .weigher((K key, Map<Integer, byte[]> data) -> 4096 + data.size() * 64 + ((Parts) data).bytes)
                     .build();
        }

        private synchronized void clear()
        {
            open.invalidateAll();
        }

        @Nullable
        private byte[] accept(final K key, final int type, final int index, final boolean last, final byte[] payload)
        {
            final Parts parts;
            synchronized (this)
            {
                final Parts saved = (Parts) open.getIfPresent(key);
                if (index < 0 || index >= MAX_PARTS || payload.length > budget || (saved != null
                      && (saved.type != type || saved.containsKey(index) || saved.bytes > budget - payload.length)))
                {
                    open.invalidate(key);
                    return null;
                }
                if (saved == null && last) return index == 0 ? payload : null;
                parts = saved == null ? new Parts(type) : saved;
                parts.put(index, payload);
                parts.bytes += payload.length;
                if (!last)
                {
                    // Reweigh after appending. Both metadata and bytes are bounded.
                    open.put(key, parts);
                    return null;
                }
                open.invalidate(key);
            }

            for (int i = 0; i < parts.size(); ++i)
            {
                if (!parts.containsKey(i)) return null;
            }
            final byte[] data = new byte[parts.bytes];
            int offset = 0;
            for (int i = 0; i < parts.size(); ++i)
            {
                final byte[] part = parts.get(i);
                System.arraycopy(part, 0, data, offset, part.length);
                offset += part.length;
            }
            return data;
        }
    }
}
