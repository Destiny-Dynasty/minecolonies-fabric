package com.minecolonies.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.minecolonies.fabric.common.MinecraftForge;
import com.minecolonies.fabric.event.Event;
import com.minecolonies.fabric.event.entity.living.MobSpawnEvent;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.NaturalSpawner;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Emits the retained Forge position-check event at vanilla's spawn-rule gate. */
@Mixin(NaturalSpawner.class)
public abstract class NaturalSpawnerMixin
{
    @WrapOperation(
      method = {
        "isValidPositionForMob(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/Mob;D)Z",
        "spawnMobsForChunkGeneration(Lnet/minecraft/world/level/ServerLevelAccessor;Lnet/minecraft/core/Holder;Lnet/minecraft/world/level/ChunkPos;Lnet/minecraft/util/RandomSource;)V"
      },
      require = 2,
      at = @At(
        value = "INVOKE",
        target = "Lnet/minecraft/world/entity/Mob;checkSpawnRules(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/entity/MobSpawnType;)Z"))
    private static boolean minecolonies$onPositionCheck(final Mob mob, final LevelAccessor level,
      final MobSpawnType spawnType, final Operation<Boolean> original)
    {
        final MobSpawnEvent.PositionCheck event = new MobSpawnEvent.PositionCheck(
          mob, level, mob.getX(), mob.getY(), mob.getZ(), spawnType);
        if (MinecraftForge.EVENT_BUS.post(event) || event.getResult() == Event.Result.DENY)
        {
            return false;
        }
        // Architectury also hooks the chunk-generation rule. Delegate to the
        // composed operation so its spawn decision still runs for allowed mobs.
        return original.call(mob, level, spawnType);
    }
}
