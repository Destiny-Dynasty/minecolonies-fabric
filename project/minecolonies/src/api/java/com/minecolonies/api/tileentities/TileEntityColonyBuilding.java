package com.minecolonies.api.tileentities;

import net.minecraft.server.level.ServerLevel;
import com.minecolonies.fabric.inventory.ContainerUpdateHooks;
import net.minecraft.world.level.block.Rotation;
import java.util.Objects;
import com.ldtteam.structurize.blockentities.interfaces.IBlueprintDataProviderBE;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.storage.StructurePackMeta;
import com.ldtteam.structurize.storage.StructurePacks;
import com.ldtteam.structurize.util.BlockInfo;
import com.minecolonies.api.blocks.AbstractBlockHut;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.IColonyView;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.buildings.IBuildingContainer;
import com.minecolonies.api.colony.buildings.views.IBuildingView;
import com.minecolonies.api.colony.permissions.Action;
import com.minecolonies.api.compatibility.newstruct.BlueprintMapping;
import com.minecolonies.api.inventory.api.CombinedItemHandler;
import com.minecolonies.api.inventory.container.ContainerBuildingInventory;
import com.minecolonies.api.util.BlockPosUtil;
import com.minecolonies.api.util.ItemStackUtils;
import com.minecolonies.api.util.Log;
import com.minecolonies.api.util.WorldUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import com.minecolonies.fabric.capability.Capability;
import com.minecolonies.fabric.capability.ForgeCapabilities;
import com.minecolonies.fabric.util.LazyOptional;
import com.minecolonies.fabric.inventory.IItemHandlerModifiable;
import com.minecolonies.fabric.inventory.InvWrapper;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.function.Predicate;

import static com.minecolonies.api.util.constant.BuildingConstants.DEACTIVATED;
import static com.minecolonies.api.util.constant.NbtTagConstants.TAG_BUILDING_TYPE;

/**
 * Class which handles the tileEntity of our colonyBuildings.
 */
@SuppressWarnings("PMD.ExcessiveImports")
public class TileEntityColonyBuilding extends AbstractTileEntityColonyBuilding implements ITickable
{
    /**
     * NBTTag to store the colony id.
     */
    private static final String TAG_COLONY = "colony";
    private static final String TAG_MIRROR = "mirror";
    private static final String TAG_STYLE  = "style";
    private static final String TAG_PACK   = "pack";
    private static final String TAG_PATH   = "path";

    /**
     * The colony id.
     */
    private int colonyId = 0;
    private long nextClaimCheck = Long.MIN_VALUE;

    /**
     * The colony.
     */
    private IColony colony;

    /**
     * The building the tileEntity belongs to.
     */
    private IBuilding building;

    /**
     * Check if the building has a mirror.
     */
    private boolean mirror;

    /**
     * The style of the building.
     */
    private String packMeta = "";

    /**
     * Path of the blueprint.
     */
    private String path = "";

    /**
     * The name of the building location.
     */
    public ResourceLocation registryName;

    /**
     * Create the combined inv wrapper for the building.
     */
    private LazyOptional<CombinedItemHandler> combinedInv;
    private boolean incompleteInventory;

    private record BlueprintRequest(String pack, String path, Future<Blueprint> result) {}

    @Nullable private BlueprintRequest pendingBlueprint;

    /** Bounds of a plan already rotated for placement. Never retain the palette or a world reference here. */
    public record Placement(BlockPos min, BlockPos max, int rotation)
    {
        /**
         * The transform is an axis permutation with signs. Two opposite corners
         * relative to the anchor suffice, even when a caller reuses a rotated plan.
         * Never mutate the builder's palette or its tile entities just to measure it.
         */
        public static Placement of(final BlockPos pos, final Blueprint plan, final Rotation rotation, final Mirror mirror)
        {
            final BlockPos anchor = plan.getPrimaryBlockOffset();
            final BlockPos a = transform(plan, BlockPos.ZERO.subtract(anchor), rotation, mirror);
            final BlockPos b = transform(plan, new BlockPos(plan.getSizeX() - 1, plan.getSizeY() - 1, plan.getSizeZ() - 1).subtract(anchor), rotation, mirror);
            return new Placement(pos.offset(Math.min(a.getX(), b.getX()), a.getY(), Math.min(a.getZ(), b.getZ())),
              pos.offset(Math.max(a.getX(), b.getX()), b.getY(), Math.max(a.getZ(), b.getZ())), rotation.ordinal());
        }

        private static BlockPos transform(final Blueprint plan, final BlockPos delta, final Rotation rotation, final Mirror mirror)
        {
            final Rotation inverse = switch (plan.getRotation())
            {
                case CLOCKWISE_90 -> Rotation.COUNTERCLOCKWISE_90;
                case COUNTERCLOCKWISE_90 -> Rotation.CLOCKWISE_90;
                default -> plan.getRotation();
            };
            final BlockPos unrotated = Blueprint.transformedBlockPos(delta, Mirror.NONE, inverse);
            final BlockPos original = Blueprint.transformedBlockPos(unrotated, plan.getMirror(), Rotation.NONE);
            return Blueprint.transformedBlockPos(original, mirror, rotation);
        }
    }

    @Nullable
    private Placement placement;

    public void preparePlacement(final Placement placement)
    {
        this.placement = placement;
    }

    @Nullable
    public Placement takePlacement()
    {
        final Placement result = placement;
        placement = null;
        return result;
    }

    /**
     * Default constructor used to create a new TileEntity via reflection. Do not use.
     */
    public TileEntityColonyBuilding(final BlockPos pos, final BlockState state)
    {
        this(MinecoloniesTileEntities.BUILDING.get(), pos, state);
    }

    /**
     * Alternative overriden constructor.
     *
     * @param type the entity type.
     */
    public TileEntityColonyBuilding(final BlockEntityType<? extends AbstractTileEntityColonyBuilding> type, final BlockPos pos, final BlockState state)
    {
        super(type, pos, state);
        buildingPos = worldPosition;
    }

    /**
     * Returns the colony ID.
     *
     * @return ID of the colony.
     */
    @Override
    public int getColonyId()
    {
        return colonyId;
    }

    /**
     * Returns the colony of the tile entity.
     *
     * @return Colony of the tile entity.
     */
    @Override
    public IColony getColony()
    {
        if (colony == null)
        {
            updateColonyReferences();
        }
        return colony;
    }

    /**
     * Synchronises colony references from the tile entity.
     */
    private void updateColonyReferences()
    {
        if (level == null || level.isClientSide || isRemoved()) return;
        if (colony == null)
        {
            if (colonyId == 0)
            {
                colony = IColonyManager.getInstance().getColonyByPosFromWorld(getLevel(), this.getBlockPos());
            }
            else
            {
                colony = IColonyManager.getInstance().getColonyByWorld(colonyId, getLevel());
            }

            if (colony != null && colonyId == 0)
            {
                colonyId = colony.getID();
                setChanged();
            }
        }

        if (building == null && colony != null)
        {
            building = colony.getBuildingManager().getBuilding(getPosition());
            if (building != null)
            {
                registryName = building.getBuildingType().getRegistryName();
                building.setTileEntity(this);
            }
        }
    }

    /**
     * Returns the position of the tile entity.
     *
     * @return Block Coordinates of the tile entity.
     */
    @Override
    public BlockPos getPosition()
    {
        return worldPosition;
    }

    /**
     * Check for a certain item and return the position of the chest containing it.
     *
     * @param itemStackSelectionPredicate the stack to search for.
     * @return the position or null.
     */
    @Override
    @Nullable
    public BlockPos getPositionOfChestWithItemStack(@NotNull final Predicate<ItemStack> itemStackSelectionPredicate)
    {
        final Predicate<ItemStack> notEmptyPredicate = itemStackSelectionPredicate.and(ItemStackUtils.NOT_EMPTY_PREDICATE);
        @Nullable final IBuildingContainer theBuilding = getBuilding();

        if (theBuilding != null)
        {
            for (final BlockPos pos : theBuilding.getContainerSnapshot())
            {
                if (WorldUtil.isBlockLoaded(level, pos))
                {
                    final BlockEntity entity = getLevel().getBlockEntity(pos);
                    if (entity instanceof AbstractTileEntityRack)
                    {
                        if (((AbstractTileEntityRack) entity).hasItemStack(notEmptyPredicate))
                        {
                            return pos;
                        }
                    }
                    else if (isInTileEntity(entity, notEmptyPredicate))
                    {
                        return pos;
                    }
                }
            }
        }
        return null;
    }

    /**
     * Sets the colony of the tile entity.
     *
     * @param c Colony to set in references.
     */
    @Override
    public void setColony(final IColony c)
    {
        if (colony != c)
        {
            invalidateContainers();
            building = null;
        }
        colony = c;
        colonyId = c.getID();
        setChanged();
    }

    @Override
    public void setChanged()
    {
        super.setChanged();
        if (building != null)
        {
            building.markDirty();
        }
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket()
    {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @NotNull
    @Override
    public CompoundTag getUpdateTag()
    {
        return saveWithId();
    }

    @Override
    public void handleUpdateTag(final CompoundTag tag)
    {
        this.load(tag);
    }

    public void onLoad()
    {
        if (building != null)
        {
            building.setTileEntity(null);
        }
    }

    /**
     * Returns the building associated with the tile entity.
     *
     * @return {@link IBuildingContainer} associated with the tile entity.
     */
    @Override
    public IBuilding getBuilding()
    {
        if (building == null)
        {
            updateColonyReferences();
        }
        return building;
    }

    /**
     * Sets the building associated with the tile entity.
     *
     * @param b {@link IBuilding} to associate with the tile entity.
     */
    @Override
    public void setBuilding(final IBuilding b)
    {
        if (building != b) invalidateContainers();
        building = b;
    }

    @NotNull
    @Override
    public Component getDisplayName()
    {
        return getBlockState().getBlock().getName();
    }

    /**
     * Returns the view of the building associated with the tile entity.
     *
     * @return {@link IBuildingView} the tile entity is associated with.
     */
    @Override
    public IBuildingView getBuildingView()
    {
        final IColonyView c = IColonyManager.getInstance().getColonyView(colonyId, level.dimension());
        return c == null ? null : c.getBuilding(getPosition());
    }

    @Override
    public void load(@NotNull final CompoundTag compound)
    {
        cancelPendingBlueprint();
        // Reading schematic data notifies the live building. Its callback must
        // see this load's identity, rather than an empty or previously used pack.
        final String schematicName = compound.contains(IBlueprintDataProviderBE.TAG_BLUEPRINTDATA)
                                       ? compound.getCompound(IBlueprintDataProviderBE.TAG_BLUEPRINTDATA)
                                           .getString(IBlueprintDataProviderBE.TAG_SCHEMATIC_NAME).replace(".blueprint", "")
                                       : getSchematicName();
        if (compound.contains(TAG_COLONY))
        {
            final int id = compound.getInt(TAG_COLONY);
            if (id != colonyId)
            {
                invalidateContainers();
                colony = null;
                building = null;
                nextClaimCheck = Long.MIN_VALUE;
                colonyId = id;
            }
        }
        mirror = compound.getBoolean(TAG_MIRROR);

        String packName;
        String path;
        if (compound.contains(TAG_STYLE) && !compound.getString(TAG_STYLE).isEmpty())
        {
            packName = BlueprintMapping.getStyleMapping(compound.getString(TAG_STYLE));

            if (schematicName.isEmpty())
            {
                path = null;
            }
            else
            {
                final String level = schematicName.substring(schematicName.length() - 1);
                path = BlueprintMapping.getPathMapping(compound.getString(TAG_STYLE), schematicName.substring(0, schematicName.length() - 1)) + level
                         + ".blueprint";
            }
        }
        else
        {
            packName = compound.getString(TAG_PACK);
            path = compound.getString(TAG_PATH);
        }

        if (packName == null || packName.isEmpty())
        {
            final var incomingTags = compound.contains(IBlueprintDataProviderBE.TAG_BLUEPRINTDATA)
                                       ? IBlueprintDataProviderBE.readTagPosMapFrom(compound.getCompound(IBlueprintDataProviderBE.TAG_BLUEPRINTDATA))
                                       : getPositionedTags();
            final List<String> tags = new ArrayList<>(incomingTags.getOrDefault(BlockPos.ZERO, new ArrayList<>()));
            if (!tags.isEmpty())
            {
                tags.remove(DEACTIVATED);
                if (!tags.isEmpty())
                {
                    packName = BlueprintMapping.getStyleMapping(tags.get(0));
                    if (path == null || path.isEmpty())
                    {
                        path = BlueprintMapping.getPathMapping(tags.get(0), ((AbstractBlockHut) getBlockState().getBlock()).getBlueprintName()) + "1.blueprint";
                    }
                }
            }
            else if (level != null && level.isClientSide && StructurePacks.selectedPack != null)
            {
                packName = StructurePacks.selectedPack.getName();
            }
        }

        if (path == null || path.isEmpty() || path.contains("null"))
        {
            path = BlueprintMapping.getPathMapping("", ((AbstractBlockHut) getBlockState().getBlock()).getBlueprintName()) + "1.blueprint";
        }

        this.packMeta = packName == null ? "" : packName;
        this.path = BlueprintMapping.hutPath(path);

        if (compound.contains(TAG_BUILDING_TYPE))
        {
            registryName = new ResourceLocation(compound.getString(TAG_BUILDING_TYPE));
        }
        super.load(compound);
        // Rack loading reads its saved owner position; a hut always owns itself.
        buildingPos = worldPosition;
    }

    @Override
    public void saveAdditional(@NotNull final CompoundTag compound)
    {
        super.saveAdditional(compound);
        compound.putInt(TAG_COLONY, colonyId);
        compound.putBoolean(TAG_MIRROR, mirror);
        compound.putString(TAG_PACK, packMeta == null ? "" : packMeta);
        compound.putString(TAG_PATH, path == null ? "" : path);
        if (registryName != null)
        {
            compound.putString(TAG_BUILDING_TYPE, registryName.toString());
        }
    }

    @Override
    public void tick()
    {
        if (incompleteInventory) invalidateContainers();
        // Unclaimed huts can stay in loaded chunks indefinitely. Placement, registration and
        // explicit queries still resolve immediately, so only the idle retry needs a delay.
        if (colony == null && level != null && !level.isClientSide && level.getGameTime() >= nextClaimCheck)
        {
            updateColonyReferences();
            if (colony == null)
            {
                final long now = level.getGameTime();
                nextClaimCheck = now + 20 - Math.floorMod(now + worldPosition.hashCode(), 20);
            }
        }

        final BlueprintRequest pending = pendingBlueprint;
        if (pending != null && pending.result().isDone())
        {
            pendingBlueprint = null;
            final Future<Blueprint> request = pending.result();
            if (request.isCancelled() || isRemoved() || level.getBlockEntity(worldPosition) != this) return;
            try
            {
                processBlueprint(request.get());
            }
            catch (final InterruptedException e)
            {
                Thread.currentThread().interrupt();
            }
            catch (final ExecutionException | RuntimeException e)
            {
                Log.getLogger().warn("Cannot restore hut metadata at {} from {} / {}", worldPosition, pending.pack(), pending.path(), e);
            }
        }
    }

    public boolean isUsableByPlayer(@NotNull final Player player)
    {
        return this.hasAccessPermission(player);
    }

    /**
     * Checks if the player has permission to access the hut.
     *
     * @param player Player to check permission of.
     * @return True when player has access, or building doesn't exist, otherwise false.
     */
    @Override
    public boolean hasAccessPermission(final Player player)
    {
        // TODO This is called every tick the GUI is open. Is that bad?
        final IBuilding current = getBuilding();
        return current == null || current.getColony().getPermissions().hasPermission(player, Action.ACCESS_HUTS);
    }

    /**
     * Set if the entity is mirrored.
     *
     * @param mirror true if so.
     */
    @Override
    public void setMirror(final boolean mirror)
    {
        if (this.mirror != mirror) placement = null;
        this.mirror = mirror;
    }

    /**
     * Check if building is mirrored.
     *
     * @return true if so.
     */
    @Override
    public boolean isMirrored()
    {
        return mirror;
    }

    /**
     * Getter for the style.
     *
     * @return the string of it.
     */
    @Override
    public StructurePackMeta getStructurePack()
    {
        return StructurePacks.getStructurePack(this.packMeta);
    }

    /**
     * Set the style of the tileEntity.
     *
     * @param style the style to set.
     */
    public void setStructurePack(final StructurePackMeta style)
    {
        if (style != null) setPackName(style.getName());
    }

    @Override
    public void setSchematicName(final String name)
    {
        if (pendingBlueprint != null && !Objects.equals(getSchematicName(), name)) cancelPendingBlueprint();
        super.setSchematicName(name);
    }

    @Override
    public void setBlueprintPath(final String path)
    {
        final String location = BlueprintMapping.hutPath(path);
        if (!this.path.equals(location)) cancelPendingBlueprint();
        this.path = location;
    }

    @Override
    public void setPackName(final String packName)
    {
        if (!Objects.equals(this.packMeta, packName)) cancelPendingBlueprint();
        this.packMeta = packName == null ? "" : packName;
    }

    @Override
    public String getPackName()
    {
        return packMeta;
    }

    @Override
    public String getBlueprintPath()
    {
        return path;
    }

    @Override
    public ResourceLocation getBuildingName()
    {
        if (registryName != null && !registryName.getPath().isEmpty())
        {
            return registryName;
        }
        return getBlockState().getBlock() instanceof AbstractBlockHut<?> ? ((AbstractBlockHut<?>) getBlockState().getBlock()).getBuildingEntry().getRegistryName() : null;
    }

    @Override
    public void updateBlockState()
    {
        // Do nothing
    }

    /** Container registration can change between two transfers in the same tick. */
    public void invalidateContainers()
    {
        incompleteInventory = false;
        if (combinedInv != null)
        {
            combinedInv.invalidate();
            combinedInv = null;
        }
    }

    @NotNull
    @Override
    public <T> LazyOptional<T> getCapability(@NotNull final Capability<T> capability, @Nullable final Direction side)
    {
        if (isRemoved()) return LazyOptional.empty();
        if (capability != ForgeCapabilities.ITEM_HANDLER || getBuilding() == null) return super.getCapability(capability, side);
        if (combinedInv != null) return combinedInv.cast();

        final Level world = building.getColony().getWorld();
        if (world == null) return LazyOptional.empty();
        final List<BlockPos> positions = building.getContainerSnapshot();
        final List<IItemHandlerModifiable> handlers = new ArrayList<>(positions.size());
        // Reprobe uncached client/unregistered views. A missing server-side container has a
        // lifecycle subscription, so no new combined handler is needed until it appears.
        final ContainerUpdateHooks lifecycle = world instanceof ServerLevel server ? ContainerUpdateHooks.of(server) : null;
        boolean incomplete = lifecycle == null;
        for (final BlockPos pos : positions)
        {
            if (pos.equals(worldPosition)) continue;
            if (!WorldUtil.isBlockLoaded(world, pos))
            {
                if (!incomplete && !lifecycle.tracks(building, pos)) incomplete = true;
                continue;
            }

            final BlockEntity te = world.getBlockEntity(pos);
            if (te == null || te.isRemoved())
            {
                if (!incomplete && !lifecycle.tracks(building, pos)) incomplete = true;
                continue;
            }
            if (te instanceof AbstractTileEntityRack rack)
            {
                handlers.add(rack.getInventory());
                rack.setBuildingPos(worldPosition);
            }
            else if (te instanceof Container container)
            {
                handlers.add(new InvWrapper(container));
            }
            else
            {
                building.removeContainerPosition(pos);
            }
        }

        handlers.add(getInventory());
        incompleteInventory = incomplete;
        combinedInv = LazyOptional.ofValue(new CombinedItemHandler(building.getSchematicName(), handlers.toArray(IItemHandlerModifiable[]::new)));
        return combinedInv.cast();
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(final int id, @NotNull final Inventory inv, @NotNull final Player player)
    {
        return new ContainerBuildingInventory(id, inv, colonyId, this, 0);
    }

    /**
     * Reactivate the hut of this tileEntity.
     * Load the schematic data and set the style correctly.
     */
    public void reactivate()
    {
        if (level == null || level.isClientSide || isRemoved()) return;
        String style = null;
        for (final String tag : getPositionedTags().getOrDefault(BlockPos.ZERO, List.of()))
        {
            if (!DEACTIVATED.equals(tag) && !tag.isBlank())
            {
                style = tag;
                break;
            }
        }
        if (style == null)
        {
            requestBlueprint(packMeta, path);
            return;
        }

        final int slash = style.indexOf('/');
        final String packName;
        final String blueprintPath;
        if (slash > 0)
        {
            packName = style.substring(0, slash);
            blueprintPath = style.substring(slash + 1);
        }
        else if (!getSchematicName().isEmpty())
        {
            final String name = getSchematicName();
            final int last = name.length() - 1;
            packName = BlueprintMapping.getStyleMapping(style);
            blueprintPath = BlueprintMapping.getPathMapping(style, name.substring(0, last)) + name.substring(last) + ".blueprint";
        }
        else
        {
            requestBlueprint(packMeta, path);
            return;
        }
        if (StructurePacks.hasPack(packName) && !blueprintPath.isBlank()) requestBlueprint(packName, blueprintPath);
        else requestBlueprint(packMeta, path);
    }

    public void refreshSchematicData(final String fallbackPack, final String fallbackPath)
    {
        if (pendingBlueprint != null || isRemoved() || level == null || level.isClientSide) return;
        if (!getSchematicName().isEmpty() && !path.isBlank() && StructurePacks.hasPack(packMeta)) requestBlueprint(packMeta, path);
        else requestBlueprint(fallbackPack, fallbackPath);
    }

    private void requestBlueprint(final String packName, final String requestedPath)
    {
        final String blueprintPath = BlueprintMapping.hutPath(requestedPath);
        if (pendingBlueprint != null && pendingBlueprint.pack().equals(packName) && pendingBlueprint.path().equals(blueprintPath)
              && !pendingBlueprint.result().isCancelled()) return;
        cancelPendingBlueprint();
        if (packName == null || packName.isBlank() || blueprintPath.isEmpty()) return;
        pendingBlueprint = new BlueprintRequest(packName, blueprintPath, StructurePacks.getBlueprintFuture(packName, blueprintPath));
    }

    public boolean isRefreshingSchematic()
    {
        return pendingBlueprint != null;
    }

    private void cancelPendingBlueprint()
    {
        placement = null;
        if (pendingBlueprint != null)
        {
            pendingBlueprint.result().cancel(false);
            pendingBlueprint = null;
        }
    }

    @Override
    public void setRemoved()
    {
        cancelPendingBlueprint();
        invalidateContainers();
        super.setRemoved();
    }

    /** Derive the turn from the same mirrored state used by Blueprint.rotateWithMirror. */
    public static int rotationFor(final Blueprint blueprint, final BlockState hut, final boolean mirrored)
    {
        final BlockState anchor = blueprint.getRawBlockState(blueprint.getPrimaryBlockOffset());
        if (anchor == null || !(anchor.getBlock() instanceof AbstractBlockHut) || !(hut.getBlock() instanceof AbstractBlockHut)) return -1;
        final int original = (mirrored ? anchor.mirror(Mirror.FRONT_BACK) : anchor).getValue(AbstractBlockHut.FACING).get2DDataValue();
        return (hut.getValue(AbstractBlockHut.FACING).get2DDataValue() - original) & 3;
    }

    /**
     * Process the blueprint to read relevant data.
     *
     * @param blueprint the queried blueprint.
     */
    private void processBlueprint(final Blueprint blueprint)
    {
        if (blueprint == null)
        {
            Log.getLogger().warn("No blueprint for hut metadata at {}", worldPosition);
            return;
        }
        final int rotation = rotationFor(blueprint, getBlockState(), isMirrored());
        if (rotation < 0)
        {
            Log.getLogger().warn("Invalid hut anchor for {} at {}", blueprint.getName(), worldPosition);
            return;
        }
        blueprint.rotateWithMirror(BlockPosUtil.getRotationFromRotations(rotation), isMirrored() ? Mirror.FRONT_BACK : Mirror.NONE, level);
        final BlockInfo info = blueprint.getBlockInfo(blueprint.getPrimaryBlockOffset());
        final var pack = StructurePacks.getStructurePack(blueprint.getPackName());
        if (info == null || !info.hasTileEntityData() || pack == null || !info.getTileEntityData().contains(TAG_BLUEPRINTDATA)) return;
        final String location = pack.getSubPath(blueprint.getFilePath().resolve(blueprint.getFileName() + ".blueprint")).replace('\\', '/');
        setPackName(blueprint.getPackName());
        setBlueprintPath(location);
        if (building != null && building.getTileEntity() == this)
        {
            if (!packMeta.equals(building.getStructurePack())) building.setStructurePack(packMeta);
            if (!path.equals(building.getBlueprintPath())) building.setBlueprintPath(path);
        }
        readSchematicDataFromNBT(info.getTileEntityData().copy());
        setChanged();
    }
}
