package com.minecolonies.coremod.entity.ai.citizen.herders;

import net.minecraft.world.entity.animal.Animal;
import com.minecolonies.api.entity.ai.statemachine.AITarget;
import com.minecolonies.api.entity.ai.statemachine.states.IAIState;
import com.minecolonies.api.util.InventoryUtils;
import com.minecolonies.api.util.constant.ToolType;
import com.minecolonies.coremod.Network;
import com.minecolonies.coremod.colony.buildings.workerbuildings.BuildingShepherd;
import com.minecolonies.coremod.colony.jobs.JobShepherd;
import com.minecolonies.coremod.network.messages.client.LocalizedParticleEffectMessage;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import org.jetbrains.annotations.NotNull;

import java.util.List;

import static com.minecolonies.api.entity.ai.statemachine.states.AIWorkerState.*;
import static com.minecolonies.api.util.constant.Constants.TICKS_SECOND;

/**
 * The AI behind the {@link JobShepherd} for Breeding, Killing and Shearing sheep.
 */
public class EntityAIWorkShepherd extends AbstractEntityAIHerder<JobShepherd, BuildingShepherd>
{
    /**
     * Constants used for sheep dying calculations.
     */
    private static final int HUNDRED_PERCENT_CHANCE      = 100;

    /**
     * Creates the abstract part of the AI. Always use this constructor!
     *
     * @param job the job to fulfill
     */
    public EntityAIWorkShepherd(@NotNull final JobShepherd job)
    {
        super(job);
        super.registerTargets(
          new AITarget(SHEPHERD_SHEAR, this::shearSheep, TICKS_SECOND)
        );
    }

    @NotNull
    @Override
    public List<ToolType> getExtraToolsNeeded()
    {
        final List<ToolType> toolsNeeded = super.getExtraToolsNeeded();
        if (building.getSetting(BuildingShepherd.SHEARING).getValue())
        {
            toolsNeeded.add(ToolType.SHEARS);
        }
        return toolsNeeded;
    }

    @Override
    public Class<BuildingShepherd> getExpectedBuildingClass()
    {
        return BuildingShepherd.class;
    }

    @Override
    public IAIState decideWhatToDo()
    {
        final IAIState result = super.decideWhatToDo();
        if (result != SHEPHERD_SHEAR) worker.getCitizenItemHandler().removeHeldItem();
        return result;
    }

    @Override
    public double getButcheringAttackDamage()
    {
        return Math.max(1.0, getSecondarySkillLevel() / 10.0);
    }

    private int shearTarget;

    @Override
    protected IAIState additionalHerdWork(final List<? extends Animal> animals)
    {
        if (building.getSetting(BuildingShepherd.SHEARING).getValue())
        {
            for (final Animal animal : animals)
            {
                if (animal instanceof Sheep sheep && sheep.readyForShearing())
                {
                    shearTarget = sheep.getId();
                    return SHEPHERD_SHEAR;
                }
            }
        }
        return START_WORKING;
    }

    /**
     * Shears a sheep, with a chance of dyeing it.
     *
     * @return The next {@link IAIState}
     */
    private IAIState shearSheep()
    {
        if (!building.getSetting(BuildingShepherd.SHEARING).getValue()
          || !(animalInPen(shearTarget) instanceof Sheep sheep) || !sheep.readyForShearing()) return DECIDE;
        if (!equipTool(InteractionHand.MAIN_HAND, ToolType.SHEARS)) return PREPARING;
        if (walkingToAnimal(sheep)) return getState();

        int enchantmentLevel = net.minecraft.world.item.enchantment.EnchantmentHelper.getItemEnchantmentLevel(Enchantments.BLOCK_FORTUNE, worker.getMainHandItem());
        enchantmentLevel *= Math.max(1.0, getPrimarySkillLevel() / 5.0);
        final ItemStack wool = new ItemStack(woolFor(sheep.getColor()), 1 + worker.getRandom().nextInt(enchantmentLevel + 1));
        if (!InventoryUtils.canInsertAll(getInventory(), wool)) return INVENTORY_FULL;

        sheep.setSheared(true);
        worker.swing(InteractionHand.MAIN_HAND);
        sheep.playSound(SoundEvents.SHEEP_SHEAR, 1.0F, 1.0F);
        storeOrDrop(wool);
        Network.getNetwork().sendToTrackingEntity(new LocalizedParticleEffectMessage(wool.copyWithCount(1), sheep.getOnPos().above()), worker);
        dyeSheepChance(sheep);
        worker.getCitizenItemHandler().damageItemInHand(InteractionHand.MAIN_HAND, 1);
        worker.getCitizenExperienceHandler().addExperience(XP_PER_ACTION);
        incrementActionsDoneAndDecSaturation();
        return DECIDE;
    }

    /**
     * Possibly dyes a sheep based on their Worker Hut Level
     *
     * @param sheep the {@link Sheep} to possibly dye.
     */
    private void dyeSheepChance(final Sheep sheep)
    {
        if (building != null && building.getSetting(BuildingShepherd.DYEING).getValue())
        {
            final int chanceToDye = building.getBuildingLevel();
            final int rand = worker.getRandom().nextInt(HUNDRED_PERCENT_CHANCE);

            if (rand <= chanceToDye)
            {
                final DyeColor[] colors = DyeColor.values();
                final int dyeIndex = worker.getRandom().nextInt(colors.length);
                sheep.setColor(colors[dyeIndex]);
            }
        }
    }

    private static net.minecraft.world.item.Item woolFor(final DyeColor color)
    {
        return switch (color)
        {
            case WHITE -> Items.WHITE_WOOL;
            case ORANGE -> Items.ORANGE_WOOL;
            case MAGENTA -> Items.MAGENTA_WOOL;
            case LIGHT_BLUE -> Items.LIGHT_BLUE_WOOL;
            case YELLOW -> Items.YELLOW_WOOL;
            case LIME -> Items.LIME_WOOL;
            case PINK -> Items.PINK_WOOL;
            case GRAY -> Items.GRAY_WOOL;
            case LIGHT_GRAY -> Items.LIGHT_GRAY_WOOL;
            case CYAN -> Items.CYAN_WOOL;
            case PURPLE -> Items.PURPLE_WOOL;
            case BLUE -> Items.BLUE_WOOL;
            case BROWN -> Items.BROWN_WOOL;
            case GREEN -> Items.GREEN_WOOL;
            case RED -> Items.RED_WOOL;
            case BLACK -> Items.BLACK_WOOL;
        };
    }
}
