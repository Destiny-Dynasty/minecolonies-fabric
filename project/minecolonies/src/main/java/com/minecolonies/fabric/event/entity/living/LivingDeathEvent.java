package com.minecolonies.fabric.event.entity.living;

import com.minecolonies.fabric.event.Event;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.damagesource.DamageSource;

public class LivingDeathEvent extends Event
{
    private final LivingEntity entity;
    private final DamageSource source;

    public LivingDeathEvent(final LivingEntity entity)
    {
        this(entity, entity.getLastDamageSource());
    }

    public LivingDeathEvent(final LivingEntity entity, final DamageSource source)
    {
        this.entity = entity;
        this.source = source == null ? entity.damageSources().generic() : source;
    }

    public LivingEntity getEntity() { return entity; }
    public DamageSource getSource() { return source; }
}
