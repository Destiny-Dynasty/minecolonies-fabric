package com.minecolonies.coremod.entity.ai.citizen.builder;

import com.minecolonies.coremod.entity.pathfinding.pathjobs.PathJobMoveCloseToXNearY;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static com.minecolonies.api.util.constant.CitizenConstants.STANDARD_WORKING_RANGE;
import static org.junit.jupiter.api.Assertions.*;

class BuilderWorkWindowTest
{
    @Test
    void usesActualFeetAtTheEdgeOfReach()
    {
        final BlockPos target = new BlockPos(-8, 5, 0);
        assertTrue(PathJobMoveCloseToXNearY.isWithinWorkRange(new Vec3(-3.99, 0, .1), target, 1.62, 5));
        assertFalse(PathJobMoveCloseToXNearY.isWithinWorkRange(new Vec3(-3.01, 0, .1), target, 1.62, 5));
        assertFalse(PathJobMoveCloseToXNearY.isWithinHorizontalWorkRange(new Vec3(-8, 5.01, .75), target, 5));
        assertTrue(PathJobMoveCloseToXNearY.isWithinHorizontalWorkRange(new Vec3(-7.02, -12, .8), target, 5));
        assertFalse(PathJobMoveCloseToXNearY.isWithinHorizontalWorkRange(new Vec3(-2, 0, .1), target, 5));
    }

    @Test
    void trimAndReloadMatchFullRescoringWithMovedFeetAndHeightChanges()
    {
        final BuilderWorkWindow window = new BuilderWorkWindow();
        final Random random = new Random(34873L);
        final BlockPos site = new BlockPos(-1001, 32, -1124);
        final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int repeat = 0; repeat < 20; ++repeat)
        {
            window.clear();
            for (int i = 0; i < BuilderWorkWindow.CAPACITY; ++i)
            {
                cursor.setWithOffset(site, random.nextInt(9), random.nextInt(14), random.nextInt(9));
                window.add(cursor);
            }
            cursor.set(BlockPos.ZERO);
            assertEquals(-1, window.indexOf(BlockPos.ZERO));
            BlockPos previous = null;
            while (window.size() > 1)
            {
                final BlockPos current = window.get(window.size() - 1);
                for (int step = 0; step < 6; step++)
                {
                    final Vec3 feet = new Vec3(current.getX() + random.nextDouble(), current.getY() + random.nextDouble(),
                      current.getZ() + random.nextDouble());
                    final double eye = step < 2 ? .82 : 1.62;
                    final boolean vertical = step == 4;
                    BlockPos best = null;
                    double max = Double.NEGATIVE_INFINITY;
                    for (int i = 0; i < window.size(); i++)
                    {
                        final BlockPos candidate = window.get(i);
                        final Vec3 from = candidate.equals(current) ? feet : Vec3.atBottomCenterOf(candidate);
                        int covered = 0;
                        for (int j = 0; j < window.size(); j++)
                        {
                            final BlockPos target = window.get(j);
                            if (vertical
                              ? PathJobMoveCloseToXNearY.isWithinHorizontalWorkRange(from, target, STANDARD_WORKING_RANGE)
                              : PathJobMoveCloseToXNearY.isWithinWorkRange(from, target, eye, STANDARD_WORKING_RANGE)) covered++;
                        }
                        final double score = covered * 100.0 - distance(current, candidate) * 2.0 - distance(site, candidate) * .25
                          + (candidate.equals(previous) ? 1 : 0);
                        if (score > max)
                        {
                            best = candidate;
                            max = score;
                        }
                    }
                    assertEquals(best, window.chooseAnchor(current, feet, site, previous, eye, vertical));
                    previous = best;
                }
                window.completeThrough(repeat % 3 == 0 && window.size() > 3 ? 2 : 0);
            }
            assertEquals(site, window.chooseAnchor(site, Vec3.ZERO, site, previous, 1.62, true));
            window.completeThrough(0);
            assertTrue(window.isEmpty());
        }
    }

    private static int distance(final BlockPos a, final BlockPos b)
    {
        return Math.abs(a.getX() - b.getX()) + Math.abs(a.getZ() - b.getZ());
    }
}
