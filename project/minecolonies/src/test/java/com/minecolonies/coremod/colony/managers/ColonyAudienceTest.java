package com.minecolonies.coremod.colony.managers;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ColonyAudienceTest
{
    @Test
    void newcomersReceiveOneResetAndExistingPlayersKeepTheirCache()
    {
        final Set<String> nearby = Set.of("old", "arrived");
        final Set<String> joining = Set.of("arrived", "far");
        assertEquals(Set.of("old", "arrived", "far"), ColonyAudience.all(nearby, joining));
        assertEquals(Set.of("old"), ColonyAudience.existing(nearby, joining));
        assertEquals(Set.of("old", "arrived"), nearby);
        assertEquals(Set.of("arrived", "far"), joining);
    }

    @Test
    void commonAudiencesDoNotAllocateAnotherSet()
    {
        final Set<String> nearby = Set.of("a", "b");
        assertSame(nearby, ColonyAudience.all(nearby, Set.of()));
        assertSame(nearby, ColonyAudience.existing(nearby, Set.of()));
        assertSame(nearby, ColonyAudience.all(nearby, Set.of("a")));
        assertSame(nearby, ColonyAudience.all(Set.of(), nearby));
        assertTrue(ColonyAudience.existing(Set.of("a"), nearby).isEmpty());
    }
}
