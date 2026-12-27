package com.minecolonies.fabric.gametest;

import com.ldtteam.structurize.storage.StructurePacks;
import com.ldtteam.structurize.util.PlacementSettings;
import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.tileentities.TileEntityColonyBuilding;
import com.minecolonies.api.util.constant.Constants;
import com.minecolonies.coremod.MineColonies;
import com.minecolonies.coremod.placementhandlers.main.SurvivalHandler;
import com.minecolonies.fabric.common.MinecraftForge;
import com.minecolonies.fabric.event.SubscribeEvent;
import com.minecolonies.fabric.event.level.BlockEvent;
import com.mojang.authlib.GameProfile;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.ChestBlockEntity;

import java.util.UUID;

import static com.minecolonies.api.util.constant.NbtTagConstants.TAG_COLONY_ID;
import static com.minecolonies.api.util.constant.NbtTagConstants.TAG_OTHER_LEVEL;

public final class MineColoniesPlacementGameTests implements FabricGameTest
{
    private static ServerPlayer player(final GameTestHelper helper, final String name, final BlockPos at)
    {
        final var level = helper.getLevel();
        final var player = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), name));
        level.getServer().getPlayerList().placeNewPlayer(new Connection(PacketFlow.SERVERBOUND), player);
        player.setGameMode(GameType.SURVIVAL);
        player.setPos(at.getX() + 2.5, at.getY(), at.getZ() + 0.5);
        player.setNoGravity(true);
        return player;
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_tool_survival")
    public void buildToolCommitsOnlyOnceAndProtectsThePreviousBlock(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Structure pack discovery interrupted");
        final var level = helper.getLevel();
        final var pos = helper.absolutePos(new BlockPos(-32768, 1, -32768));
        level.getChunkAt(pos);
        helper.assertTrue(IColonyManager.getInstance().isFarEnoughFromColonies(level, pos), "Build tool fixture overlaps another colony");
        final var owner = player(helper, "HutOwner", pos);
        final String style = Constants.DEFAULT_STYLE;
        final String path = "fundamentals/townhall1.blueprint";
        final var blueprint = StructurePacks.getBlueprint(style, path);
        helper.assertTrue(blueprint != null && blueprint.getBlockState(blueprint.getPrimaryBlockOffset()).is(ModBlocks.blockHutTownHall), "Missing town hall");
        final var settings = new PlacementSettings(Mirror.FRONT_BACK, Rotation.CLOCKWISE_90);
        final var tool = new SurvivalHandler();
        final Runnable place = () -> tool.handle(blueprint, style, path, false, level, owner, pos, settings);
        final var stack = new ItemStack(ModBlocks.blockHutTownHall);
        owner.getInventory().setItem(0, stack);
        level.setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState());
        final var chest = (ChestBlockEntity) level.getBlockEntity(pos);
        chest.setItem(0, new ItemStack(Items.BREAD, 12));
        place.run();
        helper.assertTrue(level.getBlockEntity(pos) == chest && chest.getItem(0).getCount() == 12 && stack.getCount() == 1,
          "Placement destroyed a container or charged the player");
        chest.clearContent();
        level.setBlockAndUpdate(pos, Blocks.BEDROCK.defaultBlockState());
        place.run();
        helper.assertTrue(level.getBlockState(pos).is(Blocks.BEDROCK) && stack.getCount() == 1, "Replaced unbreakable terrain");
        level.setBlockAndUpdate(pos, Blocks.DIRT.defaultBlockState());
        final var veto = new Object()
        {
            @SubscribeEvent
            public void cancel(final BlockEvent.EntityPlaceEvent event)
            {
                if (event.getPlayer() == owner && event.getPos().equals(pos) && event.getPlacedBlock().is(ModBlocks.blockHutTownHall)) event.setCanceled(true);
            }
        };
        MinecraftForge.EVENT_BUS.register(veto);
        try
        {
            place.run();
            helper.assertTrue(level.getBlockState(pos).is(Blocks.DIRT) && stack.getCount() == 1, "Denied placement changed the ground or inventory");
        }
        finally
        {
            MinecraftForge.EVENT_BUS.unregister(veto);
        }
        place.run();
        helper.assertTrue(stack.isEmpty() && level.getBlockState(pos).is(ModBlocks.blockHutTownHall), "First town hall did not consume exactly one item");
        final var tile = (TileEntityColonyBuilding) level.getBlockEntity(pos);
        helper.assertTrue(tile.isMirrored() && path.equals(tile.getBlueprintPath()) && style.equals(tile.getPackName()), "Hut lost style, mirror or path");
        final var colony = IColonyManager.getInstance().createColony(level, pos, owner, "Placement", style);
        final var townHall = colony.getBuildingManager().addNewBuilding(tile, level);
        final var expected = TileEntityColonyBuilding.Placement.of(pos, blueprint, Rotation.CLOCKWISE_90, Mirror.FRONT_BACK);
        helper.assertTrue(townHall != null && townHall.getRotation() == expected.rotation() && townHall.getCorners().getA().equals(expected.min())
          && townHall.getCorners().getB().equals(expected.max()), "Registration lost the rotated footprint");

        final BlockPos site = pos.east(7);
        final String builderPath = "fundamentals/builder1.blueprint";
        final var builder = StructurePacks.getBlueprint(style, builderPath);
        final var unrelated = new ItemStack(ModBlocks.blockHutBuilder);
        unrelated.getOrCreateTag().putInt(TAG_COLONY_ID, colony.getID() + 20);
        owner.getInventory().setItem(0, unrelated);
        final var moved = new ItemStack(ModBlocks.blockHutBuilder);
        moved.getOrCreateTag().putInt(TAG_COLONY_ID, colony.getID());
        moved.getOrCreateTag().putInt(TAG_OTHER_LEVEL, 2);
        owner.getInventory().setItem(1, moved);
        level.setBlockAndUpdate(site, Blocks.AIR.defaultBlockState());
        tool.handle(builder, style, builderPath, false, level, owner, site, settings);
        final var registered = colony.getBuildingManager().getBuilding(site);
        helper.assertTrue(registered != null && registered.getBuildingLevel() == 2 && registered.isDeconstructed() && registered.isMirrored()
          && unrelated.getCount() == 1 && moved.isEmpty(), "Moved hut did not retain the correct level or consumed a foreign item");

        owner.setGameMode(GameType.CREATIVE);
        final var creativeStack = new ItemStack(ModBlocks.blockHutBuilder);
        owner.getInventory().setItem(2, creativeStack);
        final BlockPos creative = site.south(5);
        level.setBlockAndUpdate(creative, Blocks.AIR.defaultBlockState());
        tool.handle(builder, style, builderPath, false, level, owner, creative, settings);
        helper.assertTrue(level.getBlockState(creative).is(ModBlocks.blockHutBuilder) && creativeStack.getCount() == 1, "Creative build tool consumed an item");
        helper.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE, batch = "minecolonies_hut_break")
    public void onlyConfirmedBreaksRemoveBuildingsAndOnlyOwnersMayBreakTerrain(final GameTestHelper helper)
    {
        helper.assertTrue(StructurePacks.waitUntilFinishedLoading(), "Missing structure packs");
        final var level = helper.getLevel();
        final var site = helper.absolutePos(new BlockPos(-49152, 1, -49152));
        level.getChunkAt(site);
        final var owner = player(helper, "HutBuilder", site);
        final var outsider = player(helper, "HutVisitor", site);
        final var colony = IColonyManager.getInstance().createColony(level, site, owner, "Dismantle", Constants.DEFAULT_STYLE);
        final var config = MineColonies.getConfig().getServer().enableColonyProtection;
        final boolean previous = config.get();
        config.set(true);
        final var veto = new Object()
        {
            @SubscribeEvent
            public void cancel(final BlockEvent.BreakEvent event)
            {
                if (event.getPlayer() == owner && event.getPos().equals(site)) event.setCanceled(true);
            }
        };
        try
        {
            final var dirt = site.north();
            level.setBlockAndUpdate(dirt, Blocks.DIRT.defaultBlockState());
            helper.assertTrue(!outsider.gameMode.destroyBlock(dirt) && level.getBlockState(dirt).is(Blocks.DIRT), "A visitor without BREAK_BLOCKS dug up protected land");
            helper.assertTrue(owner.gameMode.destroyBlock(dirt), "Owner could not break terrain");
            level.setBlockAndUpdate(site, ModBlocks.blockHutBuilder.defaultBlockState());
            final var tile = (TileEntityColonyBuilding) level.getBlockEntity(site);
            tile.setStructurePack(StructurePacks.getStructurePack(Constants.DEFAULT_STYLE));
            tile.setBlueprintPath("fundamentals/builder1.blueprint");
            final var registered = colony.getBuildingManager().addNewBuilding(tile, level);
            helper.assertTrue(registered != null, "Missing builder");
            MinecraftForge.EVENT_BUS.register(veto);
            helper.assertTrue(!owner.gameMode.destroyBlock(site) && level.getBlockEntity(site) == tile
              && colony.getBuildingManager().getBuilding(site) == registered, "A later cancellation deleted a live building");
            MinecraftForge.EVENT_BUS.unregister(veto);
            helper.assertTrue(owner.gameMode.destroyBlock(site) && colony.getBuildingManager().getBuilding(site) == null, "Confirmed break did not remove the building");
        }
        finally
        {
            MinecraftForge.EVENT_BUS.unregister(veto);
            config.set(previous);
        }
        helper.succeed();
    }
}
