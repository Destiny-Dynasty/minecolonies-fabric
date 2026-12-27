package com.minecolonies.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.minecolonies.coremod.event.QuestObjectiveEventHandler;
import com.minecolonies.fabric.lifecycle.FabricGameplayHooks;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Right clicks may open a container or fail placement. Only a successful placement counts for a quest. */
@Mixin(BlockItem.class)
public abstract class BlockItemPlacementMixin
{
    @WrapOperation(method = "place", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/world/item/BlockItem;placeBlock(Lnet/minecraft/world/item/context/BlockPlaceContext;Lnet/minecraft/world/level/block/state/BlockState;)Z"))
    private boolean minecolonies$place(final BlockItem item, final BlockPlaceContext context, final BlockState state, final Operation<Boolean> original)
    {
        final var level = context.getLevel();
        final var player = context.getPlayer();
        if (level.isClientSide || player == null) return original.call(item, context, state);

        final var pos = context.getClickedPos().immutable();
        if (!FabricGameplayHooks.allowsPlacement(level, player, pos, state)) return false;
        if (!original.call(item, context, state)) return false;
        if (level.getBlockState(pos).is(state.getBlock())) QuestObjectiveEventHandler.onBlockPlaced(state.getBlock(), player);
        return true;
    }
}
