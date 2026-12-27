package com.minecolonies.coremod.colony.managers;

import com.minecolonies.coremod.entity.citizen.citizenhandlers.CitizenSleepHandler;
import com.minecolonies.coremod.colony.buildings.workerbuildings.BuildingHospital;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import com.minecolonies.api.MinecoloniesAPIProxy;
import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.ICitizenDataManager;
import com.minecolonies.api.colony.ICivilianData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.HiringMode;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.citizens.event.CitizenAddedEvent;
import com.minecolonies.api.colony.managers.interfaces.ICitizenManager;
import com.minecolonies.api.entity.ModEntities;
import com.minecolonies.api.entity.citizen.AbstractCivilianEntity;
import com.minecolonies.api.entity.citizen.AbstractEntityCitizen;
import com.minecolonies.api.entity.citizen.happiness.IHappinessModifier;
import com.minecolonies.api.util.EntityUtils;
import com.minecolonies.api.util.MessageUtils;
import com.minecolonies.api.util.NBTUtils;
import com.minecolonies.api.util.WorldUtil;
import com.minecolonies.api.util.constant.CitizenConstants;
import com.minecolonies.coremod.MineColonies;
import com.minecolonies.coremod.Network;
import com.minecolonies.coremod.colony.CitizenData;
import com.minecolonies.coremod.colony.Colony;
import com.minecolonies.coremod.colony.buildings.modules.*;
import com.minecolonies.coremod.colony.colonyEvents.citizenEvents.CitizenSpawnedEvent;
import com.minecolonies.coremod.colony.jobs.AbstractJobGuard;
import com.minecolonies.coremod.colony.jobs.JobUndertaker;
import com.minecolonies.coremod.entity.citizen.EntityCitizen;
import com.minecolonies.coremod.network.messages.client.colony.ColonyViewCitizenViewMessage;
import com.minecolonies.coremod.network.messages.client.colony.ColonyViewRemoveCitizenMessage;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import com.minecolonies.fabric.common.MinecraftForge;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.minecolonies.api.research.util.ResearchConstants.CITIZEN_CAP;
import static com.minecolonies.api.util.constant.Constants.*;
import static com.minecolonies.api.util.constant.NbtTagConstants.TAG_CITIZENS;
import static com.minecolonies.api.util.constant.NbtTagConstants.TAG_ID;
import static com.minecolonies.api.util.constant.TranslationConstants.*;

public class CitizenManager implements ICitizenManager
{
    /**
     * Map of citizens with ID,CitizenData
     */
    @NotNull
    private final Map<Integer, ICitizenData> citizens = new HashMap<>();
    private List<ICitizenData> snapshot;

    // Preserve the encounter order used by getCitizenSnapshot. Several empty
    // work places in one colony tick should not each walk all employed adults.
    private int nextJobless;
    private final IntOpenHashSet employed = new IntOpenHashSet();

    private void invalidateMembers()
    {
        snapshot = null;
        nextJobless = 0;
    }

    @Override
    public void onEmploymentChanged(final ICitizenData citizen)
    {
        final int id = citizen.getId();
        if (citizens.get(id) != citizen) return;
        if (citizen.getJob() != null) employed.add(id);
        else
        {
            employed.remove(id);
            if (!citizen.isChild()) nextJobless = 0;
        }
    }

    @Override
    public int getEmployedCount()
    {
        return employed.size();
    }

    /**
     * Variables to determine if citizens have to be updated on the client side.
     */
    private boolean isCitizensDirty = false;

    /**
     * Lower bound for the next available positive citizen id.
     */
    private int nextFreeId = 1;

    /**
     * Max citizens without housing.
     */
    private int maxCitizens = 0;

    /**
     * Max citizens considering the spot in the empty guard tower.
     */
    private int potentialMaxCitizens;

    /**
     * The colony of the manager.
     */
    private final Colony colony;

    /**
     * The initial citizen spawn interval
     */
    private int respawnInterval = 30 * TICKS_SECOND;

    /**
     * Random obj.
     */
    private Random random = new Random();

    /**
     * Whether all citizens excluding guards are sleeping
     */
    private boolean areCitizensSleeping;
    private int awakeCitizenId;

    /**
     * Creates the Citizenmanager for a colony.
     *
     * @param colony the colony.
     */
    public CitizenManager(final Colony colony)
    {
        this.colony = colony;
    }

    @Override
    public void registerCivilian(final AbstractCivilianEntity entity)
    {
        final ICitizenData data = citizens.get(entity.getCivilianID());
        final AbstractEntityCitizen existing = data == null ? null : data.getEntity().orElse(null);
        if (entity.getCivilianID() == 0 || data == null || !entity.isAlive() || entity.level() != colony.getWorld()
              || (existing != null && existing != entity && existing.isAlive())
              || (data instanceof CitizenData resident && !resident.acceptsEntity(entity.getUUID())))
        {
            entity.remove(Entity.RemovalReason.DISCARDED);
            return;
        }
        if (existing != entity) data.setEntity(entity);

        final var board = entity.level().getScoreboard();
        final var team = colony.getTeam();
        final String key = entity.getScoreboardName();
        if (board.getPlayersTeam(key) == team) return;

        // Migrate only the old membership in this colony. Leave unrelated scores alone.
        final String legacy = entity.getName().getString() + " (" + entity.getCivilianID() + ")";
        if (board.getPlayersTeam(legacy) == team) board.removePlayerFromTeam(legacy, team);
        board.addPlayerToTeam(key, team);
    }

    @Override
    public void unregisterCivilian(final AbstractCivilianEntity entity)
    {
        final ICitizenData data = citizens.get(entity.getCivilianID());
        if (data == null || data.getEntity().orElse(null) != entity) return;

        final var board = entity.level().getScoreboard();
        final String key = entity.getScoreboardName();
        final var team = board.getPlayersTeam(key);
        if (team != null && team.getName().equals(colony.getTeamName())) board.removePlayerFromTeam(key, team);
        data.setEntity(null);
    }

    @Override
    public void read(@NotNull final CompoundTag compound)
    {
        citizens.forEach((id, citizen) -> citizen.getEntity().ifPresent(e -> e.remove(Entity.RemovalReason.DISCARDED)));
        citizens.clear();
        employed.clear();
        invalidateMembers();
        nextFreeId = 1;
        //  Citizens before Buildings, because Buildings track the Citizens
        citizens.putAll(NBTUtils.streamCompound(compound.getList(TAG_CITIZENS, Tag.TAG_COMPOUND))
                          .map(this::deserializeCitizen)
                          .collect(Collectors.toMap(ICitizenData::getId, Function.identity())));

        // Update child state after loading citizen data
        invalidateMembers();
        for (final ICitizenData member : citizens.values())
        {
            if (member instanceof CitizenData resident) resident.validateFamily();
            onEmploymentChanged(member);
        }
        colony.updateHasChilds();
    }

    /**
     * Creates a citizen data from NBT
     *
     * @param compound NBT
     * @return citizen data
     */
    private ICitizenData deserializeCitizen(@NotNull final CompoundTag compound)
    {
        return ICitizenDataManager.getInstance().createFromNBT(compound, colony);
    }

    @Override
    public void write(@NotNull final CompoundTag compoundNBT)
    {
        final ListTag citizenTagList = new ListTag();
        for (final ICitizenData citizen : getCitizenSnapshot()) citizenTagList.add(citizen.serializeNBT());
        compoundNBT.put(TAG_CITIZENS, citizenTagList);
    }

    @Override
    public void sendPackets(
      @NotNull final Set<ServerPlayer> closeSubscribers,
      @NotNull final Set<ServerPlayer> newSubscribers)
    {
        if (!isCitizensDirty && newSubscribers.isEmpty()) return;
        final Set<ServerPlayer> changed = isCitizensDirty ? ColonyAudience.all(closeSubscribers, newSubscribers) : newSubscribers;
        for (final ICitizenData citizen : citizens.values())
        {
            final Set<ServerPlayer> players = citizen.isDirty() ? changed : newSubscribers;
            if (!players.isEmpty()) Network.getNetwork().sendToPlayers(new ColonyViewCitizenViewMessage(colony, citizen), players);
        }
    }

    @Override
    public ICitizenData spawnOrCreateCivilian(@Nullable final ICivilianData data, final Level world, final BlockPos spawnPos, final boolean force)
    {
        if (data != null && (citizens.get(data.getId()) != data || data.getEntity().filter(Entity::isAlive).isPresent()))
        {
            return (ICitizenData) data;
        }
        if (world != colony.getWorld() || !colony.getBuildingManager().hasTownHall() || (!colony.canMoveIn() && !force))
        {
            return (ICitizenData) data;
        }

        BlockPos spawnLocation = spawnPos;
        if (colony.hasTownHall() && (spawnLocation == null || spawnLocation.equals(BlockPos.ZERO)))
        {
            spawnLocation = colony.getBuildingManager().getTownHall().getPosition();
        }

        if (WorldUtil.isEntityBlockLoaded(world, spawnLocation))
        {
            BlockPos calculatedSpawn = EntityUtils.getSpawnPoint(world, spawnLocation);
            if (calculatedSpawn != null)
            {
                return spawnCitizenOnPosition((ICitizenData) data, world, force, calculatedSpawn);
            }
            else
            {
                if (colony.hasTownHall())
                {
                    calculatedSpawn = EntityUtils.getSpawnPoint(world, colony.getBuildingManager().getTownHall().getID());
                    if (calculatedSpawn != null)
                    {
                        return spawnCitizenOnPosition((ICitizenData) data, world, force, calculatedSpawn);
                    }
                }

                MessageUtils.format(WARNING_COLONY_NO_ARRIVAL_SPACE, spawnLocation.getX(), spawnLocation.getY(), spawnLocation.getZ()).sendTo(colony).forAllPlayers();
            }
        }

        return (ICitizenData) data;
    }

    @NotNull
    private ICitizenData spawnCitizenOnPosition(
      @Nullable final ICitizenData data,
      @NotNull final Level world,
      final boolean force,
      final BlockPos spawnPoint)
    {
        ICitizenData citizenData = data;
        if (citizenData == null)
        {
            citizenData = createAndRegisterCivilianData();

            if (!force && getCurrentCitizenCount() >= Math.min(maxCitizensFromResearch(), MineColonies.getConfig().getServer().maxCitizenPerColony.get()))
            {
                if (maxCitizensFromResearch() <= getCurrentCitizenCount())
                {
                    MessageUtils.format(WARNING_MAX_CITIZENS_RESEARCH, colony.getName()).sendTo(colony).forAllPlayers();
                }
                else
                {
                    MessageUtils.format(WARNING_MAX_CITIZENS_CONFIG, colony.getName()).sendTo(colony).forAllPlayers();
                }
            }

            colony.getEventDescriptionManager().addEventDescription(new CitizenSpawnedEvent(spawnPoint, citizenData.getName()));
        }
        final EntityCitizen entity = (EntityCitizen) ModEntities.CITIZEN.create(world);

        entity.setPos(spawnPoint.getX() + HALF_BLOCK, spawnPoint.getY() + SLIGHTLY_UP, spawnPoint.getZ() + HALF_BLOCK);
        if (!world.addFreshEntity(entity) || !entity.isAlive())
        {
            // Keep the data registered for a later retry. Never bind a failed spawn over a live citizen.
            markDirty();
            return citizenData;
        }
        if (citizenData instanceof CitizenData resident) resident.authorizeSpawn(entity.getUUID());
        entity.getCitizenColonyHandler().registerWithColony(citizenData.getColony().getID(), citizenData.getId());

        colony.getProgressManager().progressCitizenSpawn(citizens.size(), getEmployedCount());
        markDirty();
        return citizenData;
    }

    /** Reuse holes while keeping consecutive admissions linear across the whole batch. */
    private int nextCitizenId()
    {
        while (citizens.containsKey(nextFreeId)) nextFreeId++;
        return nextFreeId;
    }

    @Override
    public ICitizenData createAndRegisterCivilianData()
    {
        final CitizenData citizenData = new CitizenData(nextCitizenId(), colony);
        citizenData.initForNewCivilian();
        citizens.put(citizenData.getId(), citizenData);
        invalidateMembers();
        onEmploymentChanged(citizenData);

        return citizenData;
    }

    @Override
    public ICitizenData resurrectCivilianData(@NotNull final CompoundTag compoundNBT, final boolean resetId, @NotNull final Level world, final BlockPos spawnPos)
    {
        if (resetId || compoundNBT.getInt(TAG_ID) <= 0 || citizens.containsKey(compoundNBT.getInt(TAG_ID)))
        {
            compoundNBT.putInt(TAG_ID, nextCitizenId());
        }

        final ICitizenData citizenData = deserializeCitizen(compoundNBT);
        citizenData.onResurrect();
        if (citizenData instanceof CitizenData resident) resident.restoreFamily(compoundNBT);
        citizens.put(citizenData.getId(), citizenData);
        invalidateMembers();
        onEmploymentChanged(citizenData);
        if (citizenData.isChild()) colony.updateHasChilds();
        spawnOrCreateCitizen(citizenData, world, spawnPos);

        MinecraftForge.EVENT_BUS.post(new CitizenAddedEvent(citizenData, CitizenAddedEvent.Source.RESURRECTED));

        return citizenData;
    }

    @Override
    public void removeCivilian(@NotNull final ICivilianData citizen)
    {
        if (!(citizen instanceof ICitizenData))
        {
            return;
        }

        // IDs are reused. A stale removal must not evict a different citizen.
        if (citizens.get(citizen.getId()) != citizen) return;
        final ICitizenData resident = (ICitizenData) citizen;
        if (resident.isAsleep() && !BlockPos.ZERO.equals(resident.getBedPos()))
        {
            CitizenSleepHandler.setBedOccupation(colony.getWorld(), resident.getBedPos(), false);
        }
        citizens.remove(citizen.getId());
        // Includes guards and administrative removals. Notify once before recycling this ID.
        for (final ICitizenData relative : citizens.values()) relative.onDeath(citizen.getId());
        if (citizen.getId() > 0) nextFreeId = Math.min(nextFreeId, citizen.getId());
        employed.remove(citizen.getId());
        invalidateMembers();
        for (@NotNull final IBuilding building : colony.getBuildingManager().getBuildings().values())
        {
            if (building instanceof BuildingHospital hospital) hospital.discharge(citizen.getId());
            for (final AbstractAssignedCitizenModule assignedCitizenModule : building.getModuleSnapshot(AbstractAssignedCitizenModule.class))
            {
                assignedCitizenModule.removeCitizen((ICitizenData) citizen);
            }
        }

        if (((ICitizenData) citizen).getJob() != null) ((ICitizenData) citizen).setJob(null);
        if (((ICitizenData) citizen).isChild()) colony.updateHasChilds();
        colony.getWorkManager().clearWorkForCitizen((ICitizenData) citizen);

        Network.getNetwork().sendToPlayers(new ColonyViewRemoveCitizenMessage(colony, citizen.getId()), colony.getPackageManager().getCloseSubscribers());

        calculateMaxCitizens();
        markDirty();
        colony.markDirty();
    }

    @Override
    public ICitizenData getJoblessCitizen()
    {
        final var members = getCitizenSnapshot();
        while (nextJobless < members.size())
        {
            final ICitizenData citizen = members.get(nextJobless);
            if (!citizen.isChild() && citizen.getJob() == null) return citizen;
            nextJobless++;
        }
        return null;
    }

    @Override
    public void calculateMaxCitizens()
    {
        int newMaxCitizens = 0;
        int potentialMax = 0;

        for (final IBuilding b : colony.getBuildingManager().getBuildings().values())
        {
            if (b.getBuildingLevel() > 0)
            {
                if (b.hasModule(BuildingModules.BED) && b.hasModule(WorkAtHomeBuildingModule.class))
                {
                    final WorkAtHomeBuildingModule module = b.getFirstModuleOccurance(WorkAtHomeBuildingModule.class);
                    newMaxCitizens += b.getAssignedCitizenSnapshot().size();
                    potentialMax += module.getModuleMax() - b.getAssignedCitizenSnapshot().size();
                }
                else if (b.hasModule(LivingBuildingModule.class))
                {
                    final LivingBuildingModule module = b.getFirstModuleOccurance(LivingBuildingModule.class);
                    if (HiringMode.LOCKED.equals(module.getHiringMode()))
                    {
                        newMaxCitizens += module.assignedCount();
                    }
                    else
                    {
                        newMaxCitizens += module.getModuleMax();
                    }
                }
            }
        }
        if (maxCitizens != newMaxCitizens || potentialMaxCitizens != potentialMax + newMaxCitizens)
        {
            setMaxCitizens(newMaxCitizens);
            setPotentialMaxCitizens(potentialMax + newMaxCitizens);
            colony.markDirty();
        }
    }

    /**
     * Spawn a brand new Citizen.
     */
    public void spawnOrCreateCitizen()
    {
        spawnOrCreateCitizen(null, colony.getWorld(), null);
    }

    @NotNull
    @Override
    public Map<Integer, ICivilianData> getCivilianDataMap()
    {
        return Collections.unmodifiableMap(citizens);
    }

    @Override
    public void markDirty()
    {
        colony.markDirty();
        isCitizensDirty = true;
    }

    @Override
    public ICitizenData getCivilian(final int citizenId)
    {
        return citizens.get(citizenId);
    }

    @Override
    public void clearDirty()
    {
        isCitizensDirty = false;
        citizens.values().forEach(ICitizenData::clearDirty);
    }

    @Override
    public List<ICitizenData> getCitizens()
    {
        return new ArrayList<>(getCitizenSnapshot());
    }

    @Override
    public List<ICitizenData> getCitizenSnapshot()
    {
        if (snapshot == null) snapshot = List.copyOf(citizens.values());
        return snapshot;
    }

    @Override
    public int getMaxCitizens()
    {
        return (int) Math.max(1, Math.min(maxCitizens, Math.min(maxCitizensFromResearch(), MineColonies.getConfig().getServer().maxCitizenPerColony.get())));
    }

    @Override
    public int getPotentialMaxCitizens()
    {
        return (int) Math.max(1, Math.min(potentialMaxCitizens, Math.min(maxCitizensFromResearch(), MineColonies.getConfig().getServer().maxCitizenPerColony.get())));
    }

    @Override
    public double maxCitizensFromResearch()
    {
        if (MinecoloniesAPIProxy.getInstance().getGlobalResearchTree().hasResearchEffect(CITIZEN_CAP))
        {
            final int max = Math.max(CitizenConstants.CITIZEN_LIMIT_DEFAULT, (int) colony.getResearchManager().getResearchEffects().getEffectStrength(CITIZEN_CAP));
            return Math.min(max, MineColonies.getConfig().getServer().maxCitizenPerColony.get());
        }
        else
        {
            return MineColonies.getConfig().getServer().maxCitizenPerColony.get();
        }
    }

    /**
     * Get the current amount of citizens, might be bigger then {@link #getMaxCitizens()}
     *
     * @return The current amount of citizens in the colony.
     */
    @Override
    public int getCurrentCitizenCount()
    {
        return citizens.size() + colony.getGraveManager().getGraves().size();
    }

    @Override
    public void setMaxCitizens(final int newMaxCitizens)
    {
        this.maxCitizens = newMaxCitizens;
    }

    @Override
    public void setPotentialMaxCitizens(final int newPotentialMax)
    {
        this.potentialMaxCitizens = newPotentialMax;
    }

    @Override
    public void injectModifier(final IHappinessModifier modifier)
    {
        for (final ICitizenData citizenData : citizens.values())
        {
            citizenData.getCitizenHappinessHandler().addModifier(modifier);
        }
    }

    @Override
    public void checkCitizensForHappiness()
    {
        for (final ICitizenData citizenData : citizens.values())
        {
            citizenData.getCitizenHappinessHandler().processDailyHappiness(citizenData);
        }
    }

    @Override
    public boolean tickCitizenData()
    {
        for (final ICitizenData iCitizenData : getCitizenSnapshot())
        {
            iCitizenData.update();
        }
        return false;
    }

    /**
     * Updates the citizen entities when needed and spawn the initial citizens on colony tick.
     *
     * @param colony the colony being ticked.
     */
    @Override
    public void onColonyTick(final IColony colony)
    {
        if (colony.hasTownHall())
        {
            for (final ICitizenData citizen : getCitizenSnapshot()) citizen.updateEntityIfNecessary();
        }

        //  Spawn initial Citizens
        if (colony.canMoveIn() && colony.hasTownHall() && citizens.size() < MineColonies.getConfig().getServer().initialCitizenAmount.get())
        {
            respawnInterval -= 500 + (SECONDS_A_MINUTE * colony.getBuildingManager().getTownHall().getBuildingLevel());

            if (respawnInterval <= 0)
            {
                respawnInterval = MineColonies.getConfig().getServer().citizenRespawnInterval.get() * TICKS_SECOND;
                int femaleCount = 0;
                for (final ICitizenData citizen : getCitizenSnapshot())
                {
                    femaleCount += citizen.isFemale() ? 1 : 0;
                }
                final ICitizenData newCitizen = createAndRegisterCivilianData();

                // For first citizen, give a random chance of male or female.
                if (citizens.size() == 1)
                {
                    newCitizen.setGenderAndGenerateName(random.nextBoolean());
                }
                // Otherwise, set the new colonist's gender to whatever gender is less common.
                // Use double division to avoid getting two male colonists in a row for the first set.
                else if (femaleCount < (citizens.size() - 1) / 2.0)
                {
                    newCitizen.setGenderAndGenerateName(true);
                }
                else
                {
                    newCitizen.setGenderAndGenerateName(false);
                }

                spawnOrCreateCivilian(newCitizen, colony.getWorld(), null, true);

                MinecraftForge.EVENT_BUS.post(new CitizenAddedEvent(newCitizen, CitizenAddedEvent.Source.INITIAL));

                colony.getEventDescriptionManager().addEventDescription(new CitizenSpawnedEvent(colony.getBuildingManager().getTownHall().getPosition(),
                      newCitizen.getName()));
            }
        }
    }

    @Override
    public void updateCitizenMourn(final ICitizenData data, final boolean mourn)
    {
        if (mourn)
        {
            MessageUtils.format(COM_MINECOLONIES_COREMOD_MOURN, colony.getName(), data.getName()).sendTo(colony).forManagers();
        }

        for (final ICitizenData citizen : getCitizenSnapshot())
        {
            if (mourn)
            {
                if (!(citizen.getJob() instanceof AbstractJobGuard) && !(citizen.getJob() instanceof JobUndertaker) && (citizen.isRelatedTo(data) || citizen.doesLiveWith(data)))
                {
                    citizen.getCitizenMournHandler().addDeceasedCitizen(data.getName());
                }
            }
            else
            {
                citizen.getCitizenMournHandler().removeDeceasedCitizen(data.getName());
                if (!citizen.getCitizenMournHandler().shouldMourn()) citizen.getCitizenMournHandler().setMourning(false);
            }
        }
    }

    @Override
    public ICitizenData getRandomCitizen()
    {
        final List<ICitizenData> members = getCitizenSnapshot();
        return members.isEmpty() ? null : members.get(random.nextInt(members.size()));
    }

    @Override
    public void updateCitizenSleep(final boolean sleep)
    {
        this.areCitizensSleeping = sleep;
    }

    @Override
    public void onCitizenSleep()
    {
        if (areCitizensSleeping) return;
        final ICitizenData awake = citizens.get(awakeCitizenId);
        if (awake != null && !awake.isAsleep() && !(awake.getJob() instanceof AbstractJobGuard<?>)) return;
        for (final ICitizenData data : getCitizenSnapshot())
        {
            if (!data.isAsleep() && !(data.getJob() instanceof AbstractJobGuard<?>))
            {
                awakeCitizenId = data.getId();
                return;
            }
        }
        areCitizensSleeping = true;
        MessageUtils.format(ALL_CITIZENS_ARE_SLEEPING).sendTo(colony).forAllPlayers();
    }

    @Override
    public void onWakeUp()
    {
        for (final ICitizenData citizenData : citizens.values())
        {
            if (citizenData.getCitizenMournHandler().isMourning())
            {
                citizenData.getCitizenMournHandler().clearDeceasedCitizen();
                citizenData.getCitizenMournHandler().setMourning(false);
            }
            else
            {
                if (citizenData.getCitizenMournHandler().shouldMourn())
                {
                    citizenData.getCitizenMournHandler().setMourning(true);
                }
            }
        }
    }

    @Override
    public void afterBuildingLoad()
    {
        calculateMaxCitizens();

        for(final ICitizenData data: citizens.values())
        {
            data.onBuildingLoad();
        }
    }
}
