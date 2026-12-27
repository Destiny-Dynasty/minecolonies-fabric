package com.minecolonies.coremod.placementhandlers.main;

import net.minecraft.world.item.Item;
import com.minecolonies.api.util.WorldUtil;
import com.minecolonies.coremod.items.ItemSupplyCampDeployer;
import com.minecolonies.coremod.items.ItemSupplyChestDeployer;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.placement.StructurePlacementUtils;
import com.ldtteam.structurize.storage.ISurvivalBlueprintHandler;
import com.ldtteam.structurize.storage.StructurePacks;
import com.ldtteam.structurize.util.PlacementSettings;
import com.minecolonies.api.advancements.AdvancementTriggers;
import com.minecolonies.api.items.ModItems;
import com.minecolonies.api.util.InventoryUtils;
import com.minecolonies.api.util.ItemStackUtils;
import com.minecolonies.api.util.MessageUtils;
import com.minecolonies.api.util.SoundUtils;
import com.minecolonies.coremod.MineColonies;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import com.minecolonies.fabric.dist.Dist;
import com.minecolonies.fabric.dist.OnlyIn;
import com.minecolonies.fabric.inventory.InvWrapper;


import static com.minecolonies.api.util.constant.Constants.*;
import static com.minecolonies.api.util.constant.TranslationConstants.*;
import static com.minecolonies.api.util.constant.translation.ProgressTranslationConstants.PROGRESS_SUPPLY_CHEST_PLACED;

public class SuppliesHandler implements ISurvivalBlueprintHandler
{
    public static final String ID = MOD_ID + ":supplies";

    @Override
    public String getId()
    {
        return ID;
    }

    @Override
    public Component getDisplayName()
    {
        // this should never actually be visible
        return Component.translatable("com.minecolonies.coremod.supplies.placement");
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public boolean canHandle(final Blueprint blueprint, final Level clientLevel, final Player player, final BlockPos blockPos, final PlacementSettings placementSettings)
    {
        return false;
    }

    @Override
    public void handle(
            final Blueprint blueprint,
            final String packName,
            final String blueprintPath,
            final boolean clientPack,
            final Level world,
            final Player playerArg,
            final BlockPos blockPos,
            final PlacementSettings placementSettings)
    {
        if (clientPack || !StructurePacks.hasPack(packName))
        {
            MessageUtils.format(NO_CUSTOM_CAMPS).sendTo(playerArg);
            SoundUtils.playErrorSound(playerArg, playerArg.blockPosition());
            return;
        }

        if (!(playerArg instanceof ServerPlayer player) || player.level() != world || blueprint == null) return;
        if (!MineColonies.getConfig().getServer().allowOtherDimColonies.get() && !WorldUtil.isOverworldType(world))
        {
            MessageUtils.format(CANT_PLACE_COLONY_IN_OTHER_DIM).sendTo(player);
            return;
        }
        final Item required = SupplyBlueprint.requiredItem(blueprintPath);
        if (required == null || !blueprintPath.replace('\\', '/').endsWith("/" + blueprint.getFileName() + ".blueprint"))
        {
            MessageUtils.format(NO_CUSTOM_CAMPS).sendTo(player);
            return;
        }
        final boolean instant = player.getMainHandItem().is(required) && isFreeInstantPlacementMH(player);
        if (player.getStats().getValue(Stats.ITEM_USED.get(ModItems.supplyChest)) > 0 && !MineColonies.getConfig().getServer().allowInfiniteSupplyChests.get()
              && !instant && !player.isCreative())
        {
            MessageUtils.format(WARNING_SUPPLY_CHEST_ALREADY_PLACED).sendTo(player);
            SoundUtils.playErrorSound(player, player.blockPosition());
            return;
        }

        final int slot = instant ? player.getInventory().selected :
          InventoryUtils.findFirstSlotInItemHandlerNotEmptyWith(new InvWrapper(player.getInventory()), stack -> stack.is(required));
        if (slot != -1)
        {
            blueprint.rotateWithMirror(placementSettings.rotation, placementSettings.mirror, world);
            final BlockPos origin = blockPos.subtract(blueprint.getPrimaryBlockOffset());
            final BlockPos end = origin.offset(blueprint.getSizeX() - 1, blueprint.getSizeY() - 1, blueprint.getSizeZ() - 1);
            if (!world.isInWorldBounds(origin) || !world.isInWorldBounds(end) || !world.hasChunksAt(origin, end)
              || !(required == ModItems.supplyCamp
                ? ItemSupplyCampDeployer.canCampBePlaced(world, blockPos, null, player, blueprint)
                : ItemSupplyChestDeployer.canShipBePlaced(world, blockPos, blueprint, null, player)))
            {
                MessageUtils.format(WARNING_SUPPLY_BUILDING_BAD_BLOCKS).sendTo(player);
                return;
            }
            if (player.getInventory().removeItem(slot, 1).isEmpty()) return;
            if (player.getStats().getValue(Stats.ITEM_USED.get(ModItems.supplyChest)) < 1)
            {
                MessageUtils.format(PROGRESS_SUPPLY_CHEST_PLACED).sendTo(player);
                player.awardStat(Stats.ITEM_USED.get(ModItems.supplyChest), 1);
                AdvancementTriggers.PLACE_SUPPLY.trigger(player);
            }

            SoundUtils.playSuccessSound(player, player.blockPosition());

            StructurePlacementUtils.loadAndPlaceStructureWithRotation(player.level(), blueprint,
                    blockPos, placementSettings.getRotation(), placementSettings.getMirror(), true, player);
        }
        else
        {
            MessageUtils.format(WARNING_REMOVING_SUPPLY_CHEST).sendTo(player);
        }
    }

    /**
     * Whether the itemstack used allows a free placement.
     *
     * @param playerEntity the player to check
     * @return whether the itemstack used allows a free placement.
     */
    private boolean isFreeInstantPlacementMH(ServerPlayer playerEntity)
    {
        final ItemStack mhItem = playerEntity.getMainHandItem();
        return !ItemStackUtils.isEmpty(mhItem) && mhItem.getTag() != null && mhItem.getTag().getString(PLACEMENT_NBT).equals(INSTANT_PLACEMENT);
    }
}
