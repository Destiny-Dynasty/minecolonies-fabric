package com.minecolonies.coremod.colony.buildings.workerbuildings;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.modules.settings.ISettingKey;
import com.minecolonies.api.colony.jobs.registry.JobEntry;
import com.minecolonies.api.crafting.IRecipeStorage;
import com.minecolonies.api.crafting.ItemStorage;
import com.minecolonies.api.items.ModTags;
import com.minecolonies.api.util.ItemStackUtils;
import com.minecolonies.api.util.WorldUtil;
import com.minecolonies.api.util.constant.ToolType;
import com.minecolonies.coremod.colony.buildings.AbstractBuilding;
import com.minecolonies.coremod.colony.buildings.modules.AbstractCraftingBuildingModule;
import com.minecolonies.coremod.colony.buildings.modules.ItemListModule;
import com.minecolonies.coremod.colony.buildings.modules.MinimumStockModule;
import com.minecolonies.coremod.colony.buildings.modules.settings.BoolSetting;
import com.minecolonies.coremod.colony.buildings.modules.settings.SettingKey;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Tuple;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.FlintAndSteelItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import com.minecolonies.fabric.registry.FabricRegistries;
import org.jetbrains.annotations.NotNull;

import java.util.List;

import static com.minecolonies.api.util.ItemStackUtils.ISFOOD;
import static com.minecolonies.api.util.constant.BuildingConstants.CONST_DEFAULT_MAX_BUILDING_LEVEL;
import static com.minecolonies.api.util.constant.Constants.STACKSIZE;
import static com.minecolonies.api.util.constant.ToolLevelConstants.TOOL_LEVEL_WOOD_OR_GOLD;

public class BuildingNetherWorker extends AbstractBuilding
{

    /**
     * Settings
     */
    public static final ISettingKey<BoolSetting>  CLOSE_PORTAL = new SettingKey<>(BoolSetting.class, new ResourceLocation(com.minecolonies.api.util.constant.Constants.MOD_ID, "closeportal"));

    /**
     * 
     * Constant name for the Netherworker building
     */
    private static final String NETHER_WORKER = "netherworker";

    /**
     * How many trips we've run this period
     */
    private static final String TAG_CURRENT_TRIPS = "current_trips";

    /**
     * Which day in the period is it? 
     */
    private static final String TAG_CURRENT_DAY = "current_day";

    /**
     * How many trips we can make per period by default
     */
    private static final int MAX_PER_PERIOD = 1;

    /**
     * How many days are in a period by default
     */
    private static final int PERIOD_DAYS = 3;

    /**
     * Exclusion list id.
     */
    public static final String FOOD_EXCLUSION_LIST = "food";


    /**
     * Which day we're at in the current period
     */
    private int currentPeriodDay = 0;

    /**
     * How many trips we've done in the current period
     */
    private int currentTrips = 0;

    private static final long DAY_TICKS = 24000L;
    private static final String TAG_LAST_DAY = "last_trip_day";
    private static final String TAG_LAST_TICK = "last_trip_tick";
    private long lastDay = Long.MIN_VALUE;
    private long lastTick;

    public BuildingNetherWorker(@NotNull IColony colony, BlockPos pos)
    {
        super(colony, pos);

        keepX.put(this::isAllowedFood, new Tuple<>(STACKSIZE, true));

        keepX.put(itemStack -> ItemStackUtils.hasToolLevel(itemStack, ToolType.AXE, TOOL_LEVEL_WOOD_OR_GOLD, getMaxToolLevel()), new Tuple<>(1, true));
        keepX.put(itemStack -> ItemStackUtils.hasToolLevel(itemStack, ToolType.PICKAXE, TOOL_LEVEL_WOOD_OR_GOLD, getMaxToolLevel()), new Tuple<>(1, true));
        keepX.put(itemStack -> ItemStackUtils.hasToolLevel(itemStack, ToolType.SHOVEL, TOOL_LEVEL_WOOD_OR_GOLD, getMaxToolLevel()), new Tuple<>(1, true));
        keepX.put(itemStack -> ItemStackUtils.hasToolLevel(itemStack, ToolType.SWORD, TOOL_LEVEL_WOOD_OR_GOLD, getMaxToolLevel()), new Tuple<>(1, true));

        keepX.put(itemStack -> itemStack.getItem() instanceof FlintAndSteelItem, new Tuple<>(1, true));

        keepX.put(itemStack -> !ItemStackUtils.isEmpty(itemStack)
                && itemStack.getItem() instanceof ArmorItem
                && ((ArmorItem) itemStack.getItem()).getEquipmentSlot() == EquipmentSlot.HEAD, new Tuple<>(1, true));
        keepX.put(itemStack -> !ItemStackUtils.isEmpty(itemStack)
                && itemStack.getItem() instanceof ArmorItem
                && ((ArmorItem) itemStack.getItem()).getEquipmentSlot() == EquipmentSlot.CHEST, new Tuple<>(1, true));
        keepX.put(itemStack -> !ItemStackUtils.isEmpty(itemStack)
                && itemStack.getItem() instanceof ArmorItem
                && ((ArmorItem) itemStack.getItem()).getEquipmentSlot() == EquipmentSlot.LEGS, new Tuple<>(1, true));
        keepX.put(itemStack -> !ItemStackUtils.isEmpty(itemStack)
                && itemStack.getItem() instanceof ArmorItem
                && ((ArmorItem) itemStack.getItem()).getEquipmentSlot() == EquipmentSlot.FEET, new Tuple<>(1, true));
    }

    @NotNull
    @Override
    public String getSchematicName()
    {
        return NETHER_WORKER;
    }

    @Override
    public int getMaxBuildingLevel()
    {
        return CONST_DEFAULT_MAX_BUILDING_LEVEL;
    }

    /**
     * Should the portal be closed on return? 
     */
    public boolean shallClosePortalOnReturn()
    {
        return getSetting(CLOSE_PORTAL).getValue();
    }

    @Override
    public void onWakeUp()
    {
        super.onWakeUp();
        refreshPeriod();
    }

    @Override
    public void deserializeNBT(final CompoundTag compound)
    {
        super.deserializeNBT(compound);
        currentTrips = Math.max(0, compound.getInt(TAG_CURRENT_TRIPS));
        currentPeriodDay = Math.max(0, compound.getInt(TAG_CURRENT_DAY));
        lastDay = compound.contains(TAG_LAST_DAY) ? compound.getLong(TAG_LAST_DAY) : Long.MIN_VALUE;
        lastTick = compound.getLong(TAG_LAST_TICK);
    }

    @Override
    public CompoundTag serializeNBT()
    {
        final CompoundTag compound = super.serializeNBT();

        compound.putInt(TAG_CURRENT_TRIPS, this.currentTrips);
        compound.putInt(TAG_CURRENT_DAY, this.currentPeriodDay);
        compound.putLong(TAG_LAST_DAY, lastDay);
        compound.putLong(TAG_LAST_TICK, lastTick);

        return compound;
    }

    @Override
    public int buildingRequiresCertainAmountOfItem(final ItemStack stack, final List<ItemStorage> localAlreadyKept, final boolean inventory, final JobEntry jobEntry)
    {
        if (stack.isEmpty())
        {
            return 0;
        }

        if (inventory && getFirstModuleOccurance(MinimumStockModule.class).isStocked(stack))
        {
            return stack.getCount();
        }

        final IRecipeStorage recipe = getFirstModuleOccurance(BuildingNetherWorker.CraftingModule.class).getFirstRecipe(ItemStack::isEmpty);
        if (recipe != null)
        {
            final ItemStorage input = new ItemStorage(stack);
            if (recipe.getInput().contains(input))
            {
                if (!inventory) return 0;
                final int index = localAlreadyKept.indexOf(input);
                final ItemStorage reserved = index < 0 ? input : localAlreadyKept.get(index);
                final int before = index < 0 ? 0 : reserved.getAmount();
                final int kept = Math.min(stack.getCount(), Math.max(0, STACKSIZE - before));
                reserved.setAmount(before + kept);
                if (index < 0) localAlreadyKept.add(reserved);
                return stack.getCount() - kept;
            }
        }
        return super.buildingRequiresCertainAmountOfItem(stack, localAlreadyKept, inventory, jobEntry);
    }


    /**
     * Return whether the given stack is allowed food
     * @param stack the stack
     * @return true if so
     */
    public boolean isAllowedFood(ItemStack stack)
    {
        ItemListModule listModule = this.getModuleMatching(ItemListModule.class, m -> m.getId().equals(FOOD_EXCLUSION_LIST));
        return ISFOOD.test(stack) && !listModule.isItemInList(new ItemStorage(stack)) && !ItemStackUtils.ISCOOKABLE.test(stack);
    }

    /**
     * Check to see if it's valid to do a trip by checking how many done in this current period
     * @return true if the worker can go to the nether
     */
    public boolean isReadyForTrip()
    {
        refreshPeriod();
        return currentTrips < getMaxPerPeriod();
    }

    /** A sunrise and the AI polling on that same day must not advance the period twice.
     * Game time also advances on servers with a frozen daylight cycle. */
    private void refreshPeriod()
    {
        final long day = Math.floorDiv(colony.getWorld().getDayTime(), DAY_TICKS);
        final long tick = colony.getWorld().getGameTime();
        if (lastDay == Long.MIN_VALUE || tick < lastTick || day < lastDay)
        {
            lastDay = day;
            lastTick = tick;
        }

        final long elapsed = Math.max(day - lastDay, (tick - lastTick) / DAY_TICKS);
        if (elapsed == 0 && currentPeriodDay < getPeriodDays()) return;
        final long days = elapsed + currentPeriodDay;
        if (days >= getPeriodDays()) currentTrips = 0;
        currentPeriodDay = (int) (days % getPeriodDays());
        lastTick = day > lastDay ? tick : tick - (tick - lastTick) % DAY_TICKS;
        lastDay = day;
        markDirty();
    }

    /**
     * Let the building know we're doing a trip
     */
    public void recordTrip()
    {
        refreshPeriod();
        currentTrips++;
        markDirty();
    }

    /**
     * Get the tagged location that the worker should walk to in the portal. 
     * This should be a 'air block' in the portal that can directly be checked to see if the portal is open
     * @return the block above the tag, null if not available
     */
    public BlockPos getPortalLocation()
    {
        BlockPos portalLocation = getFirstLocationFromTag("portal");
        if(portalLocation != null) {
            return portalLocation.above();
        }
        return null;
    }

    /**
     * Get the tagged location where the worker can hide while "away" in the nether
     * 
     * @return the tagged location, null if not available.
     */
    public BlockPos getVaultLocation()
    {
        return getFirstLocationFromTag("vault");
    }

    /**
     * Get the max per period, potentially modified by research
     * @return
     */
    public static int getMaxPerPeriod()
    {
        return MAX_PER_PERIOD;
    }

    /**
     * Get how many days are in a period, potentially modified by research.
     * @return
     */
    public static int getPeriodDays()
    {
        return PERIOD_DAYS;
    }

    /**
     * On initial construction or reset request, excludes the tagged food by default.
     *
     * @param listModule The food exclusion module.
     */
    public static void onResetFoodExclusionList(final ItemListModule listModule)
    {
        listModule.clearItems();
        for (final Item item : FabricRegistries.ITEMS.tags().getTag(ModTags.excludedFood))
        {
            listModule.addItem(new ItemStorage(new ItemStack(item)));
        }
    }

    @Override
    public void onPlacement()
    {
        super.onPlacement();
        final Level world = colony.getWorld();
        if(WorldUtil.isNetherType(world))
        {
            final Block block = world.getBlockState(this.getPosition()).getBlock();
            block.destroy(world, getPosition(), world.getBlockState(getPosition()));
        }
    }

    public static class CraftingModule extends AbstractCraftingBuildingModule.Custom
    {
        /**
         * Create a new module.
         *
         * @param jobEntry the entry of the job.
         */
        public CraftingModule(final JobEntry jobEntry)
        {
            super(jobEntry);
        }
    }
}
