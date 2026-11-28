package com.minecolonies.coremod.entity.pathfinding;

import com.minecolonies.api.util.WorldUtil;
import com.minecolonies.fabric.compat.FabricVanillaCompat;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import com.minecolonies.fabric.dist.Dist;
import com.minecolonies.fabric.dist.OnlyIn;
import org.jetbrains.annotations.NotNull;

import org.jetbrains.annotations.Nullable;
import java.util.List;
import java.util.Set;

public class ChunkCache implements LevelReader
{
    /**
     * Dimensiontype.
     */
    private final DimensionType  dimType;
    protected     int            chunkX;
    protected     int            chunkZ;
    protected     LevelChunk[][] chunkArray = new LevelChunk[0][];
    private Long2ObjectOpenHashMap<LevelChunk> sparseChunks;
    /**
     * set by !chunk.getAreLevelsEmpty
     */
    protected     boolean        empty;
    /**
     * Reference to the World object.
     */
    protected     Level          world;

    /**
     * Dimension limits
     */
    private final int minBuildHeight;
    private final int maxBuildHeight;

    public ChunkCache(Level worldIn, BlockPos posFromIn, BlockPos posToIn, int subIn, final DimensionType type)
    {
        this.world = worldIn;
        this.chunkX = posFromIn.getX() - subIn >> 4;
        this.chunkZ = posFromIn.getZ() - subIn >> 4;
        final int maxX = posToIn.getX() + subIn >> 4;
        final int maxZ = posToIn.getZ() + subIn >> 4;
        this.empty = true;

        if (worldIn.getChunkSource() instanceof ServerChunkCache source)
        {
            final Set<Long> visible = FabricVanillaCompat.getVisibleChunkKeys(source);
            final int width = maxX - chunkX + 1;
            final int depth = maxZ - chunkZ + 1;
            // Keep nearby lookups dense. For distant goals, the intervening
            // rectangle can be orders of magnitude larger than the loaded world.
            if ((long) width * depth <= visible.size())
            {
                chunkArray = new LevelChunk[width][depth];
                for (int x = chunkX; x <= maxX; x++)
                {
                    for (int z = chunkZ; z <= maxZ; z++)
                    {
                        chunkArray[x - chunkX][z - chunkZ] = captureChunk(source, x, z);
                    }
                }
            }
            else
            {
                sparseChunks = new Long2ObjectOpenHashMap<>();
                for (final long key : visible)
                {
                    final int x = ChunkPos.getX(key);
                    final int z = ChunkPos.getZ(key);
                    if (x >= chunkX && x <= maxX && z >= chunkZ && z <= maxZ)
                    {
                        final LevelChunk chunk = captureChunk(source, x, z);
                        if (chunk != null)
                        {
                            sparseChunks.put(key, chunk);
                        }
                    }
                }
            }
        }
        this.dimType = type;

        minBuildHeight = worldIn.getMinBuildHeight();
        maxBuildHeight = worldIn.getMaxBuildHeight();
    }

    @Nullable
    private LevelChunk captureChunk(final ServerChunkCache source, final int x, final int z)
    {
        if (!WorldUtil.isEntityChunkLoaded(world, new ChunkPos(x, z)))
        {
            return null;
        }
        final ChunkHolder holder = FabricVanillaCompat.getVisibleChunk(source, ChunkPos.asLong(x, z));
        return holder == null ? null : holder.getFullChunkFuture().getNow(ChunkHolder.UNLOADED_LEVEL_CHUNK).left().orElse(null);
    }

    @Nullable
    private LevelChunk getCachedChunk(final int x, final int z)
    {
        if (sparseChunks != null)
        {
            return sparseChunks.get(ChunkPos.asLong(x, z));
        }
        final int i = x - chunkX;
        final int j = z - chunkZ;
        return i >= 0 && i < chunkArray.length && j >= 0 && j < chunkArray[i].length ? chunkArray[i][j] : null;
    }

    /**
     * set by !chunk.getAreLevelsEmpty
     *
     * @return if so.
     */
    @OnlyIn(Dist.CLIENT)
    public boolean isEmpty()
    {
        return this.empty;
    }

    @Nullable
    @Override
    public BlockEntity getBlockEntity(@NotNull BlockPos pos)
    {
        return this.getTileEntity(pos, LevelChunk.EntityCreationType.CHECK); // Forge: don't modify world from other threads
    }

    @Nullable
    public BlockEntity getTileEntity(BlockPos pos, LevelChunk.EntityCreationType createType)
    {
        final LevelChunk chunk = getCachedChunk(pos.getX() >> 4, pos.getZ() >> 4);
        return chunk == null ? null : chunk.getBlockEntity(pos, createType);
    }

    @Override
    public int getMinBuildHeight()
    {
        return minBuildHeight;
    }

    @Override
    public int getMaxBuildHeight()
    {
        return maxBuildHeight;
    }

    @NotNull
    @Override
    public BlockState getBlockState(BlockPos pos)
    {
        if (pos.getY() >= getMinBuildHeight() && pos.getY() < getMaxBuildHeight())
        {
            final LevelChunk chunk = getCachedChunk(pos.getX() >> 4, pos.getZ() >> 4);
            if (chunk != null)
            {
                return chunk.getBlockState(pos);
            }
        }

        return Blocks.AIR.defaultBlockState();
    }

    @Override
    public FluidState getFluidState(final BlockPos pos)
    {
        if (pos.getY() >= getMinBuildHeight() && pos.getY() < getMaxBuildHeight())
        {
            final LevelChunk chunk = getCachedChunk(pos.getX() >> 4, pos.getZ() >> 4);
            if (chunk != null)
            {
                return chunk.getFluidState(pos);
            }
        }

        return Fluids.EMPTY.defaultFluidState();
    }

    @Override
    public Holder<Biome> getUncachedNoiseBiome(final int x, final int y, final int z)
    {
        return null;
    }

    /**
     * Checks to see if an air block exists at the provided location. Note that this only checks to see if the blocks material is set to air, meaning it is possible for non-vanilla
     * blocks to still pass this check.
     */
    @Override
    public boolean isEmptyBlock(BlockPos pos)
    {
        BlockState state = this.getBlockState(pos);
        return state.isAir();
    }

    @Nullable
    @Override
    public ChunkAccess getChunk(final int x, final int z, final ChunkStatus requiredStatus, final boolean nonnull)
    {
        return getCachedChunk(x, z);
    }

    @Override
    public boolean hasChunk(final int chunkX, final int chunkZ)
    {
        return getCachedChunk(chunkX, chunkZ) != null;
    }

    @Override
    public BlockPos getHeightmapPos(final Heightmap.Types heightmapType, final BlockPos pos)
    {
        return null;
    }

    @Override
    public int getHeight(final Heightmap.Types heightmapType, final int x, final int z)
    {
        return 0;
    }

    @Override
    public int getSkyDarken()
    {
        return 0;
    }

    @Override
    public BiomeManager getBiomeManager()
    {
        return null;
    }

    @Override
    public WorldBorder getWorldBorder()
    {
        return null;
    }

    @Override
    public boolean isUnobstructed(@Nullable final Entity entityIn, final VoxelShape shape)
    {
        return false;
    }

    @Override
    public List<VoxelShape> getEntityCollisions(@org.jetbrains.annotations.Nullable final Entity p_186427_, final AABB p_186428_)
    {
        return null;
    }

    @Override
    public int getDirectSignal(BlockPos pos, Direction direction)
    {
        return this.getBlockState(pos).getDirectSignal(this, pos, direction);
    }

    @Override
    public RegistryAccess registryAccess()
    {
        return RegistryAccess.EMPTY;
    }

    @Override
    public FeatureFlagSet enabledFeatures()
    {
        return FeatureFlagSet.of();
    }

    @Override
    public boolean isClientSide()
    {
        return false;
    }

    @Override
    public int getSeaLevel()
    {
        return 0;
    }

    @Override
    public @NotNull DimensionType dimensionType()
    {
        return dimType;
    }

    @Override
    public float getShade(final Direction direction, final boolean b)
    {
        return 0;
    }

    @Override
    public LevelLightEngine getLightEngine()
    {
        return null;
    }
}
