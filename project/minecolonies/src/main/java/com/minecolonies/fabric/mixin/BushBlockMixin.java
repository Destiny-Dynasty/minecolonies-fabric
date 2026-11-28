package com.minecolonies.fabric.mixin;

import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.items.ModTags;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Let the florist's tagged plants survive neighbor updates on their growing medium. */
@Mixin(BushBlock.class)
public abstract class BushBlockMixin
{
    @Inject(method = "mayPlaceOn", at = @At("HEAD"), cancellable = true)
    private void minecolonies$allowFloristSoil(final BlockState soil, final BlockGetter level, final BlockPos pos,
      final CallbackInfoReturnable<Boolean> result)
    {
        if (soil.is(ModBlocks.blockCompostedDirt) && ((Block) (Object) this).asItem().builtInRegistryHolder().is(ModTags.floristFlowers))
        {
            result.setReturnValue(true);
        }
    }
}
