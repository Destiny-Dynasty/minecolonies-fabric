package com.minecolonies.api.entity.ai.pathfinding;

import java.util.ArrayDeque;
import com.minecolonies.api.util.BlockPosUtil;
import com.minecolonies.api.util.EntityUtils;
import net.minecraft.world.entity.Mob;
import net.minecraft.core.BlockPos;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Abstract class for the walkToProxy.
 */
public abstract class AbstractWalkToProxy implements IWalkToProxy
{
    /**
     * The distance the entity can path directly without the proxy.
     */
    private static final int MIN_RANGE_FOR_DIRECT_PATH = 400;

    /**
     * The min distance a entity has to have to a proxy.
     */
    private static final int MIN_DISTANCE = 25;

    /**
     * Range to the proxy.
     */
    private static final int PROXY_RANGE = 3;

    /**
     * The entity entity associated with the proxy.
     */
    private final Mob entity;

    /**
     * List of proxies the entity has to follow.
     */
    private final ArrayDeque<BlockPos> proxyList = new ArrayDeque<>(2);

    /**
     * The current proxy the citizen paths to.
     */
    private BlockPos currentProxy;

    /**
     * Current target the entity has.
     */
    private BlockPos target;

    /**
     * Creates a walkToProxy for a certain entity.
     *
     * @param entity the entity.
     */
    protected AbstractWalkToProxy(final Mob entity)
    {
        this.entity = entity;
    }

    /**
     * Leads the entity to a certain position due to proxies.
     *
     * @param target the position.
     * @param range  the range.
     * @return true if arrived.
     */
    public boolean walkToBlock(@NotNull final BlockPos target, final int range)
    {
        return walkToBlock(target, range, true);
    }

    /**
     * Leads the entity to a certain position due to proxies.
     *
     * @param target the target position.
     * @param range  the range.
     * @param onMove entity on move or not?
     * @return true if arrived.
     */
    public boolean walkToBlock(@NotNull final BlockPos target, final int range, final boolean onMove)
    {
        if (!target.equals(this.target))
        {
            this.resetProxyList();
            this.target = target.immutable();
        }

        final BlockPos pos = entity.blockPosition();
        final double distanceToPath = careAboutY()
                                        ? BlockPosUtil.getDistanceSquared(pos, target) : BlockPosUtil.getDistanceSquared2D(pos, target);

        if (distanceToPath <= MIN_RANGE_FOR_DIRECT_PATH)
        {
            if (distanceToPath <= MIN_DISTANCE)
            {
                currentProxy = null;
            }
            else
            {
                currentProxy = target;
            }

            proxyList.clear();
            return takeTheDirectPath(target, range, onMove);
        }

        if (currentProxy == null)
        {
            currentProxy = fillProxyList(target, distanceToPath);
        }

        final double distanceToProxy = BlockPosUtil.getDistanceSquared(pos, currentProxy);
        final double distanceToNextProxy = proxyList.isEmpty() ? BlockPosUtil.getDistanceSquared(pos, target)
                                             : BlockPosUtil.getDistanceSquared(pos, proxyList.getFirst());
        final double distanceProxyNextProxy = proxyList.isEmpty() ? BlockPosUtil.getDistanceSquared(currentProxy, target)
                                                : BlockPosUtil.getDistanceSquared(currentProxy, proxyList.getFirst());

        if (distanceToProxy < MIN_DISTANCE || distanceToNextProxy < distanceProxyNextProxy)
        {
            if (proxyList.isEmpty())
            {
                currentProxy = target;
                return takeTheDirectPath(target, range, onMove);
            }

            currentProxy = proxyList.removeFirst();
        }

        if (currentProxy != null && !isLivingAtSiteWithMove(entity, currentProxy.getX(), currentProxy.getY(), currentProxy.getZ(), PROXY_RANGE))
        {
            //only walk to the block
            return !onMove;
        }

        return !onMove;
    }

    /**
     * Getter for the proxyList.
     *
     * @return a copy of the list
     */
    public List<BlockPos> getProxyList()
    {
        return new ArrayList<>(proxyList);
    }

    /**
     * Add an entry to the proxy list.
     *
     * @param pos the position to add.
     */
    public void addToProxyList(final BlockPos pos)
    {
        if (!pos.equals(proxyList.peekLast())) proxyList.addLast(pos.immutable());
    }

    /**
     * Method to call to detect if an entity living is at site with move.
     *
     * @param entity the entity to check.
     * @param x      the x value.
     * @param y      the y value.
     * @param z      the z value.
     * @param range  the range.
     * @return true if so.
     */
    public boolean isLivingAtSiteWithMove(final Mob entity, final int x, final int y, final int z, final int range)
    {
        if (!EntityUtils.isLivingAtSiteWithMove(entity, x, y, z, range))
        {
            EntityUtils.tryMoveLivingToXYZ(entity, x, y, z);
            return false;
        }
        return true;
    }

    /**
     * Getter for the entity accociated with the proxy.
     *
     * @return the entity.
     */
    public Mob getEntity()
    {
        return entity;
    }

    /**
     * Take the direct path to a certain location.
     *
     * @param target the target position.
     * @param range  the range.
     * @param onMove entity on move or not?
     * @return true if arrived.
     */
    private boolean takeTheDirectPath(@NotNull final BlockPos target, final int range, final boolean onMove)
    {
        final boolean arrived;

        if (onMove)
        {
            final int targetY = careAboutY() ? target.getY() : entity.blockPosition().getY();
            arrived = isLivingAtSiteWithMove(entity, target.getX(), target.getY(), target.getZ(), range)
                        || EntityUtils.isLivingAtSite(entity, target.getX(), targetY, target.getZ(), range + 1);
        }
        else
        {
            arrived = !EntityUtils.isLivingAtSite(entity, target.getX(), target.getY(), target.getZ(), range);
        }

        if (arrived)
        {
            this.target = null;
        }
        return arrived;
    }

    /**
     * Calculates a list of proxies to a certain target for a entity.
     *
     * @param target         the target.
     * @param distanceToPath the complete distance.
     * @return the first position to path to.
     */
    @NotNull
    private BlockPos fillProxyList(@NotNull final BlockPos target, final double distanceToPath)
    {
        @Nullable BlockPos proxyPoint = getSpecializedProxy(target, distanceToPath);
        final BlockPos pos = entity.blockPosition();

        if (proxyPoint == null)
        {
            proxyPoint = getProxy(target, pos, distanceToPath);
        }

        // A mine entry may precede the queued underground waypoints.
        if (proxyPoint.equals(proxyList.peekFirst())) proxyList.removeFirst();

        return proxyPoint;
    }

    /**
     * Reset the proxy.
     */
    private void resetProxyList()
    {
        currentProxy = null;
        proxyList.clear();
    }

    /**
     * Returns a proxy point to the goal.
     *
     * @param target         the target.
     * @param position       the position.
     * @param distanceToPath the total distance.
     * @return a proxy or, if not applicable null.
     */
    @NotNull
    protected BlockPos getProxy(@NotNull final BlockPos target, @NotNull final BlockPos position, final double distanceToPath)
    {
        final var waypoints = getWayPoints();
        final boolean useHeight = careAboutY();
        BlockPos origin = position;
        double remaining = distanceToPath;
        while (!waypoints.isEmpty())
        {
            double bestWeight = Double.MAX_VALUE;
            BlockPos best = null;
            double nextDistance = 0;
            for (final BlockPos point : waypoints)
            {
                final double leg = useHeight ? BlockPosUtil.getDistanceSquared(origin, point) : BlockPosUtil.getDistanceSquared2D(origin, point);
                if (leg <= MIN_DISTANCE || leg >= remaining || leg * leg >= bestWeight) continue;
                final double toTarget = useHeight ? BlockPosUtil.getDistanceSquared(point, target) : BlockPosUtil.getDistanceSquared2D(point, target);
                final double weight = leg * leg + toTarget + toTarget;
                if (weight < bestWeight && toTarget * 1.5 < remaining && !proxyList.contains(point))
                {
                    bestWeight = weight;
                    best = point;
                    nextDistance = toTarget;
                }
            }
            if (best == null) break;
            proxyList.addLast(best);
            remaining = nextDistance;
            origin = best;
        }
        return firstProxyOr(target);
    }

    protected final BlockPos firstProxyOr(final BlockPos fallback)
    {
        return proxyList.isEmpty() ? fallback : proxyList.getFirst();
    }

    @Override
    public BlockPos getCurrentProxy()
    {
        return currentProxy;
    }

    @Override
    public void reset()
    {
        resetProxyList();
        this.target = null;
    }
}
