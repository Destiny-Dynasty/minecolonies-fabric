package com.minecolonies.coremod.entity.ai.citizen.builder;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

import java.lang.management.ManagementFactory;
import java.util.Arrays;
import java.util.Random;

import static com.minecolonies.api.util.constant.CitizenConstants.STANDARD_WORKING_RANGE;

/** Compares the same anchor scores for 64 complete 32-operation windows in both reach modes. */
public final class BuilderAnchorBench
{
    private static final BlockPos SITE = new BlockPos(-24, 62, 53);
    private static final BlockPos[] CELLS = new BlockPos[64 * 32];
    private static final Vec3[] FEET = new Vec3[CELLS.length];
    private static final int RANGE = STANDARD_WORKING_RANGE;
    private static volatile long digest;

    static
    {
        final Random random = new Random(27488974L);
        for (int i = 0; i < CELLS.length; i++)
        {
            final BlockPos pos = SITE.offset(random.nextInt(12) - 6, random.nextInt(17) - 8, random.nextInt(12) - 6);
            CELLS[i] = pos;
            FEET[i] = new Vec3(pos.getX() + random.nextDouble(), pos.getY() + random.nextDouble(), pos.getZ() + random.nextDouble());
        }
    }

    private static long distance(final BlockPos p, final BlockPos q)
    {
        return Math.abs((long) p.getX() - q.getX()) + Math.abs((long) p.getZ() - q.getZ());
    }

    private static double axis(final double position, final int cell)
    {
        return Math.max(0, Math.max(cell - position, position - cell - 1));
    }

    private static BlockPos reference(final int first, final int end, final Vec3 feet, final BlockPos previous,
                                      final boolean vertical, final double eye)
    {
        if (end - first < 2) return SITE;
        final BlockPos here = BlockPos.containing(feet);
        BlockPos best = null;
        double score = Double.NEGATIVE_INFINITY;
        for (int i = first; i < end; i++)
        {
            final BlockPos cell = CELLS[i];
            final Vec3 from = cell.equals(here) ? feet : Vec3.atBottomCenterOf(cell);
            int count = 0;
            for (int j = first; j < end; j++)
            {
                final BlockPos target = CELLS[j];
                final long horizontal = distance(cell, target);
                if (horizontal > RANGE || horizontal == 0 && from.y >= target.getY()) continue;
                if (!vertical)
                {
                    final double dx = axis(from.x, target.getX());
                    final double dy = axis(from.y + eye, target.getY());
                    final double dz = axis(from.z, target.getZ());
                    if (dx * dx + dy * dy + dz * dz > RANGE * RANGE) continue;
                }
                count++;
            }
            final double current = count * 100.0D - distance(here, cell) * 2.0D
              - distance(SITE, cell) * .25D + (cell.equals(previous) ? 1.0D : 0.0D);
            if (current > score)
            {
                best = cell;
                score = current;
            }
        }
        return best;
    }

    private static long run(final boolean vertical, final boolean optimized, final boolean verify)
    {
        final BuilderWorkWindow window = new BuilderWorkWindow();
        long value = 0;
        for (int start = 0; start < CELLS.length; start += 32)
        {
            final int end = start + 32;
            BlockPos previous = null;
            if (optimized)
            {
                window.clear();
                for (int i = start; i < end; ++i) window.add(CELLS[i]);
            }
            for (int i = start; i < end; ++i)
            {
                final Vec3 feet = FEET[(i + 2 < end) ? i + 2 : i];
                final double eye = 1.62;
                final BlockPos pick = optimized
                  ? window.chooseAnchor(BlockPos.containing(feet), feet, SITE, previous, eye, vertical)
                  : reference(i, end, feet, previous, vertical, eye);
                if (verify && !reference(i, end, feet, previous, vertical, eye).equals(pick))
                    throw new AssertionError("Wrong selection at " + i);
                if (optimized) window.completeThrough(0);
                value = value * 31 + pick.asLong();
                previous = pick;
            }
        }
        return value;
    }

    public static void main(final String[] args)
    {
        final var bean = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
        final long self = Thread.currentThread().getId();
        for (final boolean vertical : new boolean[]{true, false})
        {
            final long expected = run(vertical, true, true);
            for (final boolean optimized : new boolean[]{false, true})
            {
                final long[] ns = new long[31];
                final long[] bytes = new long[31];
                for (int round = -12; round < ns.length; round++)
                {
                    final long allocated = bean.getThreadAllocatedBytes(self);
                    final long before = System.nanoTime();
                    digest = run(vertical, optimized, false);
                    final long elapsed = System.nanoTime() - before;
                    if (digest != expected) throw new AssertionError();
                    if (round >= 0)
                    {
                        ns[round] = elapsed;
                        bytes[round] = bean.getThreadAllocatedBytes(self) - allocated;
                    }
                }
                Arrays.sort(ns);
                Arrays.sort(bytes);
                System.out.printf("ANCHOR %s %s %d %d %d %d%n", vertical, optimized, digest, ns[15], ns[29], bytes[15]);
            }
        }
    }
}
