package com.minecolonies.fabric.mixin;

import com.minecolonies.coremod.util.ChunkClaimBatch;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayer.class)
public abstract class ServerPlayerClaimsMixin implements ChunkClaimBatch.Holder
{
    @Unique
    private final ChunkClaimBatch minecolonies$pendingClaims = new ChunkClaimBatch();

    @Override
    public ChunkClaimBatch minecolonies$claims()
    {
        return minecolonies$pendingClaims;
    }

    @Inject(method = "untrackChunk", at = @At("HEAD"))
    private void minecolonies$untrackClaims(final ChunkPos pos, final CallbackInfo ci)
    {
        minecolonies$pendingClaims.untracked(pos);
    }
}
