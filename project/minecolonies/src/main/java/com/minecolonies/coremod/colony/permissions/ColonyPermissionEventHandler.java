package com.minecolonies.coremod.colony.permissions;

import java.util.WeakHashMap;
import net.minecraft.server.level.ServerLevel;
import com.minecolonies.fabric.capability.CapabilityHooks;
import com.minecolonies.api.util.WorldUtil;
import com.ldtteam.structurize.items.ItemScanTool;
import com.minecolonies.api.blocks.AbstractBlockHut;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.permissions.Action;
import com.minecolonies.api.colony.permissions.Explosions;
import com.minecolonies.api.colony.permissions.PermissionEvent;
import com.minecolonies.api.entity.citizen.AbstractEntityCitizen;
import com.minecolonies.api.items.ModTags;
import com.minecolonies.api.util.EntityUtils;
import com.minecolonies.api.util.ItemStackUtils;
import com.minecolonies.api.util.MessageUtils;
import com.minecolonies.api.util.constant.Constants;
import com.minecolonies.coremod.MineColonies;
import com.minecolonies.coremod.blocks.BlockDecorationController;
import com.minecolonies.coremod.blocks.huts.BlockHutTownHall;
import com.minecolonies.coremod.colony.Colony;
import com.minecolonies.coremod.colony.jobs.AbstractJobGuard;
import com.minecolonies.coremod.entity.citizen.EntityCitizen;
import net.minecraft.world.level.block.AirBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.animal.horse.Llama;
import net.minecraft.world.entity.player.Player;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PotionItem;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.Level;
import com.minecolonies.fabric.common.util.FakePlayer;
import com.minecolonies.fabric.event.entity.item.ItemTossEvent;
import com.minecolonies.fabric.event.entity.living.LivingHurtEvent;
import com.minecolonies.fabric.event.entity.player.*;
import com.minecolonies.fabric.event.level.BlockEvent;
import com.minecolonies.fabric.event.level.ExplosionEvent;
import com.minecolonies.fabric.event.Event;
import com.minecolonies.fabric.event.SubscribeEvent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

import static com.minecolonies.api.util.constant.TranslationConstants.PERMISSION_DENIED;

/**
 * This class handles all permission checks on events and cancels them if needed.
 */
public class ColonyPermissionEventHandler
{
    /**
     * The colony involved in this permission-check event
     */
    private final Colony colony;

    /**
     * The last time the player was notified about not having permission.
     */
    private final Map<Player, Long> lastPlayerNotificationTick = new WeakHashMap<>();

    /**
     * Create this EventHandler.
     *
     * @param colony the colony to check on.
     */
    public ColonyPermissionEventHandler(final Colony colony)
    {
        this.colony = colony;
    }

    /**
     * One listener per event type. Read the actual loaded claim once, not every
     * colony in every dimension. Never generate a chunk while resolving an event.
     */
    @Nullable
    private static ColonyPermissionEventHandler owner(final LevelAccessor world, final BlockPos pos)
    {
        if (!(world instanceof ServerLevel level)) return null;
        final var chunk = WorldUtil.getLoadedChunk(level.getChunkSource(), pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk == null) return null;
        final int id = CapabilityHooks.getOwningColony(chunk);
        return id == 0 ? null : handler(level, id);
    }

    @Nullable
    private static ColonyPermissionEventHandler handler(final Level level, final int id)
    {
        return IColonyManager.getInstance().getColonyByWorld(id, level) instanceof Colony target
          && target.getWorld() == level ? target.getEventHandler() : null;
    }

    @SubscribeEvent
    public static void on(final BlockEvent.EntityPlaceEvent event)
    {
        if (!MineColonies.getConfig().getServer().enableColonyProtection.get() || event.getPlayer() == null) return;
        final var owner = owner(event.getLevel(), event.getPos());
        if (owner == null) return;
        final var player = EntityUtils.getPlayerOfFakePlayer(event.getPlayer(), event.getPlayer().level());
        final Action action = event.getPlacedBlock().getBlock() instanceof AbstractBlockHut<?> ? Action.PLACE_HUTS : Action.PLACE_BLOCKS;
        if (!owner.colony.getPermissions().hasPermission(player, action))
        {
            owner.cancelEvent(event, player, owner.colony, action, event.getPos());
        }
    }

    /**
     * Cancel an event and record the denial details in the colony's town hall.
     *
     * @param event  the event to cancel
     * @param entity the player whose action was denied
     * @param colony the colony where the event took place
     * @param action the action which was denied
     * @param pos    the location of the action which was denied
     */
    private void cancelEvent(final Event event, @Nullable final Entity entity, final Colony colony, final Action action, final BlockPos pos)
    {
        event.setResult(Event.Result.DENY);
        if (event.isCancelable())
        {
            event.setCanceled(true);
            if (entity == null)
            {
                if (colony.hasTownHall())
                {
                    colony.getBuildingManager().getTownHall().addPermissionEvent(new PermissionEvent(null, "-", action, pos));
                }
                return;
            }
            if (colony.hasTownHall())
            {
                colony.getBuildingManager().getTownHall().addPermissionEvent(new PermissionEvent(entity.getUUID(), entity.getName().getString(), action, pos));
            }


            if (!(entity instanceof Player player) || player instanceof FakePlayer) return;
            final long worldTime = player.level().getGameTime();
            final Long last = lastPlayerNotificationTick.get(player);
            if (last == null || worldTime - last > (long) Constants.TICKS_SECOND * MineColonies.getConfig().getServer().secondsBetweenPermissionMessages.get())
            {
                MessageUtils.format(PERMISSION_DENIED).sendTo(player);
                lastPlayerNotificationTick.put(player, worldTime);
            }
        }
    }

    /**
     * BlockEvent.BreakEvent handler.
     *
     * @param event BlockEvent.BreakEvent
     */
    @SubscribeEvent
    public static void on(final BlockEvent.BreakEvent event)
    {
        final var owner = owner(event.getLevel(), event.getPos());
        if (owner != null) owner.checkBreak(event);
    }

    private void checkBreak(final BlockEvent.BreakEvent event)
    {
        if (!MineColonies.getConfig().getServer().enableColonyProtection.get()) return;

        final var player = event.getPlayer();
        final Block block = event.getState().getBlock();
        if (block instanceof BlockHutTownHall hall && !player.isCreative() && MineColonies.getConfig().getServer().pvp_mode.get()
            && colony.getPermissions().getRank(player).isHostile() && !hall.hasCompletedBreak(player, event.getPos()))
        {
            cancelEvent(event, player, colony, Action.BREAK_HUTS, event.getPos());
            return;
        }
        final Action required = block instanceof AbstractBlockHut<?> || block instanceof BlockDecorationController
          ? Action.BREAK_HUTS : Action.BREAK_BLOCKS;
        checkEventCancelation(required, player, player.level(), event, event.getPos());
    }

    @SubscribeEvent
    public static void on(final ExplosionEvent.Detonate event)
    {
        final Level level = event.getLevel();
        if (!(level instanceof ServerLevel)) return;
        final Explosions policy = MineColonies.getConfig().getServer().turnOffExplosionsInColonies.get();
        if (policy == Explosions.DAMAGE_EVERYTHING) return;

        // Explosions can straddle several colonies and unclaimed chunks.
        event.getAffectedBlocks().removeIf(pos -> owner(level, pos) != null);
        if (policy == Explosions.DAMAGE_ENTITIES) return;
        event.getAffectedEntities().removeIf(entity -> !(entity instanceof ServerPlayer)
          && (policy == Explosions.DAMAGE_NOTHING || !(entity instanceof Enemy) || entity instanceof Llama)
          && owner(entity.level(), entity.blockPosition()) != null);
    }

    @SubscribeEvent
    public static void on(final ExplosionEvent.Start event)
    {
        if (!MineColonies.getConfig().getServer().enableColonyProtection.get()
            || MineColonies.getConfig().getServer().turnOffExplosionsInColonies.get() != Explosions.DAMAGE_NOTHING) return;
        final var pos = BlockPos.containing(com.minecolonies.fabric.compat.FabricVanillaCompat.getExplosionPosition(event.getExplosion()));
        final var owner = owner(event.getLevel(), pos);
        if (owner != null) owner.cancelEvent(event, null, owner.colony, Action.EXPLODE, pos);
    }

    /**
     * PlayerInteractEvent handler.
     * <p>
     * Check, if a player right clicked a block. Deny if: - If the block is in colony - block is AbstractBlockHut - player has not permission
     *
     * @param event PlayerInteractEvent
     */
    @SubscribeEvent
    public static void on(final PlayerInteractEvent event)
    {
        final var owner = owner(event.getLevel(), event.getPos());
        if (owner == null) return;
        if (event instanceof PlayerInteractEvent.EntityInteract interaction) owner.on(interaction);
        else owner.interact(event);
    }

    private void interact(final PlayerInteractEvent event)
    {
        final Block block = event.getLevel().getBlockState(event.getPos()).getBlock();

        // Huts
        if (event instanceof PlayerInteractEvent.RightClickBlock && block instanceof AbstractBlockHut
              && !colony.getPermissions().hasPermission(event.getEntity(), Action.ACCESS_HUTS))
        {
            cancelEvent(event, event.getEntity(), colony, Action.ACCESS_HUTS, event.getPos());
            return;
        }

        final Permissions perms = colony.getPermissions();

        if (isFreeToInteractWith(block, event.getPos())
              && perms.hasPermission(event.getEntity(), Action.ACCESS_FREE_BLOCKS))
        {
            return;
        }

        if (MineColonies.getConfig().getServer().enableColonyProtection.get())
        {
            if (!perms.hasPermission(event.getEntity(), Action.RIGHTCLICK_BLOCK) && !(block instanceof AirBlock))
            {
                checkEventCancelation(Action.RIGHTCLICK_BLOCK, event.getEntity(), event.getLevel(), event, event.getPos());
                return;
            }

            if (block instanceof BaseEntityBlock && !perms.hasPermission(event.getEntity(),
              Action.OPEN_CONTAINER))
            {
                cancelEvent(event, event.getEntity(), colony, Action.OPEN_CONTAINER, event.getPos());
                return;
            }

            if (event.getLevel().getBlockEntity(event.getPos()) != null && !perms.hasPermission(event.getEntity(), Action.RIGHTCLICK_ENTITY))
            {
                checkEventCancelation(Action.RIGHTCLICK_ENTITY, event.getEntity(), event.getLevel(), event, event.getPos());
                return;
            }

            final ItemStack stack = event.getItemStack();
            if (ItemStackUtils.isEmpty(stack) || stack.isEdible())
            {
                return;
            }


            if (stack.getItem() instanceof PotionItem)
            {
                checkEventCancelation(Action.THROW_POTION, event.getEntity(), event.getLevel(), event, event.getPos());
                return;
            }

            if (stack.getItem() instanceof ItemScanTool
                  && !perms.hasPermission(event.getEntity(), Action.USE_SCAN_TOOL))
            {
                cancelEvent(event, event.getEntity(), colony, Action.USE_SCAN_TOOL, event.getPos());
            }
        }
    }

    /**
     * Check in the config if that block can be interacted with freely.
     *
     * @param block the block to check.
     * @param pos   the position of the interaction
     * @return true if so.
     */
    private boolean isFreeToInteractWith(@Nullable final Block block, final BlockPos pos)
    {
        return (block != null && (IColonyManager.getInstance().getCompatibilityManager().isFreeBlock(block) || colony.getFreeBlocks().contains(block) || block.defaultBlockState().is(ModTags.colonyProtectionException))) || colony.getFreePositions().contains(pos) || IColonyManager.getInstance().getCompatibilityManager().isFreePos(pos);
    }

    /**
     * PlayerInteractEvent.EntityInteract handler.
     * <p>
     * Check, if a player right clicked an entity. Deny if: - If the entity is in colony - player has not permission
     *
     * @param event PlayerInteractEvent
     */
    private void on(final PlayerInteractEvent.EntityInteract event)
    {
        if (isFreeToInteractWith(null, event.getPos())
              && colony.getPermissions().hasPermission(event.getEntity(), Action.ACCESS_FREE_BLOCKS))
        {
            return;
        }

        checkEventCancelation(Action.RIGHTCLICK_ENTITY, event.getEntity(), event.getLevel(), event, event.getPos());
    }

    /**
     * Check if the event should be canceled for a given player and minimum rank.
     *
     * @param action   the action that was performed on the position
     * @param playerIn the player.
     * @param world    the world.
     * @param event    the event.
     * @param pos      the position.  Can be null if no target was provided to the event.
     * @return true if canceled.
     */
    private boolean checkEventCancelation(
      final Action action, @NotNull final Player playerIn, @NotNull final Level world, @NotNull final Event event,
      @Nullable final BlockPos pos)
    {
        @NotNull final Player player = EntityUtils.getPlayerOfFakePlayer(playerIn, world);

        BlockPos positionToCheck = pos;
        if (null == positionToCheck)
        {
            positionToCheck = player.blockPosition();
        }
        if (MineColonies.getConfig().getServer().enableColonyProtection.get()
              && !colony.getPermissions().hasPermission(player, action))
        {
            if (MineColonies.getConfig().getServer().pvp_mode.get() && !world.isClientSide && colony.isValidAttackingPlayer(playerIn))
            {
                return false;
            }
            else
            {
                cancelEvent(event, player, colony, action, positionToCheck);
                return true;
            }
        }
        return false;
    }

    @SubscribeEvent
    public static void on(final ItemTossEvent event)
    {
        final Player player = event.getPlayer();
        final var owner = owner(player.level(), player.blockPosition());
        if (owner != null && owner.checkEventCancelation(Action.TOSS_ITEM, player, player.level(), event, player.blockPosition()))
        {
            player.getInventory().add(event.getEntity().getItem());
        }
    }

    @SubscribeEvent
    public static void on(final EntityItemPickupEvent event)
    {
        final Player player = event.getEntity();
        final var owner = owner(player.level(), player.blockPosition());
        if (owner != null) owner.checkEventCancelation(Action.PICKUP_ITEM, player, player.level(), event, player.blockPosition());
    }

    @SubscribeEvent
    public static void on(final FillBucketEvent event)
    {
        final Player player = event.getEntity();
        final BlockPos pos = event.getTarget() instanceof BlockHitResult block ? block.getBlockPos()
          : event.getTarget() instanceof EntityHitResult entity ? entity.getEntity().blockPosition() : player.blockPosition();
        final var owner = owner(player.level(), pos);
        if (owner != null) owner.checkEventCancelation(Action.FILL_BUCKET, player, player.level(), event, pos);
    }

    @SubscribeEvent
    public static void on(final ArrowLooseEvent event)
    {
        final Player player = event.getEntity();
        final var owner = owner(player.level(), player.blockPosition());
        if (owner != null) owner.checkEventCancelation(Action.SHOOT_ARROW, player, player.level(), event, player.blockPosition());
    }

    @SubscribeEvent
    public static void on(final LivingHurtEvent event)
    {
        final LivingEntity entity = event.getEntity();
        if (entity instanceof ServerPlayer player)
        {
            if (event.getSource().getEntity() instanceof EntityCitizen citizen)
            {
                // Guards can leave their colony. Raid and rank belong to the
                // attacking guard's colony, regardless of the victim's chunk.
                final var owner = handler(citizen.level(), citizen.getCitizenColonyHandler().getColonyId());
                if (owner != null && owner.colony.getRaiderManager().isRaided()
                    && !owner.colony.getPermissions().hasPermission(player, Action.GUARDS_ATTACK))
                {
                    event.setCanceled(true);
                }
            }
            return;
        }
        if (!event.getSource().is(DamageTypeTags.IS_EXPLOSION) || !MineColonies.getConfig().getServer().enableColonyProtection.get()) return;
        final Explosions policy = MineColonies.getConfig().getServer().turnOffExplosionsInColonies.get();
        if ((policy == Explosions.DAMAGE_NOTHING || policy == Explosions.DAMAGE_PLAYERS && !(entity instanceof Enemy))
            && owner(entity.level(), entity.blockPosition()) != null)
        {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void on(final AttackEntityEvent event)
    {
        if (event.getTarget() instanceof Monster)
        {
            return;
        }

        @NotNull final Player player = EntityUtils.getPlayerOfFakePlayer(event.getEntity(), event.getEntity().getCommandSenderWorld());

        if (!MineColonies.getConfig().getServer().enableColonyProtection.get()) return;
        final var owner = owner(player.level(), player.blockPosition());
        if (owner != null)
        {
            final Colony colony = owner.colony;
            final Permissions perms = colony.getPermissions();
            if (event.getTarget() instanceof EntityCitizen)
            {
                final AbstractEntityCitizen citizen = (AbstractEntityCitizen) event.getTarget();
                if (citizen.getCitizenJobHandler().getColonyJob() instanceof AbstractJobGuard && perms.hasPermission(event.getEntity(), Action.GUARDS_ATTACK))
                {
                    return;
                }

                if (perms.hasPermission(event.getEntity(), Action.ATTACK_CITIZEN))
                {
                    return;
                }

                owner.cancelEvent(event, event.getEntity(), colony, Action.ATTACK_CITIZEN, event.getTarget().blockPosition());
                return;
            }

            if (!(event.getTarget() instanceof Enemy) && !perms.hasPermission(event.getEntity(), Action.ATTACK_ENTITY))
            {
                owner.cancelEvent(event, event.getEntity(), colony, Action.ATTACK_ENTITY, event.getTarget().blockPosition());
            }
        }
    }
}
