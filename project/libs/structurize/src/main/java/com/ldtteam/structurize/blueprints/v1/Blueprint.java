package com.ldtteam.structurize.blueprints.v1;

import com.ldtteam.structurize.api.util.Log;
import com.ldtteam.structurize.util.EntityNbtUtils;
import com.ldtteam.structurize.api.util.BlockPosUtil;
import com.ldtteam.structurize.api.util.ItemStackUtils;
import com.ldtteam.structurize.blockentities.BlockEntityTagSubstitution;
import com.ldtteam.structurize.blocks.ModBlocks;
import com.ldtteam.structurize.blocks.interfaces.IAnchorBlock;
import com.ldtteam.structurize.blockentities.interfaces.IBlueprintDataProviderBE;
import com.ldtteam.structurize.util.BlockInfo;
import com.ldtteam.structurize.util.BlockUtils;
import com.ldtteam.structurize.util.BlueprintPositionInfo;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Path;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.ldtteam.structurize.blockentities.interfaces.IBlueprintDataProviderBE.*;

/**
 * The blueprint class which contains the file format for the schematics.
 */
public class Blueprint
{
    /**
     * Entity pos constant.
     */
    private static final String ENTITY_POS = "Pos";
    private static final CompoundTag[] NO_ENTITIES = new CompoundTag[0];
    private static final int PAGE_SHIFT = 7;
    private static final int PAGE_SIZE = 1 << PAGE_SHIFT;

    /**
     * The list of required mods.
     */
    private final List<String> requiredMods;

    /**
     * The size of the blueprint.
     */
    private short sizeX, sizeY, sizeZ;

    /**
     * The size of the pallete.
     */
    private short palleteSize;

    /**
     * The file name of the blueprint.
     */
    private String fileName;

    /**
     * The full file path.
     */
    private Path filePath;

    /**
     * The pack name.
     */
    private String packName;

    /**
     * The palette of different blocks.
     */
    private List<BlockState> palette;

    /**
     * The name of the blueprint.
     */
    private String name;

    /**
     * The name of the builders.
     */
    private String[] architects;

    /**
     * A list of missing modids that were missing while this schematic was loaded
     */
    private String[] missingMods;

    /**
     * The Schematic Data, each short represents an entry in the {@link Blueprint#palette}
     */
    private short[][][] structure;

    /**
     * The tileentities.
     */
    private CompoundTag[][][] tileEntities;

    /**
     * The entities.
     */
    private CompoundTag[] entities = new CompoundTag[0];

    /**
     * Various caches for storing block data in prepared structures
     */
    private List<BlockInfo>              cacheBlockInfo    = null;
    private Map<BlockPos, BlockInfo>     cacheBlockInfoMap = null;
    private Map<BlockPos, CompoundTag[]> cacheEntitiesMap  = null;
    private Map<BlockPos, CompoundTag[]> entitiesByPosition;
    private BlueprintPositionInfo[][] positionPages;

    /**
     * Cache for storing rotate/mirror anchor
     */
    private BlockPos cachePrimaryOffset = null;

    /**
     * Source of rendering.
     */
    private BlockPos renderSource = BlockPos.ZERO;

    /**
     * The rotation setting of the blueprint.
     */
    private Rotation rotation = Rotation.NONE;

    /**
     * The mirror setting of the blueprint.
     */
    private Mirror mirror = Mirror.NONE;

    /**
     * Constructor of a new Blueprint.
     *
     * @param sizeX        the x size.
     * @param sizeY        the y size.
     * @param sizeZ        the z size.
     * @param palleteSize  the size of the pallete.
     * @param pallete      the palette.
     * @param structure    the structure data.
     * @param tileEntities the tileEntities.
     * @param requiredMods the required mods.
     */
    public Blueprint(
      short sizeX,
      short sizeY,
      short sizeZ,
      short palleteSize,
      List<BlockState> pallete,
      short[][][] structure,
      CompoundTag[] tileEntities,
      List<String> requiredMods)
    {
        this.sizeX = sizeX;
        this.sizeY = sizeY;
        this.sizeZ = sizeZ;
        this.palleteSize = palleteSize;
        this.palette = pallete;
        this.structure = structure;
        this.tileEntities = new CompoundTag[sizeY][sizeZ][sizeX];

        for (final CompoundTag te : tileEntities)
        {
            if (te != null)
            {
                this.tileEntities[te.getShort("y")][te.getShort("z")][te.getShort("x")] = te;
            }
        }
        this.requiredMods = requiredMods;
    }

    /**
     * Constructor of a new Blueprint.
     *
     * @param sizeX the x size.
     * @param sizeY the y size.
     * @param sizeZ the z size.
     */
    public Blueprint(short sizeX, short sizeY, short sizeZ)
    {
        this.sizeX = sizeX;
        this.sizeY = sizeY;
        this.sizeZ = sizeZ;
        this.structure = new short[sizeY][sizeZ][sizeX];
        this.tileEntities = new CompoundTag[sizeY][sizeZ][sizeX];

        this.requiredMods = new ArrayList<>();
        this.palette = new ArrayList<>();
        this.palette.add(0, ModBlocks.blockSubstitution.get().defaultBlockState());
        this.palleteSize = 1;
    }

    /**
     * @return the Size of the Structure on the X-Axis (without rotation and/or mirroring)
     */
    public short getSizeX()
    {
        return this.sizeX;
    }

    /**
     * @return the Size of the Structure on the Y-Axis (without rotation and/or mirroring)
     */
    public short getSizeY()
    {
        return this.sizeY;
    }

    /**
     * @return the Size of the Structure on the Z-Axis (without rotation and/or mirroring)
     */
    public short getSizeZ()
    {
        return this.sizeZ;
    }

    /**
     * @return the amount of Blockstates within the pallete
     */
    public short getPalleteSize()
    {
        return this.palleteSize;
    }

    /**
     * @return the pallete (without rotation and/or mirroring)
     */
    public BlockState[] getPalette()
    {
        return this.palette.toArray(new BlockState[0]);
    }

    /**
     * Add a blockstate to the structure.
     *
     * @param pos   the position to add it to.
     * @param state the state to add.
     */
    public void addBlockState(final BlockPos pos, final BlockState state)
    {
        int index = -1;
        for (int i = 0; i < this.palette.size(); i++)
        {
            if (this.palette.get(i).equals(state))
            {
                index = i;
                break;
            }
        }

        if (index == -1)
        {
            index = this.palleteSize;
            this.palleteSize++;
            this.palette.add(state);
        }

        this.structure[pos.getY()][pos.getZ()][pos.getX()] = (short) index;
        cacheReset(true);
    }

    /**
     * @return the structure (without rotation and/or mirroring) The Coordinate order is: y, z, x
     */
    public short[][][] getStructure()
    {
        return this.structure;
    }

    /**
     * @return an array of serialized TileEntities (posX, posY and posZ tags have been localized to coordinates within the structure)
     */
    public CompoundTag[][][] getTileEntities()
    {
        return this.tileEntities;
    }

    /**
     * @return an array of serialized TileEntities (the Pos tag has been localized to coordinates within the structure)
     */
    public CompoundTag[] getEntities()
    {
        return this.entities;
    }

    /**
     * @param entities an array of serialized TileEntities (the Pos tag need to be localized to coordinates within the structure)
     */
    public void setEntities(CompoundTag[] entities)
    {
        this.entities = entities == null ? NO_ENTITIES : entities;
        entitiesByPosition = null;
        positionPages = null;
        cacheEntitiesMap = null;
    }

    /**
     * @return a list of all required mods as modid's
     */
    public List<String> getRequiredMods()
    {
        return this.requiredMods;
    }

    /**
     * @return the Name of the Structure
     */
    public String getName()
    {
        return this.name;
    }

    /**
     * Sets the name of the Structure
     *
     * @param name the name to set.
     * @return this object.
     */
    public Blueprint setName(final String name)
    {
        this.name = name;
        return this;
    }

    /**
     * Sets the file name of the Structure
     *
     * @param name the file name to set.
     * @return this object.
     */
    public Blueprint setFileName(final String name)
    {
        this.fileName = name;
        return this;
    }

    /**
     * Getter for the filename.
     * @return the unique file name of the structure.
     */
    public String getFileName()
    {
        return this.fileName;
    }

    /**
     * Sets the file path of the Structure
     *
     * @param path the file path to set.
     * @return this object.
     */
    public Blueprint setFilePath(final Path path)
    {
        this.filePath = path;
        return this;
    }

    /**
     * Set the pack this blueprint is in.
     * @param packName the id of the pack.
     * @return this object.
     */
    public Blueprint setPackName(final String packName)
    {
        this.packName = packName;
        return this;
    }

    /**
     * Getter for the file path (does not contain the file name).
     * @return the file path of the structure.
     */
    public Path getFilePath()
    {
        return this.filePath;
    }

    /**
     * Get the pack name this belongs to.
     * @return the name of the pack.
     */
    public String getPackName()
    {
        return this.packName;
    }

    /**
     * @return an Array of all architects for this structure
     */
    public String[] getArchitects()
    {
        return this.architects;
    }

    /**
     * Sets an Array of all architects for this structure
     *
     * @param architects an array of architects.
     */
    public void setArchitects(final String[] architects)
    {
        this.architects = architects;
    }

    /**
     * @return An Array of all missing mods that are required to generate this structure (only works if structure was loaded from file)
     */
    public String[] getMissingMods()
    {
        return this.missingMods;
    }

    /**
     * Sets the missing mods
     *
     * @param missingMods the missing mods list.
     * @return this object.
     */
    public Blueprint setMissingMods(final String... missingMods)
    {
        this.missingMods = missingMods;
        return this;
    }

    /**
     * Get a list of all entities in the blueprint as a list.
     *
     * @return the list of CompoundNBTs.
     */
    public final List<CompoundTag> getEntitiesAsList()
    {
        return Arrays.stream(entities).collect(Collectors.toList());
    }

    /**
     * Get a list of all blockInfo objects in the blueprint.
     *
     * @return a list of all blockinfo (position, blockState, tileEntityData).
     */
    public final List<BlockInfo> getBlockInfoAsList()
    {
        if (cacheBlockInfo == null)
        {
            final List<BlockInfo> blocks = new ArrayList<>(getVolume());
            final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            for (int y = 0; y < sizeY; ++y)
            {
                for (int z = 0; z < sizeZ; ++z)
                {
                    for (int x = 0; x < sizeX; ++x)
                    {
                        blocks.add(getBlockInfo(pos.set(x, y, z)));
                    }
                }
            }
            cacheBlockInfo = blocks;
        }
        return cacheBlockInfo;
    }

    /**
     * Get a map of all blockpos->blockInfo objects in the blueprint.
     *
     * @return a map of all blockpos->blockInfo (position, blockState, tileEntityData).
     */
    public final Map<BlockPos, BlockInfo> getBlockInfoAsMap()
    {
        if (cacheBlockInfoMap == null)
        {
            final Map<BlockPos, BlockInfo> blocks = new HashMap<>((int) Math.ceil(getVolume() / 0.75D));
            for (final BlockInfo info : getBlockInfoAsList()) blocks.put(info.getPos(), info);
            cacheBlockInfoMap = blocks;
        }
        return cacheBlockInfoMap;
    }

    /**
     * Get a map of all entities by approx position.
     *
     * @return the cached map of these.
     */
    public final Map<BlockPos, CompoundTag[]> getCachedEntitiesAsMap()
    {
        if (cacheEntitiesMap == null)
        {
            // This public view historically contains one entry for every cell, even empty ones.
            // Iteration and individual lookups use the sparse index instead.
            final Map<BlockPos, CompoundTag[]> all = new HashMap<>((int) Math.ceil(getVolume() / 0.75D));
            final Map<BlockPos, CompoundTag[]> occupied = getEntityIndex();
            for (final BlockInfo info : getBlockInfoAsList())
            {
                final BlockPos pos = info.getPos();
                all.put(pos, occupied.getOrDefault(pos, NO_ENTITIES));
            }
            cacheEntitiesMap = all;
        }
        return cacheEntitiesMap;
    }

    /**
     * Getter of the EntityInfo at a certain position.
     *
     * @param worldPos     the world position.
     * @param structurePos the position it will have in the structure.
     * @return the TE compound with real world coords.
     */
    @Nullable
    public CompoundTag getTileEntityData(final BlockPos worldPos, final BlockPos structurePos)
    {
        if (!contains(structurePos)) return null;
        final CompoundTag source = tileEntities[structurePos.getY()][structurePos.getZ()][structurePos.getX()];
        if (source == null) return null;
        final CompoundTag te = source.copy();
        te.putInt("x", structurePos.getX() + worldPos.getX());
        te.putInt("y", structurePos.getY() + worldPos.getY());
        te.putInt("z", structurePos.getZ() + worldPos.getZ());
        return te;
    }

    /**
     * Calculate the item needed to place the current block in the structure.
     * 
     * @param pos the pos its at.
     * @return an item or null if not initialized.
     */
    @Nullable
    public Item getItem(final BlockPos pos)
    {
        final BlockState state = getRawBlockState(pos);
        if (state == null || state.isAir() || BlockUtils.isLiquidOnlyBlock(state.getBlock())) return null;
        final ItemStack stack = BlockUtils.getItemStackFromBlockState(state);
        return ItemStackUtils.isEmpty(stack) ? null : stack.getItem();
    }

    private boolean contains(final BlockPos pos)
    {
        return pos != null && pos.getX() >= 0 && pos.getX() < sizeX
          && pos.getY() >= 0 && pos.getY() < sizeY && pos.getZ() >= 0 && pos.getZ() < sizeZ;
    }

    private int indexOf(final BlockPos pos)
    {
        return (pos.getY() * sizeZ + pos.getZ()) * sizeX + pos.getX();
    }

    /** A single anchor lookup must not materialize a whole structure. */
    @Nullable
    public BlockInfo getBlockInfo(final BlockPos pos)
    {
        if (!contains(pos)) return null;
        final int index = indexOf(pos);
        if (cacheBlockInfo != null) return cacheBlockInfo.get(index);
        if (positionPages != null)
        {
            final BlueprintPositionInfo[] page = positionPages[index >>> PAGE_SHIFT];
            if (page != null)
            {
                final BlueprintPositionInfo cached = page[index & (PAGE_SIZE - 1)];
                if (cached != null) return cached.getBlockInfo();
            }
        }
        return new BlockInfo(pos.immutable(), getBlockState(pos), tileEntities[pos.getY()][pos.getZ()][pos.getX()]);
    }

    private Map<BlockPos, CompoundTag[]> getEntityIndex()
    {
        if (entitiesByPosition != null) return entitiesByPosition;
        if (entities.length == 0) return entitiesByPosition = Map.of();

        final Map<BlockPos, List<CompoundTag>> grouped = new HashMap<>();
        for (final CompoundTag data : entities)
        {
            if (data == null) continue;
            final ListTag loc = data.getList(ENTITY_POS, 6);
            // Preserve the existing integer conversion and entity order for legacy blueprints.
            final BlockPos pos = new BlockPos((int) loc.getDouble(0), (int) loc.getDouble(1), (int) loc.getDouble(2));
            if (contains(pos)) grouped.computeIfAbsent(pos, key -> new ArrayList<>(1)).add(data);
        }
        final Map<BlockPos, CompoundTag[]> result = new HashMap<>(grouped.size());
        grouped.forEach((pos, data) -> result.put(pos, data.toArray(NO_ENTITIES)));
        entitiesByPosition = result;
        return result;
    }

    /**
     * Sets the primary offset for the blueprint
     *
     * @param cachePrimaryOffset the primary offset
     */
    public void setCachePrimaryOffset(final BlockPos cachePrimaryOffset)
    {
        this.cachePrimaryOffset = cachePrimaryOffset == null ? null : cachePrimaryOffset.immutable();
    }

    /**
     * Get the primary block offset.
     * 
     * @return the cached offset or a freshly calculated one.
     */
    public final BlockPos getPrimaryBlockOffset()
    {
        if (cachePrimaryOffset == null)
        {
            cachePrimaryOffset = findPrimaryBlockOffset();
        }
        return cachePrimaryOffset;
    }

    /**
     * Find the primary block offset and return it.
     * 
     * @return the offset.
     */
    private BlockPos findPrimaryBlockOffset()
    {
        BlockPos anchor = null;
        for (int y = 0; y < sizeY; ++y)
        {
            for (int z = 0; z < sizeZ; ++z)
            {
                for (int x = 0; x < sizeX; ++x)
                {
                    final CompoundTag data = tileEntities[y][z][x];
                    if (palette.get(structure[y][z][x] & 0xFFFF).getBlock() instanceof IAnchorBlock
                          || data != null && data.contains(TAG_BLUEPRINTDATA))
                    {
                        if (anchor != null) return new BlockPos(sizeX / 2, 0, sizeZ / 2);
                        anchor = new BlockPos(x, y, z);
                    }
                }
            }
        }
        return anchor == null ? new BlockPos(sizeX / 2, 0, sizeZ / 2) : anchor;
    }

    /**
     * Reset the cache
     *
     * @param resetPrimaryOffset Reset the primary offset as well or not.
     */
    private void cacheReset(final boolean resetPrimaryOffset)
    {
        cacheBlockInfo = null;
        if (resetPrimaryOffset)
        {
            cachePrimaryOffset = null;
        }
        cacheBlockInfoMap = null;
        cacheEntitiesMap = null;
        entitiesByPosition = null;
        positionPages = null;
    }

    /**
     * Rotate the structure depending on the direction it's facing.
     *
     * @param localRotation times to rotateWithMirror.
     * @param localMirror   the mirror.
     * @param world    the world.
     */
    public void rotateWithMirror(final Rotation localRotation, final Mirror localMirror, final Level world)
    {
        // Both settings describe the final orientation. Undo the old transform
        // first. A reflection reverses the sense of the previous quarter-turn.
        if (rotation == localRotation && mirror == localMirror) return;
        final Mirror mirDifference;
        final Rotation rotDifference;
        if (mirror == localMirror || mirror != Mirror.NONE && localMirror != Mirror.NONE)
        {
            mirDifference = Mirror.NONE;
            final int halfTurn = mirror == localMirror ? 0 : 2;
            rotDifference = Rotation.values()[Math.floorMod(localRotation.ordinal() - rotation.ordinal() + halfTurn, 4)];
        }
        else
        {
            mirDifference = mirror == Mirror.NONE ? localMirror : mirror;
            rotDifference = localRotation.getRotated(rotation);
        }

        final BlockPos primaryOffset = getPrimaryBlockOffset();
        final BlockPos resultSize = transformedSize(new BlockPos(sizeX, sizeY, sizeZ), rotDifference);
        final short newSizeX = (short) resultSize.getX();
        final short newSizeY = (short) resultSize.getY();
        final short newSizeZ = (short) resultSize.getZ();

        final short[][][] newStructure = new short[newSizeY][newSizeZ][newSizeX];
        final CompoundTag[] newEntities = new CompoundTag[entities.length];
        final CompoundTag[][][] newTileEntities = new CompoundTag[newSizeY][newSizeZ][newSizeX];

        final List<BlockState> palette = new ArrayList<>(this.palette.size());
        for (int i = 0; i < this.palette.size(); i++)
        {
            palette.add(i, this.palette.get(i).mirror(mirDifference).rotate(rotDifference));
        }

        final BlockPos extremes = transformedBlockPos(sizeX, sizeY, sizeZ, mirDifference, rotDifference);
        int minX = extremes.getX() < 0 ? -extremes.getX() - 1 : 0;
        int minY = extremes.getY() < 0 ? -extremes.getY() - 1 : 0;
        int minZ = extremes.getZ() < 0 ? -extremes.getZ() - 1 : 0;

        final BlockPos alongX = transformedBlockPos(1, 0, 0, mirDifference, rotDifference);
        final BlockPos alongZ = transformedBlockPos(0, 0, 1, mirDifference, rotDifference);
        for (int y = 0; y < sizeY; ++y)
        {
            for (int z = 0; z < sizeZ; ++z)
            {
                int dstX = minX + z * alongZ.getX();
                int dstZ = minZ + z * alongZ.getZ();
                for (int x = 0; x < sizeX; ++x, dstX += alongX.getX(), dstZ += alongX.getZ())
                {
                    // Copy the palette index, including structure void. Index zero
                    // may be an arbitrary block in a third-party schematic.
                    newStructure[y][dstZ][dstX] = structure[y][z][x];
                    final CompoundTag compound = tileEntities[y][z][x];
                    if (compound != null)
                    {
                        final BlockPos tempPos = new BlockPos(dstX, y, dstZ);
                        compound.putInt("x", tempPos.getX());
                        compound.putInt("y", tempPos.getY());
                        compound.putInt("z", tempPos.getZ());

                        // TODO: ideally this would be generalised to any IRotatableBlockEntity or we would instead
                        //       reinflate the entity and use the Forge rotation method, but the latter requires a
                        //       Level with blockstate and entity and the former requires reinflating everything
                        //       before we can test whether it's rotatable or not, neither of which is ideal.  So
                        //       for now this is the minimal requirement.
                        if (compound.getString("id").equals("structurize:tagsubstitution"))
                        {
                            BlockEntityTagSubstitution.ReplacementBlock replacement =
                                    new BlockEntityTagSubstitution.ReplacementBlock(compound);
                            replacement = replacement.rotateWithMirror(tempPos, rotDifference, mirDifference, world);
                            replacement.write(compound);
                        }

                        if (compound.contains(TAG_BLUEPRINTDATA))
                        {
                            CompoundTag dataCompound = compound.getCompound(TAG_BLUEPRINTDATA);

                            // Rotate tag map
                            final Map<BlockPos, List<String>> tagPosMap = IBlueprintDataProviderBE.readTagPosMapFrom(dataCompound);
                            final Map<BlockPos, List<String>> newTagPosMap = new HashMap<>();

                            for (Map.Entry<BlockPos, List<String>> entry : tagPosMap.entrySet())
                            {
                                newTagPosMap.put(transformedBlockPos(entry.getKey(), mirDifference, rotDifference), entry.getValue());
                            }

                            IBlueprintDataProviderBE.writeMapToCompound(dataCompound, newTagPosMap);

                            // Rotate corners
                            BlockPos corner1 = BlockPosUtil.readFromNBT(dataCompound, TAG_CORNER_ONE);
                            BlockPos corner2 = BlockPosUtil.readFromNBT(dataCompound, TAG_CORNER_TWO);
                            corner1 = transformedBlockPos(corner1, mirDifference, rotDifference);
                            corner2 = transformedBlockPos(corner2, mirDifference, rotDifference);
                            BlockPosUtil.writeToNBT(dataCompound, TAG_CORNER_ONE, corner1);
                            BlockPosUtil.writeToNBT(dataCompound, TAG_CORNER_TWO, corner2);
                        }
                    }
                    newTileEntities[y][dstZ][dstX] = compound;
                }
            }
        }

        final BlockPos offset = new BlockPos(minX, minY, minZ);
        for (int i = 0; i < entities.length; i++)
        {
            final CompoundTag entitiesCompound = entities[i];
            if (entitiesCompound != null)
            {
                newEntities[i] = transformEntityInfoWithSettings(entitiesCompound, world, offset, rotDifference, mirDifference);
            }
        }

        BlockPos newOffsetPos = StructureTemplate.transform(primaryOffset, mirDifference, rotDifference, BlockPos.ZERO);

        setCachePrimaryOffset(newOffsetPos.offset(minX, minY, minZ));

        sizeX = newSizeX;
        sizeY = newSizeY;
        sizeZ = newSizeZ;

        this.palette = palette;
        this.structure = newStructure;
        this.entities = newEntities;
        this.tileEntities = newTileEntities;

        cacheReset(false);

        this.rotation = localRotation;
        this.mirror = localMirror;
    }

    /**
     * Calculate the transformed size from a blockpos.
     *
     * @param pos      the pos to transform
     * @param rotation the rotation to apply.
     * @return the resulting size.
     */
    public static BlockPos transformedSize(final BlockPos pos, final Rotation rotation)
    {
        switch (rotation)
        {
            case COUNTERCLOCKWISE_90:
            case CLOCKWISE_90:
                return new BlockPos(pos.getZ(), pos.getY(), pos.getX());

            default:
                return pos;
        }
    }

    
    public static BlockPos transformedBlockPos(final BlockPos pos, final Mirror mirror, final Rotation rotation)
    {
        return transformedBlockPos(pos.getX(), pos.getY(), pos.getZ(), mirror, rotation);
    }

    /**
     * Transforms a blockpos with mirror and rotation.
     *
     * @param xIn      the x input.
     * @param y        the y input.
     * @param zIn      the z input.
     * @param mirror   the mirror.
     * @param rotation the rotation.
     * @return the resulting position.
     */
    public static BlockPos transformedBlockPos(final int xIn, final int y, final int zIn, final Mirror mirror, final Rotation rotation)
    {
        int x = xIn;
        int z = zIn;

        boolean flag = true;

        switch (mirror)
        {
            case LEFT_RIGHT:
                z = -zIn;
                break;

            case FRONT_BACK:
                x = -xIn;
                break;

            default:
                flag = false;
        }

        switch (rotation)
        {
            case COUNTERCLOCKWISE_90:
                return new BlockPos(z, y, -x);

            case CLOCKWISE_90:
                return new BlockPos(-z, y, x);

            case CLOCKWISE_180:
                return new BlockPos(-x, y, -z);

            default:
                return flag ? new BlockPos(x, y, z) : new BlockPos(xIn, y, zIn);
        }
    }

    /**
     * Transform an entity and rotate it.
     *
     * @param entityInfo the entity nbt.
     * @param world      the world.
     * @param pos        the position.
     * @param rotation   the wanted rotation.
     * @param mirror     the mirror.
     * @return the updated nbt.
     */
    private CompoundTag transformEntityInfoWithSettings(final CompoundTag entityInfo,
        final Level world,
        final BlockPos pos,
        final Rotation rotation,
        final Mirror mirror)
    {
        final Optional<EntityType<?>> type = EntityType.by(entityInfo);
        if (type.isPresent())
        {
            final Entity finalEntity = type.get().create(world);

            if (finalEntity != null)
            {
                try
                {
                    EntityNbtUtils.load(finalEntity, entityInfo);

                    final Vec3 entityVec = Blueprint
                        .transformedVector3d(rotation,
                            mirror,
                            finalEntity instanceof HangingEntity hang ? Vec3.atCenterOf(hang.getPos()) : finalEntity.position())
                        .add(Vec3.atLowerCornerOf(pos));
                    finalEntity.setYRot(finalEntity.mirror(mirror));
                    finalEntity.setYRot(finalEntity.rotate(rotation));
                    finalEntity.moveTo(entityVec.x, entityVec.y, entityVec.z, finalEntity.getYRot(), finalEntity.getXRot());

                    return EntityNbtUtils.save(finalEntity);
                }
                catch (final Exception ex)
                {
                    Log.getLogger().error("Entity: " + type.get().getDescriptionId() + " failed to load. ", ex);
                    return null;
                }
            }
        }
        return null;
    }

    /**
     * Transform a Vector3d with rotation and mirror.
     *
     * @param rotation the rotation.
     * @param mirror   the mirror.
     * @param vec      the vec to transform.
     * @return the result.
     */
    private static Vec3 transformedVector3d(final Rotation rotation, final Mirror mirror, final Vec3 vec)
    {
        double xCoord = vec.x;
        double zCoord = vec.z;
        boolean flag = true;

        switch (mirror)
        {
            case LEFT_RIGHT:
                zCoord = 1.0D - zCoord;
                break;

            case FRONT_BACK:
                xCoord = 1.0D - xCoord;
                break;

            default:
                flag = false;
        }

        switch (rotation)
        {
            case COUNTERCLOCKWISE_90:
                return new Vec3(zCoord, vec.y, 1.0D - xCoord);

            case CLOCKWISE_90:
                return new Vec3(1.0D - zCoord, vec.y, xCoord);

            case CLOCKWISE_180:
                return new Vec3(1.0D - xCoord, vec.y, 1.0D - zCoord);

            default:
                return flag ? new Vec3(xCoord, vec.y, zCoord) : vec;
        }
    }

    private int getVolume()
    {
        return (int) sizeX * sizeY * sizeZ;
    }

    @Override
    public int hashCode()
    {
        final int prime = 31;
        int result = 1;
        result = prime * result + ((name == null) ? 0 : name.hashCode());
        result = prime * result + ((fileName == null) ? 0 : fileName.hashCode());
        result = prime * result + ((filePath == null) ? 0 : filePath.hashCode());
        result = prime * result + ((packName == null) ? 0 : packName.hashCode());
        result = prime * result + palleteSize;
        result = prime * result + entities.length;
        result = prime * result + tileEntities.length;
        result = prime * result + getVolume();
        return result;
    }

    @Override
    public boolean equals(final Object obj)
    {
        if (this == obj)
        {
            return true;
        }
        if (!(obj instanceof Blueprint))
        {
            return false;
        }
        final Blueprint other = (Blueprint) obj;
        return Objects.equals(name, other.name)
                 && Objects.equals(fileName, other.fileName)
                 && Objects.equals(filePath, other.filePath)
                 && Objects.equals(packName, other.packName)
                 && palleteSize == other.palleteSize
                 && entities.length == other.entities.length
                 && tileEntities.length == other.tileEntities.length
                 && getVolume() == other.getVolume();
    }

    /**
     * Set the render source of the blueprint.
     * This will be included in the hash to differentiate.
     * This is supposed to be used for static blueprints that are not moved around only.
     * @param pos the source position.
     */
    public void setRenderSource(final BlockPos pos)
    {
        this.renderSource = pos;
    }

    /**
     * Get blueprint info at position.
     * 
     * @param pos             the position
     * @param includeEntities if entities should be included.
     * @return the info object.
     */
    public BlueprintPositionInfo getBluePrintPositionInfo(final BlockPos pos, final boolean includeEntities)
    {
        if (!contains(pos)) return new BlueprintPositionInfo(pos, null, NO_ENTITIES);

        // Allocate only pages actually visited by builders. Multiple passes over unchanged
        // cells reuse immutable coordinates and the same state/NBT and entity snapshots.
        final int index = indexOf(pos);
        if (positionPages == null)
        {
            positionPages = new BlueprintPositionInfo[((getVolume() - 1) >>> PAGE_SHIFT) + 1][];
        }
        BlueprintPositionInfo[] page = positionPages[index >>> PAGE_SHIFT];
        if (page == null)
        {
            page = new BlueprintPositionInfo[PAGE_SIZE];
            positionPages[index >>> PAGE_SHIFT] = page;
        }
        final int within = index & (PAGE_SIZE - 1);
        BlueprintPositionInfo entry = page[within];
        if (entry == null)
        {
            final BlockInfo info = getBlockInfo(pos);
            final CompoundTag[] at = entities.length == 0 ? NO_ENTITIES : getEntityIndex().getOrDefault(pos, NO_ENTITIES);
            entry = new BlueprintPositionInfo(info.getPos(), info, at);
            page[within] = entry;
        }
        if (includeEntities || entry.getEntities().length == 0) return entry;
        return new BlueprintPositionInfo(entry.getPos(), entry.getBlockInfo(), NO_ENTITIES);
    }

    /**
     * Get the blockstate at a pos.
     * 
     * @param pos the pos.
     * @return the blockstate.
     */
    public BlockState getBlockState(final BlockPos pos)
    {
        return palette.get(structure[pos.getY()][pos.getZ()][pos.getX()] & 0xFFFF);
    }

    @Nullable
    public BlockState getRawBlockState(final BlockPos pos)
    {
        return contains(pos) ? getBlockState(pos) : null;
    }

    public Function<BlockPos, BlockState> getRawBlockStateFunction()
    {
        return this::getRawBlockState;
    }

    /**
     * Get the mirror value
     * @return
     */
    public Mirror getMirror()
    {
        return mirror;
    }

    /**
     * Get the rotation value
     * @return
     */
    public Rotation getRotation()
    {
        return rotation;
    }
}
