package com.minecolonies.coremod.network.messages.server;

import com.minecolonies.api.util.BlockPosUtil;
import net.minecraft.world.level.block.Mirror;
import com.minecolonies.coremod.event.QuestObjectiveEventHandler;
import com.minecolonies.fabric.lifecycle.FabricGameplayHooks;
import com.ldtteam.structurize.storage.StructurePackMeta;
import com.ldtteam.structurize.storage.StructurePacks;
import com.ldtteam.structurize.util.IOPool;
import com.minecolonies.api.blocks.AbstractBlockHut;
import com.minecolonies.api.blocks.interfaces.IRSComponentBlock;
import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.permissions.Action;
import com.minecolonies.api.network.IMessage;
import com.minecolonies.api.tileentities.TileEntityColonyBuilding;
import com.minecolonies.api.util.Log;
import com.minecolonies.api.util.MessageUtils;
import com.minecolonies.api.util.WorldUtil;
import com.minecolonies.api.util.constant.Constants;
import com.minecolonies.coremod.event.EventHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import com.minecolonies.fabric.LogicalSide;
import com.minecolonies.fabric.network.NetworkEvent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import static com.minecolonies.api.util.constant.NbtTagConstants.TAG_COLONY_ID;
import static com.minecolonies.api.util.constant.NbtTagConstants.TAG_OTHER_LEVEL;
import static com.minecolonies.api.util.constant.TranslationConstants.WRONG_COLONY;

/**
 * Place a building directly without buildtool.
 */
public class DirectPlaceMessage implements IMessage
{
    /**
     * The state to be placed..
     */
    private BlockState state;

    /**
     * The position to place it at.
     */
    private BlockPos pos;

    /**
     * The stack which is going to be placed.
     */
    private ItemStack stack;
    private String packName = "";

    /**
     * Empty constructor used when registering the
     */
    public DirectPlaceMessage()
    {
        super();
    }

    /**
     * Place the building.
     *
     * @param state the state to be placed.
     * @param pos   the pos to place it at.
     * @param stack the stack in the hand.
     */
    public DirectPlaceMessage(final BlockState state, final BlockPos pos, final ItemStack stack)
    {
        this(state, pos, stack, "");
    }

    public DirectPlaceMessage(final BlockState state, final BlockPos pos, final ItemStack stack, final String packName)
    {
        this.packName = packName;
        this.state = state;
        this.pos = pos;
        this.stack = stack;
    }

    /**
     * Reads this packet from a {@link FriendlyByteBuf}.
     *
     * @param buf The buffer begin read from.
     */
    @Override
    public void fromBytes(@NotNull final FriendlyByteBuf buf)
    {
        state = Block.stateById(buf.readInt());
        pos = buf.readBlockPos();
        stack = buf.readItem();
        packName = buf.isReadable() ? buf.readUtf(256) : "";
    }

    /**
     * Writes this packet to a {@link FriendlyByteBuf}.
     *
     * @param buf The buffer being written to.
     */
    @Override
    public void toBytes(@NotNull final FriendlyByteBuf buf)
    {
        buf.writeInt(Block.getId(state));
        buf.writeBlockPos(pos);
        buf.writeItem(stack);
        if (!packName.isEmpty()) buf.writeUtf(packName, 256);
    }

    @Nullable
    @Override
    public LogicalSide getExecutionSide()
    {
        return LogicalSide.SERVER;
    }

    @Override
    public void onExecute(final NetworkEvent.Context ctxIn, final boolean isLogicalServer)
    {
        final ServerPlayer player = ctxIn.getSender();
        if (!isLogicalServer || player == null || !(state.getBlock() instanceof AbstractBlockHut<?> hut)
            || !player.mayBuild() || hut instanceof IRSComponentBlock || stack.isEmpty() || !stack.is(hut.asItem())) return;

        final ServerLevel level = player.serverLevel();
        if (!canPlace(player, level) || matchingItem(player).isEmpty()) return;
        final IColony colony = IColonyManager.getInstance().getColonyByPosFromWorld(level, pos);
        if (!permitted(player, colony, stack.getTag())) return;

        // The selected pack belongs to the client. A dedicated server has no such selection.
        final String style = colony == null ? null : colony.getStructurePack();
        final String requested = !packName.isEmpty() && StructurePacks.hasPack(packName) ? packName
          : style != null && StructurePacks.hasPack(style) ? style : Constants.DEFAULT_STYLE;
        final StructurePackMeta pack = StructurePacks.getStructurePack(requested);
        if (pack == null)
        {
            missingBlueprint(player);
            return;
        }
        final BlockState replaced = level.getBlockState(pos);
        final var server = level.getServer();
        IOPool.execute(() -> {
            HutBlueprintLookup.Match found = null;
            try
            {
                found = HutBlueprintLookup.resolve(pack, hut);
            }
            catch (final RuntimeException e)
            {
                Log.getLogger().warn("Cannot resolve hut {} in {}", hut.getRegistryName(), pack.getName(), e);
            }
            final var path = found;
            if (server.isRunning()) server.execute(() -> place(player, level, replaced, pack, path));
        });
    }

    private boolean canPlace(final ServerPlayer player, final ServerLevel level)
    {
        return !player.isRemoved() && player.isAlive() && !player.isSpectator() && player.level() == level
          && pos.distToCenterSqr(player.getEyePosition()) < ServerGamePacketListenerImpl.MAX_INTERACTION_DISTANCE
          && level.isInWorldBounds(pos) && WorldUtil.isBlockLoaded(level, pos) && level.mayInteract(player, pos)
          && level.getBlockState(pos).canBeReplaced() && level.getBlockEntity(pos) == null;
    }

    private ItemStack matchingItem(final ServerPlayer player)
    {
        final ItemStack offhand = player.getOffhandItem();
        if (ItemStack.isSameItemSameTags(stack, offhand)) return offhand;
        final int slot = player.getInventory().findSlotMatchingItem(stack);
        return slot == -1 ? ItemStack.EMPTY : player.getInventory().getItem(slot);
    }

    private boolean permitted(final ServerPlayer player, @Nullable final IColony colony, @Nullable final CompoundTag tag)
    {
        if (tag != null && tag.contains(TAG_COLONY_ID) && (colony == null || colony.getID() != tag.getInt(TAG_COLONY_ID)))
        {
            MessageUtils.format(WRONG_COLONY, tag.getInt(TAG_COLONY_ID)).sendTo(player);
            return false;
        }
        return colony == null ? state.is(ModBlocks.blockHutTownHall) : colony.getPermissions().hasPermission(player, Action.MANAGE_HUTS);
    }

    private void missingBlueprint(final ServerPlayer player)
    {
        player.displayClientMessage(Component.translatable("com.minecolonies.hut.direct.missing", stack.getHoverName()), false);
    }

    /** Validate again after asynchronous IO. Nothing in the world or inventory changes while waiting. */
    private void place(final ServerPlayer player, final ServerLevel level, final BlockState replaced,
      final StructurePackMeta pack, @Nullable final HutBlueprintLookup.Match match)
    {
        if (level.getServer().getPlayerList().getPlayer(player.getUUID()) != player
            || !canPlace(player, level) || level.getBlockState(pos) != replaced) return;
        if (match == null || StructurePacks.getStructurePack(pack.getName()) != pack)
        {
            missingBlueprint(player);
            return;
        }
        final ItemStack held = matchingItem(player);
        if (held.isEmpty()) return;
        final CompoundTag tag = held.getTag();
        final IColony colony = IColonyManager.getInstance().getColonyByPosFromWorld(level, pos);
        if (!permitted(player, colony, tag) || !EventHandler.onBlockHutPlaced(level, player, state.getBlock(), pos)) return;
        if (colony == null && !IColonyManager.getInstance().isFarEnoughFromColonies(level, pos))
        {
            MessageUtils.format(com.minecolonies.api.util.constant.TranslationConstants.TOWNHALL_TOO_CLOSE).sendTo(player);
            return;
        }
        if (!FabricGameplayHooks.allowsPlacement(level, player, pos, state) || level.getBlockState(pos) != replaced
            || !level.setBlockAndUpdate(pos, state)) return;
        if (!(level.getBlockEntity(pos) instanceof TileEntityColonyBuilding hut))
        {
            level.setBlockAndUpdate(pos, replaced);
            return;
        }

        hut.setStructurePack(pack);
        hut.setBlueprintPath(match.path());
        final int rotation = TileEntityColonyBuilding.rotationFor(match.blueprint(), state, false);
        if (rotation >= 0)
        {
            hut.preparePlacement(TileEntityColonyBuilding.Placement.of(pos, match.blueprint(), BlockPosUtil.getRotationFromRotations(rotation), Mirror.NONE));
        }
        state.getBlock().setPlacedBy(level, pos, state, player, held);
        if (colony != null && tag != null && tag.contains(TAG_OTHER_LEVEL))
        {
            final IBuilding building = colony.getBuildingManager().getBuilding(pos);
            if (building != null)
            {
                building.setBuildingLevel(Math.max(0, Math.min(building.getMaxBuildingLevel(), tag.getInt(TAG_OTHER_LEVEL))));
                building.setDeconstructed();
            }
        }
        hut.setChanged();
        QuestObjectiveEventHandler.onBlockPlaced(state.getBlock(), player);
        if (!player.getAbilities().instabuild)
        {
            held.shrink(1);
            player.getInventory().setChanged();
        }
    }
}
