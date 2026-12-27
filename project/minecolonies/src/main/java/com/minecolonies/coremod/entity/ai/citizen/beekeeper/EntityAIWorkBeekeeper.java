package com.minecolonies.coremod.entity.ai.citizen.beekeeper;

import net.minecraft.world.level.block.state.BlockState;
import com.minecolonies.api.util.WorldUtil;
import com.minecolonies.api.colony.interactionhandling.ChatPriority;
import com.minecolonies.api.colony.requestsystem.requestable.StackList;
import com.minecolonies.api.compatibility.Compatibility;
import com.minecolonies.api.crafting.ItemStorage;
import com.minecolonies.api.entity.ai.statemachine.AITarget;
import com.minecolonies.api.entity.ai.statemachine.states.IAIState;
import com.minecolonies.api.util.InventoryUtils;
import com.minecolonies.api.util.constant.ToolType;
import com.minecolonies.api.util.constant.translation.RequestSystemTranslationConstants;
import com.minecolonies.coremod.colony.buildings.modules.ItemListModule;
import com.minecolonies.coremod.colony.buildings.workerbuildings.BuildingBeekeeper;
import com.minecolonies.coremod.colony.interactionhandling.StandardInteraction;
import com.minecolonies.coremod.colony.jobs.JobBeekeeper;
import com.minecolonies.coremod.entity.ai.basic.AbstractEntityAIInteract;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.Bee;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.NotNull;

import java.util.*;

import static com.minecolonies.api.entity.ai.statemachine.states.AIWorkerState.*;
import static com.minecolonies.api.util.constant.BuildingConstants.BUILDING_FLOWER_LIST;
import static com.minecolonies.api.util.constant.Constants.TICKS_SECOND;
import static com.minecolonies.api.util.constant.ToolLevelConstants.TOOL_LEVEL_WOOD_OR_GOLD;
import static com.minecolonies.api.util.constant.TranslationConstants.*;

/**
 * Beekeeper AI class.
 */
public class EntityAIWorkBeekeeper extends AbstractEntityAIInteract<JobBeekeeper, BuildingBeekeeper>
{
    /**
     * Amount of animals needed to bread.
     */
    private static final int NUM_OF_ANIMALS_TO_BREED = 2;
    private static final int BEES_PER_LEVEL          = 3;

    /**
     * How many flowers there are required to start breeding.
     */
    private static final int NUM_OF_FLOWERS_TO_BREED = 2;

    /**
     * How many flowers the beekeeper would like to have in stock.
     */
    private static final int NUM_OF_WANTED_FLOWERS = 16;

    /**
     * Experience given per beehive harvested.
     */
    private static final double EXP_PER_HARVEST = 5.0;

    /**
     * Distance two animals need to be inside to breed.
     */
    private static final int DISTANCE_TO_BREED = 10;

    /**
     * Distance around a hive wher bees wander.
     */
    private static final int HIVE_BEE_RADIUS = 22;

    /**
     * Delays used to setDelay()
     */
    private static final int DECIDING_DELAY   = 40;
    private static final int NO_ANIMALS_DELAY = 100;
    private static final int NO_HIVES_DELAY   = 100;
    private static final int NO_FLOWERS_DELAY = 100;
    private static final int BREEDING_DELAY   = 40;

    /**
     * If true, last harvest contained a honey bottle
     */
    private boolean lastHarvestedBottle = false;

    /**
     * Creates the abstract part of the AI. Always use this constructor!
     *
     * @param job the job to fulfill
     */
    public EntityAIWorkBeekeeper(@NotNull JobBeekeeper job)
    {
        super(job);
        super.registerTargets(
          new AITarget(IDLE, START_WORKING, 1),
          new AITarget(START_WORKING, this::startWorkingAtOwnBuilding, TICKS_SECOND),
          new AITarget(PREPARING, this::prepareForHerding, 1),
          new AITarget(DECIDE, this::decideWhatToDo, 1),
          new AITarget(HERDER_BREED, this::breedAnimals, 1),
          new AITarget(BEEKEEPER_HARVEST, this::harvestHoney, TICKS_SECOND)
        );
    }

    @Override
    protected int getActionsDoneUntilDumping()
    {
        return 5;
    }

    private static boolean fullHive(final BlockState state)
    {
        return state.getBlock() instanceof BeehiveBlock && state.hasProperty(BlockStateProperties.LEVEL_HONEY)
          && BeehiveBlockEntity.getHoneyLevel(state) >= 5;
    }

    /**
     * Prepares the beekeeper for herding
     *
     * @return The next {@link IAIState}.
     */
    private IAIState prepareForHerding()
    {
        setDelay(DECIDING_DELAY);
        if (!building.getHarvestTypes().equals(BuildingBeekeeper.HONEY))
        {
            if (checkForToolOrWeapon(ToolType.SHEARS))
            {
                return getState();
            }
        }

        if (!building.getHarvestTypes().equals(BuildingBeekeeper.HONEYCOMB))
        {
            checkIfRequestForItemExistOrCreateAsync(new ItemStack(Items.GLASS_BOTTLE));
        }

        return DECIDE;
    }

    /**
     * Redirects the beekeeper to their building.
     *
     * @return The next {@link IAIState}.
     */
    private IAIState startWorkingAtOwnBuilding()
    {
        if (walkToBuilding())
        {
            setDelay(2);
            return getState();
        }
        return PREPARING;
    }

    private IAIState decideWhatToDo()
    {
        setDelay(DECIDING_DELAY + 99 / Math.max(1, getSecondarySkillLevel()) - 1);
        int occupants = 0;
        boolean unloaded = false;
        boolean canHarvest = false;
        for (final BlockPos pos : building.getHives())
        {
            if (!WorldUtil.isBlockLoaded(world, pos))
            {
                unloaded = true;
                continue;
            }
            final BlockState state = world.getBlockState(pos);
            if (!(state.getBlock() instanceof BeehiveBlock))
            {
                building.removeHive(pos);
                continue;
            }
            if (world.getBlockEntity(pos) instanceof BeehiveBlockEntity hive)
            {
                occupants += hive.getOccupantCount();
                canHarvest |= fullHive(state);
            }
        }
        if (building.getHives().isEmpty())
        {
            worker.getCitizenData().triggerInteraction(new StandardInteraction(Component.translatable(NO_HIVES), ChatPriority.BLOCKING));
            setDelay(NO_HIVES_DELAY);
            return DECIDE;
        }
        if (canHarvest) return BEEKEEPER_HARVEST;

        // A missing chunk is not an empty hive. Do not overbreed or remove its assignment.
        if (unloaded) return DECIDE;
        final boolean breeding = building.getSetting(BuildingBeekeeper.BREEDING).getValue();
        final int capacity = building.getBuildingLevel() * BEES_PER_LEVEL - occupants;
        if (occupants > 0 && (!breeding || capacity < NUM_OF_ANIMALS_TO_BREED + 1))
        {
            job.resetCounter();
            return DECIDE;
        }
        final List<Bee> bees = searchForAnimals(world, building);
        if (bees.isEmpty() && occupants == 0)
        {
            job.tickNoBees();
            if (job.checkForBeeInteraction())
            {
                worker.getCitizenData().triggerInteraction(new StandardInteraction(Component.translatable(NO_BEES), ChatPriority.BLOCKING));
            }
            setDelay(NO_ANIMALS_DELAY);
            return DECIDE;
        }
        job.resetCounter();
        if (!breeding || bees.size() >= capacity || bees.size() < NUM_OF_ANIMALS_TO_BREED) return DECIDE;
        final ItemListModule flowers = flowers();
        if (flowers.getList().isEmpty())
        {
            worker.getCitizenData().triggerInteraction(new StandardInteraction(Component.translatable(COM_MINECOLONIES_COREMOD_BEEKEEPER_NOFLOWERS), ChatPriority.BLOCKING));
            setDelay(NO_FLOWERS_DELAY);
            return DECIDE;
        }

        // The first adult can be on cooldown, isolated or already in love. Find an actual pair.
        for (int i = 0; i < bees.size(); ++i)
        {
            final Bee first = bees.get(i);
            if (!eligible(first)) continue;
            for (int j = i + 1; j < bees.size(); ++j)
            {
                final Bee second = bees.get(j);
                if (!eligible(second) || (first.isInLove() && second.isInLove()) || first.distanceToSqr(second) > DISTANCE_TO_BREED * DISTANCE_TO_BREED) continue;
                final int needed = first.isInLove() || second.isInLove() ? 1 : NUM_OF_FLOWERS_TO_BREED;
                if (!collectFlowers(flowers, needed)) return DECIDE;
                // Retain only IDs, never unloaded entities. Resume the same pair after walking.
                firstBee = first.getId();
                secondBee = second.getId();
                breedUntil = world.getGameTime() + 20L * TICKS_SECOND;
                return HERDER_BREED;
            }
        }
        return DECIDE;
    }

    private int firstBee;
    private int secondBee;
    private long breedUntil;

    private static boolean eligible(final Bee bee)
    {
        return bee.isAlive() && !bee.isRemoved() && !bee.hasStung() && !bee.isAngry() && bee.getAge() == 0
          && (bee.isInLove() || bee.canFallInLove());
    }

    private IAIState breedAnimals()
    {
        setDelay(BREEDING_DELAY);
        if (world.getGameTime() > breedUntil || !building.getSetting(BuildingBeekeeper.BREEDING).getValue()
          || !(world.getEntity(firstBee) instanceof Bee first) || !(world.getEntity(secondBee) instanceof Bee second)
          || first == second || !eligible(first) || !eligible(second) || first.distanceToSqr(second) > DISTANCE_TO_BREED * DISTANCE_TO_BREED
          || !nearHive(first, building.getHives()) || !nearHive(second, building.getHives()))
        {
            return DECIDE;
        }
        final ItemListModule flowers = flowers();
        if (!first.isInLove() && !feed(first, flowers)) return getState();
        if (!second.isInLove() && !feed(second, flowers)) return getState();
        incrementActionsDoneAndDecSaturation();
        return DECIDE;
    }

    private boolean feed(final Bee bee, final ItemListModule flowers)
    {
        if (walkingToAnimal(bee)) return false;
        if (!equipFlower(InteractionHand.MAIN_HAND, flowers) || !consumeHeldItem(InteractionHand.MAIN_HAND))
        {
            breedUntil = -1;
            return false;
        }
        bee.setInLove(null);
        worker.swing(InteractionHand.MAIN_HAND);
        return true;
    }

    private IAIState harvestHoney()
    {
        for (final BlockPos pos : building.getHives())
        {
            if (!WorldUtil.isBlockLoaded(world, pos)) continue;
            final BlockState state = world.getBlockState(pos);
            if (!fullHive(state) || !(world.getBlockEntity(pos) instanceof BeehiveBlockEntity hive)) continue;
            if (walkToBlock(pos)) return getState();
            final String mode = building.getHarvestTypes();
            final boolean shear = BuildingBeekeeper.HONEYCOMB.equals(mode) || (BuildingBeekeeper.BOTH.equals(mode) && lastHarvestedBottle);
            final List<ItemStack> products;
            if (shear)
            {
                if (!equipTool(InteractionHand.MAIN_HAND, ToolType.SHEARS)) return PREPARING;
                products = Compatibility.getCombsFromHive(pos, world, getHoneycombsPerHarvest());
                if (products.isEmpty()) return DECIDE;
                for (final ItemStack product : products)
                {
                    if (!InventoryUtils.canInsertAll(getInventory(), product)) return INVENTORY_FULL;
                }
            }
            else
            {
                if (!equipItem(InteractionHand.MAIN_HAND, new ItemStack(Items.GLASS_BOTTLE))) return PREPARING;
                final ItemStack honey = new ItemStack(Items.HONEY_BOTTLE, getHoneyBottlesPerHarvest());
                if (worker.getMainHandItem().getCount() > 1 && !InventoryUtils.canInsertAll(getInventory(), honey)) return INVENTORY_FULL;
                products = List.of(honey);
            }
            final BlockState harvested = state.setValue(BlockStateProperties.LEVEL_HONEY, 0);
            if (!world.setBlockAndUpdate(pos, harvested)) return DECIDE;
            if (shear)
            {
                worker.getCitizenItemHandler().damageItemInHand(InteractionHand.MAIN_HAND, 1);
            }
            else if (!consumeHeldItem(InteractionHand.MAIN_HAND))
            {
                if (world.getBlockState(pos) == harvested) world.setBlockAndUpdate(pos, state);
                return PREPARING;
            }
            for (final ItemStack product : products) storeOrDrop(product);
            lastHarvestedBottle = !shear;
            worker.swing(InteractionHand.MAIN_HAND);
            worker.getCitizenExperienceHandler().addExperience(EXP_PER_HARVEST);

            if (!hive.isRemoved() && (50 - getPrimarySkillLevel() / 99. * 50.) / 100 > worker.getRandom().nextDouble())
            {
                for (final Entity entity : com.minecolonies.fabric.compat.FabricVanillaCompat.releaseAllOccupants(
                  hive, harvested, BeehiveBlockEntity.BeeReleaseStatus.EMERGENCY))
                {
                    if (entity instanceof Bee bee && worker.distanceToSqr(bee) <= 16.0D)
                    {
                        bee.setRemainingPersistentAngerTime(400 + worker.getRandom().nextInt(400));
                        bee.setLastHurtByMob(worker);
                    }
                }
            }
            incrementActionsDoneAndDecSaturation();
            return START_WORKING;
        }
        return DECIDE;
    }

    /**
     * Lets the herder walk to the animal.
     *
     * @param animal the animal to walk to.
     * @return true if the herder is walking to the animal.
     */
    public boolean walkingToAnimal(final Animal animal)
    {
        if (animal != null)
        {
            return walkToBlock(animal.blockPosition());
        }
        else
        {
            return false;
        }
    }

    private ItemListModule flowers()
    {
        return building.getModuleMatching(ItemListModule.class, m -> m.getId().equals(BUILDING_FLOWER_LIST));
    }

    private static boolean allowedFlower(final ItemListModule flowers, final ItemStack stack)
    {
        if (!stack.is(ItemTags.FLOWERS)) return false;
        for (final ItemStorage item : flowers.getList())
        {
            if (ItemStack.isSameItemSameTags(item.getItemStack(), stack)) return true;
        }
        return false;
    }

    private boolean collectFlowers(final ItemListModule flowers, final int needed)
    {
        final int missing = collectAvailable(stack -> allowedFlower(flowers, stack), needed);
        if (missing == 0) return true;
        if (building.hasWorkerRequest(worker.getCitizenData(), r -> r.getRequest() instanceof StackList list
          && list.getStacks().stream().anyMatch(stack -> allowedFlower(flowers, stack)))) return false;
        final List<ItemStack> options = new ArrayList<>();
        for (final ItemStorage item : flowers.getList())
        {
            final ItemStack option = item.getItemStack();
            if (option.is(ItemTags.FLOWERS)) options.add(option.copyWithCount(NUM_OF_WANTED_FLOWERS));
        }
        if (!options.isEmpty())
        {
            worker.getCitizenData().createRequestAsync(new StackList(options, RequestSystemTranslationConstants.REQUEST_TYPE_FLOWERS,
              NUM_OF_WANTED_FLOWERS - needed + missing, missing));
        }
        return false;
    }

    private boolean equipFlower(final InteractionHand hand, final ItemListModule flowers)
    {
        final int slot = InventoryUtils.findFirstSlotInItemHandlerWith(getInventory(), stack -> allowedFlower(flowers, stack));
        if (slot < 0) return false;
        worker.getCitizenItemHandler().setHeldItem(hand, slot);
        return true;
    }

    /**
     * Sets the tool as held item.
     *
     * @param toolType the {@link ToolType} we want to equip
     * @param hand     the hand to equip it in.
     * @return true if the tool was equipped.
     */
    public boolean equipTool(final InteractionHand hand, final ToolType toolType)
    {
        final int slot = getToolSlot(toolType);
        if (slot < 0) return false;
        worker.getCitizenItemHandler().setHeldItem(hand, slot);
        return true;
    }

    /**
     * Gets the slot in which the Tool is in.
     *
     * @param toolType this herders tool type.
     * @return slot number.
     */
    private int getToolSlot(final ToolType toolType)
    {
        final int slot = InventoryUtils.getFirstSlotOfItemHandlerContainingTool(getInventory(), toolType,
          TOOL_LEVEL_WOOD_OR_GOLD, building.getMaxToolLevel());

        if (slot == -1)
        {
            checkForToolOrWeapon(toolType);
        }
        return slot;
    }

    /**
     * Sets the {@link ItemStack} as held item or returns false.
     *
     * @param itemStack the {@link ItemStack} to equip.
     * @param hand      the hand to equip it in.
     * @return true if the item was equipped.
     */
    public boolean equipItem(final InteractionHand hand, final ItemStack itemStack)
    {
        if (!checkIfRequestForItemExistOrCreateAsync(itemStack)) return false;
        final int slot = getItemSlot(itemStack.getItem());
        if (slot < 0) return false;
        worker.getCitizenItemHandler().setHeldItem(hand, slot);
        return true;
    }

    /**
     * Sets the {@link ItemStack} as held item or returns false.
     *
     * @param hand the hand to equip it in.
     * @return true if the item was equipped.
     */
    public boolean equipBreedItem(final InteractionHand hand)
    {
        final ItemListModule flowers = flowers();
        return collectFlowers(flowers, NUM_OF_FLOWERS_TO_BREED) && equipFlower(hand, flowers);
    }

    /**
     * Gets the slot in which the inserted item is in. (if any).
     *
     * @param item The {@link Item} to check for.
     * @return slot number -1 if not in INV.
     */
    public int getItemSlot(final Item item)
    {
        return InventoryUtils.findFirstSlotInItemHandlerWith(getInventory(), item);
    }

    /**
     * Find animals in area.
     *
     * @return the {@link List} of animals in the area.
     */
    public static List<Bee> searchForAnimals(final Level world, final BuildingBeekeeper ownBuilding)
    {
        if (ownBuilding == null || ownBuilding.getHives().isEmpty()) return new ArrayList<>();
        final Set<BlockPos> hives = ownBuilding.getHives();
        AABB bounds = new AABB(hives.iterator().next());
        if (hives.size() == 1)
        {
            return world.getEntitiesOfClass(Bee.class, bounds.inflate(HIVE_BEE_RADIUS), Bee::isAlive);
        }
        for (final BlockPos hive : hives) bounds = bounds.minmax(new AABB(hive));
        // Most apiaries have tightly packed hives. Limit the broad phase for distant outliers.
        if (bounds.getXsize() <= HIVE_BEE_RADIUS && bounds.getYsize() <= HIVE_BEE_RADIUS && bounds.getZsize() <= HIVE_BEE_RADIUS)
        {
            return world.getEntitiesOfClass(Bee.class, bounds.inflate(HIVE_BEE_RADIUS), bee -> bee.isAlive() && nearHive(bee, hives));
        }
        final Set<Bee> unique = new LinkedHashSet<>();
        for (final BlockPos hive : hives)
        {
            unique.addAll(world.getEntitiesOfClass(Bee.class, new AABB(hive).inflate(HIVE_BEE_RADIUS), Bee::isAlive));
        }
        return new ArrayList<>(unique);
    }

    private static boolean nearHive(final Bee bee, final Set<BlockPos> hives)
    {
        final AABB box = bee.getBoundingBox();
        for (final BlockPos pos : hives)
        {
            if (box.intersects(pos.getX() - HIVE_BEE_RADIUS, pos.getY() - HIVE_BEE_RADIUS, pos.getZ() - HIVE_BEE_RADIUS,
              pos.getX() + 1 + HIVE_BEE_RADIUS, pos.getY() + 1 + HIVE_BEE_RADIUS, pos.getZ() + 1 + HIVE_BEE_RADIUS)) return true;
        }
        return false;
    }

    private int getHoneyBottlesPerHarvest()
    {
        return 1;
    }

    private int getHoneycombsPerHarvest()
    {
        return 3;
    }

    /**
     * Can be overridden in implementations to return the exact building type the worker expects.
     *
     * @return the building type associated with this AI's worker.
     */
    @Override
    public Class<BuildingBeekeeper> getExpectedBuildingClass()
    {
        return BuildingBeekeeper.class;
    }
}
