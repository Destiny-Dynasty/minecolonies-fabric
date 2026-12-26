package com.minecolonies.fabric.mixin;

import com.minecolonies.coremod.entity.DruidPotionEntity;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ThrownPotion;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/** ThrownPotion.applySplash is private in vanilla, so a subclass method alone is never called. */
@Mixin(ThrownPotion.class)
public abstract class ThrownPotionMixin
{
    @Inject(method = "applySplash(Ljava/util/List;Lnet/minecraft/world/entity/Entity;)V", at = @At("HEAD"), cancellable = true)
    private void minecolonies$filterDruidSplash(final List<MobEffectInstance> effects, @Nullable final Entity hit, final CallbackInfo info)
    {
        if ((Object) this instanceof DruidPotionEntity druidPotion)
        {
            druidPotion.applySplash(effects, hit);
            info.cancel();
        }
    }
}
