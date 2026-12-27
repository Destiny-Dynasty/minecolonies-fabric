package com.minecolonies.coremod.util;

import com.minecolonies.api.colony.IColonyTagCapability;
import com.minecolonies.api.util.WorldUtil;
import com.minecolonies.coremod.Network;
import com.minecolonies.coremod.network.messages.client.UpdateChunkRangeCapabilityMessage;
import com.minecolonies.fabric.capability.CapabilityHooks;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jetbrains.annotations.Nullable;

/** Server-thread queue owned by the tracking player. Holds only chunk keys, never worlds or chunks. */
public final class ChunkClaimBatch
{
    public interface Holder
    {
        ChunkClaimBatch minecolonies$claims();
    }

    private ResourceKey<Level> dimension;
    private LongOpenHashSet pending;

    public static ChunkClaimBatch of(final ServerPlayer player)
    {
        return ((Holder) player).minecolonies$claims();
    }

    /** A fresh chunk already has empty client state. Changes, including removals, are always sent. */
    public void tracked(final LevelChunk chunk)
    {
        final IColonyTagCapability claims = CapabilityHooks.findClaims(chunk);
        if (claims != null && !claims.isEmpty()) queue(chunk);
    }

    public static void changed(final LevelChunk chunk)
    {
        if (chunk.getLevel() instanceof ServerLevel world)
        {
            for (final ServerPlayer recipient : PlayerLookup.tracking(world, chunk.getPos())) of(recipient).queue(chunk);
        }
    }

    public void queue(final LevelChunk chunk)
    {
        final ResourceKey<Level> key = chunk.getLevel().dimension();
        if (pending == null) pending = new LongOpenHashSet();
        if (dimension != key)
        {
            pending.clear();
            dimension = key;
        }
        pending.add(chunk.getPos().toLong());
    }

    public void untracked(final ChunkPos pos)
    {
        if (pending != null) pending.remove(pos.toLong());
    }

    public void flush(final ServerPlayer player)
    {
        if (pending == null || pending.isEmpty()) return;
        if (!ServerPlayNetworking.canSend(player, Network.getNetwork().getRawChannel().id())) return;
        final UpdateChunkRangeCapabilityMessage message = drain(player.serverLevel());
        if (message != null) Network.getNetwork().sendToPlayer(message, player);
    }

    /** Read the final state once, even if several huts claimed the chunk in one tick. Never load terrain here. */
    @Nullable
    public UpdateChunkRangeCapabilityMessage drain(final ServerLevel world)
    {
        if (pending == null || pending.isEmpty()) return null;
        UpdateChunkRangeCapabilityMessage message = null;
        if (dimension == world.dimension())
        {
            for (final LongIterator it = pending.iterator(); it.hasNext(); )
            {
                final long key = it.nextLong();
                final LevelChunk chunk = WorldUtil.getLoadedChunk(world.getChunkSource(), ChunkPos.getX(key), ChunkPos.getZ(key));
                if (chunk == null) continue;
                if (message == null) message = new UpdateChunkRangeCapabilityMessage();
                message.addChunk(chunk);
            }
        }
        if (pending.size() > 256) pending = null;
        else pending.clear();
        return message;
    }
}
