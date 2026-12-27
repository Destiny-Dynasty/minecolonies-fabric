package com.minecolonies.fabric.mixin;

import com.minecolonies.api.entity.citizen.AbstractEntityCitizen;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Section unloading calls the final setRemoved directly, bypassing overrides of Entity.remove. */
@Mixin(Entity.class)
public abstract class EntityRemovalMixin
{
    @Inject(method = "setRemoved", at = @At("HEAD"))
    private void minecolonies$detachResident(final Entity.RemovalReason reason, final CallbackInfo callback)
    {
        if ((Object) this instanceof AbstractEntityCitizen citizen && !citizen.level().isClientSide)
        {
            citizen.getCitizenColonyHandler().onCitizenRemoved();
        }
    }
}
