package com.minecolonies.coremod.client.render.worldevent;

import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.util.Log;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Rotation;
import org.jetbrains.annotations.Nullable;

import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;

import static com.minecolonies.api.util.constant.Constants.STORAGE_STYLE;

/** One non-blocking attempt per marker per world or resource reload. */
final class MarkerTemplate
{
    private final String path;
    private Future<Blueprint> pending;
    private LocalBlueprintPreview preview;
    private boolean requested;

    MarkerTemplate(final String path)
    {
        this.path = path;
    }

    void clear()
    {
        pending = null;
        preview = null;
        requested = false;
    }

    @Nullable
    LocalBlueprintPreview get()
    {
        if (!requested)
        {
            requested = true;
            pending = StructurePacks.getBlueprintFuture(STORAGE_STYLE, path);
        }
        if (pending != null && pending.isDone())
        {
            try
            {
                final Blueprint blueprint = pending.get();
                if (blueprint != null) preview = new LocalBlueprintPreview(blueprint, BlockPos.ZERO, Rotation.NONE, false);
            }
            catch (final InterruptedException interrupted)
            {
                Thread.currentThread().interrupt();
            }
            catch (final CancellationException | ExecutionException failure)
            {
                Log.getLogger().warn("Could not load marker {}", path, failure);
            }
            finally
            {
                pending = null;
            }
        }
        return preview;
    }
}
