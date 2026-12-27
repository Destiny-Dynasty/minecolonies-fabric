package com.minecolonies.fabric.capability;

import com.minecolonies.coremod.entity.ai.citizen.builder.PendingTapeRemovals;
import com.minecolonies.coremod.event.capabilityproviders.MinecoloniesWorldColonyManagerCapabilityProvider;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;

/** Persists the per-dimension colony capability through Minecraft's normal world-save pipeline. */
public final class MinecoloniesColonySavedData extends ColonySavedData
{
    private static final String DATA_ID = "minecolonies_colonies";

    private final PendingTapeRemovals tape = new PendingTapeRemovals();
    private CompoundTag storedState;
    private MinecoloniesWorldColonyManagerCapabilityProvider provider;
    private final boolean loadedFromDisk;
    private boolean claimsMigrated;
    private RuntimeException loadFailure;
    private boolean initializing;

    private MinecoloniesColonySavedData()
    {
        storedState = null;
        loadedFromDisk = false;
    }

    private MinecoloniesColonySavedData(final CompoundTag storedState)
    {
        this.storedState = storedState.copy();
        tape.read(storedState);
        loadedFromDisk = true;
        claimsMigrated = storedState.getInt("minecolonies:claims_version") >= 1;
    }

    public static MinecoloniesColonySavedData get(final ServerLevel level)
    {
        return level.getDataStorage().computeIfAbsent(
            MinecoloniesColonySavedData::new,
            MinecoloniesColonySavedData::new,
            DATA_ID);
    }

    public MinecoloniesWorldColonyManagerCapabilityProvider getProvider()
    {
        if (provider == null)
        {
            provider = new MinecoloniesWorldColonyManagerCapabilityProvider();
        }
        return provider;
    }

    /** Bind the provider to the level BEFORE loading: colony loading can look it up recursively. */
    public void initializeProvider()
    {
        if (storedState != null && !initializing)
        {
            initializing = true;
            try
            {
                getProvider().deserializeNBT(storedState);
                storedState = null;
            }
            catch (final RuntimeException exception)
            {
                loadFailure = exception;
                throw exception;
            }
            finally
            {
                initializing = false;
            }
        }
    }

    public PendingTapeRemovals tape()
    {
        return tape;
    }

    public boolean wasLoadedFromDisk()
    {
        return loadedFromDisk;
    }

    public boolean needsClaimMigration()
    {
        return !claimsMigrated;
    }

    public void finishClaimMigration()
    {
        claimsMigrated = true;
        setDirty();
    }

    @Override
    public CompoundTag save(final CompoundTag tag)
    {
        if (loadFailure != null)
        {
            throw new IllegalStateException("Refusing to overwrite colony data after a failed native load", loadFailure);
        }
        final CompoundTag result;
        if (storedState != null)
        {
            // The provider has not finished loading. Do not modify its input.
            result = tag.merge(storedState);
        }
        else
        {
            result = provider == null ? tag : payload(tag, (CompoundTag) provider.serializeNBT());
        }
        tape.write(result);
        result.putInt("minecolonies:claims_version", claimsMigrated ? 1 : 0);
        return result;
    }

    /** Keeps the snapshot eligible for Minecraft's periodic and shutdown saves. */
    public static void markDirty(final ServerLevel level)
    {
        get(level).setDirty();
    }
}
