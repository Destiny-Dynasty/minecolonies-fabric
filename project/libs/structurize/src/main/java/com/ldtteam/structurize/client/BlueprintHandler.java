package com.ldtteam.structurize.client;

import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.storage.rendering.types.BlueprintPreviewData;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** Bounded render-thread cache. File names, rotations and hash codes are not blueprint identities. */
public final class BlueprintHandler
{
    private static final BlueprintHandler INSTANCE = new BlueprintHandler();
    private static final int CACHE_SIZE = 8;
    private static final long MAX_BYTES = 32L << 20;
    private static final long CACHE_EVICT_TIME = 15_000L;

    private final Map<Blueprint, BlueprintRenderer> renderers = new IdentityHashMap<>();
    private long cachedBytes;

    private BlueprintHandler()
    {
    }

    public static BlueprintHandler getInstance()
    {
        return INSTANCE;
    }

    public void draw(final BlueprintPreviewData preview, final BlockPos pos, final WorldRenderContext context)
    {
        draw(preview, pos, null, context);
    }

    public void drawAtListOfPositions(final BlueprintPreviewData preview, final List<BlockPos> points, final WorldRenderContext context)
    {
        if (!points.isEmpty()) draw(preview, null, points, context);
    }

    private void draw(final BlueprintPreviewData preview, final BlockPos pos, final List<BlockPos> points, final WorldRenderContext context)
    {
        final Blueprint blueprint = preview == null ? null : preview.getBlueprint();
        if (blueprint == null) return;
        final var profiler = Minecraft.getInstance().getProfiler();
        profiler.push("struct_render_cache");
        try
        {
            final BlueprintRenderer renderer = renderers.computeIfAbsent(blueprint, BlueprintRenderer::buildRendererForBlueprint);
            final long previous = renderer.bytes();
            renderer.lastDraw = Util.getMillis();
            try
            {
                if (points == null) renderer.draw(preview, pos, context);
                else for (final BlockPos point : points) renderer.draw(preview, point, context);
            }
            finally
            {
                cachedBytes += renderer.bytes() - previous;
                while (renderers.size() > CACHE_SIZE || (cachedBytes > MAX_BYTES && renderers.size() > 1))
                {
                    Blueprint oldest = null;
                    long last = Long.MAX_VALUE;
                    for (final var entry : renderers.entrySet())
                    {
                        if (entry.getKey() != blueprint && entry.getValue().lastDraw < last)
                        {
                            oldest = entry.getKey();
                            last = entry.getValue().lastDraw;
                        }
                    }
                    release(renderers.remove(oldest));
                }
            }
        }
        finally
        {
            profiler.pop();
        }
    }

    private void release(final BlueprintRenderer renderer)
    {
        cachedBytes -= renderer.bytes();
        renderer.close();
    }

    public void cleanCache()
    {
        if (renderers.isEmpty()) return;
        final long cutoff = Util.getMillis() - CACHE_EVICT_TIME;
        final var entries = renderers.values().iterator();
        while (entries.hasNext())
        {
            final BlueprintRenderer renderer = entries.next();
            if (renderer.lastDraw < cutoff)
            {
                entries.remove();
                release(renderer);
            }
        }
    }

    public void clearCache()
    {
        renderers.values().forEach(BlueprintRenderer::close);
        renderers.clear();
        cachedBytes = 0;
    }
}
