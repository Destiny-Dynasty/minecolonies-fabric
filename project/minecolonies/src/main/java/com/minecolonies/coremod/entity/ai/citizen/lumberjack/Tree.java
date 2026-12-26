package com.minecolonies.coremod.entity.ai.citizen.lumberjack;

import com.ldtteam.structurize.util.BlockUtils;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.fabric.capability.CapabilityHooks;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.compatibility.Compatibility;
import com.minecolonies.api.crafting.ItemStorage;
import com.minecolonies.api.items.ModTags;
import com.minecolonies.api.util.BlockPosUtil;
import com.minecolonies.api.util.BlockStateUtils;
import com.minecolonies.api.util.ItemStackUtils;
import com.minecolonies.api.util.WorldUtil;
import com.minecolonies.coremod.MineColonies;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;

import static com.minecolonies.api.items.ModTags.fungi;
import static com.minecolonies.api.util.constant.NbtTagConstants.*;

/**
 * Custom class for Trees. Used by lumberjack
 */
public class Tree
{
    /**
     * Radius propertyname for dynamic trees, used to check growth status
     */
    private static final String DYNAMICTREERADIUS = "radius";

    /**
     * Number of leaves necessary for a tree to be recognized.
     */
    private static final int NUMBER_OF_LEAVES = 3;

    /**
     * Number of leaves in every direction from the middle of the tree.
     */
    private static final int LEAVES_WIDTH = 4;

    /**
     * A lot of luck to get a guaranteed saplings drop.
     */
    private static final int A_LOT_OF_LUCK = 10000;

    /**
     * The location of the tree stump.
     */
    private BlockPos location;

    /**
     * The location of the tree stump.
     */
    private BlockPos topLog;

    /**
     * All wood blocks connected to the tree.
     */
    private LinkedList<BlockPos> woodBlocks = new LinkedList<>();

    /**
     * All leaves of the tree.
     */
    private LinkedList<BlockPos> leaves = new LinkedList<>();

    /**
     * Is the tree a tree?
     */
    private boolean isTree;

    /**
     * The spaling the lj has to use to replant the tree.
     */
    private ItemStack sapling;

    /**
     * The locations of the stumps (Some trees are connected to dirt by 4 logs).
     */
    private ArrayList<BlockPos> stumpLocations;

    /**
     * The wood variant of the Tree. Can change depending on Mod
     */
    private Property<?> variant;

    /**
     * If the Tree is a Slime Tree.
     */
    private boolean slimeTree = false;

    /**
     * If the tree is a Dynamic Tree
     */
    private boolean dynamicTree = false;

    /**
     * If the tree is a Nether Tree
     */
    private boolean netherTree = false;

    /**
     * Private constructor of the tree. Used by the equals and createFromNBt method.
     */
    private Tree()
    {
        isTree = true;
    }

    /**
     * Creates a new tree Object for the lumberjack. Since the same type of variant of the block old log or new log do not match we have to separate them.
     *
     * @param world  The world where the tree is in.
     * @param log    the position of the found log.
     * @param colony the colony to search for buildings, or null if we don't care.
     */
    public Tree(@NotNull final Level world, @NotNull final BlockPos log, @Nullable final IColony colony)
    {
        final BlockState block = BlockPosUtil.getBlockState(world, log);
        if (block.is(ModTags.tree) || Compatibility.isSlimeBlock(block.getBlock()) || Compatibility.isDynamicBlock(block.getBlock()))
        {
            final LogGroup group = scanLogs(world, log, block, colony);
            if (group.logs().isEmpty()) return;
            isTree = true;
            location = group.base();
            topLog = group.top();
            woodBlocks.addAll(group.logs());
            dynamicTree = Compatibility.isDynamicBlock(block.getBlock());
            stumpLocations = new ArrayList<>();
            collectLeaves(world);
            slimeTree = Compatibility.isSlimeBlock(block.getBlock());
            sapling = calcSapling(world);
            if (sapling.is(fungi))
            {
                netherTree = true;
            }

            // Calculate the Tree's variant Property, add mod compat for other property names later when needed
            variant = BlockStateUtils.getPropertyByNameFromState(world.getBlockState(location), "variant");
        }
        else
        {
            isTree = false;
        }
    }

    /**
     * Checks the leaf above the highest Log for drops
     *
     * @param world world the tree is in
     * @return ItemStack of the sapling found
     */
    private ItemStack calcSapling(final Level world)
    {
        if (topLog == null)
        {
            return ItemStack.EMPTY;
        }

        ItemStack sapling;

        // Try leaf directly above the tree base first
        final BlockPos firstLeaf = getFirstLeaf(world);
        sapling = calcSaplingForPos(world, firstLeaf, true);
        if (sapling != null)
        {
            return sapling;
        }

        // Try all leaves found related to the tree
        for (final BlockPos pos : leaves)
        {
            sapling = calcSaplingForPos(world, pos, true);

            if (sapling != null)
            {
                return sapling;
            }
        }

        // Get sapling from Leaf above the treebase without checking compability
        sapling = calcSaplingForPos(world, firstLeaf, false);
        if (sapling != null)
        {
            return sapling;
        }

        return ItemStackUtils.EMPTY;
    }

    /**
     * Calculates a sapling from the leaf at the given position
     *
     * @param world         world to use for accessing blocks
     * @param pos           Blockposition of the leaf
     * @param checkFitsBase boolean whether we should check leaf and tree's log compatibility
     * @return the sapling to plant at the given position
     */
    private ItemStack calcSaplingForPos(final Level world, final BlockPos pos, final boolean checkFitsBase)
    {
        BlockState blockState = world.getBlockState(pos);
        final Block block = blockState.getBlock();

        if (blockState.is(BlockTags.LEAVES) || Compatibility.isDynamicLeaf(block))
        {
            NonNullList<ItemStack> list = NonNullList.create();

            if (checkFitsBase)
            {
                // Check if the tree's base log variant fits the leaf
                if (Compatibility.isDynamicLeaf(block))
                {
                    if (!isDynamicTree() || !Compatibility.isDynamicFamilyFitting(pos, location, world))
                    {
                        return null;
                    }
                }
            }

            // Dynamic trees is using a custom Drops function
            if (Compatibility.isDynamicLeaf(block))
            {
                list = (Compatibility.getDropsForDynamicLeaf(world, pos, blockState, A_LOT_OF_LUCK, block));
            }
            else
            {
                list.addAll(getSaplingsForLeaf((ServerLevel) world, pos));
            }

            for (final ItemStack stack : list)
            {
                // Skip bad stacks from drops calc
                if (stack.isEmpty())
                {
                    continue;
                }

                if (stack.is(ItemTags.SAPLINGS))
                {
                    IColonyManager.getInstance().getCompatibilityManager().connectLeafToSapling(blockState, stack);
                    return stack;
                }
            }
        }
        else if (blockState.is(BlockTags.WART_BLOCKS))
        {
            if (block == Blocks.WARPED_WART_BLOCK)
            {
                return new ItemStack(Items.WARPED_FUNGUS, 1);
            }
            return new ItemStack(Items.CRIMSON_FUNGUS, 1);
        }
        return null;
    }

    /**
     * Fills the list of drops for a leaf.
     *
     * @param world    world reference
     * @param position position of the leaf
     * @return the list of saplings.
     */
    public static List<ItemStack> getSaplingsForLeaf(ServerLevel world, BlockPos position)
    {
        NonNullList<ItemStack> list = NonNullList.create();
        BlockState state = world.getBlockState(position);

        if (state.is(Blocks.MANGROVE_LEAVES))
        {
            list.add(new ItemStack(Items.MANGROVE_PROPAGULE));
            return list;
        }

        for (int i = 1; i < 100; i++)
        {
            list.addAll(state.getDrops(new LootParams.Builder(world)
                                         .withParameter(LootContextParams.TOOL,
                                           new ItemStack(Items.WOODEN_AXE)).withLuck(100)
                                         .withParameter(LootContextParams.ORIGIN, new Vec3(position.getX(), position.getY(), position.getZ()))));
            if (!list.isEmpty())
            {
                for (ItemStack stack : list)
                {
                    if (stack.is(ItemTags.SAPLINGS))
                    {
                        return list;
                    }
                }
            }
        }
        return list;
    }

    /**
     * Returns the first Leaf above the toplog
     *
     * @param world the world to search in
     * @return leaf pos found
     */
    private BlockPos getFirstLeaf(final LevelAccessor world)
    {
        // Find the closest leaf above, stay below max height
        for (int i = 1; i < 10 && i + topLog.getY() < world.getMaxBuildHeight(); i++)
        {
            final BlockState blockState = world.getBlockState(topLog.offset(0, i, 0));
            if (blockState.is(BlockTags.LEAVES))
            {
                return topLog.offset(0, i, 0);
            }
        }
        return topLog.offset(0, 1, 0);
    }

    /**
     * For use in PathJobFindTree.
     *
     * @param world         the world.
     * @param pos           The coordinates.
     * @param treesToNotCut the trees the lumberjack is not supposed to cut.
     * @param dyntreesize   the radius a dynamic tree must have in order to get cut down.
     * @return true if the log is part of a tree.
     */
    public static boolean checkTree(@NotNull final LevelReader world, final BlockPos pos, final List<ItemStorage> treesToNotCut, final int dyntreesize)
    {
        //Is the first block a log?
        final BlockState state = world.getBlockState(pos);
        final Block block = state.getBlock();
        if (!state.is(ModTags.tree) && !Compatibility.isSlimeBlock(block) && !Compatibility.isDynamicBlock(block))
        {
            return false;
        }

        // Only harvest nearly fully grown dynamic trees(8 max)
        if (Compatibility.isDynamicBlock(block)
              && BlockStateUtils.getPropertyByNameFromState(state, DYNAMICTREERADIUS) != null
              && ((Integer) state.getValue(BlockStateUtils.getPropertyByNameFromState(state, DYNAMICTREERADIUS)) < dyntreesize))
        {
            return false;
        }

        final LogGroup group = scanLogs(world, pos, state, null);
        final BlockState floor = world.getBlockState(group.base().below());
        return BlockUtils.isAnySolid(floor) && !floor.is(Blocks.COBBLESTONE)
                 && hasEnoughLeavesAndIsSupposedToCut(world, group.top(), treesToNotCut);
    }

    private record LogGroup(List<BlockPos> logs, BlockPos base, BlockPos top) { }

    /**
     * Bounded breadth-first search. Previously the probe returned at the first
     * branch, while harvesting recursively searched the tree twice. Keep the
     * accepted list as the queue and never retain its mutable scan cursor.
     */
    private static LogGroup scanLogs(final LevelReader world, final BlockPos start, final BlockState trunk, @Nullable final IColony colony)
    {
        final int limit = MineColonies.getConfig().getServer().maxTreeSize.get();
        final List<BlockPos> logs = new ArrayList<>();
        BlockPos bottom = start.immutable();
        BlockPos top = bottom;
        if (insideBuilding(colony, start)) return new LogGroup(logs, bottom, top);
        logs.add(bottom);
        // Dynamic trees are cut at their base and have separate growth rules.
        if (Compatibility.isDynamicBlock(trunk.getBlock())) return new LogGroup(logs, bottom, top);

        final LongOpenHashSet visited = new LongOpenHashSet();
        visited.add(start.asLong());
        final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int i = 0; i < logs.size() && logs.size() < limit; i++)
        {
            final BlockPos log = logs.get(i);
            for (int y = -1; y <= 1; y++)
            {
                for (int x = -1; x <= 1; x++)
                {
                    for (int z = -1; z <= 1; z++)
                    {
                        if (x == 0 && y == 0 && z == 0) continue;
                        cursor.setWithOffset(log, x, y, z);
                        if (world instanceof Level level && ((cursor.getX() >> 4) != (log.getX() >> 4) || (cursor.getZ() >> 4) != (log.getZ() >> 4))
                              && !WorldUtil.isChunkLoaded(level, cursor.getX() >> 4, cursor.getZ() >> 4)) continue;
                        final BlockState state = world.getBlockState(cursor);
                        if (!(state.is(ModTags.tree) || Compatibility.isSlimeBlock(state.getBlock()))
                              || !isBlockPartOfSameTree(state, trunk) || !visited.add(cursor.asLong()) || insideBuilding(colony, cursor)) continue;
                        final BlockPos accepted = cursor.immutable();
                        logs.add(accepted);
                        if (accepted.getY() < bottom.getY()) bottom = accepted;
                        if (accepted.getY() > top.getY()) top = accepted;
                        if (logs.size() >= limit) return new LogGroup(logs, bottom, top);
                    }
                }
            }
        }
        return new LogGroup(logs, bottom, top);
    }

    private static boolean insideBuilding(@Nullable final IColony colony, final BlockPos pos)
    {
        if (colony == null) return false;
        for (final IBuilding building : colony.getBuildingManager().getBuildings().values())
        {
            if (building.isInBuilding(pos)) return true;
        }
        return false;
    }

    /**
     * Check if the tree has enough leaves and the lj is supposed to cut them.
     *
     * @param world         the world it is in.
     * @param pos           the position.
     * @param treesToNotCut the trees the lj is not supposed to cut.
     * @return true if so.
     */
    private static boolean hasEnoughLeavesAndIsSupposedToCut(@NotNull final LevelReader world, final BlockPos pos, final List<ItemStorage> treesToNotCut)
    {
        boolean checkedLeaves = false;
        int leafCount = 0;
        int dynamicBonusY = 0;
        final BlockState blockState = world.getBlockState(pos);
        // Additional leaf search range for dynamic trees, as we start from the baselog
        if (blockState.is(ModTags.mangroveTree) || Compatibility.isDynamicBlock(blockState.getBlock()))
        {
            dynamicBonusY = 8;
        }

        final BlockPos.MutableBlockPos leafPos = new BlockPos.MutableBlockPos();
        for (int dx = -1; dx <= 1; dx++)
        {
            for (int dz = -1; dz <= 1; dz++)
            {
                for (int dy = -3; dy <= 3 + dynamicBonusY; dy++)
                {
                    final BlockState leaf = world.getBlockState(leafPos.setWithOffset(pos, dx, dy, dz));
                    if (leaf.is(BlockTags.LEAVES) || leaf.is(BlockTags.WART_BLOCKS))
                    {
                        if (!checkedLeaves && !supposedToCut(treesToNotCut, leaf))
                        {
                            return false;
                        }
                        checkedLeaves = true;

                        leafCount++;
                        // Dynamic tree growth is checked by radius instead of leafcount
                        if (leafCount >= NUMBER_OF_LEAVES || Compatibility.isDynamicLeaf(leaf.getBlock()))
                        {
                            return true;
                        }
                    }
                }
            }
        }
        return false;
    }

    /**
     * Check if the Lj is supposed to cut a tree.
     *
     * @param world         the world it is in.
     * @param treesToNotCut the trees he is not supposed to cut.
     * @param leafPos       the position a leaf is at.
     * @return false if not.
     */
    private static boolean supposedToCut(final List<ItemStorage> treesToNotCut, final BlockState leaf)
    {
        if (leaf.getOptionalValue(LeavesBlock.PERSISTENT).orElse(false))
        {
            return false;
        }

        final ItemStack sap = IColonyManager.getInstance().getCompatibilityManager().getSaplingForLeaf(leaf);

        if (sap == null)
        {
            return true;
        }

        for (final ItemStorage stack : treesToNotCut)
        {
            if (ItemStackUtils.compareItemStacksIgnoreStackSize(sap, stack.getItemStack()))
            {
                return false;
            }
        }

        return true;
    }

    /**
     * Reads the tree object from NBT.
     *
     * @param compound the compound of the tree.
     * @return a new tree object.
     */
    @NotNull
    public static Tree read(@NotNull final CompoundTag compound)
    {
        @NotNull final Tree tree = new Tree();
        tree.location = BlockPosUtil.read(compound, TAG_LOCATION);

        tree.woodBlocks = new LinkedList<>();
        final ListTag logs = compound.getList(TAG_LOGS, Tag.TAG_COMPOUND);
        for (int i = 0; i < logs.size(); i++)
        {
            tree.woodBlocks.add(BlockPosUtil.readFromListNBT(logs, i));
        }

        tree.stumpLocations = new ArrayList<>();
        final ListTag stumps = compound.getList(TAG_STUMPS, Tag.TAG_COMPOUND);
        for (int i = 0; i < stumps.size(); i++)
        {
            tree.stumpLocations.add(BlockPosUtil.readFromListNBT(stumps, i));
        }

        tree.topLog = BlockPosUtil.read(compound, TAG_TOP_LOG);

        tree.slimeTree = compound.getBoolean(TAG_IS_SLIME_TREE);
        tree.dynamicTree = compound.getBoolean(TAG_DYNAMIC_TREE);

        if (compound.contains(TAG_SAPLING))
        {
            tree.sapling = ItemStack.of(compound.getCompound(TAG_SAPLING));
        }
        else
        {
            tree.isTree = false;
        }

        if (compound.contains(TAG_NETHER_TREE))
        {
            tree.netherTree = compound.getBoolean(TAG_NETHER_TREE);
        }
        else
        {
            tree.netherTree = false;
        }

        if (compound.contains(TAG_LEAVES))
        {
            final ListTag leavesBin = compound.getList(TAG_LEAVES, Tag.TAG_COMPOUND);
            for (int i = 0; i < leavesBin.size(); i++)
            {
                tree.leaves.add(BlockPosUtil.readFromListNBT(leavesBin, i));
            }
        }

        return tree;
    }

    /**
     * Searches all logs that belong to the tree.
     *
     * @param world The world where the blocks are in.
     * @param colony the colony to search for buildings, or null if we don't care.
     */
    public void findLogs(@NotNull final Level world, @Nullable final IColony colony)
    {
        if (!isTree) return;
        if (woodBlocks.isEmpty())
        {
            final BlockState trunk = world.getBlockState(location);
            if (!trunk.is(ModTags.tree) && !Compatibility.isSlimeBlock(trunk.getBlock()) && !Compatibility.isDynamicBlock(trunk.getBlock())) return;
            final LogGroup group = scanLogs(world, location, trunk, colony);
            location = group.base();
            topLog = group.top();
            woodBlocks.addAll(group.logs());
        }
        woodBlocks.sort(java.util.Comparator.comparingDouble(log -> log.distSqr(location)));
        if (getStumpLocations().isEmpty())
        {
            fillTreeStumps(location.getY());
        }
    }

    /**
     * Checks if the tree has been planted from more than 1 saplings. Meaning that more than 1 log is on the lowest level.
     *
     * @param yLevel The base y.
     */
    public void fillTreeStumps(final int yLevel)
    {
        for (@NotNull final BlockPos pos : woodBlocks)
        {
            if (pos.getY() == yLevel)
            {
                stumpLocations.add(pos);
            }
        }

        // todo: for the sake of generic-ness this could check for adjacency rather than just special-casing,
        //       though that's harder if someone decides to make a tree bigger than 2x2.
        if (stumpLocations.size() > 1 && sapling.is(Items.MANGROVE_PROPAGULE))
        {
            BlockPos.MutableBlockPos acc = BlockPos.ZERO.mutable();
            for (final BlockPos stump : stumpLocations)
            {
                acc = acc.move(stump);
            }

            final BlockPos mean = new BlockPos(acc.getX() / stumpLocations.size(),
                    acc.getY() / stumpLocations.size(), acc.getZ() / stumpLocations.size());
            stumpLocations.clear();
            stumpLocations.add(mean);
        }
    }

    /**
     * Check if this is a log in the same tree type.
     * @param existingBlock the current block in the tree.
     * @param newBlock      block to check.
     * @return true if this is the same type of tree; false if it's something different.
     */
    private static boolean isBlockPartOfSameTree(@NotNull final BlockState existingBlock,
                                          @NotNull final BlockState newBlock)
    {
        if (existingBlock.is(ModTags.mangroveTree))
        {
            return newBlock.is(ModTags.mangroveTree);
        }

        return existingBlock.getBlock().equals(newBlock.getBlock());
    }

    /** Search only the canopy around this tree. Never load a neighbouring chunk to defoliate. */
    private void collectLeaves(final Level world)
    {
        final int minY = location.getY() + 2;
        // Use the same vertical allowance as sapling lookup and dynamic trees.
        final int maxY = Math.min(world.getMaxBuildHeight() - 1, topLog.getY() + (dynamicTree || world.getBlockState(topLog).is(ModTags.mangroveTree) ? 11 : 9));
        final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int x = location.getX() - LEAVES_WIDTH; x <= location.getX() + LEAVES_WIDTH; x++)
        {
            for (int z = location.getZ() - LEAVES_WIDTH; z <= location.getZ() + LEAVES_WIDTH; z++)
            {
                if (!WorldUtil.isChunkLoaded(world, x >> 4, z >> 4)) continue;
                for (int y = minY; y <= maxY; y++)
                {
                    final BlockState state = world.getBlockState(cursor.set(x, y, z));
                    if ((state.is(BlockTags.LEAVES) || state.is(BlockTags.WART_BLOCKS) || state.is(Blocks.SHROOMLIGHT))
                          && !state.getOptionalValue(LeavesBlock.PERSISTENT).orElse(false))
                    {
                        leaves.add(cursor.immutable());
                    }
                }
            }
        }
    }

    /**
     * Returns the next log block.
     *
     * @return the position.
     */
    public BlockPos pollNextLog()
    {
        return woodBlocks.pollLast();
    }

    /**
     * Gets the trees sapling
     *
     * @return the sapling stack.
     */
    public ItemStack getSapling()
    {
        return sapling;
    }

    /**
     * Returns the next leaf block.
     *
     * @return the position.
     */
    public BlockPos pollNextLeaf()
    {
        return leaves.pollLast();
    }

    /**
     * Looks up the next log block.
     *
     * @return the position.
     */
    public BlockPos peekNextLog()
    {
        return woodBlocks.peekLast();
    }

    /**
     * Looks up the next leaf block.
     *
     * @return the position.
     */
    public BlockPos peekNextLeaf()
    {
        return leaves.peekLast();
    }

    /**
     * Check if the found tree has any leaves.
     *
     * @return true if there are leaves associated with the tree.
     */
    public boolean hasLeaves()
    {
        return !leaves.isEmpty();
    }

    /**
     * Check if the found tree has any logs.
     *
     * @return true if there are wood blocks associated with the tree.
     */
    public boolean hasLogs()
    {
        return !woodBlocks.isEmpty();
    }

    /**
     * @return if tree is slime tree.
     */
    public boolean isSlimeTree()
    {
        return slimeTree;
    }

    /**
     * @return if tree is dynamic tree
     */
    public boolean isDynamicTree()
    {
        return dynamicTree;
    }

    /**
     * @return if tree is nether tree
     */
    public boolean isNetherTree()
    {
        return netherTree;
    }

    /**
     * All stump positions of a tree (A tree may have been planted with different saplings).
     *
     * @return an Arraylist of the positions.
     */
    @NotNull
    public List<BlockPos> getStumpLocations()
    {
        return new ArrayList<>(stumpLocations);
    }

    /**
     * Removes a stump from the stump list.
     *
     * @param pos the position of the stump.
     */
    public void removeStump(final BlockPos pos)
    {
        stumpLocations.remove(pos);
    }

    /**
     * Get's the variant of a tree. A tree may only have 1 variant.
     *
     * @return the EnumType variant.
     */
    public Property<?> getVariant()
    {
        return variant;
    }

    /**
     * Returns the trees location.
     *
     * @return the position.
     */
    public BlockPos getLocation()
    {
        return location;
    }

    /**
     * Needed for the equals method.
     *
     * @return the hash code of the location.
     */
    @Override
    public int hashCode()
    {
        return location.hashCode();
    }

    /**
     * Overridden equals method checks if the location of the both trees are equal.
     *
     * @param tree the object to compare.
     * @return true if equal or false if not.
     */
    @Override
    public boolean equals(@Nullable final Object tree)
    {
        return tree != null && tree.getClass() == this.getClass() && ((Tree) tree).getLocation().equals(location);
    }

    /**
     * Writes the tree Object to NBT.
     *
     * @param compound the compound of the tree.
     */
    public void write(@NotNull final CompoundTag compound)
    {
        if (!isTree)
        {
            return;
        }

        BlockPosUtil.write(compound, TAG_LOCATION, location);

        @NotNull final ListTag logs = new ListTag();
        for (@NotNull final BlockPos log : woodBlocks)
        {
            BlockPosUtil.writeToListNBT(logs, log);
        }
        compound.put(TAG_LOGS, logs);

        @NotNull final ListTag stumps = new ListTag();
        for (@NotNull final BlockPos stump : stumpLocations)
        {
            BlockPosUtil.writeToListNBT(stumps, stump);
        }
        compound.put(TAG_STUMPS, stumps);

        BlockPosUtil.write(compound, TAG_TOP_LOG, topLog);

        compound.putBoolean(TAG_IS_SLIME_TREE, slimeTree);
        compound.putBoolean(TAG_DYNAMIC_TREE, dynamicTree);

        CompoundTag saplingNBT = new CompoundTag();
        sapling.save(saplingNBT);

        compound.put(TAG_SAPLING, saplingNBT);
        compound.putBoolean(TAG_NETHER_TREE, netherTree);

        @NotNull final ListTag leavesBin = new ListTag();
        for (@NotNull final BlockPos pos : leaves)
        {
            BlockPosUtil.writeToListNBT(leavesBin, pos);
        }
        compound.put(TAG_LEAVES, leavesBin);
    }

    /**
     * Returns whether the Tree object actually is a tree.
     *
     * @return isTree
     */
    public boolean isTree()
    {
        return isTree;
    }

    /**
     * Calculates with a colony if the position is inside the colony and optionally if it is inside a building.
     *
     * @param pos    the position.
     * @param colony the colony.
     * @param world  the world to use
     * @param allowInsideBuilding if false, also checks that the tree is not inside a building.
     * @return return false if not inside the colony or optionally if inside a building.
     */
    public static boolean checkIfInColony(final BlockPos pos, final IColony colony, final LevelReader world, final boolean allowInsideBuilding)
    {
        final ChunkAccess chunk = world.getChunk(pos.getX() >> 4, pos.getZ() >> 4, net.minecraft.world.level.chunk.ChunkStatus.FULL, false);
        if (!(chunk instanceof LevelChunk loaded) || CapabilityHooks.getOwningColony(loaded) != colony.getID())
        {
            return false;
        }

        // Dynamic trees are never part of buildings
        if (allowInsideBuilding || Compatibility.isDynamicBlock(world.getBlockState(pos).getBlock()))
        {
            return true;
        }

        return !insideBuilding(colony, pos);
    }
}
