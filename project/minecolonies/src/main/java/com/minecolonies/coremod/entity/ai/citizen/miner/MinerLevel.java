package com.minecolonies.coremod.entity.ai.citizen.miner;
import com.minecolonies.api.util.BlockPosUtil;
import com.minecolonies.api.util.Log;
import com.minecolonies.api.util.Vec2i;
import com.minecolonies.coremod.colony.buildings.workerbuildings.BuildingMiner;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.*;

import static com.minecolonies.coremod.entity.ai.citizen.miner.Node.NodeType.*;

/**
 * Miner Level Data StructureIterator.
 * <p>
 * A Level contains all the nodes for one level of the mine.
 */
public class MinerLevel
{
    /**
     * Tags used to store and retrieve level data from NBT.
     */
    private static final String TAG_DEPTH      = "Depth";
    private static final String TAG_NODES      = "Nodes";
    private static final String TAG_LADDERX    = "LadderX";
    private static final String TAG_LADDERZ    = "LadderZ";
    private static final String TAG_OPEN_NODES = "OpenNodes";
    private static final String TAG_LEVEL_SIGN = "LevelSign";

    /**
     * Possible rotations.
     */
    private static final int              ROTATE_ONCE        = 1;
    private static final int              ROTATE_TWICE       = 2;
    private static final int              ROTATE_THREE_TIMES = 3;
    private static final int              MAX_ROTATIONS      = 4;
    /**
     * Random object needed for some tasks.
     */
    private static final Random           rand               = new Random();
    /**
     * Number to choose random types. It's random.nextInt(RANDOM_TYPES),
     */
    private static final int              RANDOM_TYPES       = 4;
    /**
     * The number of nodes that need to be built near the main shaft before randomly picking the next
     */
    private static final int              MINIMUM_NODES_FOR_RANDOM = 10;
    /**
     * The hashMap of nodes, check for nodes with the tuple of the parent x and z.
     */
    @NotNull
    private final        Map<Vec2i, Node> nodes              = new HashMap<>();
    /**
     * The queue of open Nodes. Get a new node to work on here.
     */
    @NotNull
    private final Set<Node> openNodes = new LinkedHashSet<>();
    private List<Node> patrolNodes;

    /**
     * The depth of the level stored as the y coordinate.
     */
    private final int depth;

    /**
     * The node of the ladder.
     */
    private final Node ladderNode;

    /**
     * The node of the ladder.
     */
    @Nullable
    private BlockPos levelSign;

    /**
     * Offset number to make build nodes count proper
     */
    private static final int BUILT_NODES_OFFSET = -2;

    /**
     * Create a new level model.
     *
     * @param buildingMiner reference to the miner building.
     * @param depth         the depth of this level.
     * @param levelSign     the position of the level sign.
     */
    public MinerLevel(@NotNull final BuildingMiner buildingMiner, final int depth, final BlockPos levelSign)
    {
        this.depth = depth;
        this.levelSign = levelSign;

        final int cobbleX = buildingMiner.getCobbleLocation().getX();
        final int cobbleZ = buildingMiner.getCobbleLocation().getZ();

        final BlockPos vector = buildingMiner.getLadderLocation().subtract(buildingMiner.getCobbleLocation());

        //check for orientation
        @NotNull final Vec2i cobbleCenter = new Vec2i(cobbleX - (vector.getX() * 3), cobbleZ - (vector.getZ() * 3));
        @NotNull final Vec2i ladderCenter = new Vec2i(cobbleX + (vector.getX() * 4), cobbleZ + (vector.getZ() * 4));

        //They are shaft and ladderBack, their parents are the shaft.
        @NotNull final Node cobbleNode = new Node(cobbleCenter.getX(), cobbleCenter.getZ(), ladderCenter);
        cobbleNode.setStyle(LADDER_BACK);
        cobbleNode.setStatus(Node.NodeStatus.COMPLETED);
        nodes.put(cobbleCenter, cobbleNode);

        ladderNode = new Node(ladderCenter.getX(), ladderCenter.getZ(), null);
        ladderNode.setStyle(SHAFT);
        ladderNode.setStatus(Node.NodeStatus.COMPLETED);
        nodes.put(ladderCenter, ladderNode);

        final List<Vec2i> nodeCenterList = new ArrayList<>(4);
        //Calculate the center positions of the new nodes.
        nodeCenterList.add(ladderNode.getNorthNodeCenter());
        nodeCenterList.add(ladderNode.getSouthNodeCenter());
        nodeCenterList.add(ladderNode.getEastNodeCenter());
        nodeCenterList.add(ladderNode.getWestNodeCenter());

        for (final Vec2i pos : nodeCenterList)
        {
            if (cobbleCenter.equals(pos) || ladderCenter.equals(pos))
            {
                continue;
            }
            final Node tempNode = new Node(pos.getX(), pos.getZ(), ladderCenter);
            tempNode.setStyle(TUNNEL);
            nodes.put(pos, tempNode);
            openNodes.add(tempNode);
        }
    }

    /**
     * Create a level from nbt.
     *
     * @param compound compound to use.
     */
    public MinerLevel(@NotNull final CompoundTag compound)
    {

        this.depth = compound.getInt(TAG_DEPTH);
        if (compound.contains(TAG_LEVEL_SIGN))
        {
            this.levelSign = BlockPosUtil.read(compound, TAG_LEVEL_SIGN);
        }
        else
        {
            this.levelSign = null;
        }

        final ListTag nodeTagList = compound.getList(TAG_NODES, Tag.TAG_COMPOUND);
        for (int i = 0; i < nodeTagList.size(); i++)
        {
            @NotNull final Node node = Node.createFromNBT(nodeTagList.getCompound(i));
            this.nodes.put(new Vec2i(node.getX(), node.getZ()), node);
        }

        final int ladderX = Mth.floor(compound.getDouble(TAG_LADDERX));
        final int ladderZ = Mth.floor(compound.getDouble(TAG_LADDERZ));
        final Vec2i ladderPos = new Vec2i(ladderX, ladderZ);
        Node shaft = nodes.get(ladderPos);
        if (shaft == null)
        {
            for (final Node node : nodes.values())
            {
                if (node.getStyle() == SHAFT)
                {
                    shaft = node;
                    break;
                }
            }
            if (shaft == null)
            {
                shaft = new Node(ladderX, ladderZ, null);
                shaft.setStyle(SHAFT);
                shaft.setStatus(Node.NodeStatus.COMPLETED);
                nodes.put(ladderPos, shaft);
            }
        }
        this.ladderNode = shaft;

        // Old saves contain separate copies for the node map, open queue and active cursor.
        // Share one mutable Node per coordinate, keeping the original queue order.
        final ListTag queue = compound.getList(TAG_OPEN_NODES, Tag.TAG_COMPOUND);
        for (int i = 0; i < queue.size(); ++i)
        {
            final Node saved = Node.createFromNBT(queue.getCompound(i));
            final Vec2i pos = new Vec2i(saved.getX(), saved.getZ());
            final Node existing = nodes.putIfAbsent(pos, saved);
            final Node node = existing == null ? saved : existing;
            if (saved.getStatus() == Node.NodeStatus.COMPLETED) node.setStatus(Node.NodeStatus.COMPLETED);
            if (isWorkSite(node)) openNodes.add(node);
        }
        for (final Node node : nodes.values())
        {
            if (!isWorkSite(node)) continue;
            if (!compound.contains(TAG_OPEN_NODES)) openNodes.add(node);
            else if (!openNodes.contains(node)) node.setStatus(Node.NodeStatus.COMPLETED);
        }
    }

    private boolean isWorkSite(final Node node)
    {
        return node.getStatus() != Node.NodeStatus.COMPLETED && node.getStyle() != SHAFT && node.getStyle() != LADDER_BACK
          && node.getStyle() != UNDEFINED && node.getParent() != null && nodes.get(node.getParent()) != null && nodes.get(node.getParent()) != node;
    }

    @Nullable
    public Node resolve(final Node node)
    {
        return node == null ? null : nodes.get(new Vec2i(node.getX(), node.getZ()));
    }

    @Nullable
    private Node firstOpenNode()
    {
        final Iterator<Node> iterator = openNodes.iterator();
        while (iterator.hasNext())
        {
            final Node node = iterator.next();
            if (isWorkSite(node)) return node;
            iterator.remove();
        }
        return null;
    }

    /**
     * Getter for a random Node in the level.
     *
     * @param node the last node.
     * @return any random node.
     */
    public Node getRandomNode(@Nullable final Node node)
    {
        Node nextNode = null;
        if (node == null || !nodes.containsKey(new Vec2i(node.getX(), node.getZ())))
        {
            return firstOpenNode();
        }

        if (getNumberOfBuiltNodes() > MINIMUM_NODES_FOR_RANDOM && rand.nextInt(RANDOM_TYPES) > 0)
        {
            nextNode = node.getRandomNextNode(this, 0);
        }
        return nextNode == null ? firstOpenNode() : nextNode;
    }

    private List<Node> completedNodes()
    {
        // Only allocate this list for mines with actual patrols. Never follow untrusted parent chains.
        if (patrolNodes == null)
        {
            patrolNodes = new ArrayList<>();
            for (final Node node : nodes.values())
            {
                if (node.getStatus() == Node.NodeStatus.COMPLETED && node.getStyle() != LADDER_BACK) patrolNodes.add(node);
            }
        }
        return patrolNodes;
    }

    /** Snap to the regular seven-block grid. Off-grid callers fall back to completed tunnels. */
    @NotNull
    public Node nearestCompleted(final BlockPos point)
    {
        final int stride = Node.DISTANCE_TO_NEXT_NODE;
        final int x = point.getX() - Math.floorMod(point.getX() - ladderNode.getX() + stride / 2, stride) + stride / 2;
        final int z = point.getZ() - Math.floorMod(point.getZ() - ladderNode.getZ() + stride / 2, stride) + stride / 2;
        final Node snapped = nodes.get(new Vec2i(x, z));
        if (snapped != null && snapped.getStatus() == Node.NodeStatus.COMPLETED && snapped.getStyle() != LADDER_BACK) return snapped;

        Node best = ladderNode;
        long distance = Long.MAX_VALUE;
        final List<Node> choices = completedNodes();
        for (int i = 0; i < choices.size(); ++i)
        {
            final Node candidate = choices.get(i);
            final long dx = (long) candidate.getX() - point.getX();
            final long dz = (long) candidate.getZ() - point.getZ();
            final long d = dx * dx + dz * dz;
            if (d < distance)
            {
                best = candidate;
                distance = d;
            }
        }
        return best;
    }

    /** Route through the common ancestor of two completed tunnels. Never select mining work here. */
    public List<Node> route(final Node from, final Node to)
    {
        if (from == to) return List.of();
        final List<Node> ascent = ancestors(from);
        final List<Node> descent = ancestors(to);
        if (ascent.isEmpty() || descent.isEmpty()) return List.of();
        int left = ascent.size() - 1;
        int right = descent.size() - 1;
        while (left >= 0 && right >= 0 && ascent.get(left) == descent.get(right))
        {
            --left;
            --right;
        }
        // Both paths terminate at the same shaft. Include the fork once, exclude the origin.
        final List<Node> path = new ArrayList<>(left + right + 2);
        for (int i = 1; i <= left + 1; ++i) path.add(ascent.get(i));
        for (int i = right; i >= 0; --i) path.add(descent.get(i));
        return path;
    }

    private List<Node> ancestors(Node node)
    {
        final List<Node> chain = new ArrayList<>();
        Node fast = node;
        while (node != null && node.getStatus() == Node.NodeStatus.COMPLETED)
        {
            chain.add(node);
            if (node == ladderNode) return chain;
            node = nodes.get(node.getParent());
            // A corrupt save may contain a missing parent or a cycle.
            if (fast != null) fast = nodes.get(fast.getParent());
            if (fast != null) fast = nodes.get(fast.getParent());
            if (fast == node) break;
        }
        return List.of();
    }

    public BlockPos getRandomCompletedNode(final BuildingMiner buildingMiner)
    {
        final List<Node> completed = completedNodes();
        final Node next = completed.isEmpty() ? ladderNode : completed.get(rand.nextInt(completed.size()));
        if (next.getStyle() != SHAFT) return new BlockPos(next.getX(), depth + 1, next.getZ());
        if (buildingMiner.getLadderLocation() == null || buildingMiner.getCobbleLocation() == null) return buildingMiner.getPosition();
        final BlockPos vector = buildingMiner.getLadderLocation().subtract(buildingMiner.getCobbleLocation());
        return new BlockPos(ladderNode.getX() + 3 * vector.getX(), depth + 1, ladderNode.getZ() + 3 * vector.getZ());
    }

    /**
     * Closes a given node. Or close the first in the list if null. Then creates the new nodes connected to it.
     *
     * @param rotation the rotation of the node.
     * @param node     the node to close.
     */
    public void closeNextNode(final int rotation, final Node node, final Level world)
    {
        final Node tempNode = node == null ? firstOpenNode() : resolve(node);
        if (tempNode == null || !openNodes.contains(tempNode) || !isWorkSite(tempNode)) return;
        final List<Vec2i> nodeCenterList = new ArrayList<>(3);


        switch (tempNode.getStyle())
        {
            case TUNNEL:
                nodeCenterList.add(getNextNodePositionFromNodeWithRotation(tempNode, rotation, 0));
                break;
            case BEND_RIGHT:
                nodeCenterList.add(getNextNodePositionFromNodeWithRotation(tempNode, rotation, ROTATE_THREE_TIMES));
                break;
            case BEND_LEFT:
                nodeCenterList.add(getNextNodePositionFromNodeWithRotation(tempNode, rotation, ROTATE_ONCE));
                break;
            case CROSS_THREE_LEFT_RIGHT:
                nodeCenterList.add(getNextNodePositionFromNodeWithRotation(tempNode, rotation, ROTATE_ONCE));
                nodeCenterList.add(getNextNodePositionFromNodeWithRotation(tempNode, rotation, ROTATE_THREE_TIMES));
                break;
            case CROSS_THREE_TOP_LEFT:
                nodeCenterList.add(getNextNodePositionFromNodeWithRotation(tempNode, rotation, 0));
                nodeCenterList.add(getNextNodePositionFromNodeWithRotation(tempNode, rotation, ROTATE_THREE_TIMES));
                break;
            case CROSS_THREE_TOP_RIGHT:
                nodeCenterList.add(getNextNodePositionFromNodeWithRotation(tempNode, rotation, 0));
                nodeCenterList.add(getNextNodePositionFromNodeWithRotation(tempNode, rotation, ROTATE_ONCE));
                break;
            case CROSSROAD:
                nodeCenterList.add(getNextNodePositionFromNodeWithRotation(tempNode, rotation, 0));
                nodeCenterList.add(getNextNodePositionFromNodeWithRotation(tempNode, rotation, ROTATE_ONCE));
                nodeCenterList.add(getNextNodePositionFromNodeWithRotation(tempNode, rotation, ROTATE_THREE_TIMES));
                break;
            case UNDEFINED:
                Log.getLogger().error("Minecolonies node: " + node.getX() + ":" + node.getZ() +" style undefined creating children, Please tell the mod authors about this");
                return;
            default:
                return;
        }

        for (final Vec2i pos : nodeCenterList)
        {
            if (nodes.containsKey(pos))
            {
                continue;
            }

            if (!world.getFluidState(new BlockPos(pos.getX(), getDepth() + 2, pos.getZ())).isEmpty())
            {
                continue;
            }

            final Node tempNodeToAdd = new Node(pos.getX(), pos.getZ(), new Vec2i(tempNode.getX(), tempNode.getZ()));
            tempNodeToAdd.setStyle(Node.NodeType.SIDE_NODES.get(rand.nextInt(Node.NodeType.SIDE_NODES.size())));
            nodes.put(pos, tempNodeToAdd);
            openNodes.add(tempNodeToAdd);
        }
        tempNode.setStatus(Node.NodeStatus.COMPLETED);
        openNodes.remove(tempNode);
        if (patrolNodes != null) patrolNodes.add(tempNode);
    }

    /**
     * GEts the next node position from the currentNode the rotation of it and the additional rotation.
     *
     * @param node               the node.
     * @param rotation           the rotation.
     * @param additionalRotation the additional rotation.
     * @return center of the new node.
     */
    private static Vec2i getNextNodePositionFromNodeWithRotation(final Node node, final int rotation, final int additionalRotation)
    {
        final int realRotation = Math.floorMod(rotation + additionalRotation, MAX_ROTATIONS);
        switch (realRotation)
        {
            case ROTATE_ONCE:
                return node.getSouthNodeCenter();
            case ROTATE_TWICE:
                return node.getWestNodeCenter();
            case ROTATE_THREE_TIMES:
                return node.getNorthNodeCenter();
            default:
                return node.getEastNodeCenter();
        }
    }

    @NotNull
    @Override
    public String toString()
    {
        return "Level{" + "depth=" + depth + ", nodes=" + nodes + ", ladderNode=" + ladderNode + '}';
    }

    /**
     * Store the level to nbt.
     *
     * @param compound compound to use.
     */
    public void write(@NotNull final CompoundTag compound)
    {
        compound.putInt(TAG_DEPTH, depth);
        if (levelSign != null)
        {
            BlockPosUtil.write(compound, TAG_LEVEL_SIGN, levelSign);
        }

        @NotNull final ListTag nodeTagList = new ListTag();
        for (@NotNull final Node node : nodes.values())
        {
            @NotNull final CompoundTag nodeCompound = new CompoundTag();
            node.write(nodeCompound);
            nodeTagList.add(nodeCompound);
        }
        compound.put(TAG_NODES, nodeTagList);

        compound.putInt(TAG_LADDERX, ladderNode.getX());
        compound.putInt(TAG_LADDERZ, ladderNode.getZ());

        @NotNull final ListTag openNodeTagList = new ListTag();
        for (@NotNull final Node node : openNodes)
        {
            @NotNull final CompoundTag nodeCompound = new CompoundTag();
            node.write(nodeCompound);
            openNodeTagList.add(nodeCompound);
        }
        compound.put(TAG_OPEN_NODES, openNodeTagList);
    }

    @NotNull
    public Map<Vec2i, Node> getNodes()
    {
        return Collections.unmodifiableMap(nodes);
    }

    public int getNumberOfNodes()
    {
        return nodes.size();
    }

    public int getNumberOfBuiltNodes()
    {
        return nodes.size() - openNodes.size() + BUILT_NODES_OFFSET;
    }

    public int getDepth()
    {
        return depth;
    }

    @NotNull
    public Node getLadderNode()
    {
        return ladderNode;
    }

    /**
     * Returns a node by its key from the map.
     *
     * @param key the Point2D key.
     * @return the Node.
     */
    public Node getNode(final Vec2i key)
    {
        return nodes.get(key);
    }

    /**
     * Returns a node by its key from the map.
     *
     * @param key the Point2D key.
     * @return the Node.
     */
    public Node getOpenNode(final Vec2i key)
    {
        final Node node = nodes.get(key);
        return node != null && openNodes.contains(node) && isWorkSite(node) ? node : null;
    }

    /**
     * Returns position of level's levelSign
     *
     * @return levelSign
     */
    public BlockPos getLevelSign()
    {
        return levelSign;
    }
}
