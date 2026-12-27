package com.minecolonies.coremod.colony.jobs;

import net.minecraft.world.item.ShieldItem;
import net.minecraft.resources.ResourceLocation;
import com.minecolonies.api.client.render.modeltype.ModModelTypes;
import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.entity.citizen.AbstractEntityCitizen;
import com.minecolonies.api.entity.citizen.Skill;
import com.minecolonies.api.util.InventoryUtils;
import com.minecolonies.coremod.entity.ai.citizen.guard.EntityAIKnight;
import com.minecolonies.coremod.util.AttributeModifierUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.InteractionHand;
import org.jetbrains.annotations.NotNull;

import static com.minecolonies.api.research.util.ResearchConstants.SHIELD_USAGE;
import static com.minecolonies.api.util.constant.CitizenConstants.GUARD_HEALTH_MOD_LEVEL_NAME;
import static com.minecolonies.api.util.constant.GuardConstants.KNIGHT_HP_BONUS;
import static com.minecolonies.api.util.constant.NbtTagConstants.TAG_BANNER_PATTERNS;

/**
 * The Knight's job class
 *
 * @author Asherslab
 */
public class JobKnight extends AbstractJobGuard<JobKnight>
{
    /**
     * Desc of knight job.
     */
    public static final String DESC = "com.minecolonies.coremod.job.knight";

    /**
     * Initialize citizen data.
     *
     * @param entity the citizen data.
     */
    public JobKnight(final ICitizenData entity)
    {
        super(entity);
    }

    @Override
    public EntityAIKnight generateGuardAI()
    {
        return new EntityAIKnight(this);
    }

    @Override
    public void onLevelUp()
    {
        // Bonus Health for knights(gets reset upon Firing)
        if (getCitizen().getEntity().isPresent())
        {
            final AbstractEntityCitizen citizen = getCitizen().getEntity().get();

            // +1 Heart every 2 level
            final AttributeModifier healthModLevel =
              new AttributeModifier(GUARD_HEALTH_MOD_LEVEL_NAME,
                getCitizen().getCitizenSkillHandler().getLevel(Skill.Stamina) + KNIGHT_HP_BONUS,
                AttributeModifier.Operation.ADDITION);
            AttributeModifierUtils.addHealthModifier(citizen, healthModLevel);
        }
    }

    @Override
    public ResourceLocation getModel()
    {
        return ModModelTypes.KNIGHT_GUARD_ID;
    }

    /** Check research before looking for a shield, including for explosive damage. */
    public static boolean raiseShield(final AbstractEntityCitizen worker)
    {
        final var colony = worker.getCitizenColonyHandler().getColony();
        if (colony == null || worker.getCitizenData() == null
              || colony.getResearchManager().getResearchEffects().getEffectStrength(SHIELD_USAGE) <= 0) return false;

        final var inventory = worker.getInventoryCitizen();
        ItemStack stack = inventory.getHeldItem(InteractionHand.OFF_HAND);
        if (!(stack.getItem() instanceof ShieldItem) || worker.getOffhandItem() != stack)
        {
            final int slot = InventoryUtils.findFirstSlotInItemHandlerWith(inventory, item -> item.getItem() instanceof ShieldItem);
            if (slot < 0) return false;
            worker.getCitizenItemHandler().setHeldItem(InteractionHand.OFF_HAND, slot);
            stack = inventory.getStackInSlot(slot);
        }

        final CompoundTag nbt = stack.getOrCreateTagElement("BlockEntityTag");
        final var flag = colony.getColonyFlag();
        if (flag != null && !flag.equals(nbt.get(TAG_BANNER_PATTERNS))) nbt.put(TAG_BANNER_PATTERNS, flag.copy());
        if (!worker.isUsingItem()) worker.startUsingItem(InteractionHand.OFF_HAND);
        return worker.getUseItem() == stack;
    }

    @Override
    public boolean ignoresDamage(@NotNull final DamageSource damageSource)
    {
        if (damageSource.is(DamageTypeTags.IS_EXPLOSION))
        {
            final var worker = getCitizen().getEntity().orElse(null);
            if (worker != null && raiseShield(worker))
            {
                worker.decreaseSaturationForContinuousAction();
                return true;
            }
        }
        return super.ignoresDamage(damageSource);
    }
}
