package com.minecolonies.coremod.util;

import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.IColony;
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

    // An unchanged position does not imply an unchanged owner. Store this on the
    // actual player, so a respawn or a reconnect cannot inherit a stale visit.
    private ResourceKey<Level> visitedDimension;
    private ChunkPos visitedChunk;
    private int visitedOwner;
    private boolean revisit;

    /** Update subscriptions on movement and live territory changes, without loading chunks. */
    public void refreshVisit(final ServerPlayer player)
    {
        final ServerLevel world = player.serverLevel();
        final ChunkPos pos = player.chunkPosition();
        final boolean moved = visitedDimension != world.dimension() || !pos.equals(visitedChunk);
        // Also recover when tracking starts after a claim changed or a resolver was unavailable.
        if (!moved && !revisit && player.tickCount % 100 != 0) return;
        final LevelChunk chunk = WorldUtil.getLoadedChunk(world.getChunkSource(), pos.x, pos.z);
        if (chunk == null) return;

        final IColonyTagCapability claims = CapabilityHooks.findClaims(chunk);
        final int owner = claims == null ? 0 : claims.getOwningColony();
        final boolean changed = visitedDimension != world.dimension() || visitedOwner != owner;
        if (changed) leaveVisit(player);
        visitedChunk = pos;
        visitedDimension = world.dimension();
        visitedOwner = owner;
        revisit = false;
        if (owner == 0 || !player.isAlive()) return;

        final IColony colony = IColonyManager.getInstance().getColonyByWorld(owner, world);
        if (colony == null) return;
        if (!colony.getPackageManager().getCloseSubscribers().contains(player))
        {
            colony.addVisitingPlayer(player);
            colony.getPackageManager().addCloseSubscriber(player);
        }
        if (!moved && !changed) return;
        for (final Map.Entry<Integer, Set<BlockPos>> entry : claims.getAllClaimingBuildings().entrySet())
        {
            final IColony nearby = entry.getKey() == owner ? colony : IColonyManager.getInstance().getColonyByWorld(entry.getKey(), world);
            if (nearby == null) continue;
            for (final BlockPos anchor : entry.getValue())
            {
                final var building = nearby.getBuildingManager().getBuilding(anchor);
                if (building != null) building.onPlayerEnterNearby(player);
            }
        }
    }

    public void leaveVisit(final ServerPlayer player)
    {
        if (visitedOwner != 0 && visitedDimension != null)
        {
            final IColony previous = IColonyManager.getInstance().getColonyByDimension(visitedOwner, visitedDimension);
            if (previous != null)
            {
                previous.removeVisitingPlayer(player);
                previous.getPackageManager().removeCloseSubscriber(player);
            }
        }
        visitedDimension = null;
        visitedChunk = null;
        visitedOwner = 0;
        revisit = false;
    }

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
        if (key == visitedDimension && chunk.getPos().equals(visitedChunk)) revisit = true;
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
