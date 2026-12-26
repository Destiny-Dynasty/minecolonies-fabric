package com.minecolonies.coremod.util;

import com.minecolonies.api.colony.IColonyTagCapability;
import com.minecolonies.api.colony.event.ClientChunkUpdatedEvent;
import com.minecolonies.fabric.capability.CapabilityHooks;
import com.minecolonies.fabric.common.MinecraftForge;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.WeakHashMap;

import static com.minecolonies.api.colony.IColony.CLOSE_COLONY_CAP;
import static com.minecolonies.api.util.constant.ColonyManagerConstants.NO_COLONY_ID;

/** Receives claim snapshots and chunk load notifications on the client thread. */
public final class ChunkClientDataHelper
{
    private static final Pending<Level> PENDING = new Pending<>();

    private ChunkClientDataHelper() { }

    public static void receive(final Level world, final ChunkCapData data)
    {
        final LevelChunk chunk = world.getChunkSource().getChunkNow(data.x, data.z);
        if (chunk == null)
        {
            PENDING.put(world, data);
        }
        else
        {
            PENDING.take(world, chunk.getPos());
            applyCap(data, chunk);
        }
    }

    public static void applyLate(final LevelChunk chunk)
    {
        final ChunkCapData data = PENDING.take(chunk.getLevel(), chunk.getPos());
        if (data != null) applyCap(data, chunk);
    }

    public static void clear()
    {
        PENDING.clear();
    }

    public static void applyCap(final ChunkCapData data, final LevelChunk chunk)
    {
        final IColonyTagCapability cap = data.owningColony == NO_COLONY_ID && data.closeColonies.isEmpty()
          ? CapabilityHooks.findClaims(chunk) : CapabilityHooks.getCapability(chunk, CLOSE_COLONY_CAP, null).orElse(null);
        if (cap != null)
        {
            if (cap.getOwningColony() != data.owningColony) cap.setOwningColony(data.owningColony, chunk);
            // The set of nearby static claims can change even when the owner does not.
            cap.setCloseColonies(data.closeColonies);
        }
        MinecraftForge.EVENT_BUS.post(new ClientChunkUpdatedEvent(chunk));
    }

    /** Full snapshots replace one another. Values contain only coordinates and IDs, never the level. */
    static final class Pending<L>
    {
        private final Map<L, Long2ObjectOpenHashMap<ChunkCapData>> levels = new WeakHashMap<>();

        void put(final L world, final ChunkCapData data)
        {
            final long key = ChunkPos.asLong(data.x, data.z);
            // An absent client chunk starts unclaimed. Do not keep an empty record for every
            // coordinate outside the view distance, but do supersede an earlier claim.
            if (data.owningColony == NO_COLONY_ID && data.closeColonies.isEmpty())
            {
                final var claims = levels.get(world);
                if (claims != null) claims.remove(key);
                return;
            }
            levels.computeIfAbsent(world, ignored -> new Long2ObjectOpenHashMap<>()).put(key, data);
        }

        @Nullable
        ChunkCapData take(final L world, final ChunkPos pos)
        {
            final var claims = levels.get(world);
            return claims == null ? null : claims.remove(pos.toLong());
        }

        void clear()
        {
            levels.clear();
        }
    }
}
