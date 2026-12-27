package com.minecolonies.apiimp.initializer;

import net.minecraft.world.entity.EntityDimensions;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityTypeBuilder;
import com.minecolonies.api.entity.MinecoloniesMinecart;
import com.minecolonies.api.entity.ModEntities;
import com.minecolonies.api.util.constant.Constants;
import com.minecolonies.coremod.entity.*;
import com.minecolonies.coremod.entity.citizen.EntityCitizen;
import com.minecolonies.coremod.entity.citizen.VisitorCitizen;
import com.minecolonies.coremod.entity.mobs.EntityMercenary;
import com.minecolonies.coremod.entity.mobs.amazons.EntityAmazonChief;
import com.minecolonies.coremod.entity.mobs.amazons.EntityAmazonSpearman;
import com.minecolonies.coremod.entity.mobs.amazons.EntityArcherAmazon;
import com.minecolonies.coremod.entity.mobs.barbarians.EntityArcherBarbarian;
import com.minecolonies.coremod.entity.mobs.barbarians.EntityBarbarian;
import com.minecolonies.coremod.entity.mobs.barbarians.EntityChiefBarbarian;
import com.minecolonies.coremod.entity.mobs.egyptians.EntityArcherMummy;
import com.minecolonies.coremod.entity.mobs.egyptians.EntityMummy;
import com.minecolonies.coremod.entity.mobs.egyptians.EntityPharao;
import com.minecolonies.coremod.entity.mobs.norsemen.EntityNorsemenArcher;
import com.minecolonies.coremod.entity.mobs.norsemen.EntityNorsemenChief;
import com.minecolonies.coremod.entity.mobs.norsemen.EntityShieldmaiden;
import com.minecolonies.coremod.entity.mobs.pirates.EntityArcherPirate;
import com.minecolonies.coremod.entity.mobs.pirates.EntityCaptainPirate;
import com.minecolonies.coremod.entity.mobs.pirates.EntityPirate;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import com.minecolonies.fabric.event.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import com.minecolonies.fabric.registry.FabricRegistries;
import com.minecolonies.fabric.registry.FabricRegistry;
import net.minecraftforge.registries.RegisterEvent;

import static com.minecolonies.api.util.constant.CitizenConstants.CITIZEN_HEIGHT;
import static com.minecolonies.api.util.constant.CitizenConstants.CITIZEN_WIDTH;
import static com.minecolonies.api.util.constant.Constants.*;

@Mod.EventBusSubscriber(modid = Constants.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public class EntityInitializer
{
    public static void setupEntities(RegisterEvent event)
    {
        if (event.getRegistryKey().equals(FabricRegistries.Keys.ENTITY_TYPES))
        {
            final FabricRegistry<EntityType<?>> registry = event.getFabricRegistry();
            ModEntities.CITIZEN = build(registry, "citizen", MobCategory.CREATURE, EntityCitizen::new);
            ModEntities.FISHHOOK = build(registry, "fishhook", MobCategory.MISC, NewBobberEntity::new, ENTITY_UPDATE_FREQUENCY_FISHHOOK, 0.25F, 0.25F);
            ModEntities.VISITOR = build(registry, "visitor", MobCategory.CREATURE, VisitorCitizen::new);
            ModEntities.MERCENARY = build(registry, "mercenary", MobCategory.CREATURE, EntityMercenary::new);
            ModEntities.BARBARIAN = build(registry, "barbarian", MobCategory.MONSTER, EntityBarbarian::new);
            ModEntities.ARCHERBARBARIAN = build(registry, "archerbarbarian", MobCategory.MONSTER, EntityArcherBarbarian::new);
            ModEntities.CHIEFBARBARIAN = build(registry, "chiefbarbarian", MobCategory.MONSTER, EntityChiefBarbarian::new);
            ModEntities.PIRATE = build(registry, "pirate", MobCategory.MONSTER, EntityPirate::new);
            ModEntities.ARCHERPIRATE = build(registry, "archerpirate", MobCategory.MONSTER, EntityArcherPirate::new);
            ModEntities.CHIEFPIRATE = build(registry, "chiefpirate", MobCategory.MONSTER, EntityCaptainPirate::new);
            ModEntities.SITTINGENTITY = build(registry, "sittingentity", MobCategory.MISC, SittingEntity::new, ENTITY_UPDATE_FREQUENCY, 0F, 0.5F);
            ModEntities.MINECART = build(registry, "mcminecart", MobCategory.MISC, MinecoloniesMinecart::new, ENTITY_UPDATE_FREQUENCY, 0.98F, 0.7F);
            ModEntities.MUMMY = build(registry, "mummy", MobCategory.MONSTER, EntityMummy::new);
            ModEntities.ARCHERMUMMY = build(registry, "archermummy", MobCategory.MONSTER, EntityArcherMummy::new);
            ModEntities.PHARAO = build(registry, "pharao", MobCategory.MONSTER, EntityPharao::new);
            ModEntities.AMAZON = build(registry, "amazon", MobCategory.MONSTER, EntityArcherAmazon::new);
            ModEntities.AMAZONSPEARMAN = build(registry, "amazonspearman", MobCategory.MONSTER, EntityAmazonSpearman::new);
            ModEntities.AMAZONCHIEF = build(registry, "amazonchief", MobCategory.MONSTER, EntityAmazonChief::new);
            ModEntities.FIREARROW = build(registry, "firearrow", MobCategory.MISC, FireArrowEntity::new, ENTITY_UPDATE_FREQUENCY_FISHHOOK, 0.5F, 0.5F);
            ModEntities.MC_NORMAL_ARROW = build(registry, "mcnormalarrow", MobCategory.MISC, CustomArrowEntity::new, ENTITY_UPDATE_FREQUENCY_FISHHOOK, 0.5F, 0.5F);
            ModEntities.DRUID_POTION = build(registry, "druidpotion", MobCategory.MISC, DruidPotionEntity::new, ENTITY_UPDATE_FREQUENCY_FISHHOOK, 0.25F, 0.25F);
            ModEntities.SHIELDMAIDEN = build(registry, "shieldmaiden", MobCategory.MONSTER, EntityShieldmaiden::new);
            ModEntities.NORSEMEN_ARCHER = build(registry, "norsemenarcher", MobCategory.MONSTER, EntityNorsemenArcher::new);
            ModEntities.NORSEMEN_CHIEF = build(registry, "norsemenchief", MobCategory.MONSTER, EntityNorsemenChief::new);
            ModEntities.SPEAR = build(registry, "spear", MobCategory.MISC, SpearEntity::new, ENTITY_UPDATE_FREQUENCY_FISHHOOK, 0.5F, 0.5F);
        }
    }

    private static <T extends Entity> EntityType<T> build(final FabricRegistry<EntityType<?>> registry, final String key, final MobCategory category,
      final EntityType.EntityFactory<T> factory)
    {
        return build(registry, key, category, factory, ENTITY_UPDATE_FREQUENCY, (float) CITIZEN_WIDTH, (float) CITIZEN_HEIGHT);
    }

    private static <T extends Entity> EntityType<T> build(final FabricRegistry<EntityType<?>> registry, final String key, final MobCategory category,
      final EntityType.EntityFactory<T> factory, final int interval, final float width, final float height)
    {
        // Vanilla's clientTrackingRange accepts chunks. The shared constant is a distance in blocks.
        final EntityType<T> entity = FabricEntityTypeBuilder.create(category, factory)
          .dimensions(EntityDimensions.scalable(width, height))
          .trackRangeBlocks(ENTITY_TRACKING_RANGE)
          .trackedUpdateRate(interval)
          .build();
        registry.register(new ResourceLocation(Constants.MOD_ID, key), entity);
        return entity;
    }

    @SubscribeEvent
    public static void registerEntities(final RegisterEvent event)
    {
        setupEntities(event);
    }
}
