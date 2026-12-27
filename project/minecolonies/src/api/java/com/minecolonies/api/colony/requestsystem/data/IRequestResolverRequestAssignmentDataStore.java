package com.minecolonies.api.colony.requestsystem.data;

import com.minecolonies.api.colony.requestsystem.token.IToken;
import java.util.Collection;
import java.util.HashSet;

public interface IRequestResolverRequestAssignmentDataStore extends ITokenTokenAssignmentDataStore
{
    default void assign(final IToken<?> resolver, final IToken<?> request)
    {
        getAssignments().computeIfAbsent(resolver, key -> new HashSet<>()).add(request);
    }

    default boolean unassign(final IToken<?> resolver, final IToken<?> request)
    {
        final Collection<IToken<?>> assigned = getAssignments().get(resolver);
        if (assigned == null || !assigned.remove(request)) return false;
        if (assigned.isEmpty()) getAssignments().remove(resolver);
        return true;
    }
}
