package com.minecolonies.api.inventory.container;

import com.minecolonies.api.colony.permissions.Action;
import com.minecolonies.api.entity.citizen.AbstractEntityCitizen;
import com.minecolonies.api.colony.*;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.entity.ai.citizen.guards.GuardGear;
import com.minecolonies.api.entity.ai.citizen.guards.GuardGearBuilder;
import com.minecolonies.api.inventory.InventoryCitizen;
import com.minecolonies.api.inventory.ModContainers;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.network.FriendlyByteBuf;
import com.minecolonies.fabric.inventory.SlotItemHandler;
import org.jetbrains.annotations.NotNull;

import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static com.minecolonies.api.util.constant.GuardConstants.*;
import static com.minecolonies.api.util.constant.InventoryConstants.*;
import static com.minecolonies.api.util.constant.ToolLevelConstants.*;
import static com.minecolonies.api.util.constant.ToolLevelConstants.ARMOR_LEVEL_GOLD;

/**
 * The server owns both sets of citizen slots. The client gets an independent mirror even when
 * tracking starts after the menu opens, the colony view is replaced or the entity unloads.
 */
public class ContainerCitizenInventory extends AbstractContainerMenu
{
    private static final int ARMOR_SLOTS = 4;
    private final Player owner;
    private final IColony colony;
    private final ICitizenData citizen;
    private final InventoryCitizen inventory;
    private final int mainSlots;
    private final int workLevel;
    private final String displayName;
    private final Optional<AbstractEntityCitizen> entity;
    private boolean shifting;

    public static ContainerCitizenInventory fromFriendlyByteBuf(final int id, final Inventory inv, final FriendlyByteBuf buf)
    {
        final int colonyId = buf.readVarInt();
        final int citizenId = buf.readVarInt();
        return buf.isReadable()
          ? new ContainerCitizenInventory(id, inv, colonyId, citizenId, buf.readVarInt(), buf.readVarInt(), buf.readVarInt())
          : new ContainerCitizenInventory(id, inv, colonyId, citizenId);
    }

    public ContainerCitizenInventory(final int id, final Inventory inv, final int colonyId, final int citizenId)
    {
        this(id, inv, colonyId, citizenId, 0, 0, -1);
    }

    private ContainerCitizenInventory(final int id, final Inventory inv, final int colonyId, final int citizenId,
      final int slots, final int level, final int entityId)
    {
        super(ModContainers.citizenInv.get(), id);
        this.owner = inv.player;
        if (owner.level().isClientSide)
        {
            colony = null;
            citizen = null;
            final IColonyView view = IColonyManager.getInstance().getColonyView(colonyId, owner.level().dimension());
            final ICitizenDataView data = view == null ? null : view.getCitizen(citizenId);
            final int trackedId = slots > 0 ? entityId : data == null ? -1 : data.getEntityId();
            entity = owner.level().getEntity(trackedId) instanceof AbstractEntityCitizen tracked
              && tracked.getCivilianID() == citizenId && tracked.getCitizenColonyHandler().getColonyId() == colonyId
              ? Optional.of(tracked) : Optional.empty();
            displayName = data == null ? entity.map(e -> e.getName().getString()).orElse("") : data.getName();
            final var work = slots > 0 || data == null || data.getWorkBuilding() == null ? null : view.getBuilding(data.getWorkBuilding());
            workLevel = slots > 0 ? level : work == null ? 0 : work.getBuildingLevel();
            inventory = InventoryCitizen.menuMirror(slots > 0 ? slots
              : data != null && data.getInventory() != null ? data.getInventory().getSlots() : InventoryCitizen.DEFAULT_INV_SIZE);
        }
        else
        {
            colony = IColonyManager.getInstance().getColonyByWorld(colonyId, owner.level());
            citizen = resolve(colony, citizenId);
            entity = citizen == null ? Optional.empty() : citizen.getEntity();
            inventory = citizen == null ? InventoryCitizen.menuMirror(InventoryCitizen.DEFAULT_INV_SIZE) : citizen.getInventory();
            displayName = citizen == null ? "" : citizen.getName();
            workLevel = buildingLevel(citizen);
        }

        mainSlots = inventory.getSlots();
        final int inventorySize = (mainSlots + INVENTORY_COLUMNS - 1) / INVENTORY_COLUMNS;
        final int columns = inventorySize <= INVENTORY_BAR_SIZE ? INVENTORY_COLUMNS : (mainSlots + INVENTORY_BAR_SIZE - 1) / INVENTORY_BAR_SIZE;
        final int extraOffset = (inventorySize <= INVENTORY_BAR_SIZE ? 0 : 2) + 1;
        final int newOffset = 5;
        final List<GuardGear> guardGear = switch (workLevel)
        {
            case 5-> GuardGearBuilder.buildGearForLevel(ARMOR_LEVEL_IRON, ARMOR_LEVEL_MAX, LEATHER_BUILDING_LEVEL_RANGE, DIA_BUILDING_LEVEL_RANGE);
            case 4-> GuardGearBuilder.buildGearForLevel(ARMOR_LEVEL_CHAIN, ARMOR_LEVEL_DIAMOND, LEATHER_BUILDING_LEVEL_RANGE, DIA_BUILDING_LEVEL_RANGE);
            case 3-> GuardGearBuilder.buildGearForLevel(ARMOR_LEVEL_LEATHER, ARMOR_LEVEL_IRON, LEATHER_BUILDING_LEVEL_RANGE, IRON_BUILDING_LEVEL_RANGE);
            case 2-> GuardGearBuilder.buildGearForLevel(ARMOR_LEVEL_LEATHER, ARMOR_LEVEL_CHAIN, LEATHER_BUILDING_LEVEL_RANGE, CHAIN_BUILDING_LEVEL_RANGE);
            case 1-> GuardGearBuilder.buildGearForLevel(ARMOR_LEVEL_LEATHER, ARMOR_LEVEL_GOLD, LEATHER_BUILDING_LEVEL_RANGE, GOLD_BUILDING_LEVEL_RANGE);
            default-> Collections.emptyList();
        };

        for (int i = 0; i < mainSlots; ++i)
        {
            addSlot(new SlotItemHandler(inventory, i, INVENTORY_BAR_SIZE + i % columns * PLAYER_INVENTORY_OFFSET_EACH,
              newOffset + (1 + i / columns) * PLAYER_INVENTORY_OFFSET_EACH)
            {
                @Override
                public void setByPlayer(@NotNull final ItemStack stack)
                {
                    super.setByPlayer(stack);
                    if (!shifting) notifyDelivery(stack);
                }

                @Override
                public void setChanged()
                {
                    // Vanilla merges into an occupied slot by growing the existing stack in place.
                    inventory.markDirty();
                }
            });
        }

        final SimpleContainer armor = new SimpleContainer(ARMOR_SLOTS);
        for (int j = 0; j < ARMOR_SLOTS; ++j)
        {
            final EquipmentSlot equipment = EquipmentSlot.byTypeAndIndex(EquipmentSlot.Type.ARMOR, ARMOR_SLOTS - 1 - j);
            addSlot(new Slot(armor, j, INVENTORY_BAR_SIZE + 215, 23 + j * PLAYER_INVENTORY_OFFSET_EACH)
            {
                @Override
                public ItemStack getItem()
                {
                    return inventory.getArmorInSlot(equipment);
                }

                @Override
                public int getMaxStackSize()
                {
                    return 1;
                }

                @Override
                public void set(@NotNull final ItemStack stack)
                {
                    inventory.forceArmorStackToSlot(equipment, stack);
                }

                @Override
                public void setByPlayer(@NotNull final ItemStack stack)
                {
                    set(stack);
                    notifyDelivery(stack);
                }

                @Override
                public ItemStack remove(final int amount)
                {
                    final ItemStack stack = getItem();
                    if (amount <= 0 || stack.isEmpty()) return ItemStack.EMPTY;
                    inventory.forceClearArmorInSlot(equipment, stack);
                    return stack;
                }

                @Override
                public boolean mayPlace(@NotNull final ItemStack stack)
                {
                    if (!(stack.getItem() instanceof ArmorItem item) || item.getEquipmentSlot() != equipment) return false;
                    for (final GuardGear gear : guardGear)
                    {
                        if (gear.test(stack)) return true;
                    }
                    return false;
                }
            });
        }

        int i;
        for (i = 0; i < INVENTORY_ROWS; i++)
        {
            for (int j = 0; j < INVENTORY_COLUMNS; j++)
            {
                addSlot(new Slot(
                  inv,
                  j + i * INVENTORY_COLUMNS + INVENTORY_COLUMNS,
                  PLAYER_INVENTORY_INITIAL_X_OFFSET + j * PLAYER_INVENTORY_OFFSET_EACH,
                  PLAYER_INVENTORY_INITIAL_Y_OFFSET + newOffset + extraOffset + PLAYER_INVENTORY_OFFSET_EACH * Math.min(inventorySize, INVENTORY_BAR_SIZE)
                    + i * PLAYER_INVENTORY_OFFSET_EACH
                ));
            }
        }

        for (i = 0; i < INVENTORY_COLUMNS; i++)
        {
            addSlot(new Slot(
              inv, i,
              PLAYER_INVENTORY_INITIAL_X_OFFSET + i * PLAYER_INVENTORY_OFFSET_EACH,
              PLAYER_INVENTORY_HOTBAR_OFFSET + newOffset + extraOffset + PLAYER_INVENTORY_OFFSET_EACH * Math.min(inventorySize,
                INVENTORY_BAR_SIZE)
            ));
        }
    }

    private static ICitizenData resolve(final IColony colony, final int citizenId)
    {
        if (colony == null) return null;
        return citizenId > 0 ? colony.getCitizenManager().getCivilian(citizenId) : colony.getVisitorManager().getCivilian(citizenId);
    }

    private static int buildingLevel(final ICitizenData data)
    {
        return data == null || data.getWorkBuilding() == null ? 0 : data.getWorkBuilding().getBuildingLevel();
    }

    private void notifyDelivery(final ItemStack stack)
    {
        if (citizen == null || stack.isEmpty()) return;
        final IBuilding building = citizen.getWorkBuilding();
        if (building != null) building.overruleNextOpenRequestOfCitizenWithStack(citizen, stack);
    }

    @Override
    @NotNull
    public ItemStack quickMoveStack(@NotNull final Player player, final int index)
    {
        if (index < 0 || index >= slots.size() || !stillValid(player)) return ItemStack.EMPTY;
        final Slot slot = slots.get(index);
        if (!slot.hasItem() || !slot.mayPickup(player)) return ItemStack.EMPTY;

        final int startPlayer = mainSlots + ARMOR_SLOTS;
        final boolean fromCitizen = index < startPlayer;
        final ItemStack original = slot.getItem().copy();
        final ItemStack remaining = original.copy();
        shifting = true;
        try
        {
            if (!moveItemStackTo(remaining, fromCitizen ? startPlayer : 0, fromCitizen ? slots.size() : mainSlots, fromCitizen)
              || remaining.getCount() == original.getCount()) return ItemStack.EMPTY;
            slot.setByPlayer(remaining.isEmpty() ? ItemStack.EMPTY : remaining);
            slot.onTake(player, remaining);
        }
        finally
        {
            shifting = false;
        }
        if (!fromCitizen && citizen != null) notifyDelivery(original.copyWithCount(original.getCount() - remaining.getCount()));
        return original;
    }

    @Override
    public boolean stillValid(@NotNull final Player player)
    {
        if (player != owner) return false;
        if (player.level().isClientSide) return true;
        final AbstractEntityCitizen live = entity.orElse(null);
        return live != null && live.isAlive() && live.level() == player.level() && live.getCitizenData() == citizen
          && citizen.getEntity().orElse(null) == live && resolve(colony, citizen.getId()) == citizen
          && citizen.getInventory() == inventory && inventory.getSlots() == mainSlots && buildingLevel(citizen) == workLevel
          && colony.getPermissions().hasPermission(player, Action.MANAGE_HUTS);
    }

    public int getRows()
    {
        return (mainSlots + INVENTORY_COLUMNS - 1) / INVENTORY_COLUMNS;
    }

    public String getDisplayName()
    {
        return displayName;
    }

    public Optional<? extends Entity> getEntity()
    {
        return entity;
    }
}
