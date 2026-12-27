package com.minecolonies.api.tileentities;

import com.minecolonies.api.util.ItemStackUtils;
import com.minecolonies.fabric.inventory.ContainerUpdateHooks;
import net.minecraft.server.level.ServerLevel;
import com.google.common.collect.ImmutableList;
import com.ldtteam.domumornamentum.client.model.data.MaterialTextureData;
import com.ldtteam.domumornamentum.client.model.properties.ModProperties;
import com.ldtteam.domumornamentum.entity.block.IMateriallyTexturedBlockEntity;
import com.minecolonies.api.blocks.AbstractBlockMinecoloniesRack;
import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.blocks.types.RackType;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.crafting.ItemStorage;
import com.minecolonies.api.inventory.api.CombinedItemHandler;
import com.minecolonies.api.inventory.container.ContainerRack;
import com.minecolonies.api.util.BlockPosUtil;
import com.minecolonies.api.util.WorldUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import com.minecolonies.fabric.client.model.data.ModelData;
import com.minecolonies.fabric.capability.Capability;
import com.minecolonies.fabric.capability.ForgeCapabilities;
import com.minecolonies.fabric.util.LazyOptional;
import com.minecolonies.fabric.inventory.IItemHandler;
import com.minecolonies.fabric.inventory.ItemStackHandler;
import org.jetbrains.annotations.NotNull;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import java.util.*;
import java.util.function.Predicate;

import static com.minecolonies.api.util.constant.Constants.*;
import static com.minecolonies.api.util.constant.NbtTagConstants.*;
import static com.minecolonies.api.util.constant.TranslationConstants.RACK;

/**
 * Tile entity for the warehouse shelves.
 */
public class TileEntityRack extends AbstractTileEntityRack implements IMateriallyTexturedBlockEntity
{
    /**
     * All Racks current version id
     */
    private static final byte VERSION = 2;
    public static final int MAX_STORAGE_UPGRADE = 3;

    /**
     * The racks version
     */
    private byte version = 0;

    /**
     * The content of the chest.
     */
    private final Map<ItemStorage, Integer> content = new HashMap<>();

    /**
     * Size multiplier of the inventory. 0 = default value. 1 = 1*9 additional slots, and so on.
     */
    private int size = 0;

    /**
     * Amount of free slots
     */
    private int freeSlots = inventory.getSlots();

    /** Previous values must survive in-place changes by vanilla slots. Empty racks allocate no array. */
    @Nullable
    private ItemStorage[] indexedSlots;
    private int matchingRevision = ItemStackUtils.getMatchingRevision();

    /**
     * Last optional we created.
     */
    private LazyOptional<IItemHandler> lastOptional;
    @Nullable
    private TileEntityRack paired;

    /**
     * Static texture mappings
     */
    private static final List<ResourceLocation> textureMapping = ImmutableList.<ResourceLocation>builder()
        .add(new ResourceLocation("block/bricks"))
        .add(new ResourceLocation("block/sand"))
        .add(new ResourceLocation("block/orange_wool"))
        .add(new ResourceLocation("block/dirt"))
        .add(new ResourceLocation("block/obsidian"))
        .add(new ResourceLocation("block/polished_andesite"))
        .add(new ResourceLocation("block/andesite"))
        .add(new ResourceLocation("block/blue_wool")).build();

    private static final List<ResourceLocation> secondarytextureMapping = ImmutableList.<ResourceLocation>builder()
                                                                            .add(new ResourceLocation("block/oak_log"))
                                                                            .add(new ResourceLocation("block/spruce_log"))
                                                                            .add(new ResourceLocation("block/birch_log"))
                                                                            .add(new ResourceLocation("block/jungle_log"))
                                                                            .add(new ResourceLocation("block/acacia_log"))
                                                                            .add(new ResourceLocation("block/dark_oak_log"))
                                                                            .add(new ResourceLocation("block/mangrove_log"))
                                                                            .add(new ResourceLocation("block/crimson_stem"))
                                                                            .build();

    // Only rack blocks render contents. Publish a complete snapshot for chunk rebuild threads.
    private volatile MaterialTextureData textureDataCache = MaterialTextureData.EMPTY;

    /**
     * Create a new rack.
     * @param type the specific block entity type.
     * @param pos the position.
     * @param state its state.
     */
    public TileEntityRack(final BlockEntityType<? extends TileEntityRack> type, final BlockPos pos, final BlockState state)
    {
        super(type, pos, state);
    }

    /**
     * Create a rack with a specific inventory size.
     * @param type the specific block entity type.
     * @param pos the position.
     * @param state its state.
     * @param size the ack size.
     */
    public TileEntityRack(final BlockEntityType<? extends TileEntityRack> type, final BlockPos pos, final BlockState state, final int size)
    {
        super(type, pos, state, size);
        this.size = ((size - DEFAULT_SIZE) / SLOT_PER_LINE);
    }

    /**
     * Create a new default rack.
     * @param pos the position.
     * @param state its state.
     */
    public TileEntityRack(final BlockPos pos, final BlockState state)
    {
        super(MinecoloniesTileEntities.RACK.get(), pos, state);
    }

    @Override
    public void setInWarehouse(final Boolean isInWarehouse)
    {
        final boolean next = Boolean.TRUE.equals(isInWarehouse);
        if (next == inWarehouse) return;
        inWarehouse = next;
        if (level != null && !level.isClientSide) setChanged();
    }

    @Override
    public int getFreeSlots()
    {
        return freeSlots;
    }

    @Override
    public boolean hasItemStack(final ItemStack stack, final int count, final boolean ignoreDamageValue)
    {
        final ItemStorage checkItem = new ItemStorage(stack, ignoreDamageValue);

        return getCount(checkItem) >= count;
    }

    @Override
    public int getCount(final ItemStack stack, final boolean ignoreDamageValue, final boolean ignoreNBT)
    {
        final ItemStorage checkItem = new ItemStorage(stack, ignoreDamageValue, ignoreNBT);
        return getCount(checkItem);
    }

    @Override
    public int getCount(final ItemStorage storage)
    {
        refreshMatchingRules();
        if (storage.ignoreDamageValue() || storage.ignoreNBT())
        {
            if (!content.containsKey(storage))
            {
                return 0;
            }

            int count = 0;
            for (final Map.Entry<ItemStorage, Integer> contentStorage : content.entrySet())
            {
                if (contentStorage.getKey().equals(storage))
                {
                    count += contentStorage.getValue();
                }
            }
            return count;
        }

        return content.getOrDefault(storage, 0);
    }

    @Override
    public boolean hasItemStack(@NotNull final Predicate<ItemStack> itemStackSelectionPredicate)
    {
        // A custom selector can distinguish tags that a compatibility rule groups together.
        if (indexedSlots == null) return false;
        for (final ItemStorage item : indexedSlots)
        {
            if (item != null && itemStackSelectionPredicate.test(item.getItemStack())) return true;
        }
        return false;
    }

    @Override
    public boolean hasSimilarStack(@NotNull final ItemStack stack)
    {
        refreshMatchingRules();
        final ItemStorage checkItem = new ItemStorage(stack, true, true);
        if (content.containsKey(checkItem))
        {
            return true;
        }

        final var compatibility = IColonyManager.getInstance().getCompatibilityManager();
        final var category = compatibility.getCreativeTab(checkItem);
        for (final ItemStorage storage : content.keySet())
        {
            if (category == compatibility.getCreativeTab(storage))
            {
                return true;
            }
        }

        return false;
    }

    /**
     * Gets the content of the Rack
     *
     * @return the map of content.
     */
    public Map<ItemStorage, Integer> getAllContent()
    {
        refreshMatchingRules();
        return content;
    }

    @Override
    public void upgradeRackSize()
    {
        expandTo(size + 1);
    }

    /** Apply missing warehouse tiers in a single pass. Never shrink existing player storage. */
    public void expandTo(final int upgrade)
    {
        if (upgrade <= size) return;
        final ItemStackHandler expanded = createInventory(DEFAULT_SIZE + upgrade * SLOT_PER_LINE);
        for (int slot = 0; slot < inventory.getSlots(); ++slot)
        {
            final ItemStack stack = inventory.getStackInSlot(slot);
            if (!stack.isEmpty()) restoreSlot(expanded, slot, stack.copy());
        }
        size = upgrade;
        inventory = expanded;
        inventoryReplaced();
        updateContent();
        setChanged();
    }

    @Override
    public int getItemCount(final Predicate<ItemStack> predicate)
    {
        if (indexedSlots == null) return 0;
        int matched = 0;
        for (final ItemStorage item : indexedSlots)
        {
            if (item != null && predicate.test(item.getItemStack())) matched += item.getAmount();
        }
        return matched;
    }

    @Override
    public void updateItemStorage()
    {
        final boolean wasEmpty = content.isEmpty();
        updateContent();
        notifyContentsChanged(wasEmpty);
    }

    @Override
    public boolean updateItemStorage(final int slot)
    {
        if (slot < 0 || slot >= inventory.getSlots()) return false;
        final boolean wasEmpty = content.isEmpty();
        refreshMatchingRules();
        final ItemStack current = inventory.getStackInSlot(slot);
        final ItemStorage old = indexedSlots == null ? null : indexedSlots[slot];
        int added = current.getCount();
        if (old == null && current.isEmpty()) return false;
        if (old != null && ItemStack.isSameItemSameTags(old.getItemStack(), current))
        {
            final int change = current.getCount() - old.getAmount();
            if (change == 0) return false;
            added = change;
            old.setAmount(current.getCount());
            old.getItemStack().setCount(current.getCount());
            content.merge(old, change, Integer::sum);
        }
        else
        {
            if (old != null)
            {
                final int remaining = content.getOrDefault(old, 0) - old.getAmount();
                indexedSlots[slot] = null;
                if (remaining <= 0) content.remove(old);
                else if (old.getItemStack().hasTag() || ItemStackUtils.ignoresAllTags(old.getItem()))
                {
                    // A compatibility key may coalesce several physically different stacks.
                    // Never retain a removed stack as their display item.
                    content.remove(old);
                    for (final ItemStorage entry : indexedSlots)
                    {
                        if (entry != null && entry.equals(old))
                        {
                            content.put(entry, remaining);
                            break;
                        }
                    }
                }
                else content.put(old, remaining);
                ++freeSlots;
            }
            if (!current.isEmpty()) addToIndex(slot, current);
        }
        notifyContentsChanged(wasEmpty);
        if (added > 0 && level instanceof ServerLevel server
          && (this instanceof TileEntityColonyBuilding || ContainerUpdateHooks.of(server).isRegistered(worldPosition)))
        {
            // Report only the new items, once, even when vanilla merged a stack directly.
            updateWarehouseIfAvailable(current.copyWithCount(added));
        }
        return true;
    }

    private void notifyContentsChanged(final boolean wasEmpty)
    {
        if (level == null || level.isClientSide) return;
        // An insertion into a nonempty half or a partial extraction cannot change the rack variant.
        if (wasEmpty != content.isEmpty()) updateBlockState();
        setChanged();
    }

    @Override
    protected void updateBlockState()
    {
        if (getBlockState().is(ModBlocks.blockRack))
        {
            final AbstractTileEntityRack neighbor = getOtherChest();
            final boolean empty = content.isEmpty() && (neighbor == null || neighbor.isEmpty());
            setFillState(this, empty);
            if (neighbor != null) setFillState(neighbor, empty);
        }
    }

    private void setFillState(final AbstractTileEntityRack rack, final boolean empty)
    {
        final BlockState state = rack.getBlockState();
        final RackType type = state.getValue(AbstractBlockMinecoloniesRack.VARIANT);
        final RackType next = type.getInvBasedVariant(empty);
        if (next != type) level.setBlockAndUpdate(rack.getBlockPos(), state.setValue(AbstractBlockMinecoloniesRack.VARIANT, next));
    }

    private void addToIndex(final int slot, final ItemStack stack)
    {
        if (indexedSlots == null) indexedSlots = new ItemStorage[inventory.getSlots()];
        final ItemStorage key = new ItemStorage(stack.copy());
        indexedSlots[slot] = key;
        content.merge(key, stack.getCount(), Integer::sum);
        --freeSlots;
    }

    private void refreshMatchingRules()
    {
        final int revision = ItemStackUtils.getMatchingRevision();
        if (revision == matchingRevision) return;
        matchingRevision = revision;
        content.clear();
        if (indexedSlots == null) return;
        for (final ItemStorage item : indexedSlots)
        {
            if (item != null) content.merge(item, item.getAmount(), Integer::sum);
        }
    }

    private void updateContent()
    {
        matchingRevision = ItemStackUtils.getMatchingRevision();
        content.clear();
        indexedSlots = null;
        freeSlots = inventory.getSlots();
        for (int slot = 0; slot < inventory.getSlots(); ++slot)
        {
            final ItemStack stack = inventory.getStackInSlot(slot);
            if (!stack.isEmpty()) addToIndex(slot, stack);
        }
    }

    private static void restoreSlot(final ItemStackHandler target, final int slot, final ItemStack stack)
    {
        if (target instanceof RackInventory rack) rack.restore(slot, stack);
        else target.setStackInSlot(slot, stack);
    }

    @Nullable
    @Override
    public AbstractTileEntityRack getOtherChest()
    {
        final BlockState state = getBlockState();
        if (level == null || isRemoved() || !state.is(ModBlocks.blockRack) || !state.getValue(AbstractBlockMinecoloniesRack.VARIANT).isDoubleVariant()) return null;
        final Direction facing = state.getValue(AbstractBlockMinecoloniesRack.FACING);
        final BlockPos neighbor = worldPosition.relative(facing);
        if (!WorldUtil.isBlockLoaded(level, neighbor) || !(level.getBlockEntity(neighbor) instanceof TileEntityRack other) || other.isRemoved()) return null;
        final BlockState adjacent = other.getBlockState();
        return adjacent.is(ModBlocks.blockRack) && adjacent.getValue(AbstractBlockMinecoloniesRack.VARIANT).isDoubleVariant()
          && adjacent.getValue(AbstractBlockMinecoloniesRack.FACING) == facing.getOpposite() ? other : null;
    }

    @Override
    public ItemStackHandler createInventory(final int slots)
    {
        return new RackInventory(slots);
    }

    @Override
    public boolean isEmpty()
    {
        return content.isEmpty();
    }

    @Override
    public void load(final CompoundTag compound)
    {
        super.load(compound);
        final ListTag contents = compound.getList(TAG_INVENTORY, TAG_COMPOUND);
        // Never discard present slots if legacy size metadata is stale. A corrupt size alone
        // cannot demand more memory than the supported tiers or the actual saved list.
        final int rows = Math.max(0, (contents.size() - DEFAULT_SIZE + SLOT_PER_LINE - 1) / SLOT_PER_LINE);
        final int saved = compound.contains(TAG_SIZE) ? compound.getInt(TAG_SIZE) : size;
        size = Math.max(rows, Math.min(MAX_STORAGE_UPGRADE, saved));
        final int slots = DEFAULT_SIZE + size * SLOT_PER_LINE;
        if (inventory.getSlots() != slots)
        {
            inventory = createInventory(slots);
            inventoryReplaced();
        }

        // Restore into the existing handler when possible. Client screens may still use it.
        // Loading saved stacks must not fulfill requests or generate stash pickup events.
        for (int i = 0; i < inventory.getSlots(); ++i)
        {
            final CompoundTag entry = i < contents.size() ? contents.getCompound(i) : null;
            restoreSlot(inventory, i, entry == null || entry.isEmpty() || entry.contains(TAG_EMPTY) ? ItemStack.EMPTY : ItemStack.of(entry));
        }
        updateContent();
        this.inWarehouse = compound.getBoolean(TAG_IN_WAREHOUSE);
        this.buildingPos = compound.contains(TAG_POS) ? BlockPosUtil.read(compound, TAG_POS) : BlockPos.ZERO;
        version = compound.getByte(TAG_VERSION);
        refreshClientRack();
    }

    @Override
    public void saveAdditional(final CompoundTag compound)
    {
        super.saveAdditional(compound);
        compound.putInt(TAG_SIZE, size);
        // TAG_SIZE declares the capacity independently. Preserve all interior holes
        // and the legacy slot order, but do not encode a compound per unused tail slot.
        final ListTag inventoryTagList = new ListTag();
        int end = inventory.getSlots();
        while (end > 0 && inventory.getStackInSlot(end - 1).isEmpty()) --end;
        for (int slot = 0; slot < end; ++slot)
        {
            // Empty compounds preserve slot indices and are understood by the previous reader.
            final ItemStack stack = inventory.getStackInSlot(slot);
            final CompoundTag entry = new CompoundTag();
            if (!stack.isEmpty()) stack.save(entry);
            inventoryTagList.add(entry);
        }
        compound.put(TAG_INVENTORY, inventoryTagList);
        compound.putBoolean(TAG_IN_WAREHOUSE, inWarehouse);
        BlockPosUtil.write(compound, TAG_POS, buildingPos);
        compound.putByte(TAG_VERSION, version);
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket()
    {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @NotNull
    @Override
    public CompoundTag getUpdateTag()
    {
        return this.saveWithId();
    }

    public void onDataPacket(final Connection net, final ClientboundBlockEntityDataPacket packet)
    {
        this.load(packet.getTag());
    }

    public void handleUpdateTag(final CompoundTag tag)
    {
        this.load(tag);
    }

    @NotNull
    public <T> LazyOptional<T> getCapability(@NotNull final Capability<T> capability, final Direction dir)
    {
        if (isRemoved() || capability != ForgeCapabilities.ITEM_HANDLER) return LazyOptional.empty();
        version = VERSION;
        final TileEntityRack other = getOtherChest() instanceof TileEntityRack rack ? rack : null;
        if (paired != other)
        {
            invalidateCap();
            if (other != null)
            {
                other.invalidateCap();
                paired = other;
                other.paired = this;
            }
        }
        if (lastOptional != null && lastOptional.isPresent()) return lastOptional.cast();

        final IItemHandler handler;
        if (other == null)
        {
            handler = new CombinedItemHandler(RACK, getInventory());
        }
        else
        {
            final boolean second = getBlockState().getValue(AbstractBlockMinecoloniesRack.VARIANT) == RackType.EMPTYAIR;
            handler = second ? new CombinedItemHandler(RACK, other.getInventory(), getInventory())
              : new CombinedItemHandler(RACK, getInventory(), other.getInventory());
        }
        lastOptional = LazyOptional.ofValue(handler);
        return lastOptional.cast();
    }


    @Override
    public int getUpgradeSize()
    {
        return size;
    }

    @Override
    public void setChanged()
    {
        if (level != null)
        {
            WorldUtil.markChunkDirty(level, worldPosition);
            super.setChanged();
        }
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(final int id, @NotNull final Inventory inv, @NotNull final Player player)
    {
        return new ContainerRack(id, inv, this, 0);
    }

    @NotNull
    @Override
    public Component getDisplayName()
    {
        return Component.literal("Rack");
    }

    @Override
    public void setRemoved()
    {
        super.setRemoved();
        invalidateCap();
    }

    /**
     * Invalidates the cached inventory view after removal or pair normalization.
     */
    public void invalidateCap()
    {
        final TileEntityRack previous = paired;
        paired = null;
        invalidateLocal();
        if (previous != null && previous.paired == this)
        {
            previous.paired = null;
            previous.invalidateLocal();
        }
    }

    private void inventoryReplaced()
    {
        invalidateCap();
        if (this instanceof TileEntityColonyBuilding hut) hut.invalidateContainers();
        if (level instanceof ServerLevel server) ContainerUpdateHooks.onInventoryLifecycle(this, server);
    }

    private void invalidateLocal()
    {
        final LazyOptional<IItemHandler> old = lastOptional;
        lastOptional = null;
        if (old != null) old.invalidate();
    }

    @Override
    public void setBlockState(final BlockState state)
    {
        final BlockState old = getBlockState();
        super.setBlockState(state);
        if (old == state) return;
        if (level != null && level.isClientSide && state.is(ModBlocks.blockRack)) refreshClientRack();
        if (lastOptional == null && paired == null) return;
        if (!old.is(ModBlocks.blockRack) || !state.is(ModBlocks.blockRack))
        {
            if (old.getBlock() != state.getBlock()) invalidateCap();
            return;
        }
        final RackType from = old.getValue(AbstractBlockMinecoloniesRack.VARIANT);
        final RackType to = state.getValue(AbstractBlockMinecoloniesRack.VARIANT);
        if (old.getValue(AbstractBlockMinecoloniesRack.FACING) != state.getValue(AbstractBlockMinecoloniesRack.FACING)
          || from.isDoubleVariant() != to.isDoubleVariant() || (from == RackType.EMPTYAIR) != (to == RackType.EMPTYAIR))
        {
            invalidateCap();
        }
    }

    @Override
    public void updateTextureDataWith(final MaterialTextureData materialTextureData)
    {
        // noop
    }

    /** Updates only the visible half of a rack. No world reads from mesh-building threads. */
    public void refreshClientRack()
    {
        if (level == null || !level.isClientSide || isRemoved() || !getBlockState().is(ModBlocks.blockRack)) return;
        final RackType type = getBlockState().getValue(AbstractBlockMinecoloniesRack.VARIANT);
        final TileEntityRack other = getOtherChest() instanceof TileEntityRack rack ? rack : null;
        if (type == RackType.EMPTYAIR)
        {
            textureDataCache = MaterialTextureData.EMPTY;
            if (other != null && other.getBlockState().getValue(AbstractBlockMinecoloniesRack.VARIANT) == RackType.FULLDOUBLE)
            {
                other.refreshTextureCache(this);
            }
        }
        else if (type == RackType.FULL || type == RackType.FULLDOUBLE)
        {
            refreshTextureCache(other);
        }
        else
        {
            textureDataCache = MaterialTextureData.EMPTY;
        }
    }

    private void refreshTextureCache(@Nullable final TileEntityRack neighbor)
    {
        refreshMatchingRules();
        final int capacity = getBlockState().getValue(AbstractBlockMinecoloniesRack.VARIANT) == RackType.FULLDOUBLE ? 8 : 4;
        final int slotsPerRow = Math.max(1, inventory.getSlots() / 4);
        final Map<ItemStorage, Integer> amounts;
        if (neighbor != null)
        {
            neighbor.refreshMatchingRules();
            amounts = new HashMap<>(content);
            neighbor.content.forEach((key, value) -> amounts.merge(key, value, Integer::sum));
        }
        else amounts = content;

        // Only the most numerous non-block item can use a dedicated row.
        // Select up to four/eight rows without sorting the entire inventory.
        final Block[] choices = new Block[capacity];
        final int[] counts = new int[capacity];
        final int[] extra = new int[capacity];
        int barrels = 0;
        int topItem = 0;
        for (final var entry : amounts.entrySet())
        {
            final ItemStack stack = entry.getKey().getItemStack();
            final int count = entry.getValue();
            final int perRow = Math.max(1, stack.getMaxStackSize() * slotsPerRow);
            final int repeats = (count - 1) / perRow;
            if (stack.getItem() instanceof BlockItem item)
            {
                addDisplay(choices, counts, extra, item.getBlock(), count, repeats);
            }
            else
            {
                topItem = Math.max(topItem, count);
                barrels += repeats + 1;
            }
        }
        if (topItem > 0)
        {
            addDisplay(choices, counts, extra, Blocks.BARREL, topItem, 0);
            --barrels;
        }

        final Map<ResourceLocation, Block> components = new HashMap<>(capacity * 3);
        int next = 0;
        for (int i = 0; i < capacity; ++i)
        {
            Block block = choices[i];
            while (next <= i && extra[next] <= 0) ++next;
            if (counts[i] < 16 && next <= i)
            {
                block = choices[next];
                --extra[next];
            }
            if (block == null) block = barrels-- > 0 ? Blocks.BARREL : Blocks.AIR;
            final boolean overlay = block != Blocks.AIR && !block.defaultBlockState().isSolidRender(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
            components.put(textureMapping.get(i), overlay ? Blocks.BARREL : block);
            components.put(secondarytextureMapping.get(i), overlay ? block : Blocks.AIR);
        }
        if (!textureDataCache.getTexturedComponents().equals(components))
        {
            textureDataCache = new MaterialTextureData(Map.copyOf(components));
            level.sendBlockUpdated(worldPosition, Blocks.AIR.defaultBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    private static void addDisplay(final Block[] blocks, final int[] counts, final int[] extra,
      final Block block, final int count, final int repeats)
    {
        int index = blocks.length - 1;
        if (counts[index] >= count) return;
        while (index > 0 && count > counts[index - 1])
        {
            blocks[index] = blocks[index - 1];
            counts[index] = counts[index - 1];
            extra[index] = extra[index - 1];
            --index;
        }
        blocks[index] = block;
        counts[index] = count;
        extra[index] = repeats;
    }

    public ModelData getModelData()
    {
        return ModelData.builder()
                 .with(ModProperties.MATERIAL_TEXTURE_PROPERTY, textureDataCache)
                 .build();
    }

    @Override
    public @NotNull MaterialTextureData getTextureData()
    {
        return textureDataCache;
    }
}
