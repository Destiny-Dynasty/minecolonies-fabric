package com.minecolonies.coremod.colony.buildings;

import com.google.common.collect.ImmutableCollection;
import com.google.common.collect.ImmutableList;
import com.google.common.reflect.TypeToken;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.MinecoloniesAPIProxy;
import com.minecolonies.api.blocks.AbstractBlockHut;
import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.modules.*;
import com.minecolonies.api.colony.buildings.modules.settings.ISetting;
import com.minecolonies.api.colony.buildings.modules.settings.ISettingKey;
import com.minecolonies.api.colony.buildings.registry.BuildingEntry;
import com.minecolonies.api.colony.interactionhandling.ChatPriority;
import com.minecolonies.api.colony.jobs.registry.JobEntry;
import com.minecolonies.api.colony.modules.ModuleContainerUtils;
import com.minecolonies.api.colony.requestsystem.StandardFactoryController;
import com.minecolonies.api.colony.requestsystem.data.IRequestSystemBuildingDataStore;
import com.minecolonies.api.colony.requestsystem.location.ILocation;
import com.minecolonies.api.colony.requestsystem.manager.IRequestManager;
import com.minecolonies.api.colony.requestsystem.request.IRequest;
import com.minecolonies.api.colony.requestsystem.request.RequestState;
import com.minecolonies.api.colony.requestsystem.requestable.IDeliverable;
import com.minecolonies.api.colony.requestsystem.requestable.IRequestable;
import com.minecolonies.api.colony.requestsystem.requestable.deliveryman.Pickup;
import com.minecolonies.api.colony.requestsystem.requester.IRequester;
import com.minecolonies.api.colony.requestsystem.resolver.IRequestResolver;
import com.minecolonies.api.colony.requestsystem.resolver.player.IPlayerRequestResolver;
import com.minecolonies.api.colony.requestsystem.resolver.retrying.IRetryingRequestResolver;
import com.minecolonies.api.colony.requestsystem.token.IToken;
import com.minecolonies.api.colony.workorders.IWorkOrder;
import com.minecolonies.api.colony.workorders.WorkOrderType;
import com.minecolonies.api.crafting.IRecipeStorage;
import com.minecolonies.api.crafting.ItemStorage;
import com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding;
import com.minecolonies.api.tileentities.MinecoloniesTileEntities;
import com.minecolonies.api.tileentities.TileEntityColonyBuilding;
import com.minecolonies.api.util.*;
import com.minecolonies.api.util.constant.Constants;
import com.minecolonies.api.util.constant.TypeConstants;
import com.minecolonies.api.util.constant.translation.RequestSystemTranslationConstants;
import com.minecolonies.coremod.colony.Colony;
import com.minecolonies.coremod.colony.buildings.modules.AbstractAssignedCitizenModule;
import com.minecolonies.coremod.colony.buildings.modules.settings.BoolSetting;
import com.minecolonies.coremod.colony.buildings.modules.settings.SettingKey;
import com.minecolonies.coremod.colony.interactionhandling.RequestBasedInteraction;
import com.minecolonies.coremod.colony.jobs.AbstractJobCrafter;
import com.minecolonies.coremod.colony.requestsystem.management.IStandardRequestManager;
import com.minecolonies.coremod.colony.requestsystem.requesters.BuildingBasedRequester;
import com.minecolonies.coremod.colony.requestsystem.requests.StandardRequests;
import com.minecolonies.coremod.colony.requestsystem.resolvers.BuildingRequestResolver;
import com.minecolonies.coremod.colony.workorders.WorkOrderBuilding;
import com.minecolonies.coremod.entity.ai.citizen.builder.ConstructionTapeHelper;
import com.minecolonies.coremod.entity.ai.citizen.deliveryman.EntityAIWorkDeliveryman;
import com.minecolonies.coremod.util.ChunkDataHelper;
import com.minecolonies.coremod.util.ColonyUtils;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Tuple;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AirBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import com.minecolonies.fabric.capability.ForgeCapabilities;
import com.minecolonies.fabric.util.LazyOptional;
import com.minecolonies.fabric.inventory.IItemHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.function.IntSupplier;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import static com.minecolonies.api.colony.requestsystem.requestable.deliveryman.AbstractDeliverymanRequestable.getPlayerActionPriority;
import static com.minecolonies.api.colony.requestsystem.requestable.deliveryman.AbstractDeliverymanRequestable.getMaxBuildingPriority;
import static com.minecolonies.api.util.constant.BuildingConstants.CONST_DEFAULT_MAX_BUILDING_LEVEL;
import static com.minecolonies.api.util.constant.BuildingConstants.NO_WORK_ORDER;
import static com.minecolonies.api.util.constant.Constants.MOD_ID;
import static com.minecolonies.api.util.constant.NbtTagConstants.*;
import static com.minecolonies.api.util.constant.Suppression.GENERIC_WILDCARD;
import static com.minecolonies.api.util.constant.Suppression.UNCHECKED;
import static com.minecolonies.api.util.constant.TranslationConstants.*;

/**
 * Base building class, has all the foundation for what a building stores and does.
 * <p>
 * We suppress the warning which warns you about referencing child classes in the parent because that's how we register the instances of the childClasses to their views and
 * blocks.
 */
@SuppressWarnings({"squid:S2390", "PMD.ExcessiveClassLength"})
public abstract class AbstractBuilding extends AbstractBuildingContainer
{
    /**
     * Breeding setting.
     */
    public static final ISettingKey<BoolSetting> BREEDING = new SettingKey<>(BoolSetting.class, new ResourceLocation(MOD_ID, "breeding"));

    /**
     * Feeding setting.
     */
    public static final ISettingKey<BoolSetting> FEEDING = new SettingKey<>(BoolSetting.class, new ResourceLocation(MOD_ID, "feeding"));

    public static final ISettingKey<BoolSetting> USE_SHEARS = new SettingKey<>(BoolSetting.class, new ResourceLocation(Constants.MOD_ID, "useshears"));

    /**
     * The data store id for request system related data.
     */
    private IToken<?> rsDataStoreToken;

    /**
     * The ID of the building. Needed in the request system to identify it.
     */
    private IRequester requester;

    /**
     * If the building has been built already.
     */
    private boolean isBuilt = false;

    /**
     * The custom name of the building, empty by default.
     */
    private String customName = "";

    /**
     * Whether a guard building is near
     */
    private boolean guardBuildingNear = false;

    /**
     * Whether we need to recheck if a guard building is near
     */
    private boolean recheckGuardBuildingNear = true;

    /**
     * Made to check if the building has to update the server/client.
     */
    private boolean dirty = false;

    /** Slot callbacks must not complete a request in the middle of a player transfer. */
    private int transferDepth;

    /** Normal production pickups share a fixed window; later deposits must not postpone it. */
    private static final int PICKUP_BATCH_TICKS = 20 * 20;
    private static final String TAG_PENDING_PICKUP = "pendingPickupBatch";
    private int pendingPickupPriority = -1;
    private long pendingPickupDue;

    /**
     * Set of building modules this building has.
     */
    private final ModuleContainerUtils.Index<IBuildingModule> moduleIndex = new ModuleContainerUtils.Index<>();
    private Set<ICitizenData> assignedSnapshot;
    protected List<IBuildingModule>                  modules    = new ArrayList<>();
    protected Int2ObjectOpenHashMap<IBuildingModule> modulesMap = new Int2ObjectOpenHashMap<>();

    /**
     * Constructor for a AbstractBuilding.
     *
     * @param colony Colony the building belongs to.
     * @param pos    Location of the building (it's Hut Block).
     */
    protected AbstractBuilding(@NotNull final IColony colony, final BlockPos pos)
    {
        super(pos, colony);

        this.requester = StandardFactoryController.getInstance().getNewInstance(TypeToken.of(BuildingBasedRequester.class), this);
        setupRsDataStore();
    }

    @Override
    public boolean hasModule(final Class<? extends IBuildingModule> clazz)
    {
        return !getModuleSnapshot(clazz).isEmpty();
    }

    @Override
    public boolean hasModule(final BuildingEntry.ModuleProducer producer)
    {
        return modulesMap.containsKey(producer.getRuntimeID());
    }

    @NotNull
    @Override
    public <T extends IBuildingModule> T getFirstModuleOccurance(final Class<T> clazz)
    {
        final List<T> matches = getModuleSnapshot(clazz);
        if (!matches.isEmpty()) return matches.get(0);
        throw new IllegalStateException("Missing module " + clazz.getName() + " in " + getBuildingType().getTranslationKey() + " at " + getID().toShortString());
    }

    @NotNull
    @Override
    public <T extends IBuildingModule> T getModuleMatching(final Class<T> clazz, final Predicate<? super T> modulePredicate)
    {
        final List<T> matches = getModuleSnapshot(clazz);
        for (int i = 0; i < matches.size(); ++i)
        {
            final T module = matches.get(i);
            if (modulePredicate.test(module)) return module;
        }
        throw new IllegalStateException("No matching " + clazz.getName() + " in " + getBuildingType().getTranslationKey() + " at " + getID().toShortString());
    }

    @Override
    public <M extends IBuildingModule, V extends IBuildingModuleView> M getModule(final BuildingEntry.ModuleProducer<M,V> producer)
    {
        return (M) modulesMap.get(producer.getRuntimeID());
    }

    @Override
    public IBuildingModule getModule(final int id)
    {
        return modulesMap.get(id);
    }

    @NotNull
    @Override
    public <T extends IBuildingModule> List<T> getModulesByType(final Class<T> clazz)
    {
        return new ArrayList<>(getModuleSnapshot(clazz));
    }

    @Override
    public <T extends IBuildingModule> List<T> getModuleSnapshot(final Class<T> type)
    {
        return moduleIndex.snapshot(modules, type);
    }

    @Override
    public void registerModule(@NotNull final IBuildingModule module)
    {
        if (modulesMap.containsKey(module.getProducer().getRuntimeID()))
        {
            Log.getLogger().error("Trying to register same module twice!"+module.getProducer().key, new RuntimeException());
            return;
        }
        modulesMap.put(module.getProducer().getRuntimeID(),module);
        this.modules.add(module);
        moduleIndex.invalidate();
        onAssignmentsChanged();
    }

    /**
     * Getter for the custom name of a building.
     *
     * @return the custom name.
     */
    @Override
    @NotNull
    public String getCustomName()
    {
        return this.customName;
    }

    /**
     * Getter for the custom name of a building.
     * Returns either the custom name (if any) or the translation key.
     *
     * @return the custom name or the schematic name.
     */
    @Override
    @NotNull
    public String getBuildingDisplayName()
    {
        if (customName.isEmpty())
        {
            return getBuildingType().getTranslationKey();
        }
        return this.customName;
    }

    /**
     * Executed when a new day start.
     */
    @Override
    public void onWakeUp()
    {
        getModuleSnapshot(IBuildingEventsModule.class).forEach(IBuildingEventsModule::onWakeUp);
    }

    /**
     * Executed every time when citizen finish inventory cleanup called after citizen got paused. Use for cleaning a state only.
     */
    @Override
    public void onCleanUp(final ICitizenData citizen)
    {
        /*
         * Buildings override this if required.
         */
    }

    /**
     * Executed when RestartCitizenMessage is called and worker is paused. Use for reseting, onCleanUp is called before this
     */
    @Override
    public void onRestart(final ICitizenData citizen)
    {
        // Unpause citizen
        citizen.setPaused(false);
        /*
         * Buildings override this if required.
         */
    }

    @Override
    public void onPlayerEnterBuilding(final Player player)
    {
        getModuleSnapshot(IBuildingEventsModule.class).forEach(module -> module.onPlayerEnterBuilding(player));
    }

    @Override
    public void onPlayerEnterNearby(final Player player)
    {
        if (getBuildingLevel() == 0 || getSchematicName() == null || getSchematicName().isEmpty())
        {
            return;
        }

        if (isInBuilding(player.blockPosition()))
        {
            onPlayerEnterBuilding(player);
        }
    }

    /**
     * On setting down the building.
     */
    @Override
    public void onPlacement()
    {
        if (getBuildingLevel() == 0)
        {
            ChunkDataHelper.claimBuildingChunks(colony, true, getPosition(), getClaimRadius(getBuildingLevel()), getCorners());
        }
    }

    /**
     * Checks if a block matches the current object.
     *
     * @param block Block you want to know whether it matches this class or not.
     * @return True if the block matches this class, otherwise false.
     */
    @Override
    public boolean isMatchingBlock(@NotNull final Block block)
    {
        return this.getBuildingType().getBuildingBlock() == block;
    }

    @Override
    public void deserializeNBT(final CompoundTag compound)
    {
        super.deserializeNBT(compound);
        loadRequestSystemFromNBT(compound);
        pendingPickupPriority = -1;
        if (getPickUpPriority() > 0 && compound.contains(TAG_PENDING_PICKUP, Tag.TAG_COMPOUND))
        {
            final CompoundTag pending = compound.getCompound(TAG_PENDING_PICKUP);
            final int priority = pending.getInt("priority");
            if (priority > 0 && priority < getMaxBuildingPriority(true) && pending.contains("due", Tag.TAG_LONG))
            {
                pendingPickupPriority = priority;
                pendingPickupDue = pending.getLong("due");
            }
        }
        if (compound.contains(TAG_IS_BUILT))
        {
            isBuilt = compound.getBoolean(TAG_IS_BUILT);
        }
        else if (getBuildingLevel() > 0)
        {
            isBuilt = true;
        }
        if (compound.contains(TAG_CUSTOM_NAME))
        {
            this.customName = compound.getString(TAG_CUSTOM_NAME);
        }

        if (compound.contains(TAG_BUILDING_MODULES))
        {
            for (IPersistentModule module : getModuleSnapshot(IPersistentModule.class))
            {
                if (compound.getCompound(TAG_BUILDING_MODULES).contains(module.getProducer().key))
                {
                    module.deserializeNBT(compound.getCompound(TAG_BUILDING_MODULES).getCompound(module.getProducer().key));
                }
                else
                {
                    module.deserializeNBT(compound);
                }
            }
        }
        else
        {
            getModuleSnapshot(IPersistentModule.class).forEach(module -> module.deserializeNBT(compound));
        }
    }

    @Override
    public CompoundTag serializeNBT()
    {
        final CompoundTag compound = super.serializeNBT();
        final ListTag list = new ListTag();
        for (final IRequestResolver<?> requestResolver : getResolvers())
        {
            list.add(StandardFactoryController.getInstance().serialize(requestResolver.getId()));
        }
        compound.put(TAG_RESOLVER, list);
        compound.putString(TAG_BUILDING_TYPE, this.getBuildingType().getRegistryName().toString());
        writeRequestSystemToNBT(compound);
        compound.putBoolean(TAG_IS_BUILT, isBuilt);
        if (pendingPickupPriority >= 0)
        {
            final CompoundTag pending = new CompoundTag();
            pending.putInt("priority", pendingPickupPriority);
            pending.putLong("due", pendingPickupDue);
            compound.put(TAG_PENDING_PICKUP, pending);
        }
        compound.putString(TAG_CUSTOM_NAME, customName);

        CompoundTag modules = new CompoundTag();
        for (IPersistentModule module : getModuleSnapshot(IPersistentModule.class))
        {
            final CompoundTag tag = new CompoundTag();
            module.serializeNBT(tag);
            modules.put(module.getProducer().key, tag);
        }

        compound.put(TAG_BUILDING_MODULES, modules);
        return compound;
    }

    /**
     * Destroys the block. Calls {@link #onDestroyed()}.
     */
    @Override
    public final void destroy()
    {
        onDestroyed();
        colony.getBuildingManager().removeBuilding(this, colony.getPackageManager().getCloseSubscribers());
        colony.getRequestManager().getDataStoreManager().remove(this.rsDataStoreToken);

        for (final BlockPos childpos : getChildren())
        {
            final IBuilding building = colony.getBuildingManager().getBuilding(childpos);
            if (building != null)
            {
                building.destroy();
            }
        }
    }

    @Override
    public void onDestroyed()
    {
        final AbstractTileEntityColonyBuilding tileEntityNew = this.getTileEntity();
        final Level world = colony.getWorld();
        final Block block = world.getBlockState(this.getPosition()).getBlock();

        if (tileEntityNew != null)
        {
            InventoryUtils.dropItemHandler(tileEntityNew.getInventory(),
              world,
              tileEntityNew.getPosition().getX(),
              tileEntityNew.getPosition().getY(),
              tileEntityNew.getPosition().getZ());
            world.updateNeighbourForOutputSignal(this.getPosition(), block);
        }

        ChunkDataHelper.claimBuildingChunks(colony, false, this.getID(), getClaimRadius(getBuildingLevel()), getCorners());
        ConstructionTapeHelper.removeConstructionTape(getCorners(), world);

        getModuleSnapshot(IBuildingEventsModule.class).forEach(IBuildingEventsModule::onDestroyed);
    }

    /**
     * Adds work orders to the {@link Colony#getWorkManager()}.
     *
     * @param type    what to do with the work order
     * @param builder the assigned builder.
     */
    protected void requestWorkOrder(WorkOrderType type, final BlockPos builder)
    {
        for (@NotNull final WorkOrderBuilding o : colony.getWorkManager().getWorkOrdersOfType(WorkOrderBuilding.class))
        {
            if (o.getLocation().equals(getID()))
            {
                return;
            }
        }

        WorkOrderBuilding workOrder = WorkOrderBuilding.create(type, this);
        if (type == WorkOrderType.REMOVE && !canDeconstruct())
        {
            MessageUtils.format(BUILDER_CANNOT_DECONSTRUCT).sendTo(colony).forAllPlayers();
            return;
        }


        if (type != WorkOrderType.REMOVE &&
              !canBeBuiltByBuilder(workOrder.getTargetLevel()) &&
              !workOrder.canBeResolved(colony, workOrder.getTargetLevel()))
        {
            MessageUtils.format(BUILDER_NECESSARY, Integer.toString(workOrder.getTargetLevel())).sendTo(colony).forAllPlayers();
            return;
        }

        if (workOrder.tooFarFromAnyBuilder(colony, workOrder.getTargetLevel()) &&
              builder.equals(BlockPos.ZERO))
        {
            MessageUtils.format(BUILDER_TOO_FAR_AWAY).sendTo(colony).forAllPlayers();
            return;
        }

        final int max = colony.getWorld().getMaxBuildHeight();
        if (getCorners().getA().getY() >= max || getCorners().getB().getY() >= max)
        {
            MessageUtils.format(BUILDER_BUILDING_TOO_HIGH).sendTo(colony).forAllPlayers();
            return;
        }
        else if (getPosition().getY() <= colony.getWorld().getMinBuildHeight())
        {
            MessageUtils.format(BUILDER_BUILDING_TOO_LOW).sendTo(colony).forAllPlayers();
            return;
        }

        if (!builder.equals(BlockPos.ZERO))
        {
            final IBuilding building = colony.getBuildingManager().getBuilding(builder);
            if (building instanceof AbstractBuildingStructureBuilder &&
                  (building.getBuildingLevel() >= workOrder.getTargetLevel() || canBeBuiltByBuilder(workOrder.getTargetLevel())))
            {
                workOrder.setClaimedBy(builder);
            }
            else
            {
                MessageUtils.format(BUILDER_NECESSARY, Integer.toString(workOrder.getTargetLevel())).sendTo(colony).forAllPlayers();
                return;
            }
        }

        colony.getWorkManager().addWorkOrder(workOrder, false);
        if (workOrder.getID() != 0)
        {
            colony.getProgressManager().progressWorkOrderPlacement(workOrder);
            MessageUtils.format(WORK_ORDER_CREATED,
                workOrder.getDisplayName(),
                colony.getName(),
                workOrder.getLocation().getX(),
                workOrder.getLocation().getY(),
                workOrder.getLocation().getZ())
              .sendTo(colony).forAllPlayers();
        }
        markDirty();
    }

    /**
     * Check if this particular building can be deconstructed.
     *
     * @return true if so.
     */
    public boolean canDeconstruct()
    {
        return true;
    }

    /**
     * Method to define if a builder can build this although the builder is not level 1 yet.
     *
     * @return true if so.
     */
    @Override
    public boolean canBeBuiltByBuilder(final int newLevel)
    {
        return false;
    }

    @Override
    public final void markDirty()
    {
        dirty = true;
        if (colony != null)
        {
            colony.getBuildingManager().markBuildingsDirty();
        }
    }

    @Override
    public final boolean isDirty()
    {
        for (final IBuildingModule module : modules)
        {
            if (module.checkDirty())
            {
                return true;
            }
        }
        return dirty;
    }

    @Override
    public final void clearDirty()
    {
        dirty = false;
        for (final IBuildingModule module : modules)
        {
            module.clearDirty();
        }
    }

    @Override
    public void processOfflineTime(final long time)
    {
        // Do nothing.
    }

    /**
     * Checks if this building have a work order.
     *
     * @return true if the building is building, upgrading or repairing.
     */
    @Override
    public boolean hasWorkOrder()
    {
        return getCurrentWorkOrderLevel() != NO_WORK_ORDER;
    }

    /**
     * Get the current level of the work order.
     *
     * @return NO_WORK_ORDER if not current work otherwise the level requested.
     */
    private int getCurrentWorkOrderLevel()
    {
        return colony.getWorkManager().getWorkOrdersOfType(WorkOrderBuilding.class)
          .stream()
          .filter(f -> f.getLocation().equals(getID()))
          .map(IWorkOrder::getTargetLevel)
          .findFirst()
          .orElse(NO_WORK_ORDER);
    }

    /**
     * Remove the work order for the building.
     * <p>
     * Remove either the upgrade or repair work order
     */
    @Override
    public void removeWorkOrder()
    {
        for (@NotNull final WorkOrderBuilding o : colony.getWorkManager().getWorkOrdersOfType(WorkOrderBuilding.class))
        {
            if (o.getLocation().equals(getID()))
            {
                colony.getWorkManager().removeWorkOrder(o.getID());
                markDirty();

                final BlockPos buildingPos = o.getClaimedBy();
                final IBuilding building = colony.getBuildingManager().getBuilding(buildingPos);
                if (building != null)
                {
                    for (final AbstractAssignedCitizenModule module : building.getModuleSnapshot(AbstractAssignedCitizenModule.class))
                    {
                        for (final ICitizenData citizen : module.getAssignmentSnapshot())
                        {
                            building.cancelAllRequestsOfCitizen(citizen);
                        }
                    }
                }
                return;
            }
        }
    }

    @Override
    public Set<ICitizenData> getAllAssignedCitizen()
    {
        return new HashSet<>(getAssignedCitizenSnapshot());
    }

    @Override
    public void onAssignmentsChanged()
    {
        assignedSnapshot = null;
    }

    @Override
    public Set<ICitizenData> getAssignedCitizenSnapshot()
    {
        if (assignedSnapshot == null)
        {
            final Set<ICitizenData> citizens = new LinkedHashSet<>();
            for (final AbstractAssignedCitizenModule module : getModuleSnapshot(AbstractAssignedCitizenModule.class))
            {
                citizens.addAll(module.getAssignmentSnapshot());
            }
            assignedSnapshot = citizens.isEmpty() ? Set.of() : Collections.unmodifiableSet(citizens);
        }
        return assignedSnapshot;
    }

    /**
     * Method to calculate the radius to be claimed by this building depending on the level.
     *
     * @param newLevel the new level of the building.
     * @return the radius.
     */
    @Override
    public int getClaimRadius(final int newLevel)
    {
        switch (newLevel)
        {
            case 1:
            case 2:
            case 3:
                return 1;
            case 4:
            case 5:
                return 2;
            default:
                return 0;
        }
    }

    /**
     * Serializes to view.
     *
     * @param buf FriendlyByteBuf to write to.
     */
    @Override
    public void serializeToView(@NotNull final FriendlyByteBuf buf)
    {
        buf.writeUtf(this.getBuildingType().getRegistryName().toString());
        buf.writeInt(getBuildingLevel());
        buf.writeInt(getMaxBuildingLevel());
        buf.writeInt(getPickUpPriority());
        buf.writeInt(getCurrentWorkOrderLevel());
        buf.writeUtf(getStructurePack());
        buf.writeUtf(getBlueprintPath());
        buf.writeBlockPos(getParent());
        buf.writeUtf(this.customName);

        buf.writeInt(getRotation());
        buf.writeBoolean(isMirrored());
        buf.writeInt(getClaimRadius(getBuildingLevel()));

        final CompoundTag requestSystemCompound = new CompoundTag();
        writeRequestSystemToNBT(requestSystemCompound);

        final ImmutableCollection<IRequestResolver<?>> resolvers = getResolvers();
        buf.writeInt(resolvers.size());
        for (final IRequestResolver<?> resolver : resolvers)
        {
            buf.writeNbt(StandardFactoryController.getInstance().serialize(resolver.getId()));
        }
        buf.writeNbt(StandardFactoryController.getInstance().serialize(getId()));
        buf.writeInt(containerList.size());
        for (BlockPos blockPos : containerList)
        {
            buf.writeBlockPos(blockPos);
        }
        buf.writeNbt(requestSystemCompound);

        buf.writeBoolean(isDeconstructed());

        final List<IBuildingModule> syncedModules = new ArrayList<>();
        for(final IBuildingModule module:modules)
        {
            if (module.getProducer().hasView())
            {
                syncedModules.add(module);
            }
        }

        buf.writeInt(syncedModules.size());
        for (final IBuildingModule module: syncedModules)
        {
            buf.writeInt(module.getProducer().getRuntimeID());
            module.serializeToView(buf);
        }
    }

    /**
     * Regularly tick this building and check if we  got the minimum stock(like once a minute is still fine) - If not: Check if there is a request for this already. -- If not:
     * Create a request. - If so: Check if there is a request for this still. -- If so: cancel it.
     */
    @Override
    public void onColonyTick(final IColony colony)
    {
        getModuleSnapshot(ITickingModule.class).forEach(module -> module.onColonyTick(colony));
        if (pendingPickupPriority >= 0 && colony.getWorld() != null
              && colony.getWorld().getGameTime() >= pendingPickupDue)
        {
            final int priority = pendingPickupPriority;
            pendingPickupPriority = -1;
            markDirty();
            // Recheck at dispatch: cooking/crafting may have consumed the surplus meanwhile.
            if (getOpenRequestsByRequestableType().getOrDefault(TypeConstants.PICKUP, Collections.emptyList()).isEmpty()
                  && hasPickupSurplus())
            {
                createRequest(new Pickup(priority), true);
            }
        }
    }

    /**
     * If an incoming request is a minimum stock request.
     *
     * @param request the request to check.
     * @return true if so.
     */
    public boolean isMinimumStockRequest(final IRequest<? extends IDeliverable> request)
    {
        for (final IMinimumStockModule module : getModuleSnapshot(IMinimumStockModule.class))
        {
            if (module.isMinimumStockRequest(request))
            {
                return true;
            }
        }
        return false;
    }

    /**
     * Set the custom building name of the building.
     *
     * @param name the name to set.
     */
    @Override
    public void setCustomBuildingName(final String name)
    {
        this.customName = name;
        this.markDirty();

        this.colony.getWorkManager().getWorkOrders().values().stream()
          .filter(f -> f instanceof WorkOrderBuilding)
          .map(m -> (WorkOrderBuilding) m)
          .filter(f -> f.getLocation().equals(this.getID()) || this.getChildren().contains(f.getLocation()))
          .forEach(f -> {
              IBuilding building = this.colony.getBuildingManager().getBuilding(f.getLocation());
              if (building != null)
              {
                  f.setCustomName(building);
                  this.colony.getWorkManager().setDirty(true);
              }
          });
    }

    /**
     * Check if the building should be gathered by the dman.
     *
     * @return true if so.
     */
    @Override
    public boolean canBeGathered()
    {
        return true;
    }

    /**
     * Requests an upgrade for the current building.
     *
     * @param player  the requesting player.
     * @param builder the assigned builder.
     */
    @Override
    public void requestUpgrade(final Player player, final BlockPos builder)
    {
        final ResourceLocation hutResearch = colony.getResearchManager().getResearchEffectIdFrom(this.getBuildingType().getBuildingBlock());

        if (MinecoloniesAPIProxy.getInstance().getGlobalResearchTree().hasResearchEffect(hutResearch) &&
              colony.getResearchManager().getResearchEffects().getEffectStrength(hutResearch) < 1)
        {
            MessageUtils.format(WARNING_BUILDING_REQUIRES_RESEARCH_UNLOCK).sendTo(player);
            return;
        }
        if (MinecoloniesAPIProxy.getInstance().getGlobalResearchTree().hasResearchEffect(hutResearch) &&
              (colony.getResearchManager().getResearchEffects().getEffectStrength(hutResearch) <= getBuildingLevel()))
        {
            MessageUtils.format(WARNING_BUILDING_REQUIRES_RESEARCH_UPGRADE).sendTo(player);
            return;
        }

        final IBuilding parentBuilding = colony.getBuildingManager().getBuilding(getParent());

        if (getBuildingLevel() == 0 && (parentBuilding == null || parentBuilding.getBuildingLevel() > 0))
        {
            requestWorkOrder(WorkOrderType.BUILD, builder);
        }
        else if (getBuildingLevel() < getMaxBuildingLevel() && (parentBuilding == null || getBuildingLevel() < parentBuilding.getBuildingLevel() || parentBuilding.getBuildingLevel() >= parentBuilding.getMaxBuildingLevel()))
        {
            requestWorkOrder(WorkOrderType.UPGRADE, builder);
        }
        else
        {
            MessageUtils.format(WARNING_NO_UPGRADE).sendTo(player);
        }
    }

    @Override
    public void requestRemoval(final Player player, final BlockPos builder)
    {
        if (this.isDeconstructed())
        {
            pickUp(player);
        }
        else
        {
            requestWorkOrder(WorkOrderType.REMOVE, builder);
        }
    }

    @Override
    public void pickUp(final Player player)
    {
        if (hasParent())
        {
            MessageUtils.format(WARNING_BUILDING_PICKUP_DENIED).sendTo(player);
            return;
        }

        final ItemStack stack = new ItemStack(colony.getWorld().getBlockState(getPosition()).getBlock(), 1);
        final CompoundTag compoundNBT = new CompoundTag();
        compoundNBT.putInt(TAG_COLONY_ID, this.getColony().getID());
        compoundNBT.putInt(TAG_OTHER_LEVEL, this.getBuildingLevel());
        stack.setTag(compoundNBT);
        if (InventoryUtils.addItemStackToProvider(player, stack))
        {
            this.destroy();
            colony.getWorld().destroyBlock(this.getPosition(), false);
        }
        else
        {
            MessageUtils.format(WARNING_BUILDING_PICKUP_PLAYER_INVENTORY_FULL).sendTo(player);
        }
    }

    /**
     * Requests a repair for the current building.
     *
     * @param builder the assigned builder.
     */
    @Override
    public void requestRepair(final BlockPos builder)
    {
        if (getBuildingLevel() > 0)
        {
            requestWorkOrder(WorkOrderType.REPAIR, builder);
        }
    }

    /**
     * Check if the building was built already.
     *
     * @return true if so.
     */
    @Override
    public boolean isBuilt()
    {
        return isBuilt;
    }

    /**
     * Deconstruct the building on destroyed.
     */
    @Override
    public void deconstruct()
    {
        final Tuple<BlockPos, BlockPos> tuple = getCorners();
        for (int x = tuple.getA().getX(); x < tuple.getB().getX(); x++)
        {
            for (int z = tuple.getA().getZ(); z < tuple.getB().getZ(); z++)
            {
                for (int y = tuple.getA().getY(); y < tuple.getB().getY(); y++)
                {
                    colony.getWorld().destroyBlock(new BlockPos(x, y, z), false);
                }
            }
        }
    }

    @Override
    public AbstractTileEntityColonyBuilding getTileEntity()
    {
        if (tileEntity != null && tileEntity.isRemoved())
        {
            tileEntity = null;
        }

        if ((tileEntity == null)
              && colony != null
              && colony.getWorld() != null
              && getPosition() != null
              && WorldUtil.isBlockLoaded(colony.getWorld(), getPosition())
              && !(colony.getWorld().getBlockState(getPosition()).getBlock() instanceof AirBlock)
              && colony.getWorld().getBlockState(this.getPosition()).getBlock() instanceof AbstractBlockHut)
        {
            final BlockEntity te = colony.getWorld().getBlockEntity(getPosition());
            if (te instanceof TileEntityColonyBuilding)
            {
                tileEntity = (TileEntityColonyBuilding) te;
                if (tileEntity.getBuilding() == null)
                {
                    tileEntity.setColony(colony);
                    tileEntity.setBuilding(this);
                }
            }
            else
            {
                Log.getLogger().error("Somehow the wrong TileEntity is at the location where the building should be!", new Exception());
                Log.getLogger().error("Trying to restore order!");

                final AbstractTileEntityColonyBuilding tileEntityColonyBuilding = new TileEntityColonyBuilding(MinecoloniesTileEntities.BUILDING.get(), getPosition(), colony.getWorld().getBlockState(this.getPosition()));
                colony.getWorld().setBlockEntity(tileEntityColonyBuilding);
                this.tileEntity = tileEntityColonyBuilding;
            }
        }

        return tileEntity;
    }

    @Override
    public void onUpgradeComplete(final int newLevel)
    {
        cachedRotation = -1;
        ChunkDataHelper.claimBuildingChunks(colony, true, this.getID(), this.getClaimRadius(newLevel), getCorners());
        recheckGuardBuildingNear = true;

        ConstructionTapeHelper.removeConstructionTape(getCorners(), colony.getWorld());
        colony.getProgressManager().progressBuildBuilding(this);
        calculateCorners();
        this.isBuilt = true;

        final IPlayerRequestResolver playerRequests = colony.getRequestManager().getPlayerResolver();
        final IRetryingRequestResolver retryingRequests = colony.getRequestManager().getRetryingRequestResolver();

        for (final Collection<IToken<?>> requestList : new ArrayList<>(getOpenRequestsByCitizen().values()))
        {
            for (final IToken<?> requestToken : new ArrayList<>(requestList))
            {
                final IRequest<?> request = colony.getRequestManager().getRequestForToken(requestToken);
                if (request instanceof StandardRequests.ToolRequest && isRequestStuck(request, playerRequests, retryingRequests))
                {
                    colony.getRequestManager().updateRequestState(requestToken, RequestState.CANCELLED);
                }
            }
        }

        getModuleSnapshot(IBuildingEventsModule.class).forEach(module -> module.onUpgradeComplete(newLevel));
        colony.getResearchManager().checkAutoStartResearch();
        colony.getBuildingManager().onBuildingUpgradeComplete(this, newLevel);
    }

    @Override
    public void calculateCorners()
    {
        final AbstractTileEntityColonyBuilding te = getTileEntity();
        if (te != null && !te.getSchematicName().isEmpty())
        {
            setCorners(te.getInWorldCorners().getA(), te.getInWorldCorners().getB());
            return;
        }

        try
        {
            final Blueprint blueprint = StructurePacks.getBlueprint(getStructurePack(), getBlueprintPath());
            if (blueprint == null)
            {
                setCorners(getPosition(), getPosition());
                return;
            }
            final Tuple<BlockPos, BlockPos> corners
              = ColonyUtils.calculateCorners(this.getPosition(),
              colony.getWorld(),
              blueprint,
              getRotation(),
              isMirrored());
            this.setCorners(corners.getA(), corners.getB());

            if (te != null)
            {
                this.getTileEntity().setSchematicCorners(corners.getA().subtract(getPosition()), corners.getB().subtract(getPosition()));
            }
        }
        catch (final Exception ex)
        {
            setCorners(getPosition(), getPosition());
        }
    }

    @Override
    public boolean isGuardBuildingNear()
    {
        if (recheckGuardBuildingNear)
        {
            guardBuildingNear = colony.getBuildingManager().hasGuardBuildingNear(this);
            recheckGuardBuildingNear = false;
        }
        return guardBuildingNear;
    }

    @Override
    public void resetGuardBuildingNear()
    {
        this.recheckGuardBuildingNear = true;
    }

    //------------------------- Starting Required Tools/Item handling -------------------------//

    @Override
    public int buildingRequiresCertainAmountOfItem(final ItemStack stack, final List<ItemStorage> localAlreadyKept, final boolean inventory, final JobEntry jobEntry)
    {
        for (final Map.Entry<Predicate<ItemStack>, Tuple<Integer, Boolean>> entry : getRequiredItemsAndAmount().entrySet())
        {
            if (inventory && !entry.getValue().getB())
            {
                continue;
            }

            if (entry.getKey().test(stack))
            {
                final ItemStorage kept = ItemStorage.getItemStackOfListMatchingPredicate(localAlreadyKept, entry.getKey());
                final int toKeep = entry.getValue().getA();
                int rest = stack.getCount() - toKeep;
                if (kept != null)
                {
                    if (kept.getAmount() >= toKeep && !ItemStackUtils.isBetterTool(stack, kept.getItemStack()))
                    {
                        return stack.getCount();
                    }

                    rest = kept.getAmount() + stack.getCount() - toKeep;

                    localAlreadyKept.remove(kept);
                    kept.setAmount(kept.getAmount() + ItemStackUtils.getSize(stack) - Math.max(0, rest));
                    localAlreadyKept.add(kept);
                }
                else
                {
                    final ItemStorage newStorage = new ItemStorage(stack);
                    newStorage.setAmount(ItemStackUtils.getSize(stack) - Math.max(0, rest));
                    localAlreadyKept.add(newStorage);
                }

                if (rest <= 0)
                {
                    return 0;
                }

                return Math.min(rest, ItemStackUtils.getSize(stack));
            }
        }
        return stack.getCount();
    }

    /**
     * Override this method if you want to keep an amount of items in inventory. When the inventory is full, everything get's dumped into the building chest. But you can use this
     * method to hold some stacks back.
     *
     * @return a list of objects which should be kept.
     */
    @Override
    public Map<Predicate<ItemStack>, Tuple<Integer, Boolean>> getRequiredItemsAndAmount()
    {
        final Map<Predicate<ItemStack>, Tuple<Integer, Boolean>> toKeep = new HashMap<>(keepX);

        final Map<ItemStorage, Tuple<Integer, Boolean>> requiredItems = new HashMap<>();
        final Collection<IRequestResolver<?>> resolvers = getResolvers();
        for (final IRequestResolver<?> resolver : resolvers)
        {
            final IStandardRequestManager requestManager = (IStandardRequestManager) colony.getRequestManager();
            final List<IRequest<? extends IDeliverable>> deliverableRequests =
              requestManager.getRequestHandler().getRequestsMadeByRequester(resolver)
                .stream()
                .filter(iRequest -> iRequest.getRequest() instanceof IDeliverable)
                .map(iRequest -> (IRequest<? extends IDeliverable>) iRequest)
                .collect(Collectors.toList());
            for (IRequest<? extends IDeliverable> request : deliverableRequests)
            {
                for (ItemStack item : request.getDeliveries())
                {
                    final ItemStorage output = new ItemStorage(item);
                    int amount = output.getAmount();
                    if (requiredItems.containsKey(output))
                    {
                        amount += requiredItems.get(output).getA();
                    }
                    requiredItems.put(output, new Tuple<>(amount, false));
                }
            }
        }
        toKeep.putAll(requiredItems.entrySet().stream()
          .collect(Collectors.toMap(key -> (stack -> ItemStackUtils.compareItemStacksIgnoreStackSize(stack, key.getKey().getItemStack())), Map.Entry::getValue)));

        if (keepFood())
        {
            toKeep.put(stack -> ItemStackUtils.CAN_EAT.test(stack) && canEat(stack), new Tuple<>(getBuildingLevel() * 2, true));
        }
        for (final IHasRequiredItemsModule module : getModuleSnapshot(IHasRequiredItemsModule.class))
        {
            toKeep.putAll(module.getRequiredItemsAndAmount());
        }

        getModuleSnapshot(IAltersRequiredItems.class).forEach(module -> module.alterItemsToBeKept((stack, qty, inv) -> toKeep.put(stack, new Tuple<>(qty, inv))));
        return toKeep;
    }

    @Override
    public boolean canEat(final ItemStack stack)
    {
        return stack.getItem().getFoodProperties().getNutrition() >= getBuildingLevel();
    }

    @Override
    public int getMaxBuildingLevel()
    {
        return CONST_DEFAULT_MAX_BUILDING_LEVEL;
    }

    @Override
    public List<IItemHandler> getHandlers()
    {
        if (this.getAssignedCitizenSnapshot().isEmpty() || colony == null || colony.getWorld() == null)
        {
            return Collections.emptyList();
        }

        final Set<IItemHandler> handlers = new HashSet<>();
        for (final ICitizenData workerEntity : this.getAssignedCitizenSnapshot())
        {
            handlers.add(workerEntity.getInventory());
        }

        final BlockEntity entity = colony.getWorld().getBlockEntity(getID());
        if (entity != null)
        {
            final LazyOptional<IItemHandler> handler = com.minecolonies.fabric.capability.CapabilityHooks.getCapability(entity, ForgeCapabilities.ITEM_HANDLER, null);
            handler.ifPresent(handlers::add);
        }

        return ImmutableList.copyOf(handlers);
    }

    @Override
    public <T extends ISetting<S>, S> T getSetting(@NotNull final ISettingKey<T> key)
    {
        return getFirstModuleOccurance(ISettingsModule.class).getSetting(key);
    }

    @Override
    public <T extends ISetting<S>, S> S getSettingValueOrDefault(@NotNull final ISettingKey<T> key, @NotNull final S def)
    {
        return getFirstModuleOccurance(ISettingsModule.class).getSettingValueOrDefault(key, def);
    }


    /**
     * Get the right module for the recipe.
     *
     * @param token the recipe trying to be fulfilled.
     * @return the matching module.
     */
    public ICraftingBuildingModule getCraftingModuleForRecipe(final IToken<?> token)
    {
        for (final ICraftingBuildingModule module : getModuleSnapshot(ICraftingBuildingModule.class))
        {
            if (module.holdsRecipe(token))
            {
                return module;
            }
        }
        return null;
    }

    /**
     * Get the right module for a recipe, including runtime recipes which are supplied by a worker module
     * but are not persisted in the global recipe manager.
     *
     * @param token  the recipe trying to be fulfilled.
     * @param output the requested recipe output.
     * @return the matching module.
     */
    @Nullable
    public ICraftingBuildingModule getCraftingModuleForRecipe(final IToken<?> token, @NotNull final ItemStack output)
    {
        final ICraftingBuildingModule directModule = getCraftingModuleForRecipe(token);
        if (directModule != null)
        {
            return directModule;
        }

        for (final ICraftingBuildingModule module : getModuleSnapshot(ICraftingBuildingModule.class))
        {
            final IRecipeStorage runtimeRecipe = module.getFirstRecipe(
              stack -> ItemStackUtils.compareItemStacksIgnoreStackSize(stack, output));
            if (runtimeRecipe != null && runtimeRecipe.getToken().equals(token))
            {
                return module;
            }
        }
        return null;
    }

    /**
     * If the worker should keep some food in the inventory/building.
     *
     * @return true if so.
     */
    protected boolean keepFood()
    {
        return true;
    }

    /**
     * Try to transfer a stack to one of the inventories of the building and force the transfer.
     *
     * @param stack the stack to transfer.
     * @param world the world to do it in.
     * @return the itemStack which has been replaced or the itemStack which could not be transfered
     */
    @Override
    @Nullable
    public ItemStack forceTransferStack(final ItemStack stack, final Level world)
    {
        if (getTileEntity() == null)
        {
            for (final BlockPos pos : containerList)
            {
                if (!WorldUtil.isBlockLoaded(world, pos)) continue;
                final BlockEntity tempTileEntity = world.getBlockEntity(pos);
                if (InventoryUtils.isStorageContainer(tempTileEntity) && !InventoryUtils.isProviderFull(tempTileEntity))
                {
                    return forceItemStackToProvider(tempTileEntity, stack);
                }
            }
        }
        else
        {
            return forceItemStackToProvider(getTileEntity(), stack);
        }
        return stack;
    }

    @Nullable
    private ItemStack forceItemStackToProvider(@NotNull final Object provider, @NotNull final ItemStack itemStack)
    {
        final List<ItemStorage> localAlreadyKept = new ArrayList<>();
        return InventoryUtils.forceItemStackToProvider(provider,
          itemStack,
          (ItemStack stack) -> EntityAIWorkDeliveryman.workerRequiresItem(this, stack, localAlreadyKept) != stack.getCount());
    }

    //------------------------- Ending Required Tools/Item handling -------------------------//

    //------------------------- !START! RequestSystem handling for minecolonies buildings -------------------------//

    @Override
    public boolean isItemStackInRequest(@Nullable final ItemStack stack)
    {
        if (ItemStackUtils.isEmpty(stack))
        {
            return false;
        }

        for (final AbstractAssignedCitizenModule module : getModuleSnapshot(AbstractAssignedCitizenModule.class))
        {
            for (final ICitizenData citizen : module.getAssignmentSnapshot())
            {
                for (final IRequest<?> request : getOpenRequests(citizen.getId()))
                {
                    for (final ItemStack deliveryStack : request.getDeliveries())
                    {
                        if (ItemStackUtils.compareItemStacksIgnoreStackSize(deliveryStack, stack, false, true))
                        {
                            return true;
                        }
                    }
                }
            }
        }
        return false;
    }

    protected void writeRequestSystemToNBT(final CompoundTag compound)
    {
        compound.put(TAG_REQUESTOR_ID, StandardFactoryController.getInstance().serialize(requester));
        compound.put(TAG_RS_BUILDING_DATASTORE, StandardFactoryController.getInstance().serialize(rsDataStoreToken));
    }

    protected void setupRsDataStore()
    {
        // Only the identity is needed before deserialization. The request manager creates the store on first access.
        rsDataStoreToken = StandardFactoryController.getInstance().getNewInstance(TypeConstants.ITOKEN);
    }

    private void loadRequestSystemFromNBT(final CompoundTag compound)
    {
        if (compound.contains(TAG_REQUESTOR_ID))
        {
            this.requester = StandardFactoryController.getInstance().deserialize(compound.getCompound(TAG_REQUESTOR_ID));
        }
        else
        {
            this.requester = StandardFactoryController.getInstance().getNewInstance(TypeToken.of(BuildingBasedRequester.class), this);
        }

        if (compound.contains(TAG_RS_BUILDING_DATASTORE))
        {
            this.rsDataStoreToken = StandardFactoryController.getInstance().deserialize(compound.getCompound(TAG_RS_BUILDING_DATASTORE));
        }
        else
        {
            setupRsDataStore();
        }
    }

    private IRequestSystemBuildingDataStore getDataStore()
    {
        return colony.getRequestManager().getDataStoreManager().get(rsDataStoreToken, TypeConstants.REQUEST_SYSTEM_BUILDING_DATA_STORE);
    }

    @Override
    public Map<TypeToken<?>, Collection<IToken<?>>> getOpenRequestsByRequestableType()
    {
        return getDataStore().getOpenRequestsByRequestableType();
    }

    protected Map<Integer, Collection<IToken<?>>> getOpenRequestsByCitizen()
    {
        return getDataStore().getOpenRequestsByCitizen();
    }

    private Map<Integer, Collection<IToken<?>>> getCompletedRequestsByCitizen()
    {
        return getDataStore().getCompletedRequestsByCitizen();
    }

    private Map<IToken<?>, Integer> getCitizensByRequest()
    {
        return getDataStore().getCitizensByRequest();
    }

    /**
     * Create a request for a citizen.
     *
     * @param citizenData the data of the citizen.
     * @param requested   the request to create.
     * @param async       if async or not.
     * @param <R>         the type of the request.
     * @return the Token of the request.
     */
    @Override
    public <R extends IRequestable> IToken<?> createRequest(@NotNull final ICitizenData citizenData, @NotNull final R requested, final boolean async)
    {
        final IToken<?> requestToken = colony.getRequestManager().createRequest(requester, requested);
        final IRequest<?> request = colony.getRequestManager().getRequestForToken(requestToken);

        if (async)
        {
            citizenData.getJob().getAsyncRequests().add(requestToken);
            citizenData.triggerInteraction(new RequestBasedInteraction(Component.translatable(RequestSystemTranslationConstants.REQUEST_RESOLVER_ASYNC,
              request.getLongDisplayString()), ChatPriority.PENDING, Component.translatable(RequestSystemTranslationConstants.REQUEST_RESOLVER_ASYNC), request.getId()));
        }
        else
        {
            citizenData.triggerInteraction(new RequestBasedInteraction(Component.translatable(RequestSystemTranslationConstants.REQUEST_RESOLVER_NORMAL,
              request.getLongDisplayString()), ChatPriority.BLOCKING, Component.translatable(RequestSystemTranslationConstants.REQUEST_RESOLVER_NORMAL), request.getId()));
        }

        addRequestToMaps(citizenData.getId(), requestToken, TypeToken.of(requested.getClass()));

        colony.getRequestManager().assignRequest(requestToken);

        markDirty();

        return requestToken;
    }

    /**
     * Create a request for the building.
     *
     * @param requested the request to create.
     * @param async     if async or not.
     * @param <R>       the type of the request.
     * @return the Token of the request.
     */
    @Override
    public <R extends IRequestable> IToken<?> createRequest(@NotNull final R requested, final boolean async)
    {
        final IToken<?> requestToken = colony.getRequestManager().createRequest(requester, requested);
        addRequestToMaps(-1, requestToken, TypeToken.of(requested.getClass()));

        colony.getRequestManager().assignRequest(requestToken);

        markDirty();

        return requestToken;
    }

    @Override
    public void registerBlockPosition(@NotNull final BlockState blockState, @NotNull final BlockPos pos, @NotNull final Level world)
    {
        super.registerBlockPosition(blockState, pos, world);
        getModuleSnapshot(IModuleWithExternalBlocks.class).forEach(module -> module.onBlockPlacedInBuilding(blockState, pos, world));
    }

    /**
     * Internal method used to register a new Request to the request maps. Helper method.
     *
     * @param citizenId    The id of the citizen.
     * @param requestToken The {@link IToken} that is used to represent the request.
     * @param requested    The class of the type that has been requested eg. {@code ItemStack.class}
     */
    private void addRequestToMaps(final int citizenId, @NotNull final IToken<?> requestToken, @NotNull final TypeToken<?> requested)
    {
        final IRequestSystemBuildingDataStore data = getDataStore();
        data.getOpenRequestsByRequestableType().computeIfAbsent(requested, key -> new ArrayList<>()).add(requestToken);
        data.getCitizensByRequest().put(requestToken, citizenId);
        data.getOpenRequestsByCitizen().computeIfAbsent(citizenId, key -> new ArrayList<>()).add(requestToken);
    }

    @Override
    public boolean hasWorkerOpenRequests(final int citizenId)
    {
        final Collection<IToken<?>> tokens = getOpenRequestsByCitizen().get(citizenId);
        return tokens != null && !tokens.isEmpty();
    }

    @Override
    public Collection<IRequest<?>> getOpenRequests(final int citizenId)
    {
        if (!getOpenRequestsByCitizen().containsKey(citizenId))
        {
            return ImmutableList.of();
        }

        final Collection<IToken<?>> tokens = getOpenRequestsByCitizen().get(citizenId);
        final List<IRequest<?>> requests = new ArrayList<>(tokens.size());

        for (final IToken<?> token : tokens)
        {
            final IRequest<?> request = colony.getRequestManager().getRequestForToken(token);
            if (request != null)
            {
                requests.add(request);
            }
        }

        return Collections.unmodifiableList(requests);
    }

    @Override
    public boolean hasWorkerOpenRequestsFiltered(final int citizenId, @NotNull final Predicate<IRequest<?>> selectionPredicate)
    {
        final var tokens = getOpenRequestsByCitizen().get(citizenId);
        if (tokens == null || tokens.isEmpty()) return false;
        final var manager = colony.getRequestManager();
        for (final IToken<?> token : tokens)
        {
            final IRequest<?> request = manager.getRequestForToken(token);
            if (request != null && selectionPredicate.test(request)) return true;
        }
        return false;
    }

    /** Query both outstanding orders and delivered materials still waiting for collection. */
    public boolean hasWorkerRequest(final ICitizenData citizen, final Predicate<IRequest<?>> matches)
    {
        if (hasWorkerOpenRequestsFiltered(citizen.getId(), matches)) return true;
        if (!hasCitizenCompletedRequests(citizen)) return false;
        for (final IRequest<?> request : getCompletedRequests(citizen))
        {
            if (matches.test(request)) return true;
        }
        return false;
    }

    @Override
    public boolean hasOpenSyncRequest(@NotNull final ICitizenData citizen)
    {
        final IRequestSystemBuildingDataStore data = getDataStore();
        final Collection<IToken<?>> tokens = data.getOpenRequestsByCitizen().get(citizen.getId());
        if (tokens == null) return false;
        for (final Iterator<IToken<?>> it = tokens.iterator(); it.hasNext(); )
        {
            final IToken<?> token = it.next();
            if (colony.getRequestManager().getRequestForToken(token) == null)
            {
                // Old saves may contain a token after its request was removed.
                it.remove();
                data.getCitizensByRequest().remove(token);
                data.getOpenRequestsByRequestableType().values().removeIf(entries -> entries.remove(token) && entries.isEmpty());
                citizen.onRequestCancelled(token);
                markDirty();
            }
            else if (!citizen.isRequestAsync(token)) return true;
        }
        if (tokens.isEmpty()) data.getOpenRequestsByCitizen().remove(citizen.getId());
        return false;
    }

    @Override
    public <R> boolean hasWorkerOpenRequestsOfType(final int citizenId, final TypeToken<R> requestType)
    {
        return hasWorkerOpenRequestsFiltered(citizenId, request -> request.getType().isSubtypeOf(requestType));
    }

    @Override
    @SuppressWarnings({GENERIC_WILDCARD, UNCHECKED})
    public <R> ImmutableList<IRequest<? extends R>> getOpenRequestsOfType(
      final int citizenId,
      final TypeToken<R> requestType)
    {
        return ImmutableList.copyOf(getOpenRequests(citizenId).stream()
          .filter(request -> request.getType().isSubtypeOf(requestType))
          .map(request -> (IRequest<? extends R>) request)
          .iterator());
    }

    @Override
    public void alterPickUpPriority(final int value)
    {
        super.alterPickUpPriority(value);
        if (getPickUpPriority() == 0)
        {
            pendingPickupPriority = -1;
        }
    }

    @Override
    public boolean createPickupRequest(final int scaledPriority)
    {
        if (scaledPriority <= 0 || scaledPriority > getPlayerActionPriority(true))
        {
            return false;
        }

        final List<IToken<?>> reqs = new ArrayList<>(getOpenRequestsByRequestableType().getOrDefault(TypeConstants.PICKUP, Collections.emptyList()));
        if (!reqs.isEmpty())
        {
            for (final IToken<?> req : reqs)
            {
                final IRequest<?> request = colony.getRequestManager().getRequestForToken(req);
                if (request != null && request.getState() == RequestState.IN_PROGRESS)
                {
                    final IRequestResolver<?> resolver = colony.getRequestManager().getResolverForRequest(req);
                    if (resolver instanceof IPlayerRequestResolver || resolver instanceof IRetryingRequestResolver)
                    {
                        colony.getRequestManager().reassignRequest(req, Collections.emptyList());
                    }
                }
            }
            return false;
        }

        if (scaledPriority < getMaxBuildingPriority(true))
        {
            if (getPickUpPriority() == 0 || colony.getWorld() == null)
            {
                return false;
            }
            if (pendingPickupPriority < 0)
            {
                if (!hasPickupSurplus())
                {
                    return false;
                }
                pendingPickupDue = colony.getWorld().getGameTime() + PICKUP_BATCH_TICKS;
            }
            if (scaledPriority > pendingPickupPriority)
            {
                pendingPickupPriority = scaledPriority;
                markDirty();
            }
            return true;
        }

        // Full storage and explicit player pickups retain their immediate behavior.
        pendingPickupPriority = -1;
        createRequest(new Pickup(scaledPriority), true);
        return true;
    }

    /** Use the courier's retention rules and complete combined inventory, without extracting items. */
    private boolean hasPickupSurplus()
    {
        final IItemHandler handler = getCapability(ForgeCapabilities.ITEM_HANDLER, null).orElse(null);
        if (handler == null)
        {
            return false;
        }
        final List<ItemStorage> kept = new ArrayList<>();
        for (int slot = 0; slot < handler.getSlots(); slot++)
        {
            final ItemStack stack = handler.getStackInSlot(slot);
            if (!stack.isEmpty() && EntityAIWorkDeliveryman.workerRequiresItem(this, stack, kept) > 0)
            {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean hasCitizenCompletedRequests(@NotNull final ICitizenData data)
    {
        final Collection<IToken<?>> tokens = getCompletedRequestsByCitizen().get(data.getId());
        return tokens != null && !tokens.isEmpty();
    }

    @Override
    public boolean hasCitizenCompletedRequestsToPickup(@NotNull final ICitizenData data)
    {
        final Collection<IToken<?>> tokens = getCompletedRequestsByCitizen().get(data.getId());
        if (tokens == null) return false;
        for (final IToken<?> token : tokens)
        {
            if (!data.isRequestAsync(token)) return true;
        }
        return false;
    }

    @Override
    public Collection<IRequest<?>> getCompletedRequests(@NotNull final ICitizenData data)
    {
        final Collection<IToken<?>> tokens = getCompletedRequestsByCitizen().get(data.getId());
        if (tokens == null || tokens.isEmpty())
        {
            return ImmutableList.of();
        }

        final List<IRequest<?>> requests = new ArrayList<>(tokens.size());

        for (final Iterator<IToken<?>> iterator = tokens.iterator(); iterator.hasNext();)
        {
            final IToken<?> token = iterator.next();
            final IRequest<?> request = colony.getRequestManager().getRequestForToken(token);
            if (request != null)
            {
                requests.add(request);
            }
            else
            {
                iterator.remove();
                data.onRequestCancelled(token);
                markDirty();
            }
        }
        if (tokens.isEmpty())
        {
            getCompletedRequestsByCitizen().remove(data.getId());
        }

        return Collections.unmodifiableList(requests);
    }

    @Override
    @SuppressWarnings({GENERIC_WILDCARD, UNCHECKED})
    public <R> ImmutableList<IRequest<? extends R>> getCompletedRequestsOfType(@NotNull final ICitizenData citizenData, final TypeToken<R> requestType)
    {
        return ImmutableList.copyOf(getCompletedRequests(citizenData).stream()
          .filter(request -> request.getType().isSubtypeOf(requestType))
          .map(request -> (IRequest<? extends R>) request)
          .iterator());
    }

    @Override
    @SuppressWarnings({GENERIC_WILDCARD, UNCHECKED})
    public <R> ImmutableList<IRequest<? extends R>> getCompletedRequestsOfTypeFiltered(
      @NotNull final ICitizenData citizenData,
      final TypeToken<R> requestType,
      final Predicate<IRequest<? extends R>> filter)
    {
        return ImmutableList.copyOf(getCompletedRequests(citizenData).stream()
          .filter(request -> request.getType().isSubtypeOf(requestType))
          .map(request -> (IRequest<? extends R>) request)
          .filter(filter)
          .iterator());
    }

    @Override
    public void markRequestAsAccepted(@NotNull final ICitizenData data, @NotNull final IToken<?> token)
    {
        final var completed = getCompletedRequestsByCitizen();
        final Collection<IToken<?>> tokens = completed.get(data.getId());
        if (tokens == null || !tokens.remove(token))
        {
            throw new IllegalArgumentException("No completed request waiting for acceptance: " + token);
        }
        if (tokens.isEmpty()) completed.remove(data.getId());
        if (data.getJob() != null) data.getJob().getAsyncRequests().remove(token);
        if (colony.getRequestManager().getRequestForToken(token) != null)
        {
            colony.getRequestManager().updateRequestState(token, RequestState.RECEIVED);
        }
        markDirty();
    }

    @Override
    public void cancelAllRequestsOfCitizen(@NotNull final ICitizenData data)
    {
        final IRequestManager manager = colony.getRequestManager();
        for (final IRequest<?> request : getOpenRequests(data.getId()))
        {
            if (manager.getRequestForToken(request.getId()) != null) manager.updateRequestState(request.getId(), RequestState.CANCELLED);
            removeOpenRequest(request);
            data.onRequestCancelled(request.getId());
        }
        for (final IRequest<?> request : getCompletedRequests(data))
        {
            if (manager.getRequestForToken(request.getId()) != null) manager.updateRequestState(request.getId(), RequestState.RECEIVED);
            data.onRequestCancelled(request.getId());
        }
        getOpenRequestsByCitizen().remove(data.getId());
        getCompletedRequestsByCitizen().remove(data.getId());
        markDirty();
    }

    /** Defer request resolution until all slots of a player transfer have settled. */
    public int applyInventoryTransfer(final IntSupplier transfer)
    {
        ++transferDepth;
        try
        {
            return transfer.getAsInt();
        }
        finally
        {
            --transferDepth;
        }
    }

    @Override
    public void overruleNextOpenRequestWithStack(@NotNull final ItemStack stack)
    {
        if (transferDepth != 0 || ItemStackUtils.isEmpty(stack)) return;
        final IStandardRequestManager manager = (IStandardRequestManager) colony.getRequestManager();
        final IPlayerRequestResolver player = manager.getPlayerResolver();
        final IRetryingRequestResolver retry = manager.getRetryingRequestResolver();
        if (!player.hasAssignedRequests() && !retry.hasAssignedRequests()) return;

        // Scan once and preserve the building's resolver priority. Never assign fresh
        // resolver identities or mutate the colony while selecting a request.
        final Collection<IToken<?>> resolvers = manager.getProviderHandler().getRegisteredResolvers(this);
        if (!resolvers.isEmpty())
        {
            int best = resolvers.size();
            IRequest<?> selected = null;
            ImmutableList<ItemStack> deliveries = ImmutableList.of();
            for (final IRequest<?> candidate : manager.getRequestIdentitiesDataStore().getIdentities().values())
            {
                if (candidate.getState() != RequestState.IN_PROGRESS || !(candidate.getRequest() instanceof IDeliverable)) continue;
                final IToken<?> requesterId = candidate.getRequester().getId();
                int index = 0;
                for (final IToken<?> resolver : resolvers)
                {
                    if (index >= best || resolver.equals(requesterId)) break;
                    ++index;
                }
                if (index >= best) continue;
                final ImmutableList<ItemStack> stock = availableFor(candidate, stack, player, retry);
                if (stock.isEmpty()) continue;
                selected = candidate;
                deliveries = stock;
                best = index;
                if (best == 0) break;
            }
            if (selected != null)
            {
                selected.overrideCurrentDeliveries(deliveries);
                manager.overruleRequest(selected.getId(), null);
                return;
            }
        }

        for (final var entry : getOpenRequestsByCitizen().entrySet())
        {
            // A request made by the building itself is stored under -1.
            if (entry.getKey() >= 0 && colony.getCitizenManager().getCivilian(entry.getKey()) == null) continue;
            for (final IToken<?> token : entry.getValue())
            {
                final IRequest<?> candidate = manager.getRequestForToken(token);
                if (candidate == null || !candidate.getRequester().getId().equals(getId())) continue;
                final ImmutableList<ItemStack> stock = availableFor(candidate, stack, player, retry);
                if (stock.isEmpty()) continue;
                candidate.overrideCurrentDeliveries(stock);
                manager.overruleRequest(candidate.getId(), null);
                return;
            }
        }
    }

    @SuppressWarnings(UNCHECKED)
    private ImmutableList<ItemStack> availableFor(final IRequest<?> request, final ItemStack stack,
      final IPlayerRequestResolver player, final IRetryingRequestResolver retry)
    {
        if (request.getState() != RequestState.IN_PROGRESS || !(request.getRequest() instanceof IDeliverable demand)
            || !demand.matches(stack) || !isRequestStuck(request, player, retry)) return ImmutableList.of();
        return BuildingRequestResolver.selectDeliveries(this, (IRequest<? extends IDeliverable>) request);
    }

    private boolean isRequestStuck(final IRequest<?> target, final IPlayerRequestResolver player, final IRetryingRequestResolver retry)
    {
        if (player.hasAssignedRequest(target.getId()) || retry.hasAssignedRequest(target.getId())) return true;
        if (!target.hasChildren()) return false;

        // A stale, cyclic or reassigned child must not complete the wrong parent.
        final Set<IToken<?>> visited = new HashSet<>();
        final ArrayDeque<IRequest<?>> pending = new ArrayDeque<>();
        visited.add(target.getId());
        pending.add(target);
        final IRequestManager manager = colony.getRequestManager();
        while (!pending.isEmpty())
        {
            final IRequest<?> parent = pending.removeFirst();
            for (final IToken<?> token : parent.getChildren())
            {
                final IRequest<?> child = manager.getRequestForToken(token);
                if (child == null || !child.hasParent() || !parent.getId().equals(child.getParent()) || !visited.add(token)) continue;
                if (player.hasAssignedRequest(token) || retry.hasAssignedRequest(token)) return true;
                if (child.hasChildren()) pending.addLast(child);
            }
        }
        return false;
    }

    @Override
    @SuppressWarnings({GENERIC_WILDCARD, UNCHECKED})
    public <R> ImmutableList<IRequest<? extends R>> getOpenRequestsOfTypeFiltered(
      @NotNull final ICitizenData citizenData,
      final TypeToken<R> requestType,
      final Predicate<IRequest<? extends R>> filter)
    {
        return ImmutableList.copyOf(getOpenRequests(citizenData.getId()).stream()
          .filter(request -> request.getType().isSubtypeOf(requestType))
          .map(request -> (IRequest<? extends R>) request)
          .filter(filter)
          .iterator());
    }

    @Override
    public boolean overruleNextOpenRequestOfCitizenWithStack(@NotNull final ICitizenData citizenData, @NotNull final ItemStack stack)
    {
        if (ItemStackUtils.isEmpty(stack))
        {
            return false;
        }

        final IRequest<? extends IDeliverable> target = firstMatchingRequest(getOpenRequestsOfType(citizenData.getId(), TypeConstants.DELIVERABLE), stack);

        if (target == null)
        {
            if (citizenData.getJob() instanceof AbstractJobCrafter)
            {
                final AbstractJobCrafter<?, ?> crafterJob = citizenData.getJob(AbstractJobCrafter.class);

                final List<IToken<?>> assignedTasks = crafterJob.getAssignedTasks();
                if (!assignedTasks.isEmpty())
                {
                    final IRequest<? extends IDeliverable> deliverableChildRequest = assignedTasks
                      .stream()
                      .map(colony.getRequestManager()::getRequestForToken)
                      .filter(java.util.Objects::nonNull)
                      .map(IRequest::getChildren)
                      .flatMap(Collection::stream)
                      .map(colony.getRequestManager()::getRequestForToken)
                      .filter(iRequest -> iRequest != null && iRequest.getRequest() instanceof IDeliverable)
                      .filter(iRequest -> ((IRequest<? extends IDeliverable>) iRequest).getRequest()
                        .matches(stack))
                      .findFirst()
                      .map(iRequest -> (IRequest<? extends IDeliverable>) iRequest)
                      .orElse(null);

                    if (deliverableChildRequest != null)
                    {
                        colony.getRequestManager().overruleRequest(deliverableChildRequest.getId(), stack.copy());
                        return true;
                    }
                }
            }

            return false;
        }

        try
        {
            colony.getRequestManager().overruleRequest(target.getId(), stack.copy());
        }
        catch (final Exception ex)
        {
            Log.getLogger().error("Error during overruling", ex);
            Log.getLogger().error(target.getId().toString() + " " + target.getState().name() + " " + target.getShortDisplayString().toString());
            return false;
        }

        return true;
    }

    private IRequest<? extends IDeliverable> firstMatchingRequest(
      @NotNull final Collection<IRequest<? extends IDeliverable>> queue,
      @NotNull final ItemStack stack)
    {
        if (queue.isEmpty())
        {
            return null;
        }

        final IStandardRequestManager manager = (IStandardRequestManager) colony.getRequestManager();
        final Collection<IToken<?>> resolvers = manager.getProviderHandler().getRegisteredResolvers(this);
        for (final IRequest<? extends IDeliverable> request : queue)
        {
            if (request.getState() != RequestState.IN_PROGRESS) continue;
            final IToken<?> requesterId = request.getRequester().getId();
            if ((getId().equals(requesterId) || resolvers.contains(requesterId)) && request.getRequest().matches(stack)) return request;
        }
        return null;
    }

    @Override
    public IToken<?> getId()
    {
        return requester.getId();
    }

    @Override
    public final ImmutableCollection<IRequestResolver<?>> getResolvers()
    {
        final IStandardRequestManager manager = (IStandardRequestManager) colony.getRequestManager();
        final Collection<IToken<?>> resolvers = manager.getProviderHandler().getRegisteredResolvers(this);
        if (resolvers.isEmpty()) return createResolvers();
        final ImmutableList.Builder<IRequestResolver<?>> result = ImmutableList.builderWithExpectedSize(resolvers.size());
        for (final IToken<?> resolver : resolvers) result.add(manager.getResolverHandler().getResolver(resolver));
        return result.build();
    }

    @Override
    public ImmutableCollection<IRequestResolver<?>> createResolvers()
    {
        final ImmutableList.Builder<IRequestResolver<?>> builder = ImmutableList.builder();

        for (final ICreatesResolversModule module : getModuleSnapshot(ICreatesResolversModule.class))
        {
            builder.addAll(module.createResolvers());
        }
        builder.add(new BuildingRequestResolver(getRequester().getLocation(), colony.getRequestManager().getFactoryController().getNewInstance(TypeConstants.ITOKEN)));
        return builder.build();
    }

    @Override
    public IRequester getRequester()
    {
        return requester;
    }

    @NotNull
    @Override
    public ILocation getLocation()
    {
        return getRequester().getLocation();
    }

    @Override
    public void onRequestedRequestComplete(@NotNull final IRequestManager manager, @NotNull final IRequest<?> request)
    {
        final Integer citizen = removeOpenRequest(request);
        if (citizen == null) return;
        if (citizen >= 0)
        {
            // The integer map key is an id, not a capacity hint.
            getCompletedRequestsByCitizen().computeIfAbsent(citizen, ignored -> new ArrayList<>(1)).add(request.getId());
        }
        else
        {
            colony.getRequestManager().updateRequestState(request.getId(), RequestState.RECEIVED);
        }
        markDirty();
    }

    @Nullable
    private Integer removeOpenRequest(final IRequest<?> request)
    {
        final IRequestSystemBuildingDataStore data = getDataStore();
        final IToken<?> token = request.getId();
        final Integer citizen = data.getCitizensByRequest().remove(token);
        if (citizen == null) return null;
        final Collection<IToken<?>> worker = data.getOpenRequestsByCitizen().get(citizen);
        if (worker != null)
        {
            worker.remove(token);
            if (worker.isEmpty()) data.getOpenRequestsByCitizen().remove(citizen);
        }
        final TypeToken<?> type = request.getType();
        final Collection<IToken<?>> group = data.getOpenRequestsByRequestableType().get(type);
        if (group != null)
        {
            group.remove(token);
            if (group.isEmpty()) data.getOpenRequestsByRequestableType().remove(type);
        }
        return citizen;
    }

    @Override
    public void onRequestedRequestCancelled(@NotNull final IRequestManager manager, @NotNull final IRequest<?> request)
    {
        final Integer citizen = removeOpenRequest(request);
        if (citizen != null && citizen >= 0)
        {
            final ICitizenData worker = colony.getCitizenManager().getCivilian(citizen);
            if (worker != null) worker.onRequestCancelled(request.getId());
        }
        markDirty();
    }

    @NotNull
    @Override
    public MutableComponent getRequesterDisplayName(@NotNull final IRequestManager manager, @NotNull final IRequest<?> request)
    {
        if (!getCitizensByRequest().containsKey(request.getId()))
        {
            return Component.literal("<UNKNOWN>");
        }

        final int citizenId = getCitizensByRequest().get(request.getId());
        if (citizenId == -1)
        {
            return Component.translatable(getBuildingDisplayName());
        }

        final ICitizenData citizenData = colony.getCitizenManager().getCivilian(citizenId);
        if (citizenData == null) return Component.translatable(getBuildingDisplayName());
        if (citizenData.getJob() == null)
        {
            return Component.literal(citizenData.getName());
        }

        final MutableComponent jobName = Component.translatable(citizenData.getJob().getJobRegistryEntry().getTranslationKey().toLowerCase());
        return jobName.append(Component.literal(" " + citizenData.getName()));
    }

    @Override
    public Optional<ICitizenData> getCitizenForRequest(@NotNull final IToken<?> token)
    {
        if (!getCitizensByRequest().containsKey(token) || colony == null)
        {
            return Optional.empty();
        }

        final int citizenID = getCitizensByRequest().get(token);
        if (citizenID == -1 || colony.getCitizenManager().getCivilian(citizenID) == null)
        {
            return Optional.empty();
        }

        return Optional.of(colony.getCitizenManager().getCivilian(citizenID));
    }

    @Override
    public Map<ItemStorage, Integer> reservedStacksExcluding(@NotNull final IRequest<? extends IDeliverable> excluded)
    {
        final Map<ItemStorage, Integer> map = new HashMap<>();
        for (final IHasRequiredItemsModule module : getModuleSnapshot(IHasRequiredItemsModule.class))
        {
            for (final Map.Entry<ItemStorage, Integer> content : module.reservedStacksExcluding(excluded).entrySet())
            {
                final int current = map.getOrDefault(content.getKey(), 0);
                map.put(content.getKey(), current + content.getValue());
            }
        }
        return map;
    }

    //------------------------- !END! RequestSystem handling for minecolonies buildings -------------------------//
}
