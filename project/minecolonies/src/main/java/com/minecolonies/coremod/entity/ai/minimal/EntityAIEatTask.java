package com.minecolonies.coremod.entity.ai.minimal;

import com.minecolonies.api.advancements.AdvancementTriggers;
import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.interactionhandling.ChatPriority;
import com.minecolonies.api.colony.jobs.IJob;
import com.minecolonies.api.crafting.ItemStorage;
import com.minecolonies.api.entity.ai.IStateAI;
import com.minecolonies.api.entity.ai.statemachine.states.CitizenAIState;
import com.minecolonies.api.entity.ai.statemachine.states.IState;
import com.minecolonies.api.entity.ai.statemachine.tickratestatemachine.TickingTransition;
import com.minecolonies.api.util.InventoryUtils;
import com.minecolonies.api.util.SoundUtils;
import com.minecolonies.api.util.WorldUtil;
import com.minecolonies.api.util.constant.CitizenConstants;
import com.minecolonies.coremod.Network;
import com.minecolonies.coremod.colony.buildings.modules.ItemListModule;
import com.minecolonies.coremod.colony.buildings.workerbuildings.BuildingCook;
import com.minecolonies.coremod.colony.interactionhandling.StandardInteraction;
import com.minecolonies.coremod.colony.jobs.AbstractJobGuard;
import com.minecolonies.coremod.entity.SittingEntity;
import com.minecolonies.coremod.entity.citizen.EntityCitizen;
import com.minecolonies.coremod.network.messages.client.ItemParticleEffectMessage;
import com.minecolonies.coremod.util.AdvancementUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;

import java.util.function.Predicate;

import static com.minecolonies.api.research.util.ResearchConstants.SATURATION;
import static com.minecolonies.api.util.ItemStackUtils.CAN_EAT;
import static com.minecolonies.api.util.ItemStackUtils.ISCOOKABLE;
import static com.minecolonies.api.util.constant.Constants.SECONDS_A_MINUTE;
import static com.minecolonies.api.util.constant.Constants.TICKS_SECOND;
import static com.minecolonies.api.util.constant.GuardConstants.BASIC_VOLUME;
import static com.minecolonies.api.util.constant.TranslationConstants.*;
import static com.minecolonies.coremod.entity.ai.minimal.EntityAIEatTask.EatingState.*;

/**
 * The AI task for citizens to execute when they are supposed to eat.
 */
public class EntityAIEatTask implements IStateAI
{
    /**
     * Max waiting time for food in minutes..
     */
    private static final int MINUTES_WAITING_TIME = 2;

    /**
     * Min distance in blocks to placeToPath block.
     */
    private static final int MIN_DISTANCE_TO_RESTAURANT = 3;

    /**
     * Time required to eat in seconds.
     */
    private static final int REQUIRED_TIME_TO_EAT = 5;

    /**
     * Amount of food to get by yourself
     */
    private static final int GET_YOURSELF_SATURATION = 30;

    /**
     * Limit to go to the restaurant.
     */
    public static final double RESTAURANT_LIMIT = 2.5;

    /**
     * The different types of AIStates related to eating.
     */
    public enum EatingState implements IState
    {
        CHECK_FOR_FOOD,
        GO_TO_HUT,
        SEARCH_RESTAURANT,
        GO_TO_RESTAURANT,
        WAIT_FOR_FOOD,
        GET_FOOD_YOURSELF,
        GO_TO_EAT_POS,
        EAT,
        DONE
    }

    /**
     * Maximum number of one-second checks for a trip to a hut.
     */
    private static final int MAX_WALK_CHECKS = 400;

    /**
     * The citizen assigned to this task.
     */
    private final EntityCitizen citizen;

    /**
     * Ticks since we're waiting for something.
     */
    private int waitingTicks = 0;

    /**
     * Inventory slot with food in it.
     */
    private int foodSlot = -1;

    /**
     * The eating position to go to
     */
    private BlockPos eatPos = null;

    /**
     * Restaurant to which the citizen should path.
     */
    private BlockPos restaurantPos;

    /**
     * Timeout for walking
     */
    private int timeOutWalking = 0;

    /**
     * Instantiates this task.
     *
     * @param citizen the citizen.
     */
    public EntityAIEatTask(final EntityCitizen citizen)
    {
        super();
        this.citizen = citizen;

        citizen.getCitizenAI().addTransition(new TickingTransition<>(CitizenAIState.EATING,() -> true,() ->{ reset(); return CHECK_FOR_FOOD;},20));

        citizen.getCitizenAI().addTransition(new TickingTransition<>(DONE, () -> true,() -> CitizenAIState.IDLE, 1));
        citizen.getCitizenAI().addTransition(new TickingTransition<>(CHECK_FOR_FOOD, () -> true, this::getFood, 20));
        citizen.getCitizenAI().addTransition(new TickingTransition<>(GO_TO_HUT, () -> true, this::goToHut, 20));
        citizen.getCitizenAI().addTransition(new TickingTransition<>(EAT, () -> true, this::eat, 20));
        citizen.getCitizenAI().addTransition(new TickingTransition<>(SEARCH_RESTAURANT, () -> true, this::searchRestaurant, 20));
        citizen.getCitizenAI().addTransition(new TickingTransition<>(GO_TO_RESTAURANT, () -> true, this::goToRestaurant, 20));
        citizen.getCitizenAI().addTransition(new TickingTransition<>(WAIT_FOR_FOOD, () -> true, this::waitForFood, 20));
        citizen.getCitizenAI().addTransition(new TickingTransition<>(GO_TO_EAT_POS, () -> true, this::goToEatingPlace, 20));
        citizen.getCitizenAI().addTransition(new TickingTransition<>(GET_FOOD_YOURSELF, () -> true, this::getFoodYourself, 20));
    }

    /**
     * Eats when it has food, or goes to check his building for food.
     *
     * @return
     */
    private EatingState getFood()
    {
        timeOutWalking = 0;
        waitingTicks = 0;
        if (hasFood())
        {
            return EAT;
        }

        explainMissingFood();
        return GO_TO_HUT;
    }

    /**
     * Check if a citizen can eat something.
     *
     * @param citizenData the citizen to check.
     * @param stack       the stack to check.
     * @return true if so.
     */
    private boolean canEat(final ICitizenData citizenData, final ItemStack stack)
    {
        return citizenData.getWorkBuilding() == null || citizenData.getWorkBuilding().canEat(stack);
    }

    /**
     * Actual action of eating.
     *
     * @return the next state to go to, if successful idle.
     */
    private IState eat()
    {
        if (!hasFood())
        {
            citizen.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            waitingTicks = 0;
            leaveSeat();
            return CHECK_FOR_FOOD;
        }

        final ICitizenData citizenData = citizen.getCitizenData();
        final ItemStack foodStack = citizenData.getInventory().getStackInSlot(foodSlot);

        citizen.setItemInHand(InteractionHand.MAIN_HAND, foodStack);

        citizen.swing(InteractionHand.MAIN_HAND);
        citizen.playSound(SoundEvents.GENERIC_EAT, (float) BASIC_VOLUME, (float) SoundUtils.getRandomPitch(citizen.getRandom()));
        Network.getNetwork()
          .sendToTrackingEntity(new ItemParticleEffectMessage(citizen.getMainHandItem(),
            citizen.getX(),
            citizen.getY(),
            citizen.getZ(),
            citizen.getXRot(),
            citizen.getYRot(),
            citizen.getEyeHeight()), citizen);

        waitingTicks++;
        if (waitingTicks < REQUIRED_TIME_TO_EAT)
        {
            return EAT;
        }

        final ItemStack meal = InventoryUtils.consumeServing(citizenData.getInventory(), foodSlot, citizen);
        if (meal.isEmpty()) return CHECK_FOR_FOOD;
        final double satIncrease = meal.getItem().getFoodProperties().getNutrition()
          * (1.0 + citizen.getCitizenColonyHandler().getColony().getResearchManager().getResearchEffects().getEffectStrength(SATURATION));
        citizenData.increaseSaturation(satIncrease / 2.0);

        IColony citizenColony = citizen.getCitizenColonyHandler().getColony();
        if (citizenColony != null)
        {
            AdvancementUtils.TriggerAdvancementPlayersForColony(citizenColony, playerMP -> AdvancementTriggers.CITIZEN_EAT_FOOD.trigger(playerMP, meal));
        }

        citizenData.markDirty(60);
        citizen.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);

        if (citizenData.getSaturation() < CitizenConstants.FULL_SATURATION && citizenData.getInventory().getStackInSlot(foodSlot).isEdible())
        {
            waitingTicks = 0;
            return EAT;
        }

        citizenData.setJustAte(true);
        leaveSeat();
        return CitizenAIState.IDLE;
    }

    /**
     * Try to gather some food from the restaurant block.
     *
     * @return the next state to go to.
     */
    private EatingState getFoodYourself()
    {
        if (hasFood()) return EAT;
        if (restaurantPos == null || ++timeOutWalking > MAX_WALK_CHECKS) return CHECK_FOR_FOOD;
        final IColony colony = citizen.getCitizenData().getColony();
        if (!(colony.getBuildingManager().getBuilding(restaurantPos) instanceof BuildingCook cook)) return SEARCH_RESTAURANT;
        if (!citizen.isWorkerAtSiteWithMove(cook.getPosition(), MIN_DISTANCE_TO_RESTAURANT)) return GET_FOOD_YOURSELF;
        final ItemListModule excluded = cook.getModuleMatching(ItemListModule.class, m -> m.getId().equals(BuildingCook.FOOD_EXCLUSION_LIST));
        return takeMeal(cook, stack -> CAN_EAT.test(stack) && canEat(citizen.getCitizenData(), stack)
                               && !excluded.isItemInList(new ItemStorage(stack)), WAIT_FOR_FOOD);
    }

    private EatingState takeMeal(final IBuilding source, final Predicate<ItemStack> allowed, final EatingState unavailable)
    {
        if (InventoryUtils.transferFoodUpToSaturation(source, citizen.getInventoryCitizen(), GET_YOURSELF_SATURATION, allowed) > 0)
        {
            waitingTicks = 0;
            return EAT;
        }
        if (InventoryUtils.isItemHandlerFull(citizen.getInventoryCitizen()))
        {
            for (final var handler : InventoryUtils.getItemHandlersFromProvider(source))
            {
                final int slot = InventoryUtils.findFirstSlotInItemHandlerNotEmptyWith(handler, allowed);
                final ItemStack meal = InventoryUtils.consumeServing(handler, slot, citizen);
                if (!meal.isEmpty())
                {
                    citizen.getCitizenData().increaseSaturation(meal.getItem().getFoodProperties().getNutrition() / 2.0);
                    citizen.getCitizenData().setJustAte(true);
                    return DONE;
                }
            }
        }
        return unavailable;
    }

    /**
     * Walks to the eating position
     *
     * @return
     */
    private EatingState goToEatingPlace()
    {
        final EatingState next = waitOrFetch(GO_TO_EAT_POS);
        if (next != GO_TO_EAT_POS || citizen.getVehicle() instanceof SittingEntity) return next;
        if (eatPos == null || !WorldUtil.isBlockLoaded(citizen.level(), eatPos)) return WAIT_FOR_FOOD;
        if (citizen.isWorkerAtSiteWithMove(eatPos, 2) && !citizen.isPassenger())
        {
            SittingEntity.sitDown(eatPos, citizen, TICKS_SECOND * 60);
        }
        return GO_TO_EAT_POS;
    }

    /** Walking to a seat and waiting for service share the same deadline. */
    private EatingState waitOrFetch(final EatingState waiting)
    {
        if (citizen.getCitizenData().justAte())
        {
            leaveSeat();
            return DONE;
        }
        if (hasFood())
        {
            timeOutWalking = 0;
            waitingTicks = 0;
            return EAT;
        }
        if (waiting == GO_TO_EAT_POS && !isDiningAtRestaurant())
        {
            leaveSeat();
            return SEARCH_RESTAURANT;
        }
        if (++waitingTicks > SECONDS_A_MINUTE * MINUTES_WAITING_TIME
              || (citizen.getCitizenData().getJob() instanceof AbstractJobGuard<?> && !WorldUtil.isDayTime(citizen.level())))
        {
            waitingTicks = 0;
            timeOutWalking = 0;
            leaveSeat();
            return GET_FOOD_YOURSELF;
        }
        return waiting;
    }

    private boolean isDiningAtRestaurant()
    {
        return restaurantPos != null && citizen.getCitizenData().getColony().getBuildingManager().getBuilding(restaurantPos) instanceof BuildingCook cook
                 && cook.isInBuilding(citizen.blockPosition());
    }

    private void leaveSeat()
    {
        if (citizen.getVehicle() instanceof SittingEntity) citizen.stopRiding();
        eatPos = null;
    }

    /**
     * Wander around the placeToPath a bit while waiting for the cook to deliver food. After waiting for a certain time, get the food yourself.
     *
     * @return the next state to go to.
     */
    private EatingState waitForFood()
    {
        final EatingState next = waitOrFetch(WAIT_FOR_FOOD);
        if (next != WAIT_FOR_FOOD) return next;
        if (restaurantPos == null || !(citizen.getCitizenData().getColony().getBuildingManager().getBuilding(restaurantPos) instanceof BuildingCook cook))
        {
            return SEARCH_RESTAURANT;
        }
        if (!cook.isInBuilding(citizen.blockPosition())) return GO_TO_RESTAURANT;
        eatPos = cook.getNextSittingPosition();
        return eatPos == null ? WAIT_FOR_FOOD : GO_TO_EAT_POS;
    }

    /**
     * Go to the hut to try to get food there first.
     *
     * @return the next state to go to.
     */
    private EatingState goToHut()
    {
        final IBuilding workplace = citizen.getCitizenData().getWorkBuilding();
        if (hasFood()) return EAT;
        if (workplace == null || ++timeOutWalking > MAX_WALK_CHECKS) return SEARCH_RESTAURANT;
        if (!citizen.isWorkerAtSiteWithMove(workplace.getPosition(), MIN_DISTANCE_TO_RESTAURANT)) return GO_TO_HUT;
        return takeMeal(workplace, stack -> CAN_EAT.test(stack) && canEat(citizen.getCitizenData(), stack), SEARCH_RESTAURANT);
    }

    /**
     * Go to the previously found placeToPath to get some food.
     *
     * @return the next state to go to.
     */
    private EatingState goToRestaurant()
    {
        if (hasFood()) return EAT;
        if (restaurantPos == null || ++timeOutWalking > MAX_WALK_CHECKS) return CHECK_FOR_FOOD;
        final IBuilding building = citizen.getCitizenData().getColony().getBuildingManager().getBuilding(restaurantPos);
        if (!(building instanceof BuildingCook)) return SEARCH_RESTAURANT;
        if (building.isInBuilding(citizen.blockPosition())) return WAIT_FOR_FOOD;
        // A doorway can be within reach of the hut block while outside the dining area.
        return citizen.isWorkerAtSiteWithMove(restaurantPos, 1) ? GET_FOOD_YOURSELF : GO_TO_RESTAURANT;
    }

    /**
     * Search for a placeToPath within the colony of the citizen.
     *
     * @return the next state to go to.
     */
    private EatingState searchRestaurant()
    {
        timeOutWalking = 0;
        waitingTicks = 0;
        final ICitizenData citizenData = citizen.getCitizenData();
        final IColony colony = citizenData.getColony();
        if (citizenData.getWorkBuilding() != null)
        {
            restaurantPos = colony.getBuildingManager().getBestBuilding(citizenData.getWorkBuilding().getPosition(), BuildingCook.class);
        }
        else if (citizenData.getHomeBuilding() != null)
        {
            restaurantPos = colony.getBuildingManager().getBestBuilding(citizenData.getHomeBuilding().getPosition(), BuildingCook.class);
        }
        else
        {
            restaurantPos = colony.getBuildingManager().getBestBuilding(citizen, BuildingCook.class);
        }

        final IJob<?> job = citizen.getCitizenJobHandler().getColonyJob();
        if (job != null && citizenData.isWorking())
        {
            citizenData.setWorking(false);
        }

        if (restaurantPos == null)
        {
            citizenData.triggerInteraction(new StandardInteraction(Component.translatable(NO_RESTAURANT), ChatPriority.BLOCKING));
            return CHECK_FOR_FOOD;
        }
        return GO_TO_RESTAURANT;
    }

    /**
     * Checks if the citizen has food in the inventory and makes a decision based on that.
     *
     * @return the next state to go to.
     */
    private boolean hasFood()
    {
        final ICitizenData data = citizen.getCitizenData();
        final var inventory = data.getInventory();
        if (foodSlot >= 0 && foodSlot < inventory.getSlots())
        {
            final ItemStack current = inventory.getStackInSlot(foodSlot);
            if (CAN_EAT.test(current) && canEat(data, current)) return true;
        }
        foodSlot = InventoryUtils.findFirstSlotInItemHandlerNotEmptyWith(inventory, stack -> CAN_EAT.test(stack) && canEat(data, stack));
        return foodSlot >= 0;
    }

    private void explainMissingFood()
    {
        final ICitizenData citizenData = citizen.getCitizenData();

        if (InventoryUtils.hasItemInItemHandler(citizen.getInventoryCitizen(), ISCOOKABLE))
        {
            citizenData.triggerInteraction(new StandardInteraction(Component.translatable(RAW_FOOD), ChatPriority.PENDING));
        }
        else if (InventoryUtils.hasItemInItemHandler(citizen.getInventoryCitizen(), stack -> CAN_EAT.test(stack) && !canEat(citizenData, stack)))
        {
            if (citizenData.isChild())
            {
                citizenData.triggerInteraction(new StandardInteraction(Component.translatable(BETTER_FOOD_CHILDREN), ChatPriority.BLOCKING));
            }
            else
            {
                citizenData.triggerInteraction(new StandardInteraction(Component.translatable(BETTER_FOOD), ChatPriority.BLOCKING));
            }
        }
    }

    /**
     * Resets the state of the AI.
     */
    private void reset()
    {
        waitingTicks = 0;
        foodSlot = -1;
        timeOutWalking = 0;
        leaveSeat();
        citizen.releaseUsingItem();
        citizen.stopUsingItem();
        citizen.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        restaurantPos = null;
        eatPos = null;
    }
}
