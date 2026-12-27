package probe;

import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.placement.AbstractBlueprintIterator;
import com.ldtteam.structurize.placement.StructurePlacer;
import com.ldtteam.structurize.placement.structure.CreativeStructureHandler;
import com.ldtteam.structurize.util.PlacementSettings;
import com.sun.management.ThreadMXBean;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;

import java.lang.management.ManagementFactory;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static com.ldtteam.structurize.placement.AbstractBlueprintIterator.Result.*;

/** Compare the exact visit order, saved cursors and independent lookahead used by builders. */
public final class BuilderIteratorBench
{
    private static final ThreadMXBean COUNTER = (ThreadMXBean) ManagementFactory.getThreadMXBean();
    private static volatile long sink;

    public static void main(final String[] args)
    {
        for (final String mode : List.of("default", "hilbert", "random", "inwardcircle", "inwardcircleheight1", "inwardcircleheight2",
          "inwardcircleheight3", "inwardcircleheight4"))
        {
            int invalid = 0;
            long combined = 0;
            String example = "";
            for (short x = 1; x <= 10; x++)
                for (short z = 1; z <= 10; z++)
                    for (short y = 1; y <= 5; y++)
                        for (boolean up : List.of(true, false))
                        {
                            final long hash = checkLayer(mode, x, y, z, up);
                            if (hash == 0)
                            {
                                if (invalid++ == 0) example = x + "x" + y + "x" + z + "/" + up;
                            }
                            else combined = combined * 31 + hash;
                            if (args.length > 0) System.out.println("GRID " + mode + " " + x + " " + y + " " + z + " " + up + " " + hash);
                        }
            System.out.println("ITER_GRID " + mode + " " + invalid + " " + combined + " " + example);
            if (invalid > 0 && args.length == 0) throw new AssertionError(mode + " failed on " + example);
        }
        run(1, 3, 9);
        run(10, 6, 1);
        run(9, 5, 10);
        run(22, 22, 11);
        run(20, 18, 24);
        run(38, 28, 33);
    }

    private static long checkLayer(final String mode, final short x, final short y, final short z, final boolean up)
    {
        final var plan = new Blueprint(x, y, z, (short) 1, Collections.singletonList(null), new short[y][z][x], new CompoundTag[0], List.of());
        final var handler = new CreativeStructureHandler(null, BlockPos.ZERO, plan, new PlacementSettings(), true);
        final var placer = new StructurePlacer(handler, mode);
        final var active = placer.getIterator();
        final boolean[] seen = new boolean[x * y * z];
        long hash = 1;
        BlockPos last = AbstractBlueprintIterator.NULL_POS;
        for (int n = 0; n < seen.length; ++n)
        {
            if ((up ? active.increment() : active.decrement()) != NEW_BLOCK) return 0;
            final BlockPos pos = active.getProgressPos();
            if (pos.getX() < 0 || pos.getZ() < 0 || pos.getY() < 0 || pos.getX() >= x || pos.getY() >= y || pos.getZ() >= z) return 0;
            final int index = (pos.getY() * z + pos.getZ()) * x + pos.getX();
            if (seen[index]) return 0;
            seen[index] = true;
            if (n % 11 == 0)
            {
                final var resumed = placer.createIteratorPreview(last, false, !up);
                if ((up ? resumed.increment() : resumed.decrement()) != NEW_BLOCK || !pos.equals(resumed.getProgressPos())) return 0;
            }
            hash = 31 * hash + pos.asLong();
            last = pos;
        }
        return (up ? active.increment() : active.decrement()) == AT_END ? hash : 0;
    }

    private static void run(final int x, final int y, final int z)
    {
        final var plan = new Blueprint((short) x, (short) y, (short) z, (short) 1, Collections.singletonList(null),
          new short[y][z][x], new CompoundTag[0], List.of());
        final var handler = new CreativeStructureHandler(null, BlockPos.ZERO, plan, new PlacementSettings(), true);
        final var placer = new StructurePlacer(handler, "hilbert");
        final int volume = x * y * z;
        for (boolean up : List.of(true, false))
        {
            final var active = placer.getIterator();
            active.reset();
            final BlockPos[] positions = new BlockPos[volume];
            final boolean[] seen = new boolean[volume];
            long digest = 1;
            for (int i = 0; i < volume; i++)
            {
                if ((up ? active.increment() : active.decrement()) != NEW_BLOCK) throw new AssertionError("Short layer");
                final BlockPos pos = positions[i] = active.getProgressPos();
                final int n = (pos.getY() * z + pos.getZ()) * x + pos.getX();
                if (seen[n]) throw new AssertionError("Duplicate " + pos);
                seen[n] = true;
                digest = 31 * digest + pos.asLong();
            }
            if ((up ? active.increment() : active.decrement()) != AT_END) throw new AssertionError("Excess positions");
            final BlockPos last = active.getProgressPos();
            final long thread = Thread.currentThread().getId();
            for (int phase = 0; phase < 3; phase++)
            {
                final long[] bytes = new long[21];
                final long[] time = new long[bytes.length];
                for (int i = -8; i < time.length; i++)
                {
                    final long before = COUNTER.getThreadAllocatedBytes(thread);
                    final long start = System.nanoTime();
                    long checksum = 0;
                    if (phase == 0)
                    {
                        final var iterator = new StructurePlacer(handler, "hilbert").getIterator();
                        for (int j = 0; j < volume; ++j)
                        {
                            if ((up ? iterator.increment() : iterator.decrement()) != NEW_BLOCK) throw new AssertionError();
                            checksum = 31 * checksum + iterator.getProgressPos().asLong();
                        }
                    }
                    else
                    {
                        final var shared = placer.createIteratorPreview(AbstractBlueprintIterator.NULL_POS, false, !up);
                        for (int j = 0; j < 64; ++j)
                        {
                            final int n = (j * 2621 + 13) % (volume - 1);
                            final var preview = phase == 1 ? placer.createIteratorPreview(positions[n], false, !up) : shared;
                            if (phase == 2) preview.setProgressPos(positions[n]);
                            if ((up ? preview.increment() : preview.decrement()) != NEW_BLOCK || !positions[n + 1].equals(preview.getProgressPos()))
                                throw new AssertionError("Cursor at " + positions[n]);
                            checksum = 31 * checksum + preview.getProgressPos().asLong();
                        }
                    }
                    sink = checksum;
                    final long end = System.nanoTime();
                    final long used = COUNTER.getThreadAllocatedBytes(thread) - before;
                    if (!last.equals(active.getProgressPos())) throw new AssertionError("Lookahead moved the worker");
                    if (i >= 0)
                    {
                        bytes[i] = used;
                        time[i] = end - start;
                    }
                }
                Arrays.sort(bytes);
                Arrays.sort(time);
                System.out.println("ITER_REPORT " + volume + " " + up + " " + phase + " " + digest + " " + sink + " " + bytes[10] + " " + time[10]);
            }
        }
    }
}
