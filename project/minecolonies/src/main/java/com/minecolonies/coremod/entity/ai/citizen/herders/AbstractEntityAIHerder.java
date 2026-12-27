package com.minecolonies.coremod.entity.ai.citizen.herders;

import net.minecraft.core.BlockPos;
import com.minecolonies.api.entity.ai.statemachine.AITarget;
import com.minecolonies.api.entity.ai.statemachine.states.IAIState;
import com.minecolonies.api.entity.citizen.VisibleCitizenStatus;
import com.minecolonies.api.util.InventoryUtils;
import com.minecolonies.api.util.ItemStackUtils;
import com.minecolonies.api.util.WorldUtil;
import com.minecolonies.api.util.constant.ToolType;
import com.minecolonies.coremod.colony.buildings.AbstractBuilding;
import com.minecolonies.coremod.colony.buildings.modules.AnimalHerdingModule;
import com.minecolonies.coremod.colony.jobs.AbstractJob;
import com.minecolonies.coremod.entity.ai.basic.AbstractEntityAIInteract;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Stream;

import static com.minecolonies.api.entity.ai.statemachine.states.AIWorkerState.*;
import static com.minecolonies.api.util.constant.Constants.TICKS_SECOND;
import static com.minecolonies.api.util.constant.ToolLevelConstants.TOOL_LEVEL_WOOD_OR_GOLD;

/**
 * Abstract class for all Citizen Herder AIs
 */
public abstract class AbstractEntityAIHerder<J extends AbstractJob<?, J>, B extends AbstractBuilding> extends AbstractEntityAIInteract<J, B>
{
    /**
     * How many animals per hut level the worker should max have.
     */
    private static final int ANIMAL_MULTIPLIER = 2;

    /**
     * Amount of animals needed to bread.
     */
    private static final int NUM_OF_ANIMALS_TO_BREED = 2;

    /**
     * Request this many sets of breeding items at once, to reduce courier workload.
     */
    private static final int EXTRA_BREEDING_ITEMS_REQUEST = 8;

    /**
     * Butchering attack damage.
     */
    protected static final int BUTCHERING_ATTACK_DAMAGE = 5;

    /**
     * Distance two animals need to be inside to breed.
     */
    private static final int DISTANCE_TO_BREED = 10;

    /**
     * Delays used to setDelay()
     */
    private static final int BUTCHER_DELAY    = 20;
    private static final int DECIDING_DELAY   = 40;
    private static final int BREEDING_DELAY   = 40;

    /**
     * Level limit to feed children.
     */
    public static final int LIMIT_TO_FEED_CHILDREN = 10;

    /**
     * Number of actions needed to dump inventory.
     */
    private static final int ACTIONS_FOR_DUMP   = 10;

    /**
     * New born age.
     */
    private static final double MAX_ENTITY_AGE = AgeableMob.BABY_START_AGE;

    /**
     * Xp per action, like breed feed butcher
     */
    protected static final double XP_PER_ACTION = 0.5;

    /**
     * The current herding module we're working on
     */
    @Nullable protected AnimalHerdingModule current_module;

    // Never pin removed animals in an interrupted worker goal.
    private int firstParent;
    private int secondParent;
    private long breedUntil;
    private int dropTarget = -1;
    private int deferredDrop = -1;
    private long pickupUntil;
    private long retryPickupAt;

    /**
     * Creates the abstract part of the AI. Always use this constructor!
     *
     * @param job the job to fulfill.
     */
    public AbstractEntityAIHerder(@NotNull final J job)
    {
        super(job);
        super.registerTargets(
          new AITarget(IDLE, START_WORKING, 1),
          new AITarget(START_WORKING, this::startWorkingAtOwnBuilding, TICKS_SECOND),
          new AITarget(PREPARING, this::prepareForHerding, TICKS_SECOND),
          new AITarget(DECIDE, this::decideWhatToDo, DECIDING_DELAY),
          new AITarget(HERDER_BREED, this::breedAnimals, BREEDING_DELAY),
          new AITarget(HERDER_BUTCHER, this::butcherAnimals, BUTCHER_DELAY),
          new AITarget(HERDER_PICKUP, this::pickupItems, TICKS_SECOND),
          new AITarget(HERDER_FEED, this::feedAnimals, TICKS_SECOND)
        );
        worker.setCanPickUpLoot(true);
    }

    @Override
    protected int getActionsDoneUntilDumping()
    {
        return ACTIONS_FOR_DUMP;
    }

    @NotNull
    @Override
    protected List<ItemStack> itemsNiceToHave()
    {
        final List<ItemStack> list = super.itemsNiceToHave();
        if (building.getSetting(AbstractBuilding.BREEDING).getValue() ||
                building.getSetting(AbstractBuilding.FEEDING).getValue())
        {
            for (final AnimalHerdingModule module : building.getModuleSnapshot(AnimalHerdingModule.class))
            {
                list.addAll(getRequestBreedingItems(module));
            }
        }
        return list;
    }

    /**
     * Get the extra tools needed for this job.
     *
     * @return a list of tools or empty.
     */
    @NotNull
    public List<ToolType> getExtraToolsNeeded()
    {
        final List<ToolType> toolsNeeded = new ArrayList<>();
        toolsNeeded.add(ToolType.AXE);
        return toolsNeeded;
    }

    /**
     * Get the extra items needed for this job.
     *
     * @return a list of items needed or empty.
     */
    @NotNull
    public List<ItemStack> getExtraItemsNeeded()
    {
        return new ArrayList<>();
    }

    /**
     * Decides what job the herder should switch to, breeding or Butchering.
     *
     * @return The next {@link IAIState} the herder should switch to, after executing this method.
     */
    public IAIState decideWhatToDo()
    {
        worker.getCitizenData().setVisibleStatus(VisibleCitizenStatus.WORKING);
        for (final AnimalHerdingModule module : building.getModuleSnapshot(AnimalHerdingModule.class))
        {
            final List<? extends Animal> animals = searchForAnimals(a -> a.isAlive() && module.isCompatible(a));
            if (animals.isEmpty()) continue;
            current_module = module;
            if (selectDrop()) return HERDER_PICKUP;
            if (maxAnimals(animals)) return HERDER_BUTCHER;

            final boolean breed = canBreedChildren() && animals.size() >= NUM_OF_ANIMALS_TO_BREED;
            final boolean feed = canFeedChildren();
            if (breed || feed)
            {
                final List<ItemStack> food = module.getBreedingItems();
                final int count = InventoryUtils.getItemCountInItemHandler(getInventory(),
                  stack -> ItemStackUtils.compareItemStackListIgnoreStackSize(food, stack));
                if (count > 0)
                {
                    if (breed && selectPair(animals, count)) return HERDER_BREED;
                    if (feed)
                    {
                        for (final Animal animal : animals)
                        {
                            if (isFeedAble(animal)) return HERDER_FEED;
                        }
                    }
                }
            }
            final IAIState specific = additionalHerdWork(animals);
            if (specific != START_WORKING) return specific;
        }
        return START_WORKING;
    }

    /** Reuse the pen query for specialized work. Do not retain the returned list. */
    protected IAIState additionalHerdWork(final List<? extends Animal> animals)
    {
        return START_WORKING;
    }

    private boolean selectDrop()
    {
        final long now = world.getGameTime();
        double distance = Double.POSITIVE_INFINITY;
        dropTarget = -1;
        for (final ItemEntity item : searchForItemsInArea())
        {
            if (item.getId() == deferredDrop && now < retryPickupAt || !item.isAlive() || item.hasPickUpDelay()) continue;
            final double next = worker.distanceToSqr(item);
            if (next < distance && building.isInBuilding(item.blockPosition()) && worker.getInventoryCitizen().canAccept(item.getItem()))
            {
                distance = next;
                dropTarget = item.getId();
            }
        }
        if (dropTarget < 0) return false;
        pickupUntil = now + 20L * TICKS_SECOND;
        return true;
    }

    private boolean selectPair(final List<? extends Animal> animals, final int food)
    {
        final int size = animals.size();
        final int start = worker.getRandom().nextInt(size);
        for (int i = 0; i < size; ++i)
        {
            final Animal first = animals.get((start + i) % size);
            if (!isBreedAble(first)) continue;
            for (int j = i + 1; j < size; ++j)
            {
                final Animal second = animals.get((start + j) % size);
                if (!isBreedAble(second) || first == second || first.distanceToSqr(second) > DISTANCE_TO_BREED * DISTANCE_TO_BREED) continue;
                final int needed = (first.isInLove() ? 0 : 1) + (second.isInLove() ? 0 : 1);
                if (needed == 0 || needed > food || !canPair(first, second)) continue;
                firstParent = first.getId();
                secondParent = second.getId();
                breedUntil = world.getGameTime() + 20L * TICKS_SECOND;
                return true;
            }
        }
        return false;
    }

    /** Vanilla and modded compatibility checks may require both parents to be in love. */
    private static boolean canPair(final Animal first, final Animal second)
    {
        final int one = first.getInLoveTime();
        final int two = second.getInLoveTime();
        try
        {
            if (one == 0) first.setInLoveTime(5);
            if (two == 0) second.setInLoveTime(5);
            return first.canMate(second);
        }
        finally
        {
            first.setInLoveTime(one);
            second.setInLoveTime(two);
        }
    }

    @Nullable
    protected final Animal animalInPen(final int id)
    {
        return world.getEntity(id) instanceof Animal animal && animal.isAlive() && !animal.isRemoved()
          && current_module != null && current_module.isCompatible(animal) && building.isInBuilding(animal.blockPosition()) ? animal : null;
    }

    /**
     * Checks if we can breed this entity
     *
     * @param entity to check
     * @return true if breed able
     */
    protected boolean isBreedAble(final Animal entity)
    {
        return entity.getAge() == 0 && (entity.isInLove() || entity.canFallInLove());
    }

    /**
     * Checks if we can feed this entity
     *
     * @param entity to check
     * @return true if feed able
     */
    protected boolean isFeedAble(final Animal entity)
    {
        return entity.isBaby() && MAX_ENTITY_AGE / entity.getAge() <= 1 + getSecondarySkillLevel()/100.0;
    }

    /**
     * Whether or not this one can feed adults to breed children.
     * @return true if so.
     */
    protected boolean canBreedChildren()
    {
        return building.getSetting(AbstractBuilding.BREEDING).getValue();
    }

    /**
     * Whether or not this one can feed children to speed up growth.
     * @return true if so.
     */
    protected boolean canFeedChildren()
    {
        return building.getSetting(AbstractBuilding.FEEDING).getValue() &&
                getSecondarySkillLevel() >= LIMIT_TO_FEED_CHILDREN;
    }

    /**
     * Redirects the herder to their building.
     *
     * @return The next {@link IAIState}.
     */
    private IAIState startWorkingAtOwnBuilding()
    {
        if (walkToBuilding())
        {
            return getState();
        }
        return PREPARING;
    }

    /**
     * Prepares the herder for herding
     *
     * @return The next {@link IAIState}.
     */
    private IAIState prepareForHerding()
    {
        if (current_module == null)
        {
            return DECIDE;
        }

        for (final ToolType tool : getExtraToolsNeeded())
        {
            if (checkForToolOrWeapon(tool))
            {
                return getState();
            }
        }

        if (building.getSetting(AbstractBuilding.BREEDING).getValue() ||
                building.getSetting(AbstractBuilding.FEEDING).getValue())
        {
            for (final ItemStack breedingItem : current_module.getBreedingItems())
            {
                checkIfRequestForItemExistOrCreateAsync(breedingItem, breedingItem.getCount() * EXTRA_BREEDING_ITEMS_REQUEST, breedingItem.getCount());
            }
        }

        for (final ItemStack item : getExtraItemsNeeded())
        {
            checkIfRequestForItemExistOrCreateAsync(item);
        }

        return DECIDE;
    }

    /**
     * Butcher some animals (Preferably Adults and not recently fed) that the herder looks after.
     *
     * @return The next {@link IAIState}.
     */
    protected IAIState butcherAnimals()
    {
        if (current_module == null)
        {
            return DECIDE;
        }

        final List<? extends Animal> animals = searchForAnimals(current_module::isCompatible);

        if (!maxAnimals(animals))
        {
            return DECIDE;
        }

        if (!equipTool(InteractionHand.MAIN_HAND, ToolType.AXE))
        {
            return START_WORKING;
        }

        final Animal animal = animals
                                      .stream()
                                      .filter(animalToButcher -> animalToButcher.isAlive() && !animalToButcher.isBaby() && !animalToButcher.isInLove())
                                      .findFirst()
                                      .orElse(null);

        if (animal == null)
        {
            return DECIDE;
        }

        butcherAnimal(animal);

        if (!animal.isAlive())
        {
            worker.getCitizenExperienceHandler().addExperience(XP_PER_ACTION);
            incrementActionsDoneAndDecSaturation();
        }

        return HERDER_BUTCHER;
    }

    /**
     * Breed some animals together.
     *
     * @return The next {@link IAIState}.
     */
    protected IAIState breedAnimals()
    {
        final Animal first = animalInPen(firstParent);
        final Animal second = animalInPen(secondParent);
        if (world.getGameTime() > breedUntil || !canBreedChildren() || first == null || second == null || first == second
          || !isBreedAble(first) || !isBreedAble(second) || first.distanceToSqr(second) > DISTANCE_TO_BREED * DISTANCE_TO_BREED
          || !canPair(first, second))
        {
            worker.getCitizenItemHandler().removeHeldItem();
            return DECIDE;
        }
        if (!first.isInLove())
        {
            final IAIState result = giveBreedingFood(first);
            if (result != IDLE) return result;
        }
        if (!second.isInLove())
        {
            final IAIState result = giveBreedingFood(second);
            if (result != IDLE) return result;
        }
        worker.getCitizenItemHandler().removeHeldItem();
        return IDLE;
    }

    /**
     * Breed some animals together.
     *
     * @return The next {@link IAIState}.
     */
    protected IAIState feedAnimals()
    {
        if (current_module == null || !canFeedChildren()) return DECIDE;
        final List<? extends Animal> babies = searchForAnimals(a -> a.isAlive() && current_module.isCompatible(a) && isFeedAble(a));
        if (babies.isEmpty()) return DECIDE;
        final Animal baby = babies.get(0);
        if (walkingToAnimal(baby))
        {
            worker.decreaseSaturationForContinuousAction();
            return getState();
        }
        final int growth = -baby.getAge() / 200;
        if (growth <= 0 || !eatOne(baby)) return START_WORKING;
        baby.ageUp(growth, true);
        worker.getCitizenExperienceHandler().addExperience(XP_PER_ACTION);
        baby.playSound(SoundEvents.GENERIC_EAT, 1.0F, 1.0F);
        worker.getCitizenItemHandler().removeHeldItem();
        return DECIDE;
    }


    /**
     * Allows the worker to pickup any stray items around Hut. Specifically useful when he possibly leaves Butchered drops OR with chickens (that drop feathers and etc)!
     *
     * @return The next {@link IAIState}.
     */
    private IAIState pickupItems()
    {
        if (!(world.getEntity(dropTarget) instanceof ItemEntity item) || !item.isAlive() || item.hasPickUpDelay()
              || !building.isInBuilding(item.blockPosition()) || !worker.getInventoryCitizen().canAccept(item.getItem())) return DECIDE;

        if (world.getGameTime() > pickupUntil)
        {
            // An inaccessible drop must not starve feeding or milking until it despawns.
            deferredDrop = dropTarget;
            retryPickupAt = world.getGameTime() + 30L * TICKS_SECOND;
            return DECIDE;
        }
        // Default work reach exceeds the passive pickup box. Walk into the actual box.
        final BlockPos pos = worker.blockPosition();
        final BlockPos target = item.blockPosition();
        if (Math.abs(pos.getX() - target.getX()) > 2 || Math.abs(pos.getY() - target.getY()) > 1
              || Math.abs(pos.getZ() - target.getZ()) > 2)
        {
            walkToBlock(target, 1);
            return getState();
        }

        final int before = item.getItem().getCount();
        worker.getCitizenItemHandler().tryPickupItemEntity(item);
        if (!item.isAlive() || item.getItem().getCount() < before) incrementActionsDoneAndDecSaturation();
        return DECIDE;
    }

    /**
     * Find animals in area.
     *
     * @param predicate true if the animal is interesting.
     * @return a {@link Stream} of animals in the area.
     */
    public List<? extends Animal> searchForAnimals(final Predicate<Animal> predicate)
    {
        return WorldUtil.getEntitiesWithinBuilding(world, Animal.class, building, predicate);
    }

    public int getMaxAnimalMultiplier()
    {
        return ANIMAL_MULTIPLIER;
    }

    /**
     * Find items in hut area.
     *
     * @return the {@link List} of {@link ItemEntity} in the area.
     */
    public List<? extends ItemEntity> searchForItemsInArea()
    {
        return WorldUtil.getEntitiesWithinBuilding(world, ItemEntity.class, building, null);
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

    private IAIState giveBreedingFood(final Animal animal)
    {
        if (walkingToAnimal(animal)) return getState();
        if (!eatOne(animal))
        {
            worker.getCitizenItemHandler().removeHeldItem();
            return START_WORKING;
        }
        animal.setInLove(null);
        worker.getCitizenExperienceHandler().addExperience(XP_PER_ACTION);
        worker.decreaseSaturationForAction();
        return IDLE;
    }

    private boolean eatOne(final Animal animal)
    {
        if (current_module == null) return false;
        final List<ItemStack> food = current_module.getBreedingItems();
        final int slot = InventoryUtils.findFirstSlotInItemHandlerWith(getInventory(),
          stack -> ItemStackUtils.compareItemStackListIgnoreStackSize(food, stack) && animal.isFood(stack));
        if (slot < 0) return false;
        worker.getCitizenItemHandler().setHeldItem(InteractionHand.MAIN_HAND, slot);
        if (!consumeHeldItem(InteractionHand.MAIN_HAND)) return false;
        worker.swing(InteractionHand.MAIN_HAND);
        return true;
    }

    /**
     * Returns true if animals list is above max. Returns false if animals list is within max.
     *
     * @param allAnimals the list of animals.
     * @return if amount of animals is over max.
     */
    public boolean maxAnimals(final List<? extends Animal> allAnimals)
    {
        final int limit = building.getBuildingLevel() * getMaxAnimalMultiplier();
        int adults = 0;
        for (final Animal animal : allAnimals)
        {
            if (animal.isAlive() && !animal.isBaby() && ++adults > limit) return true;
        }
        return false;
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
     * @param itemStacks the list of {@link ItemStack}s to equip one of.
     * @param hand       the hand to equip it in.
     * @return true if the item was equipped.
     */
    public boolean equipItem(final InteractionHand hand, final List<ItemStack> itemStacks)
    {
        for (final ItemStack itemStack : itemStacks)
        {
            if (checkIfRequestForItemExistOrCreateAsync(itemStack))
            {
                final int slot = InventoryUtils.findFirstSlotInItemHandlerWith(getInventory(),
                  stack -> ItemStackUtils.compareItemStacksIgnoreStackSize(stack, itemStack));
                if (slot < 0) continue;
                worker.getCitizenItemHandler().setHeldItem(hand, slot);
                return true;
            }
        }

        return false;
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
     * Butcher an animal.
     *
     * @param animal the {@link Animal} we are butchering
     */
    protected void butcherAnimal(@Nullable final Animal animal)
    {
        if (animal != null && !walkingToAnimal(animal) && !ItemStackUtils.isEmpty(worker.getMainHandItem()))
        {
            worker.swing(InteractionHand.MAIN_HAND);
            final DamageSource ds = animal.level().damageSources().playerAttack(getFakePlayer());
            animal.hurt(ds, (float) getButcheringAttackDamage());
            worker.getCitizenItemHandler().damageItemInHand(InteractionHand.MAIN_HAND, 1);
        }
    }

    /**
     * Get the attack damage to be used.
     * @return the attack damage.
     */
    public double getButcheringAttackDamage()
    {
        return BUTCHERING_ATTACK_DAMAGE;
    }

    /**
     * Gets an ItemStack of breedingItem for requesting, requests multiple items to decrease work for delivery man
     *
     * @param module the herding module.
     * @return the BreedingItem stacks.
     */
    public List<ItemStack> getRequestBreedingItems(final AnimalHerdingModule module)
    {
        final List<ItemStack> breedingItems = new ArrayList<>();

        // TODO: currently this will request some of all items, when really we should be happy with enough of *any* of
        //       these items ... but right now it doesn't matter anyway since these are currently all single item lists.
        for (final ItemStack stack : module.getBreedingItems())
        {
            final ItemStack requestable = stack.copy();
            ItemStackUtils.setSize(requestable, stack.getCount() * EXTRA_BREEDING_ITEMS_REQUEST);
            breedingItems.add(requestable);
        }

        return breedingItems;
    }
}
