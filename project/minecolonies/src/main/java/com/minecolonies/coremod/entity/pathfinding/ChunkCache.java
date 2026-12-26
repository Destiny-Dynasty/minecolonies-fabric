package com.minecolonies.coremod.entity.pathfinding;

import com.minecolonies.api.colony.IColonyTagCapability;
import com.minecolonies.fabric.capability.CapabilityHooks;
import com.minecolonies.fabric.compat.FabricVanillaCompat;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biomes;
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

public class ChunkCache implements LevelReader
{
    /**
     * Dimensiontype.
     */
    private final DimensionType  dimType;
    protected     int            chunkX;
    protected     int            chunkZ;
    private LevelChunk[] chunkArray;
    private int width;
    private int depth;
    private Long2ObjectOpenHashMap<LevelChunk> sparseChunks;
    private Long2IntOpenHashMap claimWeights;
    /** True when no entity-ticking chunk was available in the search rectangle. */
    protected boolean empty;
    /**
     * Reference to the World object.
     */
    protected     Level          world;

    /**
     * Dimension limits
     */
    private final int skyDarken;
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
        this.skyDarken = worldIn.getSkyDarken();

        if (worldIn.getChunkSource() instanceof ServerChunkCache source)
        {
            final LongSet visible = FabricVanillaCompat.visibleChunkKeys(source);
            width = maxX - chunkX + 1;
            depth = maxZ - chunkZ + 1;
            final BlockPos.MutableBlockPos origin = new BlockPos.MutableBlockPos();
            // Dense for short movements, sparse for routes across unloaded terrain.
            // Never allocate or scan a rectangle larger than the visible chunk set.
            if (width > 0 && depth > 0 && (long) width * depth <= visible.size())
            {
                chunkArray = new LevelChunk[width * depth];
                int offset = 0;
                for (int x = chunkX; x <= maxX; x++)
                {
                    for (int z = chunkZ; z <= maxZ; z++)
                    {
                        chunkArray[offset++] = captureChunk(source, ChunkPos.asLong(x, z), origin);
                    }
                }
            }
            else
            {
                sparseChunks = new Long2ObjectOpenHashMap<>();
                for (final LongIterator it = visible.iterator(); it.hasNext(); )
                {
                    final long key = it.nextLong();
                    final int x = ChunkPos.getX(key);
                    final int z = ChunkPos.getZ(key);
                    if (x >= chunkX && x <= maxX && z >= chunkZ && z <= maxZ)
                    {
                        final LevelChunk chunk = captureChunk(source, key, origin);
                        if (chunk != null) sparseChunks.put(key, chunk);
                    }
                }
            }
        }
        this.dimType = type;

        minBuildHeight = worldIn.getMinBuildHeight();
        maxBuildHeight = worldIn.getMaxBuildHeight();
    }

    @Nullable
    private LevelChunk captureChunk(final ServerChunkCache source, final long key, final BlockPos.MutableBlockPos origin)
    {
        // The old pre-check used getChunkNow, then read the same holder again.
        // A full visible holder was always required. Never load or wait for a chunk.
        final ChunkHolder holder = FabricVanillaCompat.getVisibleChunk(source, key);
        if (holder == null) return null;
        final LevelChunk chunk = holder.getFullChunkFuture().getNow(ChunkHolder.UNLOADED_LEVEL_CHUNK).left().orElse(null);
        if (chunk == null || world instanceof ServerLevel server
              && !server.isPositionEntityTicking(origin.set(ChunkPos.getX(key) << 4, 0, ChunkPos.getZ(key) << 4)))
        {
            return null;
        }
        empty = false;
        return chunk;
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
        return i >= 0 && i < width && j >= 0 && j < depth ? chunkArray[i * depth + j] : null;
    }

    /**
     * Optional server-thread capture for jobs needing colony boundaries. A
     * positive value means owned, weighted as in the pathway heuristic.
     * Ordinary movement doesn't inspect or allocate any claims.
     */
    public void captureClaims(final int colonyId)
    {
        claimWeights = new Long2IntOpenHashMap();
        if (chunkArray != null)
        {
            for (final LevelChunk chunk : chunkArray)
            {
                if (chunk != null) captureClaims(chunk, colonyId);
            }
        }
        else if (sparseChunks != null)
        {
            for (final LevelChunk chunk : sparseChunks.values()) captureClaims(chunk, colonyId);
        }
    }

    private void captureClaims(final LevelChunk chunk, final int colonyId)
    {
        final IColonyTagCapability claims = CapabilityHooks.findClaims(chunk);
        if (claims != null && claims.getOwningColony() == colonyId)
        {
            claimWeights.put(chunk.getPos().toLong(), 1 + claims.getAllClaimingBuildings().size());
        }
    }

    public int claimWeight(final BlockPos pos)
    {
        return claimWeights == null ? 0 : claimWeights.get(ChunkPos.asLong(pos));
    }

    /** Whether this capture contains no usable chunks. */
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
        // CHECK in LevelChunk can still promote a pending block entity. Never
        // create, remove or deserialize live block entities on a path worker.
        return chunk == null ? null : chunk.getBlockEntities().get(pos);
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
        final LevelChunk chunk = getCachedChunk(x >> 2, z >> 2);
        return chunk == null ? registryAccess().registryOrThrow(Registries.BIOME).getHolderOrThrow(Biomes.PLAINS)
                             : chunk.getNoiseBiome(x, y, z);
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
        return new BlockPos(pos.getX(), getHeight(heightmapType, pos.getX(), pos.getZ()), pos.getZ());
    }

    @Override
    public int getHeight(final Heightmap.Types heightmapType, final int x, final int z)
    {
        final LevelChunk chunk = getCachedChunk(x >> 4, z >> 4);
        // Avoid the lazy heightmap initialization in ChunkAccess on a worker.
        return chunk != null && chunk.hasPrimedHeightmap(heightmapType)
                 ? chunk.getHeight(heightmapType, x & 15, z & 15) + 1 : minBuildHeight;
    }

    @Override
    public int getSkyDarken()
    {
        return skyDarken;
    }

    @Override
    public BiomeManager getBiomeManager()
    {
        return world.getBiomeManager().withDifferentSource(this);
    }

    @Override
    public WorldBorder getWorldBorder()
    {
        return world.getWorldBorder();
    }

    @Override
    public boolean isUnobstructed(@Nullable final Entity entityIn, final VoxelShape shape)
    {
        // This block-only view has no dynamic entity collision list.
        return true;
    }

    @Override
    public List<VoxelShape> getEntityCollisions(@org.jetbrains.annotations.Nullable final Entity p_186427_, final AABB p_186428_)
    {
        return List.of();
    }

    @Override
    public int getDirectSignal(BlockPos pos, Direction direction)
    {
        return this.getBlockState(pos).getDirectSignal(this, pos, direction);
    }

    @Override
    public RegistryAccess registryAccess()
    {
        return world.registryAccess();
    }

    @Override
    public FeatureFlagSet enabledFeatures()
    {
        return world.enabledFeatures();
    }

    @Override
    public boolean isClientSide()
    {
        return false;
    }

    @Override
    public int getSeaLevel()
    {
        return world.getSeaLevel();
    }

    @Override
    public @NotNull DimensionType dimensionType()
    {
        return dimType;
    }

    @Override
    public float getShade(final Direction direction, final boolean b)
    {
        return world.getShade(direction, b);
    }

    @Override
    public LevelLightEngine getLightEngine()
    {
        return world.getLightEngine();
    }
}
