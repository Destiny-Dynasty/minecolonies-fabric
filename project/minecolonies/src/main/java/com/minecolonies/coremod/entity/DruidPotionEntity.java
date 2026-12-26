package com.minecolonies.coremod.entity;

import com.minecolonies.api.entity.ModEntities;
import com.minecolonies.api.entity.citizen.AbstractEntityCitizen;
import com.minecolonies.coremod.colony.jobs.JobDruid;
import com.minecolonies.coremod.entity.ai.citizen.guard.AbstractEntityAIGuard;
import com.minecolonies.fabric.network.NetworkHooks;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.BiPredicate;

public class DruidPotionEntity extends ThrownPotion
{
    /**
     * The X and Z size of the splash area
     */
    public static final double SPLASH_SIZE = 4.0D;

    /**
     * The height of the splash area
     */
    public static final double SPLASH_HEIGTH = 2.0D;

    /**
     * The maximum distance at which an entity gets affected
     */
    public static final double MAX_DISTANCE = 16.0D;

    /**
     * The minimum duration to get affected
     */
    public static final int                         MIN_DURATION = 20;

    /**
     * The bi-predicate to check if an effect should be applied to an entity
     */
    @Nullable
    private BiPredicate<LivingEntity, MobEffect> entitySelectionPredicate = null;

    /**
     * Create a new druid potion entity.
     * @param type entity type.
     * @param world world to spawn it in.
     */
    public DruidPotionEntity(final EntityType<? extends ThrownPotion> type, final Level world)
    {
        super(type, world);
    }

    /**
     * Set the predicate of which entities to affect.
     * @param entitySelectionPredicate if true applies to entity.
     */
    public void setEntitySelectionPredicate(final @Nullable BiPredicate<LivingEntity, MobEffect> entitySelectionPredicate)
    {
        this.entitySelectionPredicate = entitySelectionPredicate;
    }

    /**
     * Called from the Fabric hook in ThrownPotion. A projectile may be saved in flight,
     * so the default filter must be derivable from the owner and the effect alone.
     */
    public void applySplash(final List<MobEffectInstance> effects, @Nullable final Entity directHit)
    {
        final AbstractEntityCitizen citizen = getOwner();
        if (citizen == null || citizen.getCitizenData() == null || !(citizen.getCitizenData().getJob() instanceof JobDruid)) return;

        final AABB area = getBoundingBox().inflate(SPLASH_SIZE, SPLASH_HEIGTH, SPLASH_SIZE);
        for (final LivingEntity entity : level().getEntitiesOfClass(LivingEntity.class, area, LivingEntity::isAffectedByPotions))
        {
            final double distanceSq = distanceToSqr(entity);
            if (distanceSq >= MAX_DISTANCE) continue;
            final double strength = entity == directHit ? 1.0D : 1.0D - Math.sqrt(distanceSq) / SPLASH_SIZE;
            for (final MobEffectInstance instance : effects)
            {
                final MobEffect effect = instance.getEffect();
                if (entitySelectionPredicate != null ? !entitySelectionPredicate.test(entity, effect)
                      : !canAffect(citizen, entity, effect)) continue;
                if (effect.isInstantenous())
                {
                    effect.applyInstantenousEffect(this, citizen, entity, instance.getAmplifier(), strength);
                }
                else
                {
                    final int duration = (int) (strength * instance.getDuration());
                    if (duration > 0)
                    {
                        entity.addEffect(new MobEffectInstance(effect, duration, instance.getAmplifier(),
                          instance.isAmbient(), instance.isVisible(), instance.showIcon()), citizen);
                    }
                }
            }
        }
    }

    private static boolean canAffect(final AbstractEntityCitizen druid, final LivingEntity recipient, final MobEffect effect)
    {
        final boolean hostile = AbstractEntityAIGuard.isAttackableTarget(druid, recipient);
        if (!effect.isBeneficial()) return hostile;
        if (hostile || recipient.isSpectator()) return false;
        final var colony = druid.getCitizenColonyHandler().getColony();
        return colony != null && (recipient instanceof Player || recipient instanceof AbstractEntityCitizen ally
              && ally.getCitizenColonyHandler().getColony() == colony);
    }

    @Override
    public AbstractEntityCitizen getOwner()
    {
        final Entity owner = super.getOwner();
        if (owner instanceof AbstractEntityCitizen)
        {
            return (AbstractEntityCitizen)owner;
        }
        return null;
    }
    
    /**
     * Throws a potion at the target with the given inaccuracy
     *
     * @param potionStack the {@link ItemStack} of the Potion, {@link ItemStack#getItem()} must return a Potion.
     * @param target the targeted {@link LivingEntity} to throw the potion at
     * @param thrower the witch throwing the potion
     * @param world the {@link Level} of the thrower
     * @param velocity the velocity to throw the potion with
     * @param inaccuracy the inaccuracy to throw the potion with
     * @param entitySelectionPredicate the bi-predicate to check if an effect should be applied to an entity
     */
    public static void throwPotionAt(final ItemStack potionStack, final LivingEntity target, final AbstractEntityCitizen thrower, final Level world, final float velocity, final float inaccuracy, @Nullable final BiPredicate<LivingEntity, MobEffect> entitySelectionPredicate)
    {
        final DruidPotionEntity potionentity = (DruidPotionEntity) ModEntities.DRUID_POTION.create(world);
        potionentity.setOwner(thrower);
        potionentity.setEntitySelectionPredicate(entitySelectionPredicate);
        potionentity.setItem(potionStack);
        potionentity.setPos(thrower.getX(), thrower.getY() + 1, thrower.getZ());

        thrower.level().playSound(null, thrower.getX(), thrower.getY(), thrower.getZ(), SoundEvents.WITCH_THROW, thrower.getSoundSource(), 1.0F, 0.8F + thrower.getRandom().nextFloat() * 0.4F);

        Vec3 movement = target.getDeltaMovement();


        double x = target.getX() + movement.x - thrower.getX();
        double y = target.getEyeY() - (double)1.1F - thrower.getY();
        double z = target.getZ() + movement.z - thrower.getZ();
        final double distance = Math.sqrt(x * x + z * z);

        potionentity.shoot(x, y + distance * 0.2, z, velocity, inaccuracy);
        world.addFreshEntity(potionentity);
    }

    @Override
    @NotNull
    public Packet<ClientGamePacketListener> getAddEntityPacket()
    {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
