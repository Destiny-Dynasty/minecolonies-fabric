package probe;

import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.sun.management.ThreadMXBean;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;

import java.lang.management.ManagementFactory;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Single-threaded cache construction only. The server's PLAN_REPORT also checks real blocks and NBT. */
public final class BlueprintAccessBench
{
    private static final ThreadMXBean COUNTER = (ThreadMXBean) ManagementFactory.getThreadMXBean();
    private static volatile Object sink;

    public static void main(final String[] args)
    {
        run(22, 22, 11, 0);
        run(20, 18, 24, 0);
        run(38, 28, 33, 8);
    }

    private static void run(final int x, final int y, final int z, final int count)
    {
        final long thread = Thread.currentThread().getId();
        final long[] allocation = new long[15];
        final long[] ns = new long[allocation.length];
        final short[][][] blocks = new short[y][z][x];
        final CompoundTag[] entities = new CompoundTag[count];
        for (int i = 0; i < count; ++i)
        {
            final ListTag pos = new ListTag();
            pos.add(DoubleTag.valueOf(i + 0.5));
            pos.add(DoubleTag.valueOf(1.0));
            pos.add(DoubleTag.valueOf(2.5));
            final CompoundTag entity = new CompoundTag();
            entity.put("Pos", pos);
            entities[i] = entity;
        }
        final BlockPos anchor = new BlockPos(0, 1, 2);
        for (int i = -8; i < ns.length; i++)
        {
            final Blueprint plan = new Blueprint((short) x, (short) y, (short) z, (short) 1,
              Collections.singletonList(null), blocks, new CompoundTag[0], List.of());
            plan.setEntities(entities);
            plan.setCachePrimaryOffset(anchor);
            final long before = COUNTER.getThreadAllocatedBytes(thread);
            final long start = System.nanoTime();
            final var info = plan.getBluePrintPositionInfo(plan.getPrimaryBlockOffset(), true);
            sink = info;
            final long end = System.nanoTime();
            final long after = COUNTER.getThreadAllocatedBytes(thread);
            if (!info.getBlockInfo().getPos().equals(anchor) || info.getEntities().length != Math.min(count, 1))
            {
                throw new AssertionError("Incorrect anchor or entities");
            }
            if (i >= 0)
            {
                allocation[i] = after - before;
                ns[i] = end - start;
            }
        }
        Arrays.sort(allocation);
        Arrays.sort(ns);
        System.out.println("CELL_REPORT " + x * y * z + " " + count + " " + allocation[7] + " " + ns[7]);
    }
}
