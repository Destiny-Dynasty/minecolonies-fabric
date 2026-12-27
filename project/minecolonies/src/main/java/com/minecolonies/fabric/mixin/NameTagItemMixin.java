package com.minecolonies.fabric.mixin;

import com.minecolonies.coremod.entity.citizen.EntityCitizen;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.NameTagItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(NameTagItem.class)
public abstract class NameTagItemMixin
{
    @Inject(method = "interactLivingEntity", cancellable = true,
      at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;setCustomName(Lnet/minecraft/network/chat/Component;)V"))
    private void minecolonies$validateName(final ItemStack tag, final Player player, final LivingEntity target,
      final InteractionHand hand, final CallbackInfoReturnable<InteractionResult> callback)
    {
        if (target instanceof EntityCitizen citizen && !target.level().isClientSide && !citizen.applyNameTag(player, tag.getHoverName()))
        {
            // Consume the interaction once, leaving the stack and the original name untouched.
            callback.setReturnValue(InteractionResult.CONSUME);
        }
    }
}
