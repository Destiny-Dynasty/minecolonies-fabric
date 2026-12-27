package com.minecolonies.coremod.entity.ai.citizen.builder;

import com.minecolonies.api.util.BlockPosUtil;
import com.minecolonies.coremod.entity.pathfinding.pathjobs.PathJobMoveCloseToXNearY;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;

import static com.minecolonies.api.util.constant.CitizenConstants.STANDARD_WORKING_RANGE;

/** One bounded, ordered preview of operations in the same blueprint stage. */
final class BuilderWorkWindow
{
    static final int CAPACITY = Integer.SIZE;

    private final BlockPos[] targets = new BlockPos[CAPACITY];
    private final int[] coverage = new int[CAPACITY];
    private int first;
    private int end;
    private boolean prepared;
    private boolean verticalReach;
    private double height;

    int size() { return end - first; }
    boolean isEmpty() { return first == end; }
    BlockPos get(final int index) { return targets[first + index]; }

    void clear()
    {
        Arrays.fill(targets, first, end, null);
        first = end = 0;
        prepared = false;
    }

    void add(final BlockPos target)
    {
        targets[end++] = target.immutable();
        prepared = false;
    }

    int indexOf(final BlockPos pos)
    {
        for (int i = first; i < end; i++)
        {
            if (targets[i].equals(pos)) return i - first;
        }
        return -1;
    }

    void completeThrough(final int index)
    {
        final int next = first + index + 1;
        Arrays.fill(targets, first, next, null);
        first = next;
    }

    // A bit records geometric reach, never terrain safety. The worker rechecks the
    // floor and the actual next operation in the world before accepting any position.
    private void prepare(final double eyeHeight, final boolean vertical)
    {
        if (prepared && verticalReach == vertical && (vertical || eyeHeight == height)) return;
        verticalReach = vertical;
        height = eyeHeight;
        for (int i = first; i < end; i++)
        {
            int mask = 0;
            for (int j = first; j < end; j++)
            {
                if (vertical
                  ? PathJobMoveCloseToXNearY.isWithinHorizontalWorkRange(targets[i], targets[j], STANDARD_WORKING_RANGE)
                  : PathJobMoveCloseToXNearY.isWithinWorkRange(targets[i], targets[j], eyeHeight, STANDARD_WORKING_RANGE))
                {
                    mask |= 1 << j;
                }
            }
            coverage[i] = mask;
        }
        prepared = true;
    }

    int countFrom(final Vec3 feet, final double eyeHeight, final boolean vertical)
    {
        int count = 0;
        for (int i = first; i < end; i++)
        {
            if (vertical
              ? PathJobMoveCloseToXNearY.isWithinHorizontalWorkRange(feet, targets[i], STANDARD_WORKING_RANGE)
              : PathJobMoveCloseToXNearY.isWithinWorkRange(feet, targets[i], eyeHeight, STANDARD_WORKING_RANGE)) count++;
        }
        return count;
    }

    BlockPos chooseAnchor(final BlockPos current, final Vec3 feet, final BlockPos site, @Nullable final BlockPos previous,
                          final double eyeHeight, final boolean vertical)
    {
        if (size() < 2) return site;
        prepare(eyeHeight, vertical);
        BlockPos best = targets[first];
        double bestScore = Double.NEGATIVE_INFINITY;
        for (int i = first; i < end; i++)
        {
            final BlockPos candidate = targets[i];
            // Only the current cell can use fractional feet coordinates. Re-evaluate it
            // every time. All remaining candidates use the center of a stationary cell.
            final int covered = !vertical && candidate.equals(current)
              ? countFrom(feet, eyeHeight, false)
              : Integer.bitCount(coverage[i] >>> first);
            final double score = covered * 100.0D
              - BlockPosUtil.getDistance2D(current, candidate) * 2.0D
              - BlockPosUtil.getDistance2D(site, candidate) * 0.25D
              + (candidate.equals(previous) ? 1.0D : 0.0D);
            if (score > bestScore)
            {
                bestScore = score;
                best = candidate;
            }
        }
        return best;
    }

    @Override
    public String toString()
    {
        return Arrays.toString(Arrays.copyOfRange(targets, first, end));
    }
}
