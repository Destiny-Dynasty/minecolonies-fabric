package com.minecolonies.fabric.capability;

import com.minecolonies.coremod.event.capabilityproviders.MinecoloniesChunkCapabilityProvider;
import org.jetbrains.annotations.Nullable;

/** Claims live exactly as long as their LevelChunk. Reads of untouched chunks need no provider. */
public interface ChunkClaimAccess
{
    @Nullable
    MinecoloniesChunkCapabilityProvider minecolonies$getClaims(boolean create);
}
