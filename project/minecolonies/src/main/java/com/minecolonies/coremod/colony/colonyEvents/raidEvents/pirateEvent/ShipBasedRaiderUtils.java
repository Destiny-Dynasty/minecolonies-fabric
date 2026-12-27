package com.minecolonies.coremod.colony.colonyEvents.raidEvents.pirateEvent;

import org.jetbrains.annotations.Nullable;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.colonyEvents.IColonyRaidEvent;
import com.minecolonies.api.util.BlockPosUtil;
import com.minecolonies.api.util.WorldUtil;
import com.minecolonies.coremod.MineColonies;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AirBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import static com.minecolonies.api.util.constant.Constants.STORAGE_STYLE;
import static com.minecolonies.api.util.constant.NbtTagConstants.TAG_COLONY_ID;
import static com.minecolonies.api.util.constant.NbtTagConstants.TAG_EVENT_ID;

/**
 * Utils for Colony pirate events
 */
public final class ShipBasedRaiderUtils
{
    /**
     * Folder name for the pirate ship schematics
     */
    public static final String SHIP_FOLDER = "/ships/";

    /**
     * Distance at which spawners are active
     */
    private static final int SPAWNER_DISTANCE = 30;

    /**
     * Private constructor to hide the implicit public one.
     */
    private ShipBasedRaiderUtils()
    {
        /*
         * Intentionally left empty.
         */
    }

    /**
     * Used to trigger a pirate event.
     *
     * @param targetSpawnPoint the target spawn point.
     * @param colony           the target colony.
     * @param blueprint        the ship blueprint.
     * @param event            the raids event.
     * @return true if successful.
     */
    public static boolean spawnPirateShip(
      final BlockPos targetSpawnPoint,
      final IColony colony,
      final Blueprint blueprint,
      final IColonyRaidEvent event)
    {
        return colony.getEventManager()
                .getStructureManager()
                .spawnTemporaryStructure(blueprint, targetSpawnPoint, event.getID());
    }

    /**
     * Setup a spawner.
     *
     * @param location the location to set it up at.
     * @param world    the world to place it in.
     * @param mob      the mob to spawn.
     * @param event    the event.
     * @param colonyId the colony id.
     */
    public static void setupSpawner(final BlockPos location, final Level world, final EntityType<?> mob, final IColonyRaidEvent event, final int colonyId)
    {
        world.removeBlock(location, false);
        world.setBlockAndUpdate(location, Blocks.SPAWNER.defaultBlockState());
        final SpawnerBlockEntity spawner = new SpawnerBlockEntity(location, Blocks.SPAWNER.defaultBlockState());

        com.minecolonies.fabric.compat.FabricVanillaCompat.setSpawnerRequiredPlayerRange(spawner.getSpawner(), SPAWNER_DISTANCE);
        spawner.getSpawner().setEntityId(mob, world, world.getRandom(), location);
        // Sets nbt for mobs to spawn, assumes colony in same dimension as mob.
        com.minecolonies.fabric.compat.FabricVanillaCompat.getSpawnerEntityTag(spawner.getSpawner()).putInt(TAG_EVENT_ID, event.getID());
        com.minecolonies.fabric.compat.FabricVanillaCompat.getSpawnerEntityTag(spawner.getSpawner()).putInt(TAG_COLONY_ID, colonyId);

        event.addSpawner(location);
        world.setBlockEntity(spawner);
    }

    /**
     * Checks whether a pirate event is possible at this place.
     *
     * @param colony     the colony.
     * @param spawnPoint the spawn point.
     * @param raidLevel  the raid level.
     * @param rotation   the rotation.
     * @return true if successful.
     */
    public static boolean canSpawnShipAt(final IColony colony, final BlockPos spawnPoint, final int raidLevel, final int rotation, final String shipName)
    {
        return prepareShip(colony, spawnPoint, raidLevel, rotation, shipName) != null;
    }

    /** Return the same rotated plan used for validation. Placement need not open or decode it again. */
    @Nullable
    public static Blueprint prepareShip(final IColony colony, final BlockPos spawnPoint, final int raidLevel, final int rotation, final String shipName)
    {
        final Level world = colony.getWorld();
        if (world == null || spawnPoint.equals(colony.getCenter()) || spawnPoint.getY() > MineColonies.getConfig().getServer().maxYForBarbarians.get()
              || !WorldUtil.isBlockLoaded(world, spawnPoint))
        {
            return null;
        }
        final String shipSize = ShipSize.getShipForRaiderAmount(raidLevel).schematicPrefix + shipName;
        final Blueprint blueprint = StructurePacks.getBlueprint(STORAGE_STYLE, "decorations" + SHIP_FOLDER + shipSize + ".blueprint");
        if (blueprint == null) return null;
        blueprint.rotateWithMirror(BlockPosUtil.getRotationFromRotations(rotation), Mirror.NONE, world);
        return canPlaceShipAt(spawnPoint, blueprint, world) || canPlaceShipAt(spawnPoint.below(), blueprint, world) ? blueprint : null;
    }

    private static final Predicate<BlockState> WATER_OR_ICE = state -> state.liquid() || state.is(BlockTags.ICE)
      || !state.blocksMotion() && state.getFluidState().is(FluidTags.WATER);
    private static final List<Predicate<BlockState>> SHIP_MATERIALS = List.of(WATER_OR_ICE);
    private static final List<Predicate<BlockState>> SKY_SHIP_MATERIALS = List.of(WATER_OR_ICE, BlockState::isAir);

    /**
     * Checks whether the structure fits the position.
     *
     * @param pos   the position to check
     * @param ship  the ship structure to check
     * @param world the world to use
     * @return true if ship fits
     */
    public static boolean canPlaceShipAt(final BlockPos pos, final Blueprint ship, final Level world)
    {
        if (ship == null || world == null) return false;
        final BlockPos zeroPos = pos.subtract(ship.getPrimaryBlockOffset());
        return isSurfaceAreaMostlyMaterial(MineColonies.getConfig().getServer().skyRaiders.get() ? SKY_SHIP_MATERIALS : SHIP_MATERIALS,
          world, pos.getY(), zeroPos, zeroPos.offset(ship.getSizeX() - 1, 0, ship.getSizeZ() - 1), 0.85);
    }

    /**
     * Returns true when most parts of the given area are water, more then 90%
     *
     * @param materials       the materials.
     * @param world           Blockacces to use
     * @param baseY           the base y pos.
     * @param from            First corner of search rectangle
     * @param to              Second corner of search rectangle
     * @param percentRequired the required percentage.
     * @return true if enough water surface blocks are found
     */
    public static boolean isSurfaceAreaMostlyMaterial(
      @NotNull final List<Predicate<BlockState>> materials,
      @NotNull final Level world,
      final int baseY, @NotNull final BlockPos from,
      @NotNull final BlockPos to,
      final double percentRequired)
    {
        final int minX = Math.min(from.getX(), to.getX());
        final int minZ = Math.min(from.getZ(), to.getZ());
        final int maxX = Math.max(from.getX(), to.getX());
        final int maxZ = Math.max(from.getZ(), to.getZ());
        if (world.isOutsideBuildHeight(baseY) || world.isOutsideBuildHeight(baseY + 5)
              || !WorldUtil.areChunksLoaded(world, minX, minZ, maxX, maxZ)) return false;
        final long count = (maxX - minX + 1L) * (maxZ - minZ + 1L);
        long allowedMisses = count - (long) Math.ceil(count * percentRequired);
        final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int x = minX; x <= maxX; ++x)
        {
            for (int z = minZ; z <= maxZ; ++z)
            {
                final BlockState state = world.getBlockState(cursor.set(x, baseY, z));
                boolean suitable = false;
                for (int i = 0; i < materials.size(); ++i)
                {
                    if (materials.get(i).test(state))
                    {
                        suitable = true;
                        break;
                    }
                }
                for (int height = 1; suitable && height <= 5; ++height)
                {
                    suitable = !world.getBlockState(cursor.setY(baseY + height)).blocksMotion();
                }
                if (!suitable && --allowedMisses < 0) return false;
            }
        }
        return true;
    }

    /**
     * Returns a loaded blockpos towards the colony center
     *
     * @param startPos       the start position
     * @param colony         the colony to use
     * @param maxDistance    the max distance to go
     * @param maxDistancePos the position from where to calc the max distance.
     * @param minDistance    the min distance from colony center allowed
     * @param accuracy       the accuracy of steps to check in percent, min 1.
     * @return the position.
     */
    public static BlockPos getLoadedPositionTowardsCenter(
      final BlockPos startPos,
      final IColony colony,
      final int maxDistance,
      final BlockPos maxDistancePos,
      final int minDistance,
      final int accuracy)
    {
        if (accuracy < 1)
        {
            return null;
        }

        if (WorldUtil.isBlockLoaded(colony.getWorld(), startPos))
        {
            return BlockPosUtil.findAround(colony.getWorld(),
              startPos,
              30,
              3,
              (world, pos) -> (world.getBlockState(pos).canOcclude() || world.getBlockState(pos).liquid()) && world.getBlockState(
                pos.above()).isAir() && world.getBlockState(pos.above(2)).isAir());
        }

        BlockPos diff = colony.getCenter().subtract(startPos);
        diff = new BlockPos(diff.getX() / accuracy, diff.getY() / accuracy, diff.getZ() / accuracy);

        final int sqMaxDist = maxDistance * maxDistance;
        final int sqMinDist = minDistance * minDistance;

        BlockPos tempPos = new BlockPos(startPos);

        for (int i = 0; i < accuracy; i++)
        {
            tempPos = tempPos.offset(diff);

            if (BlockPosUtil.getDistanceSquared2D(maxDistancePos, tempPos) > sqMaxDist || BlockPosUtil.getDistanceSquared2D(tempPos, colony.getCenter()) < sqMinDist)
            {
                return null;
            }

            if (WorldUtil.isBlockLoaded(colony.getWorld(), tempPos))
            {
                return BlockPosUtil.getFloor(tempPos, colony.getWorld());
            }
        }
        return null;
    }

    /**
     * Finds a spawnpoint for pirates on a ship
     *
     * @param spawnPos the ships spawnpoint
     * @param world    the world
     * @param radius   the radius to check for.
     * @return the position.
     */
    public static BlockPos findSpawnPosOnShip(final BlockPos spawnPos, final Level world, final int radius)
    {
        for (int y = 0; y <= radius * 2; y += 2)
        {
            for (int x = -radius; x <= radius; x++)
            {
                for (int z = -radius; z <= radius; z++)
                {
                    if (world.getBlockState(spawnPos.offset(x, y, z)).getBlock() instanceof AirBlock && world.getBlockState(spawnPos.offset(x, y + 1, z))
                      .getBlock() instanceof AirBlock)
                    {
                        return spawnPos.offset(x, y, z);
                    }
                }
            }
        }

        return spawnPos;
    }

    /**
     * Creates a list of waypoints of a path
     *
     * @param path
     * @param spacing min distance between waypoints
     * @return list of waypoints
     */
    public static List<BlockPos> createWaypoints(final Level world, final Path path, final int spacing)
    {
        final List<BlockPos> wayPoints = new ArrayList<>();
        if (path == null) return wayPoints;

        BlockPos lastPoint = null;
        for (int i = 0, count = path.getNodeCount(); i < count; ++i)
        {
            final var node = path.getNode(i);
            if (lastPoint != null && Math.abs(lastPoint.getX() - node.x) + Math.abs(lastPoint.getY() - node.y)
                  + Math.abs(lastPoint.getZ() - node.z) <= spacing) continue;
            final BlockPos point = node.asBlockPos();
            if (WorldUtil.isBlockLoaded(world, point) && world.getBlockState(point).isAir())
            {
                wayPoints.add(point);
                lastPoint = point;
            }
        }
        return wayPoints;
    }

    /**
     * Chooses the next position to go to
     *
     * @param startPos  the Position we're starting from
     * @param target    original destination
     * @param wayPoints waypoints to compare
     * @return position to go to
     */
    public static BlockPos chooseWaypointFor(final List<BlockPos> wayPoints, final BlockPos startPos, final BlockPos target)
    {
        // The same route can be published in either direction. Ignore points behind
        // the raider and points already reached. A single useful waypoint is enough.
        final int remaining = startPos.distManhattan(target);
        BlockPos next = target;
        int nearest = remaining;
        int onward = remaining;
        for (final BlockPos waypoint : wayPoints)
        {
            final int distance = startPos.distManhattan(waypoint);
            if (distance <= 5 || distance >= remaining || distance > nearest) continue;
            final int toTarget = waypoint.distManhattan(target);
            if (toTarget < remaining && (distance < nearest || toTarget < onward))
            {
                next = waypoint;
                nearest = distance;
                onward = toTarget;
            }
        }
        return next;
    }
}
