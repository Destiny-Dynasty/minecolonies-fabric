package com.minecolonies.coremod.network.messages.client;

import com.minecolonies.api.colony.IColonyTagCapability;
import com.minecolonies.api.network.IMessage;
import com.minecolonies.fabric.capability.CapabilityHooks;
import net.minecraft.server.level.ServerLevel;
import com.minecolonies.coremod.util.ChunkCapData;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import com.minecolonies.fabric.LogicalSide;
import com.minecolonies.fabric.network.NetworkEvent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import com.minecolonies.fabric.network.ClientMessageBridge;
import java.util.ArrayList;
import java.util.List;

/**
 * Update the ChunkCapability with a colony.
 */
public class UpdateChunkRangeCapabilityMessage implements IMessage
{
    /**
     * The colonies tags to send over.
     */
    private final List<ChunkCapData> caps = new ArrayList<>();

    /**
     * Empty constructor used when registering the
     */
    public UpdateChunkRangeCapabilityMessage()
    {
        super();
    }

    /**
     * Create a message to update the chunk cap on the client side.
     *
     * @param world       the world.
     * @param xC          the x pos.
     * @param zC          the z pos.
     * @param range       the range.
     * @param checkLoaded are we checking for loaded?
     */
    public UpdateChunkRangeCapabilityMessage(@NotNull final Level world, final int xC, final int zC, final int range, boolean checkLoaded)
    {
        for (int x = -range; x <= range; x++)
        {
            for (int z = -range; z <= range; z++)
            {
                final int chunkX = xC + x;
                final int chunkZ = zC + z;
                final LevelChunk chunk = checkLoaded ? world.getChunkSource().getChunkNow(chunkX, chunkZ) : world.getChunk(chunkX, chunkZ);
                // The player's own loaded chunk used to be sent twice (range then individual).
                if (chunk == null || checkLoaded && (x != 0 || z != 0) && world instanceof ServerLevel level
                  && !level.isPositionEntityTicking(chunk.getPos().getWorldPosition()))
                {
                    continue;
                }
                addChunk(chunk);
            }
        }
    }

    public void addChunk(final LevelChunk chunk)
    {
        final int x = chunk.getPos().x;
        final int z = chunk.getPos().z;
        final IColonyTagCapability cap = CapabilityHooks.findClaims(chunk);
        caps.add(cap == null ? new ChunkCapData(x, z, 0, List.of())
          : new ChunkCapData(x, z, cap.getOwningColony(), cap.getStaticClaimColonies()));
    }

    @Override
    public void fromBytes(@NotNull final FriendlyByteBuf buf)
    {
        final int size = buf.readInt();
        if (size < 0 || size > buf.readableBytes() / (4 * Integer.BYTES)) throw new IllegalArgumentException("Invalid chunk count " + size);
        for (int i = 0; i < size; i++)
        {
            caps.add(ChunkCapData.fromBytes(buf));
        }
    }

    @Override
    public void toBytes(@NotNull final FriendlyByteBuf buf)
    {
        buf.writeInt(caps.size());
        for (final ChunkCapData c : caps)
        {
            c.toBytes(buf);
        }
    }

    @Nullable
    @Override
    public LogicalSide getExecutionSide()
    {
        return LogicalSide.CLIENT;
    }

    @Override
    public void onExecute(final NetworkEvent.Context ctxIn, final boolean isLogicalServer)
    {
        final ClientMessageBridge client = ClientMessageBridge.get();
        if (client != null)
        {
            client.handleUpdateChunkRangeCapabilityMessage(caps);
        }
    }
}
