package com.minecolonies.coremod.entity.ai.basic;

import com.minecolonies.api.inventory.InventoryCitizen;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.InteractionHand;
import com.minecolonies.api.entity.ai.citizen.guards.GuardGear;
import com.minecolonies.api.entity.ai.citizen.guards.GuardGearBuilder;
import com.minecolonies.api.entity.ai.statemachine.AITarget;
import com.minecolonies.api.entity.ai.statemachine.states.IAIState;
import com.minecolonies.api.util.InventoryFunctions;
import com.minecolonies.api.util.InventoryUtils;
import com.minecolonies.api.util.ItemStackUtils;
import com.minecolonies.api.util.constant.ToolType;
import com.minecolonies.coremod.colony.buildings.AbstractBuildingGuards;
import com.minecolonies.coremod.colony.jobs.AbstractJobGuard;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import com.minecolonies.fabric.inventory.IItemHandler;
import org.jetbrains.annotations.NotNull;

import java.util.*;

import static com.minecolonies.api.entity.ai.statemachine.states.AIWorkerState.*;
import static com.minecolonies.api.research.util.ResearchConstants.SHIELD_USAGE;
import static com.minecolonies.api.util.constant.Constants.TICKS_SECOND;
import static com.minecolonies.api.util.constant.GuardConstants.*;
import static com.minecolonies.api.util.constant.ToolLevelConstants.*;

/**
 * Class taking of the abstract guard methods for both archer and knights.
 *
 * @param <J> the generic job.
 */
public abstract class AbstractEntityAIFight<J extends AbstractJobGuard<J>, B extends AbstractBuildingGuards> extends AbstractEntityAIInteract<J, B>
{

    /**
     * Tools and Items needed by the worker.
     */
    public final List<ToolType> toolsNeeded = new ArrayList<>();

    /**
     * List of items that are required by the guard based on building level and guard level.  This array holds a pointer to the building level and then pointer to GuardGear
     */
    public final List<List<GuardGear>> itemsNeeded = new ArrayList<>();

    /**
     * The current target for our guard.
     */
    protected LivingEntity target = null;

    /**
     * The value of the speed which the guard will move.
     */
    private static final double COMBAT_SPEED = 1.0;

    /**
     * The bonus speed per worker level.
     */
    public static final double SPEED_LEVEL_BONUS = 0.01;

    /**
     * Creates the abstract part of the AI. Always use this constructor!
     *
     * @param job the job to fulfill
     */
    public AbstractEntityAIFight(@NotNull final J job)
    {
        super(job);
        super.registerTargets(
          new AITarget(IDLE, START_WORKING, 1),
          new AITarget(START_WORKING, this::startWorkingAtOwnBuilding, 100),
          new AITarget(PREPARING, this::prepare, TICKS_SECOND)
        );
        worker.setCanPickUpLoot(true);

        itemsNeeded.add(GuardGearBuilder.buildGearForLevel(ARMOR_LEVEL_IRON, ARMOR_LEVEL_MAX, LEATHER_BUILDING_LEVEL_RANGE, DIA_BUILDING_LEVEL_RANGE));
        itemsNeeded.add(GuardGearBuilder.buildGearForLevel(ARMOR_LEVEL_CHAIN, ARMOR_LEVEL_DIAMOND, LEATHER_BUILDING_LEVEL_RANGE, DIA_BUILDING_LEVEL_RANGE));
        itemsNeeded.add(GuardGearBuilder.buildGearForLevel(ARMOR_LEVEL_LEATHER, ARMOR_LEVEL_IRON, LEATHER_BUILDING_LEVEL_RANGE, IRON_BUILDING_LEVEL_RANGE));
        itemsNeeded.add(GuardGearBuilder.buildGearForLevel(ARMOR_LEVEL_LEATHER, ARMOR_LEVEL_CHAIN, LEATHER_BUILDING_LEVEL_RANGE, CHAIN_BUILDING_LEVEL_RANGE));
        itemsNeeded.add(GuardGearBuilder.buildGearForLevel(ARMOR_LEVEL_LEATHER, ARMOR_LEVEL_GOLD, LEATHER_BUILDING_LEVEL_RANGE, GOLD_BUILDING_LEVEL_RANGE));
    }

    /**
     * Redirects the guard to their building.
     *
     * @return The next {@link IAIState}.
     */
    protected IAIState startWorkingAtOwnBuilding()
    {
        if (walkToBuilding())
        {
            return getState();
        }
        return PREPARING;
    }

    @Override
    public IAIState afterRequestPickUp()
    {
        return PREPARING;
    }

    @Override
    public IAIState getStateAfterPickUp()
    {
        return PREPARING;
    }

    /**
     * Prepares the guard. Fills his required armor and tool lists and transfer from building chest if required.
     *
     * @return The next {@link IAIState}.
     */
    private IAIState prepare()
    {
        for (final ToolType tool : toolsNeeded)
        {
            if (checkForToolOrWeapon(tool))
            {
                return getState();
            }
            InventoryFunctions.matchFirstInProviderWithSimpleAction(worker,
              stack -> !ItemStackUtils.isEmpty(stack)
                         && ItemStackUtils.doesItemServeAsWeapon(stack)
                         && ItemStackUtils.hasToolLevel(stack, tool, 0, building.getMaxToolLevel()),
              itemStack -> worker.getCitizenItemHandler().setMainHeldItem(itemStack));
        }

        equipInventoryArmor();

        // Can only "see" the inventory and check for items if at the building
        if (worker.blockPosition().distSqr(building.getID()) > 50)
        {
            return DECIDE;
        }

        atBuildingActions();
        return DECIDE;
    }

    /**
     * Task to do when at the own building, as guards only go there on requests and on dump
     */
    protected void atBuildingActions()
    {
        final int level = building.getBuildingLevel();
        final boolean shields = canUseShields();
        final Upgrade[] upgrades = new Upgrade[GEAR.length];
        for (final IItemHandler storage : InventoryUtils.getItemHandlersFromProvider(building))
        {
            findUpgrades(storage, upgrades, level, shields);
        }

        // The building ranges overlap and knights used to add the same shield rule five times.
        // Issue at most one equipment request for each genuinely missing piece.
        int checked = 0;
        for (final List<GuardGear> rules : itemsNeeded)
        {
            for (final GuardGear rule : rules)
            {
                final EquipmentSlot type = rule.getType();
                final int bit = 1 << type.ordinal();
                if ((checked & bit) != 0 || !applies(rule, level, shields)) continue;
                checked |= bit;
                final Upgrade upgrade = upgrades[type.ordinal()];
                if (upgrade != null)
                {
                    takeUpgrade(type, upgrade);
                }
                else if (worker.getItemBySlot(type).isEmpty())
                {
                    checkForToolorWeaponASync(rule.getItemNeeded(), rule.getMinArmorLevel(), rule.getMaxArmorLevel());
                }
            }
        }
        equipInventoryArmor();
    }

    private static final EquipmentSlot[] GEAR = EquipmentSlot.values();

    private record Upgrade(IItemHandler source, int index, int quality) {}

    private boolean canUseShields()
    {
        return worker.getCitizenColonyHandler().getColony().getResearchManager().getResearchEffects().getEffectStrength(SHIELD_USAGE) > 0;
    }

    private static boolean applies(final GuardGear rule, final int level, final boolean shields)
    {
        return level >= rule.getMinBuildingLevelRequired() && level <= rule.getMaxBuildingLevelRequired()
          && (rule.getItemNeeded() != ToolType.SHIELD || shields);
    }

    private GuardGear matchingRule(final ItemStack stack, final EquipmentSlot type, final int level, final boolean shields)
    {
        for (int group = 0; group < itemsNeeded.size(); ++group)
        {
            final List<GuardGear> rules = itemsNeeded.get(group);
            for (int i = 0; i < rules.size(); ++i)
            {
                final GuardGear rule = rules.get(i);
                if (rule.getType() == type && applies(rule, level, shields) && rule.test(stack)) return rule;
            }
        }
        return null;
    }

    /** Scan a chest or backpack once. Equal-tier pieces must not keep swapping on idle checks. */
    private void findUpgrades(final IItemHandler storage, final Upgrade[] upgrades, final int level, final boolean shields)
    {
        for (int i = 0, slots = storage.getSlots(); i < slots; ++i)
        {
            final ItemStack stack = storage.getStackInSlot(i);
            if (stack.isEmpty()) continue;
            final EquipmentSlot type;
            if (stack.getItem() instanceof ArmorItem armor) type = armor.getEquipmentSlot();
            else if (shields && stack.getItem() instanceof ShieldItem) type = EquipmentSlot.OFFHAND;
            else continue;
            final GuardGear rule = matchingRule(stack, type, level, shields);
            if (rule == null) continue;

            final Upgrade previous = upgrades[type.ordinal()];
            final ItemStack equipped = worker.getItemBySlot(type);
            final int best = previous != null ? previous.quality() : equipped.isEmpty() ? -1
              : ItemStackUtils.getMiningLevel(equipped, rule.getItemNeeded());
            final int quality = ItemStackUtils.getMiningLevel(stack, rule.getItemNeeded());
            if (quality > best) upgrades[type.ordinal()] = new Upgrade(storage, i, quality);
        }
    }

    private void takeUpgrade(final EquipmentSlot type, final Upgrade upgrade)
    {
        final InventoryCitizen inventory = worker.getInventoryCitizen();
        // The handler may copy on insert. Keep the destination index instead of searching for
        // a stack by object identity after transfer, and never equip a stack still in storage.
        int free = -1;
        for (int i = 0; i < inventory.getSlots(); ++i)
        {
            if (inventory.getStackInSlot(i).isEmpty())
            {
                free = i;
                break;
            }
        }
        if (free < 0) return;
        final ItemStack taken = upgrade.source().extractItem(upgrade.index(), 1, false);
        if (taken.isEmpty()) return;
        inventory.setStackInSlot(free, taken);
        if (type.isArmor())
        {
            inventory.transferArmorToSlot(type, free);
            if (!inventory.getStackInSlot(free).isEmpty())
            {
                InventoryUtils.transferItemStackIntoNextFreeSlotInProvider(inventory, free, building);
            }
        }
        else
        {
            worker.getCitizenItemHandler().setHeldItem(InteractionHand.OFF_HAND, free);
        }
    }

    @Override
    public IAIState afterDump()
    {
        return PREPARING;
    }

    /**
     * Equips armor existing in inventory
     */
    public void equipInventoryArmor()
    {
        cleanVisibleSlots();
        final InventoryCitizen inventory = worker.getInventoryCitizen();
        if (inventory.isEmpty()) return;
        final Upgrade[] upgrades = new Upgrade[GEAR.length];
        findUpgrades(inventory, upgrades, building.getBuildingLevel(), canUseShields());
        for (final EquipmentSlot type : GEAR)
        {
            final Upgrade best = upgrades[type.ordinal()];
            if (best == null) continue;
            if (type.isArmor()) inventory.transferArmorToSlot(type, best.index());
            else worker.getCitizenItemHandler().setHeldItem(InteractionHand.OFF_HAND, best.index());
        }
    }

    /**
     * Removes currently equipped shield
     */
    public void cleanVisibleSlots()
    {
        final ItemStack stack = worker.getItemBySlot(EquipmentSlot.OFFHAND);
        if (!stack.isEmpty() && (stack != worker.getInventoryCitizen().getHeldItem(InteractionHand.OFF_HAND)
          || (stack.getItem() instanceof ShieldItem && !canUseShields())))
        {
            worker.getCitizenItemHandler().setHeldItem(InteractionHand.OFF_HAND, -1);
        }
    }
}
