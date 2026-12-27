package com.minecolonies.coremod.items;

import java.util.HashSet;
import java.util.UUID;
import java.util.Set;
import com.minecolonies.coremod.util.TeleportHelper;
import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.tileentities.TileEntityColonyBuilding;
import com.minecolonies.api.util.BlockPosUtil;
import com.minecolonies.api.util.MessageUtils;
import com.minecolonies.api.util.SoundUtils;
import com.minecolonies.coremod.Network;
import com.minecolonies.coremod.colony.buildings.AbstractBuildingGuards;
import com.minecolonies.coremod.colony.buildings.modules.settings.GuardFollowModeSetting;
import com.minecolonies.coremod.colony.jobs.AbstractJobGuard;
import com.minecolonies.coremod.network.messages.client.VanillaParticleMessage;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.horse.Llama;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.InteractionResult;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.core.BlockPos;

import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;

import org.jetbrains.annotations.Nullable;
import java.util.ArrayList;
import java.util.List;

import static com.minecolonies.api.util.constant.Constants.TICKS_SECOND;
import static com.minecolonies.api.util.constant.translation.ToolTranslationConstants.TOOL_GUARD_SCROLL_NO_GUARD_BUILDING;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

/**
 * Magic scroll which summons guards to the users aid, with a limited duration. Only works within the same world as the colony.
 */
public class ItemScrollGuardHelp extends AbstractItemScroll
{
    /**
     * Sets the name, creative tab, and registers the item.
     *
     * @param properties the properties.
     */
    public ItemScrollGuardHelp(final Properties properties)
    {
        super("scroll_guard_help", properties);
    }

    @Override
    protected ItemStack onItemUseSuccess(
      final ItemStack itemStack, final Level world, final ServerPlayer player)
    {
        final IColony colony = getColony(itemStack);
        final BlockPos buildingPos = BlockPosUtil.read(itemStack.getTag(), TAG_BUILDING_POS);
        final IBuilding building = colony.getBuildingManager().getBuilding(buildingPos);
        if (!(building instanceof AbstractBuildingGuards tower))
        {
            MessageUtils.format(TOOL_GUARD_SCROLL_NO_GUARD_BUILDING).sendTo(player);
            return itemStack;
        }

        final List<ICitizenData> guards = new ArrayList<>(building.getAssignedCitizenSnapshot());

        if (world.random.nextInt(10) == 0 || colony.getWorld() != world)
        {
            // Fail
            final Llama entity = EntityType.LLAMA.create(world);
            if (entity == null) return itemStack;
            itemStack.shrink(1);
            entity.setPos(player.getX(), player.getY(), player.getZ());
            world.addFreshEntity(entity);

            player.displayClientMessage(Component.translatable("minecolonies.scroll.failed" + (world.random.nextInt(FAIL_RESPONSES_TOTAL) + 1)).setStyle(Style.EMPTY.withColor(
              ChatFormatting.GOLD)), true);

            SoundUtils.playSoundForPlayer(player, SoundEvents.EVOKER_CAST_SPELL, 0.5f, 1.0f);
            return itemStack;
        }
        else
        {
            final Set<UUID> summoned = new HashSet<>();
            for (final ICitizenData citizenData : guards)
            {
                final AbstractJobGuard<?> job = citizenData.getJob(AbstractJobGuard.class);
                if (job == null || job.getWorkerAI() != null && !job.getWorkerAI().hasTool()) continue;
                final var guard = citizenData.getEntity().orElse(null);
                if (guard != null)
                {
                    if (!guard.isAlive() || guard.level() != world || guard.getCitizenDiseaseHandler().isSick()
                          || !TeleportHelper.teleportCitizen(guard, world, player.blockPosition())) continue;
                }
                else
                {
                    colony.getCitizenManager().spawnOrCreateCivilian(citizenData, world, player.blockPosition(), true);
                }
                final var deployed = citizenData.getEntity().orElse(null);
                if (deployed == null || !deployed.isAlive() || deployed.level() != world || !deployed.blockPosition().closerThan(player.blockPosition(), 16)) continue;
                citizenData.setNextRespawnPosition(buildingPos);
                citizenData.setSaturation(100);
                summoned.add(deployed.getUUID());
            }

            if (summoned.isEmpty()) return itemStack;
            itemStack.shrink(1);
            tower.beginTemporaryFollow(player, summoned, world.getGameTime() + TICKS_SECOND * 900L);
            final GuardFollowModeSetting grouping = tower.getSetting(AbstractBuildingGuards.FOLLOW_MODE);
            if (grouping.getValue().equals(GuardFollowModeSetting.LOOSE)) grouping.trigger();
            colony.getPackageManager().addCloseSubscriber(player);
            SoundUtils.playSoundForPlayer(player, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.3f, 1.0f);
        }


        return itemStack;
    }

    @Override
    protected boolean needsColony()
    {
        return true;
    }

    @Override
    @NotNull
    public InteractionResult useOn(UseOnContext ctx)
    {
        final InteractionResult result = super.useOn(ctx);

        if (ctx.getLevel().isClientSide)
        {
            return result;
        }

        final BlockEntity te = ctx.getLevel().getBlockEntity(ctx.getClickedPos());
        if (te instanceof TileEntityColonyBuilding && ctx.getPlayer() != null)
        {
            final IBuilding building = ((TileEntityColonyBuilding) te).getColony().getBuildingManager().getBuilding(ctx.getClickedPos());
            if (!(building instanceof AbstractBuildingGuards))
            {
                MessageUtils.format(TOOL_GUARD_SCROLL_NO_GUARD_BUILDING).sendTo(ctx.getPlayer());
            }
        }

        return result;
    }

    @Override
    public void onUseTick(Level worldIn, LivingEntity entity, ItemStack stack, int count)
    {
        if (!worldIn.isClientSide && worldIn.getGameTime() % 5 == 0)
        {
            Network.getNetwork()
              .sendToTrackingEntity(new VanillaParticleMessage(entity.getX(), entity.getY(), entity.getZ(), ParticleTypes.ENCHANT),
                entity);
            Network.getNetwork()
              .sendToPlayer(new VanillaParticleMessage(entity.getX(), entity.getY(), entity.getZ(), ParticleTypes.ENCHANT),
                (ServerPlayer) entity);
        }
    }

    @Override
    public void appendHoverText(
      @NotNull final ItemStack stack, @Nullable final Level worldIn, @NotNull final List<Component> tooltip, @NotNull final TooltipFlag flagIn)
    {
        final MutableComponent guiHint = Component.translatable("item.minecolonies.scroll_guard_help.tip");
        guiHint.setStyle(Style.EMPTY.withColor(ChatFormatting.DARK_GREEN));
        tooltip.add(guiHint);

        String colonyDesc = Component.translatable("item.minecolonies.scroll.colony.none").getString();

        final IColony colony = getColonyView(stack);
        if (colony != null)
        {
            colonyDesc = colony.getName();
        }

        final MutableComponent guiHint2 = Component.translatable("item.minecolonies.scroll.colony.tip", colonyDesc);
        guiHint2.setStyle(Style.EMPTY.withColor(ChatFormatting.GOLD));
        tooltip.add(guiHint2);
    }
}
