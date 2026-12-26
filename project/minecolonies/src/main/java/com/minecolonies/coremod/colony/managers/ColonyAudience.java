package com.minecolonies.coremod.colony.managers;

import java.util.HashSet;
import java.util.Set;

/** A new subscriber may be nearby or a remote officer. Inputs are never mutated. */
final class ColonyAudience
{
    private ColonyAudience() { }

    /** Dirty data goes to both groups, once per player. */
    static <T> Set<T> all(final Set<T> nearby, final Set<T> joined)
    {
        if (joined.isEmpty() || nearby.containsAll(joined)) return nearby;
        if (nearby.isEmpty() || joined.containsAll(nearby)) return joined;
        final Set<T> result = new HashSet<>(nearby);
        result.addAll(joined);
        return result;
    }

    /** Existing observers must never receive the cache-reset flag for somebody else's login. */
    static <T> Set<T> existing(final Set<T> nearby, final Set<T> joined)
    {
        if (joined.isEmpty() || nearby.isEmpty()) return nearby;
        if (joined.containsAll(nearby)) return Set.of();
        final Set<T> result = new HashSet<>(nearby);
        result.removeAll(joined);
        return result;
    }
}
