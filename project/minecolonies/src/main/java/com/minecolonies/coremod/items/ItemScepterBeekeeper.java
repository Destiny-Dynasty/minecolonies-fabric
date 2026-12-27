package com.minecolonies.coremod.items;

import com.minecolonies.api.colony.permissions.Action;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.IColonyView;
import com.minecolonies.api.items.IBlockOverlayItem;
import com.minecolonies.api.util.BlockPosUtil;
import com.minecolonies.api.util.MessageUtils;
import com.minecolonies.api.util.SoundUtils;
import com.minecolonies.coremod.Network;
import com.minecolonies.coremod.colony.buildings.workerbuildings.BuildingBeekeeper;
import com.minecolonies.coremod.network.messages.client.colony.ColonyViewBuildingViewMessage;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static com.minecolonies.api.util.constant.NbtTagConstants.TAG_ID;
import static com.minecolonies.api.util.constant.NbtTagConstants.TAG_POS;
import static com.minecolonies.api.util.constant.translation.ToolTranslationConstants.*;

/**
 * Beekeeper Scepter Item class. Used to give tasks to Beekeeper.
 */
public class ItemScepterBeekeeper extends AbstractItemMinecolonies implements IBlockOverlayItem
{
    private static final int RED_OVERLAY = 0xFFFF0000;
    private static final int YELLOW_OVERLAY = 0xFFFFFF00;

    /**
     * BeekeeperScepter constructor. Sets max stack to 1, like other tools.
     *
     * @param properties the properties.
     */
    public ItemScepterBeekeeper(final Properties properties)
    {
        super("scepterbeekeeper", properties.stacksTo(1));
    }

    @Override
    public InteractionResult useOn(final UseOnContext useContext)
    {
        final BlockPos pos = useContext.getClickedPos();
        if (useContext.getLevel().isClientSide) return InteractionResult.SUCCESS;
        if (!(useContext.getPlayer() instanceof ServerPlayer player)) return InteractionResult.FAIL;

        final ItemStack scepter = useContext.getItemInHand();
        final CompoundTag compound = scepter.getTag();
        if (compound == null || !compound.contains(TAG_ID) || !compound.contains(TAG_POS)) return InteractionResult.FAIL;
        final IColony colony = IColonyManager.getInstance().getColonyByWorld(compound.getInt(TAG_ID), useContext.getLevel());
        if (colony == null || !colony.getPermissions().hasPermission(player, Action.MANAGE_HUTS)
          || !(colony.getBuildingManager().getBuilding(BlockPosUtil.read(compound, TAG_POS)) instanceof BuildingBeekeeper building))
        {
            return InteractionResult.FAIL;
        }

        if (!(useContext.getLevel().getBlockState(pos).getBlock() instanceof BeehiveBlock))
        {
            player.setItemInHand(useContext.getHand(), ItemStack.EMPTY);
            return InteractionResult.CONSUME;
        }
        if (building.getHives().contains(pos))
        {
            building.removeHive(pos);
            MessageUtils.format(TOOL_BEEHIVE_SCEPTER_REMOVE_HIVE).sendTo(player);
            SoundUtils.playSoundForPlayer(player, SoundEvents.NOTE_BLOCK_BELL.value(), (float) SoundUtils.VOLUME * 2, 0.5f);
        }
        else
        {
            if (building.getHives().size() < building.getMaximumHives())
            {
                building.addHive(pos);
                MessageUtils.format(TOOL_BEEHIVE_SCEPTER_ADD_HIVE).sendTo(player);
                SoundUtils.playSuccessSound(player, player.blockPosition());
            }
            if (building.getHives().size() >= building.getMaximumHives())
            {
                MessageUtils.format(TOOL_BEEHIVE_SCEPTER_MAX_HIVES).sendTo(player);
                player.setItemInHand(useContext.getHand(), ItemStack.EMPTY);
            }
        }
        Network.getNetwork().sendToPlayer(new ColonyViewBuildingViewMessage(building), player);
        return InteractionResult.CONSUME;
    }

    @NotNull
    @Override
    public List<OverlayBox> getOverlayBoxes(@NotNull final Level world, @NotNull final Player player, @NotNull ItemStack stack)
    {
        final CompoundTag compound = stack.getOrCreateTag();
        final IColonyView colony = IColonyManager.getInstance().getColonyView(compound.getInt(TAG_ID), world.dimension());
        final BlockPos pos = BlockPosUtil.read(compound, TAG_POS);

        if (colony != null && colony.getBuilding(pos) instanceof final BuildingBeekeeper.View hut)
        {
            final List<OverlayBox> overlays = new ArrayList<>();

            overlays.add(new OverlayBox(new AABB(pos), RED_OVERLAY, 0.02f, true));

            for (final BlockPos hive : hut.getHives())
            {
                overlays.add(new OverlayBox(new AABB(hive), YELLOW_OVERLAY, 0.04f, true));
            }

            return overlays;
        }

        return Collections.emptyList();
    }
}
