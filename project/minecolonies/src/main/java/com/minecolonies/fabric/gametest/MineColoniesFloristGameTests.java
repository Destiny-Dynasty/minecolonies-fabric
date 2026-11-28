package com.minecolonies.fabric.gametest;

import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.coremod.colony.buildings.workerbuildings.BuildingFlorist;
import com.minecolonies.coremod.tileentities.TileEntityCompostedDirt;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

public final class MineColoniesFloristGameTests implements FabricGameTest
{
    private static final BlockPos PLOT = new BlockPos(1, 1, 1);

    @GameTest(template = EMPTY_STRUCTURE, batch = "minecolonies_florist")
    public void floristHarvestsOnlyPlantsOnIntactPlots(final GameTestHelper helper)
    {
        final ServerLevel world = helper.getLevel();
        final BlockPos soil = helper.absolutePos(PLOT);
        helper.setBlock(PLOT, ModBlocks.blockCompostedDirt);
        helper.setBlock(PLOT.above(), Blocks.CHEST);
        helper.assertFalse(BuildingFlorist.hasHarvestableFlower(world, soil), "A chest was offered for harvest");
        helper.setBlock(PLOT.above(), Blocks.POPPY);
        helper.setBlock(PLOT.above().east(), Blocks.GLASS);
        helper.assertTrue(BuildingFlorist.hasHarvestableFlower(world, soil), "A florist flower did not survive a neighbor update");
        helper.setBlock(PLOT, Blocks.DIRT);
        helper.assertFalse(BuildingFlorist.hasHarvestableFlower(world, soil), "A retired plot was offered for harvest");
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "minecolonies_florist")
    public void tallFloristPlantsRequireBothSpaces(final GameTestHelper helper)
    {
        final TileEntityCompostedDirt plot = placePlot(helper);
        helper.setBlock(PLOT.above(2), Blocks.GLASS);
        plot.compost(100.0D, new ItemStack(Items.ROSE_BUSH));
        plot.tick();
        helper.assertTrue(helper.getBlockState(PLOT.above()).isAir(), "A tall plant used a blocked plot");
        helper.assertTrue(helper.getBlockState(PLOT.above(2)).is(Blocks.GLASS), "Growth overwrote the block above the plot");
        helper.setBlock(PLOT.above(2), Blocks.AIR);
        for (int tick = 0; tick < 20; tick++)
        {
            plot.tick();
        }
        helper.assertTrue(helper.getBlockState(PLOT.above()).is(Blocks.ROSE_BUSH)
          && helper.getBlockState(PLOT.above(2)).is(Blocks.ROSE_BUSH), "Both halves should grow when the space is clear");
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "minecolonies_florist")
    public void floristCompostSurvivesIdleTimeAndReload(final GameTestHelper helper)
    {
        TileEntityCompostedDirt plot = placePlot(helper);
        for (int tick = 0; tick < 6000; tick++)
        {
            plot.tick();
        }
        plot.compost(100.0D, new ItemStack(Items.DANDELION));
        plot.tick();
        helper.assertTrue(plot.isComposted(), "A new dose expired because the plot had been idle");
        final CompoundTag saved = plot.saveWithoutMetadata();
        helper.setBlock(PLOT, Blocks.AIR);
        helper.setBlock(PLOT.above(), Blocks.AIR);
        plot = placePlot(helper);
        plot.load(saved);
        helper.assertTrue(plot.isComposted(), "Reload lost the active dose");
        for (int tick = 0; tick < 5998; tick++)
        {
            plot.tick();
        }
        helper.assertTrue(helper.getBlockState(PLOT.above()).is(Blocks.DANDELION), "Reload lost the selected flower or growth chance");
        helper.assertTrue(plot.isComposted(), "Reload shortened the dose");
        plot.tick();
        helper.assertFalse(plot.isComposted(), "Reload restarted the timer");
        plot.load(new CompoundTag());
        helper.assertFalse(plot.isComposted(), "An old plot with no saved dose should be idle");
        helper.succeed();
    }

    private static TileEntityCompostedDirt placePlot(final GameTestHelper helper)
    {
        helper.setBlock(PLOT, ModBlocks.blockCompostedDirt);
        return (TileEntityCompostedDirt) helper.getLevel().getBlockEntity(helper.absolutePos(PLOT));
    }
}
