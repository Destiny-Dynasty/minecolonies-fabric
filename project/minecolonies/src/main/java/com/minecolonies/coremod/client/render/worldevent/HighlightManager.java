package com.minecolonies.coremod.client.render.worldevent;

import com.minecolonies.coremod.client.render.worldevent.highlightmanager.IHighlightRenderData;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

public class HighlightManager
{
    /**
     * A position to highlight with a unique id.
     */
    private static final Map<String, HighlightRenderDataContainer> HIGHLIGHT_ITEMS = new HashMap<>();

    static boolean hasHighlights()
    {
        return !HIGHLIGHT_ITEMS.isEmpty();
    }

    static void cleanup()
    {
        HIGHLIGHT_ITEMS.values().forEach(item -> item.data.discard());
        HIGHLIGHT_ITEMS.clear();
    }

    static void render(final WorldEventContext context)
    {
        if (HIGHLIGHT_ITEMS.isEmpty())
        {
            return;
        }

        final long worldTime = context.clientLevel.getGameTime();

        final var entries = HIGHLIGHT_ITEMS.values().iterator();
        while (entries.hasNext())
        {
            final HighlightRenderDataContainer item = entries.next();
            item.attemptStart(context);
            if (item.isExpired(worldTime))
            {
                entries.remove();
                item.data.stopRender(context);
            }
            else
            {
                item.data.render(context);
            }
        }
    }

    /** Clear one search or placement without disturbing overlapping names or quest markers. */
    public static void clearGroup(final String group)
    {
        final String prefix = group + "/";
        HIGHLIGHT_ITEMS.entrySet().removeIf(entry -> {
            if (!entry.getKey().startsWith(prefix)) return false;
            entry.getValue().data.discard();
            return true;
        });
    }

    public static void addToGroup(final String group, final long id, final IHighlightRenderData data)
    {
        addHighlight(group + "/" + id, data);
    }

    /**
     * Clears all highlight items for the given key.
     *
     * @param key the key to remove the render data for.
     */
    public static void clearHighlightsForKey(final String key)
    {
        final HighlightRenderDataContainer previous = HIGHLIGHT_ITEMS.remove(key);
        if (previous != null) previous.data.discard();
    }

    /**
     * Adds a highlight item for the given key.
     *
     * @param key  the key of the item to render.
     * @param data the highlight render data.
     */
    public static void addHighlight(final String key, final IHighlightRenderData data)
    {
        final HighlightRenderDataContainer previous = HIGHLIGHT_ITEMS.put(key, new HighlightRenderDataContainer(data));
        if (previous != null) previous.data.discard();
    }

    /**
     * Internal container for managing highlight renderer data.
     */
    private static class HighlightRenderDataContainer
    {
        /**
         * The data for this renderer.
         */
        private final IHighlightRenderData data;

        /**
         * The time at which the highlighter was started.
         */
        private long startTime = Long.MIN_VALUE;

        /**
         * Default constructor.
         */
        private HighlightRenderDataContainer(final IHighlightRenderData data)
        {
            this.data = data;
        }

        /**
         * Check if the highlight has expired.
         *
         * @return true if expired.
         */
        private boolean isExpired(final long worldTime)
        {
            Duration duration = data.getDuration();
            if (duration != null)
            {
                return (startTime + (duration.getSeconds() * 20)) < worldTime;
            }
            return false;
        }

        /**
         * Attempt to start the rendering of the highlight data.
         *
         * @param context the world event context.
         */
        private void attemptStart(final WorldEventContext context)
        {
            if (startTime == Long.MIN_VALUE)
            {
                startTime = context.clientLevel.getGameTime();
                data.startRender(context);
            }
        }
    }
}
