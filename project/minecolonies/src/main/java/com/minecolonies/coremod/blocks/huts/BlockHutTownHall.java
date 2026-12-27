package com.minecolonies.coremod.blocks.huts;

import net.minecraft.resources.ResourceKey;
import java.util.Map;
import java.util.WeakHashMap;
import com.minecolonies.api.blocks.AbstractBlockHut;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.ModBuildings;
import com.minecolonies.api.colony.buildings.registry.BuildingEntry;
import com.minecolonies.api.util.InventoryUtils;
import com.minecolonies.api.util.MessageUtils;
import com.minecolonies.api.util.constant.Constants;
import com.minecolonies.api.util.constant.TranslationConstants;
import com.minecolonies.coremod.MineColonies;
import com.minecolonies.coremod.Network;
import com.minecolonies.coremod.network.messages.server.OpenTownHallWindowRequestMessage;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionHand;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.server.level.ServerLevel;
import com.minecolonies.fabric.inventory.InvWrapper;
import org.jetbrains.annotations.NotNull;

import static com.minecolonies.api.util.constant.TranslationConstants.TOWNHALL_BREAKING_DONE_MESSAGE;

import net.minecraft.world.level.block.state.BlockBehaviour.Properties;

import java.util.ArrayList;
import java.util.List;

/**
 * Hut for the town hall. Sets the working range for the town hall in the constructor
 */
public class BlockHutTownHall extends AbstractBlockHut<BlockHutTownHall>
{
    public BlockHutTownHall()
    {
        super(Properties.of().mapColor(MapColor.WOOD).sound(SoundType.WOOD).strength(HARDNESS, RESISTANCE));
    }

    // Blocks are singletons. Two different attackers (or two halls in different
    // dimensions) must never advance, interrupt or complete each other's siege.
    private static final class BreakProgress
    {
        final ResourceKey<Level> dimension;
        final BlockPos pos;
        final int requiredTicks;
        long lastTick;
        int ticks;

        BreakProgress(final Level level, final BlockPos pos, final int requiredTicks)
        {
            this.dimension = level.dimension();
            this.pos = pos.immutable();
            this.requiredTicks = requiredTicks;
            this.lastTick = level.getGameTime() - 1;
        }

        boolean matches(final Level level, final BlockPos target)
        {
            final long gap = level.getGameTime() - lastTick;
            return dimension == level.dimension() && pos.equals(target) && gap >= 0 && gap < 10;
        }
    }

    private final Map<Player, BreakProgress> attackers = new WeakHashMap<>();

    @Override
    public float getDestroyProgress(final BlockState state, @NotNull final Player player, @NotNull final BlockGetter blockReader, @NotNull final BlockPos pos)
    {
        final float base = super.getDestroyProgress(state, player, blockReader, pos);
        if (!MineColonies.getConfig().getServer().pvp_mode.get()) return base;
        if (player.level() instanceof ServerLevel level)
        {
            final var colony = IColonyManager.getInstance().getColonyByPosFromWorld(level, pos);
            if (colony != null && colony.getPermissions().getRank(player).isHostile())
            {
                BreakProgress progress = attackers.get(player);
                if (progress == null || !progress.matches(level, pos))
                {
                    progress = new BreakProgress(level, pos, Math.max(1, (int) Math.ceil(state.getDestroySpeed(level, pos) * 30.0)));
                    attackers.put(player, progress);
                    MessageUtils.format(TOWNHALL_BREAKING_DONE_MESSAGE, player.getName(), 100).sendTo(colony).forAllPlayers();
                }
                if (progress.lastTick != level.getGameTime() && progress.ticks < progress.requiredTicks)
                {
                    progress.lastTick = level.getGameTime();
                    final int previous = progress.ticks * 100 / progress.requiredTicks;
                    final int current = ++progress.ticks * 100 / progress.requiredTicks;
                    final int milestone = current >= 90 ? 90 : current / 25 * 25;
                    if (previous < milestone)
                    {
                        MessageUtils.format(TOWNHALL_BREAKING_DONE_MESSAGE, player.getName(), milestone).sendTo(colony).forAllPlayers();
                    }
                }
                else
                {
                    progress.lastTick = level.getGameTime();
                }
            }
        }
        return base / 12;
    }

    public boolean hasCompletedBreak(final Player player, final BlockPos pos)
    {
        final BreakProgress progress = attackers.get(player);
        return progress != null && progress.matches(player.level(), pos) && progress.ticks >= progress.requiredTicks;
    }

    @Override
    public List<MutableComponent> getRequirements(final Level level, final BlockPos pos, final Player player)
    {
        final List<MutableComponent> requirements = new ArrayList<>();
        if (InventoryUtils.findFirstSlotInItemHandlerWith(new InvWrapper(player.getInventory()), this) == -1)
        {
            requirements.add(Component.translatable("com.minecolonies.coremod.hut.cost", Component.translatable("block." + Constants.MOD_ID + "." + getHutName())).setStyle((Style.EMPTY).withColor(
              ChatFormatting.RED)));
        }

        return requirements;
    }



    @NotNull
    @Override
    public String getHutName()
    {
        return "blockhuttownhall";
    }

    @Override
    public BuildingEntry getBuildingEntry()
    {
        return ModBuildings.townHall.get();
    }

    /**
     * Choose a different gui when no colony view, for colony overview and creation/deletion
     *
     * @param state   the blockstate.
     * @param worldIn the world.
     * @param pos     the position.
     * @param player  the player.
     * @param hand    the hand.
     * @param ray     the raytraceresult.
     * @return the result type.
     */
    @NotNull
    @Override
    public InteractionResult use(
      final BlockState state,
      final Level worldIn,
      final BlockPos pos,
      final Player player,
      final InteractionHand hand,
      final BlockHitResult ray)
    {
       /*
        If the world is client, open the gui of the building
         */
        if (worldIn.isClientSide)
        {
            Network.getNetwork().sendToServer(new OpenTownHallWindowRequestMessage(pos, player.isShiftKeyDown()));
        }
        return InteractionResult.SUCCESS;
    }
}
