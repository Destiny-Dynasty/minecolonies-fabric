package com.minecolonies.coremod.entity.pathfinding.pathjobs;

import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.entity.pathfinding.PathingOptions;
import com.minecolonies.coremod.entity.pathfinding.ChunkCache;
import com.minecolonies.coremod.entity.citizen.EntityCitizen;
import com.minecolonies.coremod.entity.pathfinding.MNode;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * Path job to find a path between buildings
 */
public class PathJobPathway extends AbstractPathJob
{
    /**
     * Buildings to avoid
     */
    private final BuildingBounds[] buildings;

    public PathJobPathway(
      final int colonyID,
      final List<IBuilding> buildings,
      final Level world,
      @NotNull final BlockPos start, final BlockPos end, final int range, final EntityCitizen citizen)
    {
        super(world, start, end, range, citizen);
        ((ChunkCache) this.world).captureClaims(colonyID);
        this.buildings = buildings.stream().map(building -> BuildingBounds.capture(building, false))
          .filter(bounds -> !bounds.contains(start) && !bounds.contains(end)).toArray(BuildingBounds[]::new);
        setPathingOptions(new PathingOptions().withJumpCost(100).withStartSwimCost(30).withSwimCost(5).withCanSwim(true).withCanEnterDoors(true));
    }

    @Override
    protected double computeHeuristic(final BlockPos pos)
    {
        final int weight = ((ChunkCache) world).claimWeight(pos);
        return Math.sqrt(end.distSqr(pos)) / Math.max(weight, 1);
    }

    @Override
    protected boolean isAtDestination(final MNode n)
    {
        return (end.distSqr(n.pos) < 5 * 5);
    }

    @Override
    protected double getNodeResultScore(final MNode n)
    {
        final double dist = Math.sqrt(end.distSqr(n.pos));
        if (dist < 15)
        {
            return n.getCost();
        }

        return dist;
    }

    @Override
    protected boolean isPassable(@NotNull final BlockState state, final BlockPos pos, final MNode currentNode, final boolean head)
    {
        if (!super.isPassable(state, pos, currentNode, head)) return false;
        for (final BuildingBounds building : buildings)
        {
            if (building.contains(pos)) return false;
        }
        return true;
    }

    @Override
    protected double calcAdditionalCost(final double stepCost, final MNode parent, final BlockPos pos, final BlockState state)
    {
        if (parent.parent != null && parent.pos.getX() == parent.parent.pos.getX() && pos.getX() != parent.pos.getX())
        {
            return stepCost * 10;
        }

        if (parent.parent != null && parent.pos.getZ() == parent.parent.pos.getZ() && pos.getZ() != parent.pos.getZ())
        {
            return stepCost * 10;
        }

        return stepCost;
    }
}
