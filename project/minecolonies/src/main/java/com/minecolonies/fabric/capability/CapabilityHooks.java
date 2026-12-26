package com.minecolonies.fabric.capability;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyTagCapability;
import com.minecolonies.coremod.event.capabilityproviders.MinecoloniesChunkCapabilityProvider;
import com.minecolonies.coremod.event.capabilityproviders.MinecoloniesWorldCapabilityProvider;
import com.minecolonies.coremod.event.capabilityproviders.MinecoloniesWorldColonyManagerCapabilityProvider;
import com.minecolonies.fabric.inventory.InvWrapper;
import com.minecolonies.fabric.inventory.SidedInvWrapper;
import com.minecolonies.fabric.inventory.IItemHandler;
import com.minecolonies.fabric.util.LazyOptional;
import net.minecraft.core.Direction;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.nbt.CompoundTag;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Runtime bridge for the small Forge-capability compatibility API.
 *
 * <p>Fabric 1.20.1 does not add methods to vanilla {@code Level}, chunks or
 * block entities.  Callers therefore route lookups through this class.  The
 * providers are retained per live object, which gives world/chunk state the
 * same lifetime semantics as the old attached capabilities without requiring
 * invasive mixins just to compile and bootstrap the port.</p>
 */
public final class CapabilityHooks
{
    private static final Map<Object, List<ICapabilityProvider>> ATTACHED =
        Collections.synchronizedMap(new WeakHashMap<>());

    private CapabilityHooks()
    {
    }

    public static synchronized void attach(final Object target, final ICapabilityProvider provider)
    {
        if (target == null || provider == null)
        {
            return;
        }
        synchronized (ATTACHED)
        {
            final List<ICapabilityProvider> providers = new ArrayList<>(ATTACHED.getOrDefault(target, List.of()));
            providers.add(provider);
            ATTACHED.put(target, List.copyOf(providers));
        }
    }

    public static <T> LazyOptional<T> getCapability(final Object target, final Capability<T> capability, final Direction side)
    {
        if (target == null || capability == null)
        {
            return LazyOptional.empty();
        }

        if (target instanceof ChunkClaimAccess chunk && capability == IColony.CLOSE_COLONY_CAP)
        {
            return chunk.minecolonies$getClaims(true).getCapability(capability, side);
        }

        if (target instanceof ICapabilityProvider provider)
        {
            final LazyOptional<T> result = provider.getCapability(capability, side);
            if (result.isPresent())
            {
                return result;
            }
        }

        // A level can be read recursively by its loading thread. Other threads must wait
        // until deserialization completes before observing that published provider.
        List<ICapabilityProvider> providers = target instanceof Level ? ensureDefaultProviders(target) : ATTACHED.get(target);
        if (providers == null && (target instanceof Container || target instanceof Player))
        {
            providers = ensureDefaultProviders(target);
        }
        if (providers != null)
        {
            for (int i = 0; i < providers.size(); ++i)
            {
                final LazyOptional<T> result = providers.get(i).getCapability(capability, side);
                if (result.isPresent())
                {
                    return result;
                }
            }
        }
        return LazyOptional.empty();
    }

    /** Adapts a vanilla/Fabric object to the provider-shaped inventory API. */
    public static ICapabilityProvider asProvider(final Object target)
    {
        if (target instanceof ICapabilityProvider provider)
        {
            return provider;
        }
        return new ICapabilityProvider()
        {
            @Override
            public <T> LazyOptional<T> getCapability(final Capability<T> capability, final Direction side)
            {
                return CapabilityHooks.getCapability(target, capability, side);
            }
        };
    }

    private static synchronized List<ICapabilityProvider> ensureDefaultProviders(final Object target)
    {
        final List<ICapabilityProvider> existing = ATTACHED.get(target);
        if (existing != null) return existing;

        final List<ICapabilityProvider> providers = new ArrayList<>();
        if (target instanceof Level)
        {
            if (target instanceof ServerLevel serverLevel)
            {
                providers.add(MinecoloniesChunkUpdateSavedData.get(serverLevel).getProvider());
                providers.add(MinecoloniesColonySavedData.get(serverLevel).getProvider());
            }
            else
            {
                providers.add(new MinecoloniesWorldCapabilityProvider());
                providers.add(new MinecoloniesWorldColonyManagerCapabilityProvider());
            }
        }
        else if (target instanceof Container container)
        {
            providers.add(containerProvider(container));
        }
        else if (target instanceof Player player)
        {
            providers.add(containerProvider(player.getInventory()));
        }

        // Publish before deserialization: colony loading can look up the level recursively.
        final List<ICapabilityProvider> snapshot = List.copyOf(providers);
        ATTACHED.put(target, snapshot);
        if (target instanceof ServerLevel serverLevel)
        {
            MinecoloniesColonySavedData.get(serverLevel).initializeProvider();
        }
        return snapshot;
    }

    /** Read without allocating an empty capability for every chunk loaded, saved or queried. */
    @Nullable
    public static IColonyTagCapability findClaims(final LevelChunk chunk)
    {
        final MinecoloniesChunkCapabilityProvider provider = ((ChunkClaimAccess) chunk).minecolonies$getClaims(false);
        return provider == null ? null : provider.claims();
    }

    public static int getOwningColony(final LevelChunk chunk)
    {
        final IColonyTagCapability claims = findClaims(chunk);
        return claims == null ? 0 : claims.getOwningColony();
    }

    @Nullable
    public static CompoundTag writeChunkData(final LevelChunk chunk)
    {
        final MinecoloniesChunkCapabilityProvider provider = ((ChunkClaimAccess) chunk).minecolonies$getClaims(false);
        return provider == null || provider.claims().isEmpty() ? null : (CompoundTag) provider.serializeNBT();
    }

    public static void readChunkData(final LevelChunk chunk, final CompoundTag data)
    {
        // Older builds wrote a full, empty tag even in dimensions without colonies.
        final MinecoloniesChunkCapabilityProvider provider =
          ((ChunkClaimAccess) chunk).minecolonies$getClaims(!IColonyTagCapability.Storage.isEmpty(data));
        if (provider != null) provider.deserializeNBT(data);
    }

    /** Remove world-owned providers only after their final save has completed. */
    public static void releaseLevel(final Level level)
    {
        if (level == null) { return; }
        synchronized (ATTACHED)
        {
            ATTACHED.keySet().removeIf(target -> target == level
                || target instanceof LevelChunk chunk && chunk.getLevel() == level
                || target instanceof net.minecraft.world.level.block.entity.BlockEntity entity && entity.getLevel() == level
                || target instanceof Player player && player.level() == level);
        }
    }

    private static ICapabilityProvider containerProvider(final Container container)
    {
        // Weak keys alone do not help if a cached handler strongly references its key.
        // Reuse live handlers, while permitting an unreferenced inventory/handler pair to be collected.
        final java.lang.ref.WeakReference<Container> target = new java.lang.ref.WeakReference<>(container);
        final Map<Direction, java.lang.ref.WeakReference<IItemHandler>> handlers = new java.util.HashMap<>();
        return new ICapabilityProvider()
        {
            @Override
            public synchronized <T> LazyOptional<T> getCapability(final Capability<T> capability, final Direction side)
            {
                if (capability != ForgeCapabilities.ITEM_HANDLER) { return LazyOptional.empty(); }
                final Container inventory = target.get();
                if (inventory == null || inventory instanceof net.minecraft.world.level.block.entity.BlockEntity entity && entity.isRemoved())
                { return LazyOptional.empty(); }
                final Direction face = inventory instanceof net.minecraft.world.WorldlyContainer ? side : null;
                final java.lang.ref.WeakReference<IItemHandler> cached = handlers.get(face);
                IItemHandler handler = cached == null ? null : cached.get();
                if (handler == null)
                {
                    handler = inventory instanceof net.minecraft.world.WorldlyContainer sided && face != null
                        ? new SidedInvWrapper(sided, face) : new InvWrapper(inventory);
                    handlers.put(face, new java.lang.ref.WeakReference<>(handler));
                }
                final IItemHandler resolved = handler;
                return LazyOptional.of(() -> resolved).cast();
            }
        };
    }
}
