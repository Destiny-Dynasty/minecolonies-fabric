package com.minecolonies.coremod.entity.ai.citizen.herders;

import net.minecraft.world.item.Item;
import net.minecraft.world.entity.animal.Animal;
import com.minecolonies.api.entity.ai.statemachine.AITarget;
import com.minecolonies.api.entity.ai.statemachine.states.IAIState;
import com.minecolonies.api.entity.citizen.VisibleCitizenStatus;
import com.minecolonies.api.util.constant.Constants;
import com.minecolonies.coremod.colony.buildings.workerbuildings.BuildingCowboy;
import com.minecolonies.coremod.colony.jobs.JobCowboy;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.MushroomCow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import com.minecolonies.fabric.common.util.FakePlayer;
import org.jetbrains.annotations.NotNull;

import java.util.List;

import static com.minecolonies.api.entity.ai.statemachine.states.AIWorkerState.*;

/**
 * The AI behind the {@link JobCowboy} for Breeding, Killing and Milking Cows.
 */
public class EntityAIWorkCowboy extends AbstractEntityAIHerder<JobCowboy, BuildingCowboy>
{
    /**
     * Bucket metadata.
     */
    public static final String RENDER_META_BUCKET = "bucket";
    public static final String RENDER_META_BOWL = "bowl";

    /**
     * Herd cow icon
     */
    private final static VisibleCitizenStatus HERD_COW               =
      new VisibleCitizenStatus(new ResourceLocation(Constants.MOD_ID, "textures/icons/work/cowboy.png"), "com.minecolonies.gui.visiblestatus.cowboy");

    /**
     * Min wait between failed milking attempts.
     */
    private static final int MILK_COOL_DOWN = 10;

    private int milkCoolDown;
    private int stewCoolDown;

    /**
     * Creates the abstract part of the AI. Always use this constructor!
     *
     * @param job the job to fulfill
     */
    public EntityAIWorkCowboy(@NotNull final JobCowboy job)
    {
        super(job);
        super.registerTargets(
          new AITarget(COWBOY_MILK, this::milkCows, 1),
          new AITarget(COWBOY_STEW, this::milkMooshrooms, 1)
        );
    }

    @Override
    protected void updateRenderMetaData()
    {
        String renderMeta = getState() == IDLE ? "" : RENDER_META_WORKING;
        if (worker.getCitizenInventoryHandler().hasItemInInventory(Items.BUCKET))
        {
            renderMeta += RENDER_META_BUCKET;
        }
        if (worker.getCitizenInventoryHandler().hasItemInInventory(Items.BOWL))
        {
            renderMeta += RENDER_META_BOWL;
        }
        worker.setRenderMetadata(renderMeta);
    }

    @Override
    public Class<BuildingCowboy> getExpectedBuildingClass()
    {
        return BuildingCowboy.class;
    }

    private int milkTarget;

    @Override
    public IAIState decideWhatToDo()
    {
        if (milkCoolDown > 0) --milkCoolDown;
        if (stewCoolDown > 0) --stewCoolDown;
        return super.decideWhatToDo();
    }

    @Override
    protected IAIState additionalHerdWork(final List<? extends Animal> animals)
    {
        final BuildingCowboy.HerdingModule module = building.getFirstModuleOccurance(BuildingCowboy.HerdingModule.class);
        final boolean milk = milkCoolDown == 0 && module.canTryToMilk();
        final boolean stew = stewCoolDown == 0 && module.canTryToStew();
        if (!milk && !stew) return START_WORKING;
        MushroomCow soupTarget = null;
        for (final Animal animal : animals)
        {
            if (animal.isBaby()) continue;
            if (animal instanceof MushroomCow mooshroom)
            {
                if (stew) soupTarget = mooshroom;
            }
            else if (milk && animal instanceof Cow)
            {
                milkTarget = animal.getId();
                return COWBOY_MILK;
            }
        }
        if (soupTarget == null) return START_WORKING;
        milkTarget = soupTarget.getId();
        return COWBOY_STEW;
    }

    @Override
    public List<ItemStack> getExtraItemsNeeded()
    {
        final List<ItemStack> list = super.getExtraItemsNeeded();
        if (building == null) return list;
        final BuildingCowboy.HerdingModule module = building.getFirstModuleOccurance(BuildingCowboy.HerdingModule.class);
        boolean bucket = module.canTryToMilk();
        boolean bowl = module.canTryToStew();
        if (!bucket && !bowl) return list;
        for (final Animal animal : searchForAnimals(a -> a instanceof Cow && a.isAlive() && !a.isBaby()))
        {
            if (animal instanceof MushroomCow)
            {
                if (bowl) list.add(new ItemStack(Items.BOWL));
                bowl = false;
            }
            else
            {
                if (bucket) list.add(new ItemStack(Items.BUCKET));
                bucket = false;
            }
            if (!bucket && !bowl) break;
        }
        return list;
    }

    private IAIState milkCows()
    {
        return collectProduct(false);
    }

    private IAIState milkMooshrooms()
    {
        return collectProduct(true);
    }

    private IAIState collectProduct(final boolean stew)
    {
        worker.getCitizenData().setVisibleStatus(HERD_COW);
        final BuildingCowboy.HerdingModule module = building.getFirstModuleOccurance(BuildingCowboy.HerdingModule.class);
        if (!(animalInPen(milkTarget) instanceof Cow cow) || cow.isBaby() || (cow instanceof MushroomCow) != stew
          || !(stew ? module.canTryToStew() : module.canTryToMilk())) return DECIDE;

        final Item container = stew ? Items.BOWL : Items.BUCKET;
        final int slot = getItemSlot(container);
        if (slot < 0)
        {
            // Preparation collects both supplies at the hut. Let the other product proceed meanwhile.
            if (stew) stewCoolDown = MILK_COOL_DOWN;
            else milkCoolDown = MILK_COOL_DOWN;
            return START_WORKING;
        }
        final var inventory = getInventory();
        // Both outputs are non-stackable. A single container frees its own slot.
        if (inventory.getStackInSlot(slot).getCount() > 1 && !inventory.hasSpace()) return INVENTORY_FULL;
        worker.getCitizenItemHandler().setHeldItem(InteractionHand.MAIN_HAND, slot);
        if (walkingToAnimal(cow)) return getState();

        final FakePlayer player = getFakePlayer();
        final ItemStack taken = inventory.extractItem(slot, 1, false);
        if (taken.isEmpty()) return START_WORKING;
        worker.getCitizenItemHandler().removeHeldItem();
        ItemStack product = ItemStack.EMPTY;
        try
        {
            // Let vanilla produce the actual stew, including the brown mooshroom's stored effect.
            player.setItemInHand(InteractionHand.MAIN_HAND, taken.copy());
            if (cow.mobInteract(player, InteractionHand.MAIN_HAND).consumesAction() && !player.getMainHandItem().is(container))
            {
                product = player.getMainHandItem();
            }
        }
        finally
        {
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            if (product.isEmpty()) storeOrDrop(taken);
        }
        if (product.isEmpty())
        {
            if (stew) stewCoolDown = MILK_COOL_DOWN;
            else milkCoolDown = MILK_COOL_DOWN;
            return DECIDE;
        }
        storeOrDrop(product);
        if (stew) module.onStewed();
        else module.onMilked();
        incrementActionsDoneAndDecSaturation();
        worker.getCitizenExperienceHandler().addExperience(1.0);
        return INVENTORY_FULL;
    }

    @Override
    public double getButcheringAttackDamage()
    {
        return Math.max(1.0, getPrimarySkillLevel() / 10.0);
    }

    @Override
    protected IAIState breedAnimals()
    {
        worker.getCitizenData().setVisibleStatus(HERD_COW);
        return super.breedAnimals();
    }

    @Override
    protected IAIState butcherAnimals()
    {
        worker.getCitizenData().setVisibleStatus(HERD_COW);
        return super.butcherAnimals();
    }
}
