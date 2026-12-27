package com.minecolonies.coremod.placementhandlers.main;

import com.ldtteam.structurize.util.TickedWorldOperation;
import com.ldtteam.structurize.management.Manager;
import com.ldtteam.structurize.placement.StructurePlacer;
import com.ldtteam.structurize.storage.ServerFutureProcessor;
import net.minecraft.world.level.block.Rotation;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import com.minecolonies.api.tileentities.TileEntityColonyBuilding;
import com.minecolonies.coremod.event.QuestObjectiveEventHandler;
import com.minecolonies.fabric.lifecycle.FabricGameplayHooks;
import com.ldtteam.structurize.blocks.interfaces.ILeveledBlueprintAnchorBlock;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.storage.ISurvivalBlueprintHandler;
import com.ldtteam.structurize.storage.StructurePacks;
import com.ldtteam.structurize.util.PlacementSettings;
import com.minecolonies.api.IMinecoloniesAPI;
import com.minecolonies.api.advancements.AdvancementTriggers;
import com.minecolonies.api.blocks.AbstractBlockHut;
import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.IColonyView;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.permissions.Action;
import com.minecolonies.api.util.*;
import com.minecolonies.api.util.constant.Constants;
import com.minecolonies.coremod.Network;
import com.minecolonies.coremod.blocks.huts.BlockHutTownHall;
import com.minecolonies.coremod.event.EventHandler;
import com.minecolonies.coremod.network.messages.client.OpenDecoBuildWindowMessage;
import com.minecolonies.coremod.network.messages.client.OpenPlantationFieldBuildWindowMessage;
import com.minecolonies.coremod.util.AdvancementUtils;
import com.minecolonies.coremod.util.ColonyUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.state.BlockState;
import com.minecolonies.fabric.dist.Dist;
import com.minecolonies.fabric.dist.OnlyIn;
import org.jetbrains.annotations.Nullable;


import static com.minecolonies.api.util.constant.NbtTagConstants.*;
import static com.minecolonies.api.util.constant.TranslationConstants.*;

/**
 * Minecolonies survival blueprint handler.
 */
public class SurvivalHandler implements ISurvivalBlueprintHandler
{

    @Override
    public String getId()
    {
        return Constants.MOD_ID;
    }

    @Override
    public Component getDisplayName()
    {
        return Component.translatable("com.minecolonies.coremod.blueprint.placement");
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public boolean canHandle(final Blueprint blueprint, final Level clientLevel, final Player player, final BlockPos blockPos, final PlacementSettings placementSettings)
    {
        if (IMinecoloniesAPI.getInstance().getConfig().getServer().blueprintBuildMode.get())
        {
            final IColonyView colonyView = IColonyManager.getInstance().getClosestColonyView(clientLevel, blockPos);
            return colonyView != null;
        }

        return true;
    }

    @Override
    public void handle(
      final Blueprint blueprint,
      final String packName,
      final String blueprintPath,
      final boolean clientPack,
      final Level world,
      final Player player,
      final BlockPos blockPos,
      final PlacementSettings placementSettings)
    {
        if (blueprint == null)
        {
            // This can happen if the file didnt finish synching with the server from the client, or something went wrong when synching (package dropped, etc).
            MessageUtils.format(NO_CUSTOM_BUILDINGS).sendTo(player);
            SoundUtils.playErrorSound(player, player.blockPosition());
            return;
        }

        if (!(world instanceof ServerLevel level) || !(player instanceof ServerPlayer sender) || !sender.isAlive() || sender.isRemoved()
            || sender.level() != level || !sender.mayBuild() || sender.isSpectator() || !level.isInWorldBounds(blockPos)
            || !WorldUtil.isBlockLoaded(level, blockPos) || !level.mayInteract(sender, blockPos)) return;

        final Mirror mirror = placementSettings.mirror == Mirror.NONE ? Mirror.NONE : Mirror.FRONT_BACK;
        final Rotation rotation = placementSettings.getRotation();
        final var bounds = TileEntityColonyBuilding.Placement.of(blockPos, blueprint, rotation, mirror);
        final BlockState anchor = blueprint.getBlockState(blueprint.getPrimaryBlockOffset()).mirror(mirror).rotate(rotation);
        final IColony tempColony = IColonyManager.getInstance().getColonyByPosFromWorld(world, blockPos);
        final boolean isInColony = tempColony != null;
        if (isInColony && !tempColony.getPermissions().hasPermission(player, Action.MANAGE_HUTS))
        {
            MessageUtils.format(BP_NO_PERM).sendTo(player);
            SoundUtils.playErrorSound(player, player.blockPosition());
            return;
        }

        boolean successfulTownHallLocation = false;
        if (anchor.getBlock() instanceof BlockHutTownHall)
        {
            if (isInColony || IColonyManager.getInstance().isFarEnoughFromColonies(world, blockPos))
            {
                successfulTownHallLocation = true;
            }
            else
            {
                MessageUtils.format(TOWNHALL_TOO_CLOSE).sendTo(player);
                SoundUtils.playErrorSound(player, player.blockPosition());
                return;
            }
        }

        if (!successfulTownHallLocation && (!isInColony || !ColonyUtils.ownsBlueprintArea(world, tempColony.getID(), bounds.min(), bounds.max())))
        {
            MessageUtils.format(BP_OUTSIDE_COLONY).sendTo(player);
            SoundUtils.playErrorSound(player, player.blockPosition());
            return;
        }

        if (anchor.is(ModBlocks.blockPlantationField))
        {
            Network.getNetwork().sendToPlayer(new OpenPlantationFieldBuildWindowMessage(blockPos, packName, blueprintPath, rotation, placementSettings.mirror), sender);
            return;
        }
        if (!(anchor.getBlock() instanceof AbstractBlockHut<?> hut))
        {
            final String path = anchor.getBlock() instanceof ILeveledBlueprintAnchorBlock ? atLevel(blueprintPath, 1) : blueprintPath;
            Network.getNetwork().sendToPlayer(new OpenDecoBuildWindowMessage(blockPos, packName, path, rotation, placementSettings.mirror), sender);
            return;
        }

        if (clientPack || !StructurePacks.hasPack(packName))
        {
            MessageUtils.format(BUILDING_MISSING).sendTo(player);
            SoundUtils.playErrorSound(player, player.blockPosition());
            return;
        }
        if (!EventHandler.onBlockHutPlaced(world, player, hut, blockPos)) return;

        final ItemStack stack = placementStack(sender, hut, tempColony);
        if (stack.isEmpty() || !placeHut(level, sender, blockPos, anchor, hut, stack, tempColony, packName, blueprintPath, rotation, mirror, bounds))
        {
            SoundUtils.playErrorSound(player, player.blockPosition());
            return;
        }
        SoundUtils.playSuccessSound(player, player.blockPosition());
    }

    private static ItemStack placementStack(final ServerPlayer player, final AbstractBlockHut<?> hut, @Nullable final IColony colony)
    {
        final var inventory = player.getInventory();
        Integer wrongColony = null;
        for (int slot = 0; slot < inventory.getContainerSize(); ++slot)
        {
            final ItemStack stack = inventory.getItem(slot);
            if (stack.isEmpty() || !stack.is(hut.asItem())) continue;
            final CompoundTag tag = stack.getTag();
            if (tag == null || !tag.contains(TAG_COLONY_ID) || colony != null && tag.getInt(TAG_COLONY_ID) == colony.getID()) return stack;
            wrongColony = tag.getInt(TAG_COLONY_ID);
        }
        if (player.getAbilities().instabuild) return new ItemStack(hut);
        if (wrongColony != null) MessageUtils.format(WRONG_COLONY, wrongColony).sendTo(player);
        return ItemStack.EMPTY;
    }

    private static boolean placeHut(final ServerLevel level, final ServerPlayer player, final BlockPos pos, final BlockState state,
      final AbstractBlockHut<?> hut, final ItemStack stack, @Nullable final IColony colony, final String pack, final String path,
      final Rotation rotation, final Mirror mirror, final TileEntityColonyBuilding.Placement bounds)
    {
        final BlockState previous = level.getBlockState(pos);
        if (previous.hasBlockEntity() || level.getBlockEntity(pos) != null || previous.getDestroySpeed(level, pos) < 0
            || colony != null && colony.getBuildingManager().getBuilding(pos) != null
            || !FabricGameplayHooks.allowsPlacement(level, player, pos, state)) return false;
        final boolean replacing = !previous.isAir() && !previous.canBeReplaced();
        if (replacing && !PlayerBlockBreakEvents.BEFORE.invoker().beforeBlockBreak(level, player, pos, previous, null)) return false;
        if (level.getBlockState(pos) != previous || stack.isEmpty() || !level.setBlockAndUpdate(pos, state)) return false;
        if (!(level.getBlockEntity(pos) instanceof TileEntityColonyBuilding tile))
        {
            level.setBlockAndUpdate(pos, previous);
            return false;
        }

        tile.setMirror(mirror != Mirror.NONE);
        tile.setPackName(pack);
        tile.setBlueprintPath(path);
        tile.preparePlacement(bounds);
        hut.onBlockPlacedByBuildTool(level, pos, state, player, stack, mirror != Mirror.NONE, pack, path);
        final IBuilding building = colony == null ? null : colony.getBuildingManager().getBuilding(pos);
        if (colony != null && building == null)
        {
            level.setBlockAndUpdate(pos, previous);
            Log.getLogger().warn("Could not register hut {} at {}", hut.getRegistryName(), pos);
            return false;
        }

        final CompoundTag tag = stack.getTag();
        if (building != null && tag != null && tag.contains(TAG_OTHER_LEVEL))
        {
            final int restored = Math.max(0, Math.min(building.getMaxBuildingLevel(), tag.getInt(TAG_OTHER_LEVEL)));
            building.setBuildingLevel(restored);
            if (restored > 0)
            {
                building.setDeconstructed();
                if (tag.getBoolean(TAG_PASTEABLE)) restorePlan(level, building, hut, pack, path, restored, rotation, mirror);
            }
        }

        tile.setChanged();
        if (!player.getAbilities().instabuild)
        {
            stack.shrink(1);
            player.getInventory().setChanged();
            if (replacing) Block.dropResources(previous, level, pos, null, player, ItemStack.EMPTY);
        }
        if (replacing) PlayerBlockBreakEvents.AFTER.invoker().afterBlockBreak(level, player, pos, previous, null);
        QuestObjectiveEventHandler.onBlockPlaced(hut, player);
        if (colony != null)
        {
            AdvancementUtils.TriggerAdvancementPlayersForColony(colony, recipient -> AdvancementTriggers.PLACE_STRUCTURE.trigger(recipient, hut.getBlueprintName()));
        }
        return true;
    }

    private static String atLevel(final String path, final int level)
    {
        final String extension = ".blueprint";
        final int end = path.endsWith(extension) ? path.length() - extension.length() : path.length();
        if (end == 0 || !Character.isDigit(path.charAt(end - 1))) return path;
        return path.substring(0, end - 1) + level + path.substring(end);
    }

    /** Legacy prebuilt huts can carry an explicit paste flag. Keep a failed or interrupted placement deconstructed. */
    private static void restorePlan(final ServerLevel level, final IBuilding building, final AbstractBlockHut<?> hut, final String pack,
      final String path, final int restored, final Rotation rotation, final Mirror mirror)
    {
        final BlockPos pos = building.getPosition();
        final String target = atLevel(path, restored);
        final var future = StructurePacks.getBlueprintFuture(pack, target);
        ServerFutureProcessor.queueBlueprint(new ServerFutureProcessor.BlueprintProcessingData(future, level, plan -> {
            if (plan == null || !plan.getBlockState(plan.getPrimaryBlockOffset()).is(hut)
                || !isCurrent(level, building, hut, restored)) return;
            final var bounds = TileEntityColonyBuilding.Placement.of(pos, plan, rotation, mirror);
            if (!ColonyUtils.ownsBlueprintArea(level, building.getColony().getID(), bounds.min(), bounds.max())) return;
            plan.rotateWithMirror(rotation, mirror, level);
            final var handler = new CreativeBuildingStructureHandler(level, pos, plan, new PlacementSettings(mirror, rotation), true);
            Manager.addToQueue(new TickedWorldOperation(new StructurePlacer(handler), null)
            {
                @Override
                public boolean apply(final ServerLevel world)
                {
                    if (world != level) return false;
                    if (!isCurrent(level, building, hut, restored)) return true;
                    if (!super.apply(world)) return false;
                    building.setBlueprintPath(target);
                    building.setBuildingLevel(restored);
                    building.onUpgradeComplete(restored);
                    return true;
                }
            });
        }));
    }

    private static boolean isCurrent(final ServerLevel level, final IBuilding building, final AbstractBlockHut<?> hut, final int restored)
    {
        final BlockPos pos = building.getPosition();
        return building.getColony().getWorld() == level && building.getColony().getBuildingManager().getBuilding(pos) == building
          && WorldUtil.isBlockLoaded(level, pos) && level.getBlockState(pos).is(hut) && building.isDeconstructed() && building.getBuildingLevel() == restored;
    }
}
