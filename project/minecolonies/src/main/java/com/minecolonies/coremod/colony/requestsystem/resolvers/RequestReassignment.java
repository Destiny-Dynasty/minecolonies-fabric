package com.minecolonies.coremod.colony.requestsystem.resolvers;

import com.minecolonies.api.colony.requestsystem.manager.IRequestManager;
import com.minecolonies.api.colony.requestsystem.request.IRequest;
import com.minecolonies.api.colony.requestsystem.token.IToken;
import com.minecolonies.coremod.colony.requestsystem.management.IStandardRequestManager;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** A provider change may unblock a parent even if its current children do not match directly. */
final class RequestReassignment
{
    private RequestReassignment() {}

    static void check(final IRequestManager manager, final Predicate<IRequest<?>> matches, final IToken<?> resolver,
      final Set<IToken<?>> assigned, final Consumer<IToken<?>> forget)
    {
        if (assigned.isEmpty()) return;
        // Cancellation and reassignment both call back into the queue. A sibling may already be gone.
        // A player request is the last resort. Excluding it can strand a
        // non-retryable request in ASSIGNING if the new supplier refuses it.
        final List<IToken<?>> excluded = manager.getResolverForToken(resolver) instanceof StandardPlayerRequestResolver
          ? List.of() : List.of(resolver);
        for (final IToken<?> token : List.copyOf(assigned))
        {
            if (!assigned.contains(token)) continue;
            final IRequest<?> request = manager.getRequestForToken(token);
            if (request == null)
            {
                forget.accept(token);
                continue;
            }
            final IRequest<?> candidate = findMatch(manager, request, matches);
            if (candidate == null) continue;
            if (candidate.hasChildren())
            {
                if (!(manager instanceof IStandardRequestManager standard)) continue;
                for (final IToken<?> child : candidate.getChildren())
                {
                    standard.getRequestHandler().onRequestCancelledDirectly(child);
                }
                if (candidate.hasChildren() || manager.getRequestForToken(candidate.getId()) != candidate) continue;
                candidate.resetDeliveries();
            }
            final IToken<?> next = manager.reassignRequest(candidate.getId(), excluded);
            if (!resolver.equals(next)) forget.accept(token);
        }
    }

    private static IRequest<?> findMatch(final IRequestManager manager, IRequest<?> current, final Predicate<IRequest<?>> matches)
    {
        if (matches.test(current)) return current;
        if (!current.hasParent()) return null;
        final Set<IToken<?>> seen = new HashSet<>();
        while (current.hasParent() && seen.add(current.getId()))
        {
            current = manager.getRequestForToken(current.getParent());
            if (current == null) break;
            if (matches.test(current)) return current;
        }
        return null;
    }
}
