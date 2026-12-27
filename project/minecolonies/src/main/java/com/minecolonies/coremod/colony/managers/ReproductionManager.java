package com.minecolonies.coremod.colony.managers;

import net.minecraft.nbt.CompoundTag;
import com.minecolonies.api.MinecoloniesAPIProxy;
import com.minecolonies.api.advancements.AdvancementTriggers;
import com.minecolonies.api.colony.ICitizen;
import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.ICivilianData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.managers.interfaces.IReproductionManager;
import com.minecolonies.api.util.BlockPosUtil;
import com.minecolonies.api.util.MessageUtils;
import com.minecolonies.coremod.colony.Colony;
import com.minecolonies.coremod.colony.buildings.modules.LivingBuildingModule;
import com.minecolonies.coremod.colony.colonyEvents.citizenEvents.CitizenBornEvent;
import com.minecolonies.coremod.util.AdvancementUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static com.minecolonies.api.entity.ai.statemachine.tickratestatemachine.TickRateConstants.MAX_TICKRATE;
import static com.minecolonies.api.util.constant.StatisticsConstants.BIRTH;
import static com.minecolonies.api.util.constant.TranslationConstants.MESSAGE_NEW_CHILD_BORN;
import static com.minecolonies.coremod.colony.CitizenData.SUFFIXES;

/**
 * Repo manager to spawn children.
 */
public class ReproductionManager implements IReproductionManager
{
    /**
     * Minimum initial wait in ticks (five minutes).
     */
    private static final int MIN_TIME_BEFORE_SPAWNTRY = 20 * 60 * 5;

    /**
     * Interval at which the childen are created, in ticks. Every 10 min it tries to spawn a child.
     */
    private final static int CHILD_SPAWN_INTERVAL = 20 * 60 * 10;

    /**
     * Min necessary citizens for reproduction.
     */
    private static final int MIN_SIZE_FOR_REPRO   = 2;

    /**
     * The timer counting ticks to the next time creating a child
     */
    private int childCreationTimer;

    /**
     * The colony the manager belongs to.
     */
    private final Colony colony;

    /**
     * Random function for the manager to use.
     */
    private final Random random = new Random();
    private static final String NEXT_BIRTH_ATTEMPT = "nextBirthAttemptTicks";

    /**
     * Create a new reproduction manager.
     * @param colony the colony to spawn kids for.
     */
    public ReproductionManager(final Colony colony)
    {
        this.colony = colony;
        childCreationTimer = random.nextInt(CHILD_SPAWN_INTERVAL) + MIN_TIME_BEFORE_SPAWNTRY;
    }

    @Override
    public void onColonyTick(@NotNull final IColony colony)
    {
        childCreationTimer -= MAX_TICKRATE;
        if (childCreationTimer > 0) return;

        final var citizens = colony.getCitizenManager();
        childCreationTimer = nextInterval(MIN_TIME_BEFORE_SPAWNTRY + random.nextInt(CHILD_SPAWN_INTERVAL),
          citizens.getCurrentCitizenCount(), citizens.getMaxCitizens());
        trySpawnChild();
    }

    static int nextInterval(final int interval, final int population, final int capacity)
    {
        // Scale by occupancy *before* dividing. Integer division of the
        // fraction alone was zero for every colony with room to grow.
        if (population <= 0 || population >= capacity) return interval;
        return Math.max(MAX_TICKRATE, (int) ((long) interval * population / Math.max(4, capacity)));
    }

    public void write(final CompoundTag tag)
    {
        tag.putInt(NEXT_BIRTH_ATTEMPT, childCreationTimer);
    }

    public void read(final CompoundTag tag)
    {
        final int remaining = tag.getInt(NEXT_BIRTH_ATTEMPT);
        if (remaining > 0 && remaining <= MIN_TIME_BEFORE_SPAWNTRY + CHILD_SPAWN_INTERVAL) childCreationTimer = remaining;
    }

    /**
     * Try to spawn a new citizen as child. Mom / dad entities are required and chosen randomly in this hut. Childs inherit stats from their parents, avergaged +-2 Childs get
     * assigned to a free housing slot in the colony to be raised there, if the house has an adult living there the child takes its name and gets raised by it.
     */
    public void trySpawnChild()
    {
        // Spawn a child when adults are present
        if (colony.canMoveIn() && colony.getCitizenManager().getCurrentCitizenCount() < colony.getCitizenManager().getMaxCitizens() && colony.getCitizenManager().getCurrentCitizenCount() >= Math.min(MIN_SIZE_FOR_REPRO, MinecoloniesAPIProxy.getInstance().getConfig().getServer().initialCitizenAmount.get()))
        {
            if (!checkForBioParents())
            {
                return;
            }

            final IBuilding newHome = colony.getBuildingManager().getHouseWithSpareBed();
            if (newHome == null)
            {
                return;
            }

            final LivingBuildingModule module = newHome.getFirstModuleOccurance(LivingBuildingModule.class);
            final List<ICitizenData> assignedCitizens = module.getAssignedCitizen();
            assignedCitizens.removeIf(ICitizen::isChild);

            ICitizenData firstParent;
            ICitizenData secondParent;
            if (!assignedCitizens.isEmpty())
            {
                firstParent = assignedCitizens.get(random.nextInt(assignedCitizens.size()));
                secondParent = firstParent.getPartner();
                if (secondParent == firstParent || secondParent != null && secondParent.isChild()) secondParent = null;
                if (secondParent == null)
                {
                    assignedCitizens.removeIf(cit -> cit.getPartner() != null || cit.getName().equals(firstParent.getName()) || cit.isRelatedTo(firstParent) || cit.isChild());
                    if (assignedCitizens.size() > 0 && random.nextBoolean())
                    {
                        secondParent = assignedCitizens.get(random.nextInt(assignedCitizens.size()));
                    }
                    else
                    {
                        final BlockPos altPos = colony.getBuildingManager().getRandomBuilding(b -> b.hasModule(LivingBuildingModule.class) && !b.getPosition().equals(newHome.getPosition()) && BlockPosUtil.getDistance2D(b.getPosition(), newHome.getPosition()) < 50);
                        if (altPos != null)
                        {
                            final IBuilding building = colony.getBuildingManager().getBuilding(altPos);
                            final LivingBuildingModule altModule = building.getFirstModuleOccurance(LivingBuildingModule.class);

                            final List<ICitizenData> newAssignedCitizens = altModule.getAssignedCitizen();
                            newAssignedCitizens.removeIf(cit -> cit.isChild() || cit.getPartner() != null || cit.isRelatedTo(firstParent));
                            if (newAssignedCitizens.size() > 0)
                            {
                                secondParent = newAssignedCitizens.get(random.nextInt(newAssignedCitizens.size()));
                            }
                        }
                    }
                }
            }
            else
            {
                firstParent = null;
                secondParent = null;
            }

            final ICitizenData newCitizen = colony.getCitizenManager().createAndRegisterCivilianData();
            newCitizen.setIsChild(true);
            if (!module.assignCitizen(newCitizen))
            {
                colony.getCitizenManager().removeCivilian(newCitizen);
                return;
            }
            if (secondParent != null)
            {
                firstParent.setPartner(secondParent.getId());
                secondParent.setPartner(firstParent.getId());
            }

            newCitizen.getCitizenSkillHandler().init(colony, firstParent, secondParent, random);
            final List<String> possibleSuffixes = new ArrayList<>();
            if (firstParent != null)
            {
                newCitizen.addSiblings(firstParent.getChildren().toArray(new Integer[0]));
                firstParent.addChildren(newCitizen.getId());
                possibleSuffixes.add(firstParent.getTextureSuffix());
            }

            if (secondParent != null)
            {
                newCitizen.addSiblings(secondParent.getChildren().toArray(new Integer[0]));
                secondParent.addChildren(newCitizen.getId());
                possibleSuffixes.add(secondParent.getTextureSuffix());
            }

            newCitizen.setParents(firstParent == null ? "" : firstParent.getName(), secondParent == null ? "" : secondParent.getName());
            newCitizen.generateName(random, firstParent == null ? "" : firstParent.getName(), secondParent == null ? "" : secondParent.getName(), colony.getCitizenNameFile());


            for (final int sibling : newCitizen.getSiblings())
            {
                final ICitizenData siblingData = colony.getCitizenManager().getCivilian(sibling);
                if (siblingData != null)
                {
                    siblingData.addSiblings(newCitizen.getId());
                }
            }

            if (possibleSuffixes.contains("_w") && possibleSuffixes.contains("_d"))
            {
                possibleSuffixes.add("_b");
            }

            if (possibleSuffixes.isEmpty())
            {
                possibleSuffixes.addAll(SUFFIXES);
            }

            newCitizen.setSuffix(possibleSuffixes.get(random.nextInt(possibleSuffixes.size())));

            final int populationCount = colony.getCitizenManager().getCurrentCitizenCount();
            AdvancementUtils.TriggerAdvancementPlayersForColony(colony, playerMP -> AdvancementTriggers.COLONY_POPULATION.trigger(playerMP, populationCount));

            MessageUtils.format(MESSAGE_NEW_CHILD_BORN, newCitizen.getName(), colony.getName()).with(ChatFormatting.GOLD).sendTo(colony).forManagers();
            colony.getCitizenManager().spawnOrCreateCitizen(newCitizen, colony.getWorld(), newHome.getPosition());

            colony.getEventDescriptionManager().addEventDescription(new CitizenBornEvent(newHome.getPosition(), newCitizen.getName()));
            colony.getStatisticsManager().increment(BIRTH);
        }
    }

    /**
     * Check if there are potential biological parents in the colony.
     * (At least one male/female citizen).
     * @return true if so.
     */
    private boolean checkForBioParents()
    {
        boolean hasMale = false;
        boolean hasFemale = false;

        for (final ICitizenData data : colony.getCitizenManager().getCitizenSnapshot())
        {
            if (data.isChild()) continue;
            if (data.isFemale())
            {
                hasFemale = true;
            }
            else
            {
                hasMale = true;
            }

            if (hasFemale && hasMale)
            {
                return true;
            }
        }

        for (final ICivilianData data : colony.getVisitorManager().getCivilianDataMap().values())
        {
            if (data.isChild()) continue;
            if (data.isFemale())
            {
                hasFemale = true;
            }
            else
            {
                hasMale = true;
            }

            if (hasFemale && hasMale)
            {
                return true;
            }
        }
        return false;
    }
}
