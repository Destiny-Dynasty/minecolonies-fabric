package com.minecolonies.coremod.colony.buildings;

import net.minecraft.world.entity.Entity;
import com.minecolonies.coremod.util.TeleportHelper;
import com.minecolonies.api.util.WorldUtil;
import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.IColonyView;
import com.minecolonies.api.colony.buildings.IGuardBuilding;
import com.minecolonies.api.colony.buildings.modules.settings.ISettingKey;
import com.minecolonies.api.colony.requestsystem.location.ILocation;
import com.minecolonies.api.entity.ai.statemachine.AIOneTimeEventTarget;
import com.minecolonies.api.entity.ai.statemachine.states.AIWorkerState;
import com.minecolonies.api.entity.citizen.AbstractEntityCitizen;
import com.minecolonies.api.entity.pathfinding.PathResult;
import com.minecolonies.api.util.BlockPosUtil;
import com.minecolonies.api.util.ItemStackUtils;
import com.minecolonies.api.util.MessageUtils;
import com.minecolonies.api.util.constant.ToolType;
import com.minecolonies.coremod.colony.buildings.modules.settings.*;
import com.minecolonies.coremod.colony.buildings.views.AbstractBuildingView;
import com.minecolonies.coremod.colony.buildings.workerbuildings.BuildingMiner;
import com.minecolonies.coremod.colony.jobs.AbstractJobGuard;
import com.minecolonies.coremod.colony.requestsystem.locations.EntityLocation;
import com.minecolonies.coremod.colony.requestsystem.locations.StaticLocation;
import com.minecolonies.coremod.entity.pathfinding.Pathfinding;
import com.minecolonies.coremod.entity.pathfinding.pathjobs.PathJobRandomPos;
import com.minecolonies.coremod.items.ItemBannerRallyGuards;
import com.minecolonies.coremod.util.AttributeModifierUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Tuple;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.*;

import static com.minecolonies.api.research.util.ResearchConstants.ARCHER_USE_ARROWS;
import static com.minecolonies.api.research.util.ResearchConstants.TELESCOPE;
import static com.minecolonies.api.util.constant.CitizenConstants.GUARD_HEALTH_MOD_BUILDING_NAME;
import static com.minecolonies.api.util.constant.CitizenConstants.LOW_SATURATION;
import static com.minecolonies.api.util.constant.ToolLevelConstants.TOOL_LEVEL_WOOD_OR_GOLD;
import static com.minecolonies.api.util.constant.TranslationConstants.WARNING_RALLYING_POINT_OUT_OF_RANGE;
import static com.minecolonies.coremod.util.ServerUtils.getPlayerFromUUID;

/**
 * Abstract class for Guard huts.
 */
@SuppressWarnings({"squid:MaximumInheritanceDepth", "squid:S1448"})
public abstract class AbstractBuildingGuards extends AbstractBuilding implements IGuardBuilding
{
    /**
     * Settings.
     */
    public static final ISettingKey<BoolSetting>       RETREAT      =
      new SettingKey<>(BoolSetting.class, new ResourceLocation(com.minecolonies.api.util.constant.Constants.MOD_ID, "retreat"));
    public static final ISettingKey<BoolSetting>            HIRE_TRAINEE =
      new SettingKey<>(BoolSetting.class, new ResourceLocation(com.minecolonies.api.util.constant.Constants.MOD_ID, "hiretrainee"));
    public static final ISettingKey<GuardPatrolModeSetting> PATROL_MODE =
      new SettingKey<>(GuardPatrolModeSetting.class, new ResourceLocation(com.minecolonies.api.util.constant.Constants.MOD_ID, "patrolmode"));
    public static final ISettingKey<GuardFollowModeSetting> FOLLOW_MODE =
      new SettingKey<>(GuardFollowModeSetting.class, new ResourceLocation(com.minecolonies.api.util.constant.Constants.MOD_ID, "followmode"));
    public static final ISettingKey<GuardTaskSetting>       GUARD_TASK  =
      new SettingKey<>(GuardTaskSetting.class, new ResourceLocation(com.minecolonies.api.util.constant.Constants.MOD_ID, "guardtask"));


    //manual patroll. retreat, hire from training

    ////// --------------------------- NBTConstants --------------------------- \\\\\\
    private static final String NBT_JOB            = "guardType";
    private static final String NBT_PATROL_TARGETS = "patrol targets";
    private static final String NBT_TARGET         = "target";
    private static final String NBT_GUARD          = "guard";
    private static final String NBT_MINE_POS       = "minePos";
    private static final String NBT_PLAYER_UUID    = "playeruuid";

    ////// --------------------------- NBTConstants --------------------------- \\\\\\

    ////// --------------------------- GuardJob Enum --------------------------- \\\\\\

    /**
     * Base patrol range
     */
    private static final int PATROL_BASE_DIST = 50;

    /**
     * The Bonus Health for each building level
     */
    private static final int BONUS_HEALTH_PER_LEVEL = 2;

    /**
     * Vision range per building level.
     */
    private static final int VISION_RANGE_PER_LEVEL = 3;

    /**
     * Base Vision range per building level.
     */
    private static final int BASE_VISION_RANGE = 15;

    /**
     * The position at which the guard should guard at.
     */
    private BlockPos guardPos = this.getID();

    /**
     * The list of manual patrol targets.
     */
    protected List<BlockPos> patrolTargets = new ArrayList<>();

    /**
     * The UUID of the player the guard has been set to follow.
     */
    private UUID followPlayerUUID;

    /** The scroll applies to one tower order. Retain no player or guard object across logouts. */
    private long followUntil;
    private Set<UUID> summoned = Set.of();

    /**
     * The location the guard has been set to rally to.
     */
    private ILocation rallyLocation;

    /**
     * A temporary next patrol point, which gets consumed and used once
     */
    protected BlockPos tempNextPatrolPoint = null;

    /**
     * Pathing future for the next patrol target.
     */
    private PathResult pathResult;

    /**
     * The location of the assigned mine
     */
    private BlockPos minePos;

    /**
     * List of hostiles.
     */
    public static final String HOSTILE_LIST = "hostiles";

    /**
     * The abstract constructor of the building.
     *
     * @param c the colony
     * @param l the position
     */
    public AbstractBuildingGuards(@NotNull final IColony c, final BlockPos l)
    {
        super(c, l);

        keepX.put(itemStack -> ItemStackUtils.hasToolLevel(itemStack, ToolType.BOW, TOOL_LEVEL_WOOD_OR_GOLD, getMaxToolLevel()), new Tuple<>(1, true));
        keepX.put(itemStack -> !ItemStackUtils.isEmpty(itemStack) && ItemStackUtils.doesItemServeAsWeapon(itemStack), new Tuple<>(1, true));

        keepX.put(itemStack -> !ItemStackUtils.isEmpty(itemStack)
                                 && itemStack.getItem() instanceof ArmorItem
                                 && ((ArmorItem) itemStack.getItem()).getEquipmentSlot() == EquipmentSlot.CHEST, new Tuple<>(1, true));
        keepX.put(itemStack -> !ItemStackUtils.isEmpty(itemStack)
                                 && itemStack.getItem() instanceof ArmorItem
                                 && ((ArmorItem) itemStack.getItem()).getEquipmentSlot() == EquipmentSlot.HEAD, new Tuple<>(1, true));
        keepX.put(itemStack -> !ItemStackUtils.isEmpty(itemStack)
                                 && itemStack.getItem() instanceof ArmorItem
                                 && ((ArmorItem) itemStack.getItem()).getEquipmentSlot() == EquipmentSlot.LEGS, new Tuple<>(1, true));
        keepX.put(itemStack -> !ItemStackUtils.isEmpty(itemStack)
                                 && itemStack.getItem() instanceof ArmorItem
                                 && ((ArmorItem) itemStack.getItem()).getEquipmentSlot() == EquipmentSlot.FEET, new Tuple<>(1, true));

        keepX.put(itemStack -> {
            if (ItemStackUtils.isEmpty(itemStack) || !(itemStack.getItem() instanceof ArrowItem))
            {
                return false;
            }

            return getColony().getResearchManager().getResearchEffects().getEffectStrength(ARCHER_USE_ARROWS) > 0;
        }, new Tuple<>(128, true));
    }

    //// ---- NBT Overrides ---- \\\\

    /**
     * We use this to set possible health multipliers and give achievements.
     *
     * @param newLevel The new level.
     */
    @Override
    public void onUpgradeComplete(final int newLevel)
    {
        if (getAssignedCitizenSnapshot() != null)
        {
            for (final ICitizenData optCitizen : getAssignedCitizenSnapshot())
            {
                if (optCitizen.getEntity().isPresent())
                {
                    final AttributeModifier healthModBuildingHP = new AttributeModifier(GUARD_HEALTH_MOD_BUILDING_NAME, getBonusHealth(), AttributeModifier.Operation.ADDITION);
                    AttributeModifierUtils.addHealthModifier(optCitizen.getEntity().get(), healthModBuildingHP);
                }
            }
        }

        super.onUpgradeComplete(newLevel);
    }

    //// ---- NBT Overrides ---- \\\\

    //// ---- Overrides ---- \\\\

    @Override
    public void deserializeNBT(final CompoundTag compound)
    {
        super.deserializeNBT(compound);

        patrolTargets.clear();
        final ListTag wayPointTagList = compound.getList(NBT_PATROL_TARGETS, Tag.TAG_COMPOUND);
        for (int i = 0; i < wayPointTagList.size(); ++i)
        {
            final CompoundTag blockAtPos = wayPointTagList.getCompound(i);
            final BlockPos pos = BlockPosUtil.read(blockAtPos, NBT_TARGET);
            patrolTargets.add(pos);
        }

        guardPos = NbtUtils.readBlockPos(compound.getCompound(NBT_GUARD));
        if (compound.contains(NBT_MINE_POS))
        {
            minePos = NbtUtils.readBlockPos(compound.getCompound(NBT_MINE_POS));
        }

        followPlayerUUID = compound.hasUUID(NBT_PLAYER_UUID) ? compound.getUUID(NBT_PLAYER_UUID) : null;
        followUntil = compound.getLong("scrollFollowUntil");
        summoned = Set.of();
        if (followUntil > 0)
        {
            final Set<UUID> guards = new HashSet<>();
            for (final Tag tag : compound.getList("scrollGuards", Tag.TAG_INT_ARRAY))
            {
                if (((net.minecraft.nbt.IntArrayTag) tag).size() == 4) guards.add(NbtUtils.loadUUID(tag));
            }
            summoned = guards;
        }
    }

    @Override
    public CompoundTag serializeNBT()
    {
        final CompoundTag compound = super.serializeNBT();

        @NotNull final ListTag wayPointTagList = new ListTag();
        for (@NotNull final BlockPos pos : patrolTargets)
        {
            @NotNull final CompoundTag wayPointCompound = new CompoundTag();
            BlockPosUtil.write(wayPointCompound, NBT_TARGET, pos);

            wayPointTagList.add(wayPointCompound);
        }
        compound.put(NBT_PATROL_TARGETS, wayPointTagList);
        compound.put(NBT_GUARD, NbtUtils.writeBlockPos(guardPos));
        if (minePos != null)
        {
            compound.put(NBT_MINE_POS, NbtUtils.writeBlockPos(minePos));
        }

        if (followPlayerUUID != null)
        {
            compound.putUUID(NBT_PLAYER_UUID, followPlayerUUID);
            if (followUntil > 0)
            {
                compound.putLong("scrollFollowUntil", followUntil);
                final ListTag guards = new ListTag();
                for (final UUID guard : summoned) guards.add(NbtUtils.createUUID(guard));
                compound.put("scrollGuards", guards);
            }
        }

        return compound;
    }

    @Override
    public void serializeToView(@NotNull final FriendlyByteBuf buf)
    {
        super.serializeToView(buf);
        buf.writeInt(patrolTargets.size());

        for (final BlockPos pos : patrolTargets)
        {
            buf.writeBlockPos(pos);
        }

        final Set<ICitizenData> assigned = getAssignedCitizenSnapshot();
        buf.writeInt(assigned.size());
        for (final ICitizenData citizen : assigned)
        {
            buf.writeInt(citizen.getId());
        }

        if (minePos != null)
        {
            buf.writeBoolean(true);
            buf.writeBlockPos(minePos);
        }
        else
        {
            buf.writeBoolean(false);
        }
    }

    @Override
    public String getTask()
    {
        return this.getSetting(GUARD_TASK).getValue();
    }

    @Override
    @Nullable
    public Player getPlayerToFollowOrRally()
    {
        return rallyLocation != null && rallyLocation instanceof EntityLocation ? ((EntityLocation) rallyLocation).getPlayerEntity() : getPlayerFromUUID(followPlayerUUID, this.colony.getWorld());
    }

    /**
     * The guards which arrived at the patrol positions
     */
    private final Set<UUID> arrivedAtPatrol = new HashSet<>();

    /**
     * The last patrol position
     */
    private BlockPos lastPatrolPoint;

    /**
     * The patrol waiting for others timeout
     */
    private int patrolTimer = 0;

    @Override
    public void onColonyTick(final IColony colony)
    {
        super.onColonyTick(colony);
        checkTemporaryFollow();

        if (patrolTimer > 0 && getSetting(GUARD_TASK).getValue().equals(GuardTaskSetting.PATROL))
        {
            patrolTimer--;
            if (patrolTimer <= 0 && !getAssignedCitizenSnapshot().isEmpty())
            {
                // Next patrol point
                startPatrolNext();
            }
        }
    }

    @Override
    public boolean requiresManualTarget()
    {
        return false;
    }

    @Override
    public void arrivedAtPatrolPoint(final AbstractEntityCitizen guard)
    {
        // Start waiting timer for other guards
        if (arrivedAtPatrol.isEmpty())
        {
            patrolTimer = 1;
        }

        arrivedAtPatrol.add(guard.getUUID());

        if (getAssignedCitizenSnapshot().size() <= arrivedAtPatrol.size() || patrolTimer <= 0)
        {
            // Next patrol point
            startPatrolNext();
        }
    }

    /**
     * Set the patroll timer.
     * @param timer the timer to set.
     */
    public void setPatrolTimer(final int timer)
    {
        this.patrolTimer = timer;
    }

    /**
     * Starts the patrol to the next point
     */
    private void startPatrolNext()
    {
        final var assigned = getAssignedCitizenSnapshot();
        if (assigned.isEmpty())
        {
            clearPatrol();
            return;
        }
        getNextPatrolTarget(true);
        patrolTimer = 5;
        for (final ICitizenData data : assigned)
        {
            if (data.getEntity().isEmpty()) continue;
            final AbstractJobGuard<?> job = data.getJob(AbstractJobGuard.class);
            if (job != null && job.getWorkerAI() != null) job.getWorkerAI().setNextPatrolTarget(lastPatrolPoint);
        }
        arrivedAtPatrol.clear();
    }

    @Override
    @Nullable
    public BlockPos getNextPatrolTarget(final boolean newTarget)
    {
        if (!newTarget && lastPatrolPoint != null)
        {
            return lastPatrolPoint;
        }

        if (tempNextPatrolPoint != null)
        {
            lastPatrolPoint = tempNextPatrolPoint;
            tempNextPatrolPoint = null;
            return lastPatrolPoint;
        }

        if (lastPatrolPoint == null)
        {
            final var assigned = getAssignedCitizenSnapshot();
            if (assigned.isEmpty()) return getPosition();
            lastPatrolPoint = assigned.iterator().next().getLastPosition();
            return lastPatrolPoint;
        }

        if (!getSetting(PATROL_MODE).getValue().equals(GuardPatrolModeSetting.MANUAL) || patrolTargets == null || patrolTargets.isEmpty())
        {
            BlockPos pos = null;
            if (this.pathResult != null)
            {
                if (this.pathResult.isDone())
                {
                    if (pathResult.getPath() != null)
                    {
                        pos = this.pathResult.getPath().getTarget();
                    }
                    this.pathResult = null;
                }
            }
            else if (colony.getWorld().random.nextBoolean())
            {
                final PathJobRandomPos job = new PathJobRandomPos(colony.getWorld(), lastPatrolPoint, 20, 40, null);
                this.pathResult = job.getResult();
                Pathfinding.enqueue(job);
            }
            else
            {
                pos = colony.getBuildingManager().getRandomBuilding(b -> b.getBuildingLevel() >= 1);
            }

            if (pos != null)
            {
                if (BlockPosUtil.getDistance2D(pos, getPosition()) > getPatrolDistance())
                {
                    lastPatrolPoint = getPosition();
                    return lastPatrolPoint;
                }
                lastPatrolPoint = pos;
            }
            return lastPatrolPoint;
        }

        if (patrolTargets.contains(lastPatrolPoint))
        {
            int index = patrolTargets.indexOf(lastPatrolPoint) + 1;

            if (index >= patrolTargets.size())
            {
                index = 0;
            }

            lastPatrolPoint = patrolTargets.get(index);
            return lastPatrolPoint;
        }
        lastPatrolPoint = patrolTargets.get(0);
        return lastPatrolPoint;
    }

    @Override
    public int getPatrolDistance()
    {
        return PATROL_BASE_DIST + this.getBuildingLevel() * PATROL_DISTANCE;
    }

    @Override
    public void setTempNextPatrolPoint(final BlockPos pos)
    {
        tempNextPatrolPoint = pos;
    }

    /**
     * Return the position of the mine to guard
     *
     * @return the position of the mine
     */
    public BlockPos getMinePos()
    {
        return minePos;
    }

    /**
     * Set the position of the mine the guard is patrolling Check whether the given position is actually a mine
     *
     * @param pos the position of the mine
     */
    public void setMinePos(BlockPos pos)
    {
        if (pos == null)
        {
            this.minePos = null;
        }
        else if (colony.getBuildingManager().getBuilding(pos) instanceof BuildingMiner)
        {
            this.minePos = pos;
        }
    }

    @Override
    public boolean shallRetrieveOnLowHealth()
    {
        return getSetting(RETREAT).getValue();
    }

    @Override
    public boolean shallPatrolManually()
    {
        return getSetting(PATROL_MODE).getValue().equals(GuardPatrolModeSetting.MANUAL);
    }

    @Override
    public boolean isTightGrouping()
    {
        return getSetting(FOLLOW_MODE).getValue().equals(GuardFollowModeSetting.TIGHT);
    }

    @Override
    public BlockPos getGuardPos()
    {
        return guardPos;
    }

    @Override
    public void setGuardPos(final BlockPos guardPos)
    {
        this.guardPos = guardPos;
    }

    @Override
    public BlockPos getPositionToFollow()
    {
        Player followPlayer = getPlayerFromUUID(followPlayerUUID, this.colony.getWorld());
        if (getSetting(GUARD_TASK).getValue().equals(GuardTaskSetting.FOLLOW) && followPlayer != null && followPlayer.level().dimension() == this.colony.getDimension())
        {
            return followPlayer.blockPosition();
        }

        return this.getPosition();
    }

    @Override
    @Nullable
    public ILocation getRallyLocation()
    {
        if (rallyLocation == null)
        {
            return null;
        }

        boolean outOfRange = false;
        final IColony colonyAtPosition = IColonyManager.getInstance().getColonyByPosFromDim(rallyLocation.getDimension(), rallyLocation.getInDimensionLocation());
        if (colonyAtPosition == null || colonyAtPosition.getID() != colony.getID())
        {
            if (getColony().getResearchManager().getResearchEffects().getEffectStrength(TELESCOPE) <= 0 || BlockPosUtil.getDistance2D(rallyLocation.getInDimensionLocation(), colony.getCenter()) > 500)
            {
                outOfRange = true;
            }
        }

        if (rallyLocation instanceof EntityLocation)
        {
            final Player player = ((EntityLocation) rallyLocation).getPlayerEntity();
            if (player == null)
            {
                setRallyLocation(null);
                return null;
            }

            if (outOfRange)
            {
                MessageUtils.format(WARNING_RALLYING_POINT_OUT_OF_RANGE).sendTo(player);
                setRallyLocation(null);
                return null;
            }

            final int size = player.getInventory().getContainerSize();
            for (int i = 0; i < size; i++)
            {
                final ItemStack stack = player.getInventory().getItem(i);
                if (stack.getItem() instanceof ItemBannerRallyGuards)
                {
                    if (((ItemBannerRallyGuards) (stack.getItem())).isActiveForGuardTower(stack, this))
                    {
                        return rallyLocation;
                    }
                }
            }
            // Note: We do not reset the rallyLocation here.
            // So, if the player doesn't properly deactivate the banner, this will cause relatively minor lag.
            // But, in exchange, the player does not have to reactivate the banner so often, and it also works
            // if the user moves the banner around in the inventory.
            return null;
        }
        else if (rallyLocation instanceof StaticLocation)
        {
            if (outOfRange)
            {
                MessageUtils.format(WARNING_RALLYING_POINT_OUT_OF_RANGE).sendTo(colony.getImportantMessageEntityPlayers());
                setRallyLocation(null);
                return null;
            }
        }

        return rallyLocation;
    }

    @Override
    public void setRallyLocation(final ILocation location)
    {
        boolean reduceSaturation = false;
        if (rallyLocation != null && location == null)
        {
            reduceSaturation = true;
        }

        rallyLocation = location;

        for (final ICitizenData iCitizenData : getAssignedCitizenSnapshot())
        {
            if (reduceSaturation && iCitizenData.getSaturation() < LOW_SATURATION)
            {
                // In addition to the scaled saturation reduction during rallying, stopping a rally
                // will - if only LOW_SATURATION is left - set the saturation level to 0.
                iCitizenData.decreaseSaturation(LOW_SATURATION);
            }
        }
    }

    public void beginTemporaryFollow(final Player player, final Set<UUID> guards, final long until)
    {
        getSetting(GUARD_TASK).set(GuardTaskSetting.FOLLOW);
        setPlayerToFollow(player);
        followUntil = until;
        summoned = Set.copyOf(guards);
    }

    /** Checked by the tower and by remote guards when their tower is unloaded. */
    public boolean checkTemporaryFollow()
    {
        if (followUntil == 0 || colony.getWorld() == null) return false;
        final boolean following = GuardTaskSetting.FOLLOW.equals(getTask());
        if (following && colony.getWorld().getGameTime() < followUntil) return false;

        final Set<UUID> returning = summoned;
        followUntil = 0;
        summoned = Set.of();
        markDirty();
        if (!following) return false;
        followPlayerUUID = null;
        getSetting(GUARD_TASK).set(GuardTaskSetting.PATROL);
        final var world = colony.getWorld();
        final boolean homeLoaded = WorldUtil.isEntityBlockLoaded(world, getID());
        for (final ICitizenData data : getAssignedCitizenSnapshot())
        {
            final var guard = data.getEntity().orElse(null);
            if (guard == null || !guard.isAlive() || !returning.contains(guard.getUUID()) || guard.level() != world) continue;
            if (homeLoaded && TeleportHelper.teleportCitizen(guard, world, getID()))
            {
                data.setNextRespawnPosition(null);
            }
            else
            {
                data.setNextRespawnPosition(getID());
                guard.remove(Entity.RemovalReason.DISCARDED);
            }
        }
        return true;
    }

    private void clearPatrol()
    {
        if (pathResult != null) pathResult.cancel();
        pathResult = null;
        arrivedAtPatrol.clear();
        patrolTimer = 0;
    }

    @Override
    public void onDestroyed()
    {
        clearPatrol();
        super.onDestroyed();
    }

    @Override
    public void setPlayerToFollow(final Player player)
    {
        this.followPlayerUUID = player.getUUID();
        followUntil = 0;
        summoned = Set.of();
        clearPatrol();
        markDirty();

        for (final ICitizenData iCitizenData : getAssignedCitizenSnapshot())
        {
            final AbstractJobGuard<?> job = iCitizenData.getJob(AbstractJobGuard.class);
            if (job != null && job.getWorkerAI() != null)
            {
                job.getWorkerAI().registerTarget(new AIOneTimeEventTarget(AIWorkerState.PREPARING));
            }
        }
    }

    /**
     * Bonus guard hp per bulding level
     *
     * @return the bonus health.
     */
    public int getBonusHealth()
    {
        return getBuildingLevel() * BONUS_HEALTH_PER_LEVEL;
    }

    /**
     * Adds new patrolTargets.
     *
     * @param target the target to add
     */
    @Override
    public void addPatrolTargets(final BlockPos target)
    {
        this.patrolTargets.add(target);
        this.markDirty();
    }

    /**
     * Resets the patrolTargets list.
     */
    @Override
    public void resetPatrolTargets()
    {
        this.patrolTargets = new ArrayList<>();
        this.markDirty();
    }

    /**
     * Get the Vision bonus range for the building level
     *
     * @return an integer for the additional range.
     */
    @Override
    public int getBonusVision()
    {
        return BASE_VISION_RANGE + getBuildingLevel() * VISION_RANGE_PER_LEVEL;
    }

    /**
     * Populates the mobs list from the FabricRegistries.
     */
    @Override
    public void calculateMobs()
    {

    }

    /**
     * The client view for the Guard building.
     */
    public static class View extends AbstractBuildingView
    {
        /**
         * The list of manual patrol targets.
         */
        private List<BlockPos> patrolTargets = new ArrayList<>();

        @NotNull
        private final List<Integer> guards = new ArrayList<>();

        /**
         * Location of the assigned mine
         */
        private BlockPos minePos;

        /**
         * The client view constructor for the AbstractGuardBuilding.
         *
         * @param c the colony.
         * @param l the location.
         */
        public View(final IColonyView c, @NotNull final BlockPos l)
        {
            super(c, l);
        }

        /**
         * Getter for the list of residents.
         *
         * @return an unmodifiable list.
         */
        @NotNull
        public List<Integer> getGuards()
        {
            return Collections.unmodifiableList(guards);
        }

        @Override
        public void deserialize(@NotNull final FriendlyByteBuf buf)
        {
            super.deserialize(buf);

            final int targetSize = buf.readInt();
            patrolTargets = new ArrayList<>();

            for (int i = 0; i < targetSize; i++)
            {
                patrolTargets.add(buf.readBlockPos());
            }

            guards.clear();
            final int numResidents = buf.readInt();
            for (int i = 0; i < numResidents; ++i)
            {
                guards.add(buf.readInt());
            }

            if (buf.readBoolean())
            {
                minePos = buf.readBlockPos();
            }
            else
            {
                minePos = null;
            }
        }

        public List<BlockPos> getPatrolTargets()
        {
            return new ArrayList<>(patrolTargets);
        }

        /**
         * Return the position of the mine the guard is patrolling
         *
         * @return the position of the mine
         */
        public BlockPos getMinePos() { return minePos; }

        /**
         * Set the position of the mine the guard is patrolling
         *
         * @param pos the position of the mine
         */
        public void setMinePos(BlockPos pos) { this.minePos = pos; }
    }
}
