package com.minecolonies.fabric.mixin;

import com.minecolonies.coremod.util.ChunkClaimBatch;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.chunk.LevelChunk;
import org.apache.commons.lang3.mutable.MutableObject;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChunkMap.class)
public abstract class ChunkMapTrackingMixin
{
    @Inject(method = "playerLoadedChunk", at = @At("TAIL"))
    private void minecolonies$trackClaims(final ServerPlayer player, final MutableObject<ClientboundLevelChunkWithLightPacket> packet,
        final LevelChunk chunk, final CallbackInfo ci)
    {
        ChunkClaimBatch.of(player).tracked(chunk);
    }
}
