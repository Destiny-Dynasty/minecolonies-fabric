package com.minecolonies.coremod.client.render.worldevent;

import com.minecolonies.coremod.client.render.worldevent.highlightmanager.IHighlightRenderData;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

class HighlightManagerTest
{
    private static class Mark implements IHighlightRenderData
    {
        int discarded;

        @Override public void render(final WorldEventContext context) {}
        @Override public void discard() { discarded++; }
        @Override public Duration getDuration() { return null; }
    }

    @AfterEach
    void cleanup()
    {
        HighlightManager.cleanup();
    }

    @Test void changingSearchReleasesEveryPositionButNoOtherGroup()
    {
        final Mark inventory = new Mark();
        final Mark other = new Mark();
        HighlightManager.addToGroup("rack", -417, inventory);
        HighlightManager.addToGroup("rack", 284, inventory);
        HighlightManager.addToGroup("racks", 284, other);
        HighlightManager.clearGroup("rack");
        assertEquals(2, inventory.discarded);
        assertEquals(0, other.discarded);
        assertTrue(HighlightManager.hasHighlights());
        HighlightManager.clearGroup("racks");
        assertEquals(1, other.discarded);
        assertFalse(HighlightManager.hasHighlights());
    }

    @Test void replacementAndDisconnectReleasePriorMarksOnce()
    {
        final Mark old = new Mark();
        final Mark current = new Mark();
        final Mark canceled = new Mark();
        HighlightManager.addHighlight("quest", old);
        HighlightManager.addHighlight("quest", current);
        HighlightManager.addHighlight("other", canceled);
        HighlightManager.clearHighlightsForKey("other");
        assertEquals(1, old.discarded);
        assertEquals(1, canceled.discarded);
        assertEquals(0, current.discarded);
        HighlightManager.cleanup();
        HighlightManager.cleanup();
        assertEquals(1, current.discarded);
        assertEquals(1, old.discarded);
        assertEquals(1, canceled.discarded);
        assertFalse(HighlightManager.hasHighlights());
    }
}
