package com.minecolonies.coremod.entity.citizen.citizenhandlers;

import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.entity.citizen.AbstractEntityCitizen;
import com.minecolonies.api.entity.citizen.Skill;
import com.minecolonies.api.entity.citizen.citizenhandlers.ICitizenExperienceHandler;
import com.minecolonies.api.util.CompatibilityUtils;
import com.minecolonies.api.util.WorldUtil;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.level.GameRules;
import com.minecolonies.coremod.colony.buildings.modules.WorkerBuildingModule;

import static com.minecolonies.api.research.util.ResearchConstants.LEVELING;
import static com.minecolonies.api.util.constant.Constants.XP_PARTICLE_EXPLOSION_SIZE;

/**
 * Handles all experience related things of the citizen.
 */
public class CitizenExperienceHandler implements ICitizenExperienceHandler
{
    /**
     * The percentage share primary skills get.
     */
    public static final int PRIMARY_DEPENDENCY_SHARE = 10;

    /**
     * The percentage share secondary skills get.
     */
    public static final int SECONDARY_DEPENDENCY_SHARE = 5;

    /**
     * Number of times to attempt XP pickup before forcing it
     */
    public static final int MAX_XP_PICKUP_ATTEMPTS = 5;

    /**
     * The citizen assigned to this manager.
     */
    private final AbstractEntityCitizen citizen;

    /**
     * Number of times we've moved XP consecutively
     */
    private int counterMovedXp = 0;
    private int attractedOrb = -1;

    /**
     * Constructor for the experience handler.
     *
     * @param citizen the citizen owning the handler.
     */
    public CitizenExperienceHandler(final AbstractEntityCitizen citizen)
    {
        this.citizen = citizen;
    }

    @Override
    public void updateLevel()
    {
        if (citizen.getCitizenData().getJob() != null)
        {
            citizen.getCitizenData().getJob().onLevelUp();
        }
    }

    private WorkerBuildingModule activeWork(final ICitizenData data)
    {
        if (data == null || data.getJob() == null || data.getSaturation() <= 0
              || !(data.getJob().getWorkModule() instanceof WorkerBuildingModule module)) return null;
        final IBuilding workplace = data.getWorkBuilding();
        return workplace != null && module.getBuilding() == workplace && module.hasAssignedCitizen(data) ? module : null;
    }

    @Override
    public void addExperience(final double xp)
    {
        final ICitizenData data = citizen.getCitizenData();
        final WorkerBuildingModule module = activeWork(data);
        if (module == null || !(xp > 0) || !Double.isFinite(xp)) return;
        final IBuilding home = data.getHomeBuilding();
        final double citizenHutLevel = home == null ? 0 : home.getBuildingLevel();
        final double workBuildingLevel = module.getBuilding().getBuildingLevel();
        final double buildingXPModifier = 1 + (workBuildingLevel + citizenHutLevel) / 10;
        double localXp = xp * buildingXPModifier;
        final int intelligenceLevel = data.getCitizenSkillHandler().getLevel(Skill.Intelligence);
        localXp += localXp * (intelligenceLevel / 100.0);

        localXp *= (1 + citizen.getCitizenColonyHandler().getColony().getResearchManager().getResearchEffects().getEffectStrength(LEVELING));

        localXp = citizen.getCitizenItemHandler().applyMending(localXp);

        final Skill primary = module.getPrimarySkill();
        final Skill secondary = module.getSecondarySkill();

        data.getCitizenSkillHandler().addXpToSkill(primary, localXp, data);
        data.getCitizenSkillHandler().addXpToSkill(primary.getComplimentary(), localXp / (100.0 / PRIMARY_DEPENDENCY_SHARE), data);
        data.getCitizenSkillHandler().removeXpFromSkill(primary.getAdverse(), localXp / (100.0 / PRIMARY_DEPENDENCY_SHARE), data);

        data.getCitizenSkillHandler().addXpToSkill(secondary, localXp / 2.0, data);
        data.getCitizenSkillHandler().addXpToSkill(secondary.getComplimentary(), localXp / (100.0 / SECONDARY_DEPENDENCY_SHARE), data);
        data.getCitizenSkillHandler().removeXpFromSkill(secondary.getAdverse(), localXp / (100.0 / SECONDARY_DEPENDENCY_SHARE), data);
    }

    @Override
    public void dropExperience()
    {
        int experience;

        if (!CompatibilityUtils.getWorldFromCitizen(citizen).isClientSide && citizen.getRecentlyHit() > 0 && citizen.checkCanDropLoot() && CompatibilityUtils.getWorldFromCitizen(
          citizen).getGameRules().getBoolean(
          GameRules.RULE_DOMOBLOOT))
        {
            experience = (int) (citizen.getCitizenData().getCitizenSkillHandler().getTotalXP());

            while (experience > 0)
            {
                final int j = ExperienceOrb.getExperienceValue(experience);
                experience -= j;
                CompatibilityUtils.getWorldFromCitizen(citizen)
                  .addFreshEntity(new ExperienceOrb(CompatibilityUtils.getWorldFromCitizen(citizen), citizen.getX(), citizen.getY(), citizen.getZ(), j));
            }
        }

        //Spawn particle explosion of xp orbs on death
        for (int i = 0; i < XP_PARTICLE_EXPLOSION_SIZE; ++i)
        {
            final double d2 = citizen.getRandom().nextGaussian() * 0.02D;
            final double d0 = citizen.getRandom().nextGaussian() * 0.02D;
            final double d1 = citizen.getRandom().nextGaussian() * 0.02D;
            CompatibilityUtils.getWorldFromCitizen(citizen).addParticle(ParticleTypes.EXPLOSION,
              citizen.getX() + (citizen.getRandom().nextDouble() * citizen.getBbWidth() * 2.0F) - (double) citizen.getBbWidth(),
              citizen.getY() + (citizen.getRandom().nextDouble() * citizen.getBbHeight()),
              citizen.getZ() + (citizen.getRandom().nextDouble() * citizen.getBbWidth() * 2.0F) - (double) citizen.getBbWidth(),
              d2,
              d0,
              d1);
        }
    }

    @Override
    public void gatherXp()
    {
        if (citizen.level().isClientSide || activeWork(citizen.getCitizenData()) == null) return;

        final int growSize = counterMovedXp > 0 || citizen.getRandom().nextInt(100) < 20 ? 4 : 2;
        final AABB box = citizen.getBoundingBox().inflate(growSize);
        if (!WorldUtil.isAABBLoaded(citizen.level(), box)) return;

        int nextOrb = -1;
        for (final ExperienceOrb orb : citizen.level().getEntitiesOfClass(ExperienceOrb.class, box))
        {
            if (orb.tickCount < 5 || !orb.isAlive()) continue;

            final double dx = citizen.getX() - orb.getX();
            final double dy = citizen.getY() + citizen.getEyeHeight() * 0.5D - orb.getY();
            final double dz = citizen.getZ() - orb.getZ();
            final double distanceSq = dx * dx + dy * dy + dz * dz;
            final boolean stuck = orb.getId() == attractedOrb && counterMovedXp > MAX_XP_PICKUP_ATTEMPTS;
            if (distanceSq < 1.0D || stuck)
            {
                final double total = (double) orb.getValue() * orb.count;
                addExperience(total / (distanceSq < 1.0D ? 2.5D : 2.0D));
                orb.discard();
                continue;
            }

            final double distance = Math.sqrt(distanceSq);
            final double pull = 1.0D - distance / 8.0D;
            final double factor = pull * pull * 0.1D / distance;
            orb.setDeltaMovement(orb.getDeltaMovement().add(dx * factor, dy * factor, dz * factor));
            if (nextOrb == -1 || orb.getId() == attractedOrb) nextOrb = orb.getId();
        }
        // Count retries on one orb across scans, never the number of orbs in the scan.
        counterMovedXp = nextOrb == -1 ? 0 : nextOrb == attractedOrb ? counterMovedXp + 1 : 1;
        attractedOrb = nextOrb;
    }
}
