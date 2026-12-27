package com.minecolonies.api.inventory;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import com.minecolonies.fabric.inventory.IItemHandler;
import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.util.InventoryUtils;
import com.minecolonies.api.util.ItemStackUtils;
import com.minecolonies.api.util.Log;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.Nameable;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import com.minecolonies.fabric.inventory.IItemHandlerModifiable;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import org.jetbrains.annotations.NotNull;
import java.util.function.Consumer;

import static com.minecolonies.api.research.util.ResearchConstants.CITIZEN_INV_SLOTS;
import static com.minecolonies.api.util.constant.NbtTagConstants.*;

/**
 * Basic inventory for the citizens.
 */
public class InventoryCitizen implements IItemHandlerModifiable, Nameable
{
    /**
     * The returned slot if a slot hasn't been found.
     */
    private static final int NO_SLOT = -1;

    /**
     * The default inv size.
     */
    public static final int DEFAULT_INV_SIZE = 27;

    // Stack counts can change in-place (eating, tool breakage, mod integrations).
    // Validate the last useful slot on each query instead of trusting a stale count.
    private int emptyHint;
    private int occupiedHint;

    /**
     * The inventory. (27 main inventory, 4 armor slots)
     */
    private NonNullList<ItemStack> mainInventory = NonNullList.withSize(DEFAULT_INV_SIZE, ItemStackUtils.EMPTY);
    private NonNullList<ItemStack> armorInventory = NonNullList.withSize(4, ItemStackUtils.EMPTY);

    /**
     * The index of the currently held items (0-8).
     */
    private int mainItem    = NO_SLOT;
    private int offhandItem = NO_SLOT;
    private int revision;

    /**
     * The inventories custom name. In our case the citizens name.
     */
    private String customName;

    /**
     * The citizen which owns the inventory.
     */
    private ICitizenData citizen;

    /**
     * Creates the inventory of the citizen.
     *
     * @param title         Title of the inventory.
     * @param localeEnabled Boolean whether the inventory has a custom name.
     * @param citizen       Citizen owner of the inventory.
     */
    public InventoryCitizen(final String title, final boolean localeEnabled, final ICitizenData citizen)
    {
        this.citizen = citizen;
        if (localeEnabled)
        {
            customName = title;
        }
    }

    /**
     * Creates the inventory of the citizen.
     *
     * @param title         Title of the inventory.
     * @param localeEnabled Boolean whether the inventory has a custom name.
     */
    public InventoryCitizen(final String title, final boolean localeEnabled)
    {
        if (localeEnabled)
        {
            customName = title;
        }
    }

    /**
     * Sets the name of the inventory.
     *
     * @param customName the string to use to set the name.
     */
    public void setCustomName(final String customName)
    {
        this.customName = customName;
    }

    /**
     * Returns the item that is currently being held by citizen.
     *
     * @param hand the hand it is held in.
     * @return {@link ItemStack} currently being held by citizen.
     */
    public ItemStack getHeldItem(final InteractionHand hand)
    {
        if (hand.equals(InteractionHand.MAIN_HAND))
        {
            return getStackInSlot(mainItem);
        }

        return getStackInSlot(offhandItem);
    }

    /**
     * Set item to be held by citizen.
     *
     * @param hand the hand it is held in.
     * @param slot Slot index with item to be held by citizen.
     */
    public void setHeldItem(final InteractionHand hand, final int slot)
    {
        final int index = slot >= 0 && slot < mainInventory.size() ? slot : NO_SLOT;
        if (hand == InteractionHand.MAIN_HAND) mainItem = index;
        else offhandItem = index;
    }

    /**
     * Gets slot that hold item that is being held by citizen.
     *
     * @param hand the hand it is held in.
     * @return Slot index of held item
     */
    public int getHeldItemSlot(final InteractionHand hand)
    {
        if (hand.equals(InteractionHand.MAIN_HAND))
        {
            return mainItem;
        }

        return offhandItem;
    }

    @Override
    public int getSlots()
    {
        return this.mainInventory.size();
    }

    /**
     * Checks if the inventory has space
     *
     * @return true if the main inventory (without armor slots) has an empty slot.
     */
    public boolean hasSpace()
    {
        if (mainInventory.get(emptyHint).isEmpty()) return true;
        for (int slot = 0, size = mainInventory.size(); slot < size; ++slot)
        {
            if (mainInventory.get(slot).isEmpty())
            {
                emptyHint = slot;
                return true;
            }
        }
        return false;
    }

    /**
     * Checks if the inventory is completely empty.
     *
     * @return true if the main inventory (without armor slots) is completely empty.
     */
    public boolean isEmpty()
    {
        if (!mainInventory.get(occupiedHint).isEmpty()) return false;
        for (int slot = 0, size = mainInventory.size(); slot < size; ++slot)
        {
            if (!mainInventory.get(slot).isEmpty())
            {
                occupiedHint = slot;
                return false;
            }
        }
        return true;
    }

    /**
     * Checks if the inventory is completely full.
     *
     * @return true if the main inventory (without armor slots) is completely full.
     */
    public boolean isFull()
    {
        return !hasSpace();
    }

    /** Isolated menu mirror. The persisted slot index uses a single unsigned byte. */
    public static InventoryCitizen menuMirror(final int size)
    {
        final InventoryCitizen mirror = new InventoryCitizen("", false);
        mirror.resizeInventory(DEFAULT_INV_SIZE, Math.min(size, 256));
        return mirror;
    }

    /**
     * Resize this inventory.
     *
     * @param size       the current size.
     * @param futureSize the future size.
     */
    private void resizeInventory(final int size, final int futureSize)
    {
        if (size < futureSize)
        {
            final NonNullList<ItemStack> inv = NonNullList.withSize(futureSize, ItemStackUtils.EMPTY);

            for (int i = 0; i < mainInventory.size(); i++)
            {
                inv.set(i, mainInventory.get(i));
            }

            mainInventory = inv;
        }
    }

    /**
     * Get the name of this object. For citizens this returns their name.
     *
     * @return the name of the inventory.
     */
    @NotNull
    @Override
    public Component getName()
    {
        return Component.translatable(this.hasCustomName() ? this.customName : "citizen.inventory");
    }

    /**
     * Checks if the inventory is named.
     *
     * @return true if the inventory has a custom name.
     */
    @Override
    public boolean hasCustomName()
    {
        return this.customName != null;
    }

    /**
     * Returns the stack in the given slot.
     *
     * @param index the index.
     * @return the stack.
     */
    @NotNull
    @Override
    public ItemStack getStackInSlot(final int index)
    {
        return index < 0 || index >= mainInventory.size() ? ItemStack.EMPTY : mainInventory.get(index);
    }

    /**
     * Drain both stores before serializing a resurrection snapshot. A grave, a dropped item
     * and the revived citizen must never share ownership of the same stack.
     */
    public void transferOnDeath(@Nullable final IItemHandler grave, final Level world, final BlockPos pos)
    {
        for (int i = 0; i < mainInventory.size(); ++i)
        {
            if (!mainInventory.get(i).isEmpty()) buryOrDrop(extractItem(i, Integer.MAX_VALUE, false), grave, world, pos);
        }
        for (final EquipmentSlot slot : EquipmentSlot.values())
        {
            if (!slot.isArmor()) continue;
            final ItemStack stack = getArmorInSlot(slot);
            if (stack.isEmpty()) continue;
            forceClearArmorInSlot(slot, stack);
            buryOrDrop(stack, grave, world, pos);
        }
    }

    private static void buryOrDrop(final ItemStack stack, @Nullable final IItemHandler grave, final Level world, final BlockPos pos)
    {
        final ItemStack remaining = grave == null ? stack : InventoryUtils.transferItemStackIntoNextBestSlotInItemHandlerWithResult(stack, grave);
        if (!remaining.isEmpty()) InventoryUtils.spawnItemStack(world, pos.getX(), pos.getY(), pos.getZ(), remaining);
    }

    /**
     * Get the armor from a specific equipment slot.
     * @param equipmentSlot the slot to get it from.
     * @return the stack.
     */
    public ItemStack getArmorInSlot(final EquipmentSlot equipmentSlot)
    {
        if (equipmentSlot.isArmor())
        {
            return armorInventory.get(equipmentSlot.getIndex());
        }
        return ItemStack.EMPTY;
    }

    /**
     * Force an armor stack in a slot. This is for container interaction only.
     * @param equipmentSlot the slot to pick.
     * @param stack the stack to set.
     */
    public void forceArmorStackToSlot(final EquipmentSlot equipmentSlot, final ItemStack stack)
    {
        if (!equipmentSlot.isArmor()) return;
        final ItemStack previous = armorInventory.set(equipmentSlot.getIndex(), stack);
        if (citizen != null)
        {
            final var entity = citizen.getEntity().orElse(null);
            if (entity != null)
            {
                if (!previous.isEmpty()) entity.onArmorRemove(previous, equipmentSlot);
                if (!stack.isEmpty()) entity.onArmorAdd(stack, equipmentSlot);
            }
            markDirty();
        }
    }

    /**
     * Force remove armor stack from a slot. This is for container interaction only.
     * @param equipmentSlot the slot to clear.
     * @param stack the stack being removed.
     */
    public void forceClearArmorInSlot(final EquipmentSlot equipmentSlot, final ItemStack stack)
    {
        if (equipmentSlot.isArmor() && getArmorInSlot(equipmentSlot) == stack)
        {
            forceArmorStackToSlot(equipmentSlot, ItemStack.EMPTY);
        }
    }

    /**
     * Transfer from inventory slot to armor.
     * @param equipmentSlot the slot to transfer it to.
     * @param slot the slot to transfer it from.
     */
    public void transferArmorToSlot(final EquipmentSlot equipmentSlot, final int slot)
    {
        if (!equipmentSlot.isArmor() || slot < 0 || slot >= mainInventory.size()) return;
        final ItemStack previous = getArmorInSlot(equipmentSlot);
        final ItemStack replacement = getStackInSlot(slot);
        if (replacement.isEmpty()) return;
        forceArmorStackToSlot(equipmentSlot, replacement);
        setStackInSlot(slot, previous);
    }

    /**
     * Move armor from armor slots to inventory.
     * @param equipmentSlot the origin slot.
     */
    public void moveArmorToInventory(final EquipmentSlot equipmentSlot)
    {
        if (!equipmentSlot.isArmor()) return;
        final ItemStack armorStack = getArmorInSlot(equipmentSlot);
        if (!armorStack.isEmpty() && InventoryUtils.addItemStackToItemHandler(this, armorStack))
        {
            forceClearArmorInSlot(equipmentSlot, armorStack);
        }
    }

    /**
     * Damage an item within the inventory
     *
     * @param slot     slot to damage
     * @param amount   damage amount
     * @param entityIn entity which uses the item
     * @param onBroken action upon item break
     * @return true if the item broke
     */
    public <T extends LivingEntity> boolean damageInventoryItem(final int slot, int amount, @Nullable T entityIn, @Nullable Consumer<T> onBroken)
    {
        final ItemStack stack = mainInventory.get(slot);
        if (!ItemStackUtils.isEmpty(stack))
        {
            // The 4 parameter inner call from forge is for adding a callback to alter the damage caused,
            // but unlike its description does not actually damage the item(despite the same function name). So used to just calculate the damage.
            stack.hurtAndBreak(amount, entityIn, onBroken);

            if (ItemStackUtils.isEmpty(stack))
            {
                replaceStack(slot, ItemStack.EMPTY);
            }
            markDirty();
        }

        return ItemStackUtils.isEmpty(stack);
    }

    /**
     * Shrinks an item in the given slot
     *
     * @param slot slot to shrink
     * @return true if item is empty afterwards
     */
    public boolean shrinkInventoryItem(final int slot)
    {
        final ItemStack stack = mainInventory.get(slot);
        if (!ItemStackUtils.isEmpty(stack))
        {
            stack.setCount(stack.getCount() - 1);

            if (ItemStackUtils.isEmpty(stack))
            {
                replaceStack(slot, ItemStack.EMPTY);
            }
            markDirty();
        }

        return ItemStackUtils.isEmpty(stack);
    }

    @NotNull
    /** Return whether at least one item fits, including a partial stack in a full inventory. */
    public boolean canAccept(final ItemStack stack)
    {
        if (stack.isEmpty()) return false;
        if (hasSpace()) return true;
        if (stack.getMaxStackSize() == 1) return false;
        for (int slot = 0; slot < mainInventory.size(); ++slot)
        {
            final ItemStack existing = mainInventory.get(slot);
            if (existing.getCount() < Math.min(getSlotLimit(slot), stack.getMaxStackSize()) && ItemStack.isSameItemSameTags(existing, stack))
            {
                return true;
            }
        }
        return false;
    }

    @Override
    public ItemStack insertItem(final int slot, @NotNull final ItemStack stack, final boolean simulate)
    {
        if (stack.isEmpty() || slot < 0 || slot >= mainInventory.size())
        {
            return stack;
        }
        final ItemStack current = mainInventory.get(slot);
        // Request matching may ignore selected NBT keys. Physical stacks must never merge across those keys.
        if (!current.isEmpty() && !ItemStack.isSameItemSameTags(current, stack))
        {
            return stack;
        }
        final int room = Math.min(getSlotLimit(slot), stack.getMaxStackSize()) - current.getCount();
        if (room <= 0)
        {
            return stack;
        }
        final int moved = Math.min(room, stack.getCount());
        if (!simulate)
        {
            if (current.isEmpty())
            {
                replaceStack(slot, stack.copyWithCount(moved));
            }
            else
            {
                current.grow(moved);
            }
            markDirty();
        }
        return moved == stack.getCount() ? ItemStack.EMPTY : stack.copyWithCount(stack.getCount() - moved);
    }

    @Override
    public int getExtractableCount(final int slot)
    {
        return slot < 0 || slot >= mainInventory.size() ? 0 : mainInventory.get(slot).getCount();
    }

    @NotNull
    @Override
    public ItemStack extractItem(final int slot, final int amount, final boolean simulate)
    {
        if (amount <= 0 || slot < 0 || slot >= mainInventory.size())
        {
            return ItemStack.EMPTY;
        }
        final ItemStack current = mainInventory.get(slot);
        if (current.isEmpty())
        {
            return ItemStack.EMPTY;
        }
        if (simulate)
        {
            return current.copyWithCount(Math.min(amount, current.getCount()));
        }
        final ItemStack result;
        if (amount >= current.getCount())
        {
            replaceStack(slot, ItemStack.EMPTY);
            result = current;
        }
        else
        {
            result = current.split(amount);
        }
        markDirty();
        return result;
    }

    /**
     * Deposit from this slot, keeping the portion refused by a full or filtered
     * storage in place. There is no need to clear either hand on a partial move.
     */
    public int deposit(final int slot, final int amount, @Nullable final IItemHandler destination)
    {
        if (destination == null || destination == this || amount <= 0) return 0;
        final ItemStack offered = extractItem(slot, amount, true);
        if (offered.isEmpty()) return 0;
        final ItemStack rest = InventoryUtils.transferItemStackIntoNextBestSlotInItemHandlerWithResult(offered, destination);
        final int deposited = offered.getCount() - rest.getCount();
        if (deposited > 0) extractItem(slot, deposited, false);
        return deposited;
    }

    @Override
    public int getSlotLimit(final int slot)
    {
        return 64;
    }

    @Override
    public boolean isItemValid(final int slot, @NotNull final ItemStack stack)
    {
        return true;
    }

    /**
     * For tile entities, ensures the chunk containing the tile entity is saved to disk later - the game won't think it hasn't changed and skip it.
     */
    public void markDirty()
    {
        ++revision;
        if (this.citizen != null)
        {
            this.citizen.markDirty(20);
        }
    }

    /**
     * Get the formatted TextComponent that will be used for the sender's username in chat.
     */
    @NotNull
    @Override
    public Component getDisplayName()
    {
        return this.hasCustomName() ? Component.literal(customName) : citizen == null ? getName() : Component.literal(citizen.getName());
    }

    /**
     * Writes the inventory to nbt.
     *
     * @param nbtTagCompound the compound to store it in.
     */
    public void write(final CompoundTag nbtTagCompound)
    {
        if (citizen != null && citizen.getColony() != null)
        {
            final double researchEffect = citizen.getColony().getResearchManager().getResearchEffects().getEffectStrength(CITIZEN_INV_SLOTS);
            if (researchEffect > 0 && this.mainInventory.size() < DEFAULT_INV_SIZE + researchEffect)
            {
                resizeInventory(this.mainInventory.size(), Math.min(256, (int) (DEFAULT_INV_SIZE + researchEffect)));
            }
        }

        nbtTagCompound.putInt(TAG_INV_SIZE, this.mainInventory.size());
        // This snapshot is shared by the colony save and citizen views.
        writeHand(nbtTagCompound, TAG_HELD_ITEM_SLOT, mainItem);
        writeHand(nbtTagCompound, TAG_OFFHAND_HELD_ITEM_SLOT, offhandItem);

        final ListTag invTagList = new ListTag();
        for (int i = 0; i < this.mainInventory.size(); ++i)
        {
            if (!(this.mainInventory.get(i)).isEmpty())
            {
                final CompoundTag compoundNBT = new CompoundTag();
                compoundNBT.putByte("Slot", (byte) i);
                (this.mainInventory.get(i)).save(compoundNBT);
                invTagList.add(compoundNBT);
            }
        }
        nbtTagCompound.put(TAG_INVENTORY, invTagList);

        final ListTag armorTagList = new ListTag();
        for (int i = 0; i < this.armorInventory.size(); ++i)
        {
            if (!(this.armorInventory.get(i)).isEmpty())
            {
                final CompoundTag compoundNBT = new CompoundTag();
                compoundNBT.putByte("Slot", (byte) i);
                (this.armorInventory.get(i)).save(compoundNBT);
                armorTagList.add(compoundNBT);
            }
        }
        nbtTagCompound.put(TAG_ARMOR_INVENTORY, armorTagList);
    }

    /**
     * Reads from the given compound and fills the slots in the inventory with the correct items.
     *
     * @param nbtTagCompound the compound.
     */
    public void read(final CompoundTag nbtTagCompound)
    {
        ++revision;
        final ListTag items = nbtTagCompound.getList(TAG_INVENTORY, 10);
        final boolean legacy = !nbtTagCompound.contains(TAG_ARMOR_INVENTORY);
        final int savedSize = legacy ? items.getCompound(0).getInt(TAG_SIZE) : nbtTagCompound.getInt(TAG_INV_SIZE);
        // A second snapshot replaces all old entries, including newly empty slots.
        if (savedSize > mainInventory.size())
        {
            // The slot number is stored in an unsigned byte.
            mainInventory = NonNullList.withSize(Math.min(256, savedSize), ItemStack.EMPTY);
        }
        else
        {
            mainInventory.clear();
        }
        armorInventory.clear();
        readSlots(items, legacy ? 1 : 0, mainInventory);
        if (!legacy)
        {
            readSlots(nbtTagCompound.getList(TAG_ARMOR_INVENTORY, 10), 0, armorInventory);
        }
        mainItem = readHand(nbtTagCompound, TAG_HELD_ITEM_SLOT);
        offhandItem = readHand(nbtTagCompound, TAG_OFFHAND_HELD_ITEM_SLOT);
        // Older saves sometimes mirrored the sword slot over the shield slot.
        if (offhandItem == mainItem) offhandItem = NO_SLOT;
    }

    private void writeHand(final CompoundTag tag, final String key, final int slot)
    {
        if (getStackInSlot(slot).isEmpty()) tag.remove(key);
        else tag.putInt(key, slot);
    }

    private int readHand(final CompoundTag tag, final String key)
    {
        if (!tag.contains(key, net.minecraft.nbt.Tag.TAG_ANY_NUMERIC)) return NO_SLOT;
        final int slot = tag.getInt(key);
        return getStackInSlot(slot).isEmpty() ? NO_SLOT : slot;
    }

    private static void readSlots(final ListTag slots, final int start, final NonNullList<ItemStack> target)
    {
        for (int i = start; i < slots.size(); i++)
        {
            final CompoundTag tag = slots.getCompound(i);
            final int index = tag.getByte("Slot") & 255;
            if (index >= target.size()) continue;
            final ItemStack stack = ItemStack.of(tag);
            if (stack.isEmpty()) continue;
            target.set(index, stack);
        }
    }

    /** Changes to the contents invalidate any remembered tool slot. Recheck the stack on use, too. */
    public int getRevision()
    {
        return revision;
    }

    private void replaceStack(final int slot, final ItemStack replacement)
    {
        final ItemStack previous = mainInventory.set(slot, replacement);
        if (replacement.isEmpty()) emptyHint = slot;
        else occupiedHint = slot;
        if (previous == replacement || previous == ItemStack.EMPTY) return;
        if (mainItem == slot) releaseHand(InteractionHand.MAIN_HAND, previous);
        if (offhandItem == slot) releaseHand(InteractionHand.OFF_HAND, previous);
    }

    private void releaseHand(final InteractionHand hand, final ItemStack previous)
    {
        setHeldItem(hand, NO_SLOT);
        if (citizen == null) return;
        final var entity = citizen.getEntity().orElse(null);
        // Some jobs display a temporary prop with no inventory counterpart.
        if (entity != null && entity.getItemInHand(hand) == previous)
        {
            if (entity.isUsingItem() && entity.getUsedItemHand() == hand) entity.stopUsingItem();
            entity.setItemInHand(hand, ItemStack.EMPTY);
        }
    }

    @Override
    public void setStackInSlot(final int slot, @NotNull final ItemStack stack)
    {
        replaceStack(slot, stack.isEmpty() ? ItemStack.EMPTY : stack);
        markDirty();
    }
}
