package com.minecolonies.fabric.mixin;

import com.minecolonies.coremod.event.capabilityproviders.MinecoloniesChunkCapabilityProvider;
import com.minecolonies.fabric.capability.ChunkClaimAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Storage only. No vanilla method interception or global chunk registry. */
@Mixin(LevelChunk.class)
public abstract class LevelChunkMixin implements ChunkClaimAccess
{
    @Unique
    private volatile MinecoloniesChunkCapabilityProvider minecolonies$claims;

    @Override
    @Nullable
    public MinecoloniesChunkCapabilityProvider minecolonies$getClaims(final boolean create)
    {
        MinecoloniesChunkCapabilityProvider claims = minecolonies$claims;
        if (claims == null && create)
        {
            synchronized (this)
            {
                claims = minecolonies$claims;
                if (claims == null)
                {
                    minecolonies$claims = claims = new MinecoloniesChunkCapabilityProvider();
                }
            }
        }
        return claims;
    }
}
