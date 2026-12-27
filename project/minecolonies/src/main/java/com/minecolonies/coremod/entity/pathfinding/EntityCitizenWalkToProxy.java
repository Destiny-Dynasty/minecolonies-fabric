package com.minecolonies.coremod.entity.pathfinding;

import org.jetbrains.annotations.Nullable;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.entity.ai.pathfinding.AbstractWalkToProxy;
import com.minecolonies.api.entity.citizen.AbstractEntityCitizen;
import com.minecolonies.api.util.BlockPosUtil;
import com.minecolonies.coremod.colony.buildings.AbstractBuildingGuards;
import com.minecolonies.coremod.colony.buildings.modules.MinerLevelManagementModule;
import com.minecolonies.coremod.colony.buildings.modules.settings.GuardTaskSetting;
import com.minecolonies.coremod.colony.buildings.workerbuildings.BuildingMiner;
import com.minecolonies.coremod.colony.jobs.AbstractJobGuard;
import com.minecolonies.coremod.colony.jobs.JobMiner;
import com.minecolonies.coremod.entity.ai.citizen.miner.MinerLevel;
import com.minecolonies.coremod.entity.ai.citizen.miner.Node;
import net.minecraft.core.BlockPos;

import java.util.*;

public class EntityCitizenWalkToProxy extends AbstractWalkToProxy
{
    /**
     * Lead the miner to the other side of the shaft.
     */
    private static final int OTHER_SIDE_OF_SHAFT = 6;

    /**
     * The worker entity associated with the proxy.
     */
    private final AbstractEntityCitizen citizen;

    /**
     * Creates a walkToProxy for a certain worker.
     *
     * @param entity the citizen entity.
     */
    public EntityCitizenWalkToProxy(final AbstractEntityCitizen entity)
    {
        super(entity);
        this.citizen = entity;
    }

    @Override
    public Set<BlockPos> getWayPoints()
    {
        if (citizen.getCitizenColonyHandler().getColony() == null)
        {
            return Collections.emptySet();
        }

        return citizen.getCitizenColonyHandler().getColony().getWayPointSnapshot().keySet();
    }

    @Override
    public boolean careAboutY()
    {
        return true;
    }

    @Override
    @Nullable
    public BlockPos getSpecializedProxy(final BlockPos target, final double distanceToPath)
    {
        final IBuilding building = citizen.getCitizenColonyHandler().getWorkBuilding();
        final var job = citizen.getCitizenJobHandler().getColonyJob();
        if (job instanceof JobMiner && building instanceof BuildingMiner mine) return getMinerProxy(target, mine);
        if (job instanceof AbstractJobGuard && building instanceof AbstractBuildingGuards guard
              && GuardTaskSetting.PATROL_MINE.equals(guard.getTask()) && guard.getMinePos() != null
              && guard.getColony().getBuildingManager().getBuilding(guard.getMinePos()) instanceof BuildingMiner mine)
        {
            return getMinerProxy(target, mine);
        }
        return null;
    }

    @Nullable
    private BlockPos getMinerProxy(final BlockPos target, final BuildingMiner building)
    {
        final MinerLevel level = building.getFirstModuleOccurance(MinerLevelManagementModule.class).getCurrentLevel();
        final BlockPos ladder = building.getLadderLocation();
        if (level == null || ladder == null || building.getCobbleLocation() == null) return null;

        final BlockPos start = citizen.blockPosition();
        final int depth = level.getDepth();
        final boolean fromMine = start.getY() <= depth + 2;
        final boolean toMine = target.getY() <= depth + 2;
        if (!fromMine && !toMine) return null;

        final BlockPos hut = building.getPosition();
        final BlockPos step = ladder.subtract(building.getCobbleLocation());
        final BlockPos shaft = new BlockPos(ladder.getX() + step.getX() * OTHER_SIDE_OF_SHAFT, depth, ladder.getZ() + step.getZ() * OTHER_SIDE_OF_SHAFT);
        if (!fromMine)
        {
            getProxy(hut, start, BlockPosUtil.getDistanceSquared(start, hut));
            addToProxyList(hut);
            if (hut.getY() - depth > 25)
            {
                addToProxyList(new BlockPos(ladder.getX() + step.getX(), depth + (hut.getY() - depth) / 2, ladder.getZ() + step.getZ()));
            }
            addToProxyList(shaft);
        }
        final Node from = fromMine ? level.nearestCompleted(start) : level.getLadderNode();
        final Node to = toMine ? level.nearestCompleted(target) : level.getLadderNode();
        for (final Node node : level.route(from, to))
        {
            addToProxyList(node == level.getLadderNode() ? shaft : new BlockPos(node.getX(), depth + 2, node.getZ()));
        }
        if (!toMine)
        {
            if (from == level.getLadderNode()) addToProxyList(shaft);
            addToProxyList(hut);
            return getProxy(target, hut, BlockPosUtil.getDistanceSquared(hut, target));
        }
        return firstProxyOr(target);
    }
}
