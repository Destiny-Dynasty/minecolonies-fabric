package com.minecolonies.coremod.colony.buildings.modules;

import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.HiringMode;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.IBuildingWorkerModule;
import com.minecolonies.api.colony.buildings.modules.IBuildingEventsModule;
import com.minecolonies.api.colony.buildings.modules.ICreatesResolversModule;
import com.minecolonies.api.colony.buildings.modules.IPersistentModule;
import com.minecolonies.api.colony.buildings.modules.ITickingModule;
import com.minecolonies.api.colony.guardtype.GuardType;
import com.minecolonies.api.colony.jobs.ModJobs;
import com.minecolonies.api.entity.citizen.AbstractEntityCitizen;
import com.minecolonies.api.util.ItemStackUtils;
import com.minecolonies.coremod.colony.buildings.AbstractBuildingGuards;
import com.minecolonies.coremod.util.AttributeModifierUtils;
import net.minecraft.world.entity.EquipmentSlot;
import org.jetbrains.annotations.NotNull;

import java.util.Optional;
import java.util.Random;
import java.util.function.Function;

import static com.minecolonies.coremod.colony.buildings.AbstractBuildingGuards.HIRE_TRAINEE;

/**
 * Assignment module for guards.
 */
public class GuardBuildingModule extends WorkAtHomeBuildingModule implements IBuildingEventsModule, ITickingModule, IPersistentModule, IBuildingWorkerModule, ICreatesResolversModule
{
    /**
     * Random obj.
     */
    private static final Random random = new Random();

    public GuardBuildingModule(
      final GuardType type,
      final boolean canWorkingDuringRain,
      final Function<IBuilding, Integer> sizeLimit)
    {
        super(type.getJobEntry().get(), type.getPrimarySkill(), type.getSecondarySkill(), canWorkingDuringRain, sizeLimit);
    }

    @Override
    void onRemoval(final ICitizenData citizen)
    {
        super.onRemoval(citizen);
        final Optional<AbstractEntityCitizen> optCitizen = citizen.getEntity();
        optCitizen.ifPresent(cit -> {
            AttributeModifierUtils.removeAllHealthModifiers(cit);
            cit.setItemSlot(EquipmentSlot.CHEST, ItemStackUtils.EMPTY);
            cit.setItemSlot(EquipmentSlot.FEET, ItemStackUtils.EMPTY);
            cit.setItemSlot(EquipmentSlot.HEAD, ItemStackUtils.EMPTY);
            cit.setItemSlot(EquipmentSlot.LEGS, ItemStackUtils.EMPTY);
            cit.setItemSlot(EquipmentSlot.MAINHAND, ItemStackUtils.EMPTY);
            cit.setItemSlot(EquipmentSlot.OFFHAND, ItemStackUtils.EMPTY);

            cit.getInventoryCitizen().moveArmorToInventory(EquipmentSlot.CHEST);
            cit.getInventoryCitizen().moveArmorToInventory(EquipmentSlot.LEGS);
            cit.getInventoryCitizen().moveArmorToInventory(EquipmentSlot.HEAD);
            cit.getInventoryCitizen().moveArmorToInventory(EquipmentSlot.FEET);
        });
    }

    @Override
    public boolean isFull()
    {
        return building.getAssignedCitizenSnapshot().size() >= getModuleMax();
    }

    @Override
    public void onColonyTick(@NotNull final IColony colony)
    {
        // The roles share a single hiring limit. Let one module visit each
        // eligible role once, including towers with only one enabled role.
        final var roles = building.getModuleSnapshot(GuardBuildingModule.class);
        if (roles.isEmpty() || roles.get(0) != this || isFull() || building.getBuildingLevel() <= 0 || !building.isBuilt()) return;
        final int start = random.nextInt(roles.size());
        final boolean promote = building.getSetting(HIRE_TRAINEE).getValue();

        // Resolve trainees before a different role takes the last vacancy.
        // A successful role must not take another worker in the same tick.
        int hired = 0;
        if (promote)
        {
            for (int i = 0; i < roles.size() && !isFull(); ++i)
            {
                final var role = roles.get((start + i) % roles.size());
                if (role.automatic(colony) && role.promoteTrainee(colony)) hired |= 1 << i;
            }
        }
        for (int i = 0; i < roles.size() && !isFull(); ++i)
        {
            final var role = roles.get((start + i) % roles.size());
            if ((hired & (1 << i)) != 0 || !role.automatic(colony)) continue;
            final ICitizenData candidate = colony.getCitizenManager().getJoblessCitizen();
            if (candidate == null) return;
            role.assignCitizen(candidate);
        }
    }

    private boolean automatic(final IColony colony)
    {
        return getHiringMode() == HiringMode.AUTO || getHiringMode() == HiringMode.DEFAULT && !colony.isManualHiring();
    }

    private boolean promoteTrainee(final IColony colony)
    {
        final var training = getJobEntry() == ModJobs.archer.get() ? ModJobs.archerInTraining.get()
          : getJobEntry() == ModJobs.knight.get() ? ModJobs.knightInTraining.get() : null;
        if (training == null) return false;
        ICitizenData best = null;
        int highest = -1;
        for (final ICitizenData candidate : colony.getCitizenManager().getCitizenSnapshot())
        {
            final var job = candidate.getJob();
            if (job == null || candidate.isChild() || job.getJobRegistryEntry() != training) continue;
            final int level = candidate.getCitizenSkillHandler().getLevel(getPrimarySkill());
            if (level > highest)
            {
                highest = level;
                best = candidate;
            }
        }
        return best != null && assignWorker(best, true);
    }

    @Override
    void onAssignment(final ICitizenData citizen)
    {
        super.onAssignment(citizen);
        if (building instanceof AbstractBuildingGuards)
        {
            // Start timeout to not be stuck with an old patrol target
            ((AbstractBuildingGuards) building).setPatrolTimer(5);
        }
    }
}
