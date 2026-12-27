package com.minecolonies.coremod.colony.requestsystem.resolvers;

import com.minecolonies.api.colony.requestsystem.request.RequestState;
import com.minecolonies.api.util.Log;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import com.google.common.reflect.TypeToken;
import com.minecolonies.api.colony.requestsystem.factory.IFactoryController;
import com.minecolonies.api.colony.requestsystem.location.ILocation;
import com.minecolonies.api.colony.requestsystem.manager.IRequestManager;
import com.minecolonies.api.colony.requestsystem.request.IRequest;
import com.minecolonies.api.colony.requestsystem.requestable.IRetryable;
import com.minecolonies.api.colony.requestsystem.resolver.retrying.IRetryingRequestResolver;
import com.minecolonies.api.colony.requestsystem.token.IToken;
import com.minecolonies.api.util.constant.TypeConstants;
import com.minecolonies.coremod.MineColonies;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.function.Predicate;

import static com.minecolonies.api.util.constant.RSConstants.CONST_RETRYING_RESOLVER_PRIORITY;

public class StandardRetryingRequestResolver implements IRetryingRequestResolver
{

    private static final Integer CONST_RETRYING_ID_SCALE = -20000;

    private       IRequestManager             manager;
    private final ILocation                   location;
    private final IToken<?>                   id;
    private       IToken<?>                   current;
    // Relative to colony ticks, not game time. An inactive colony must not age pending work.
    private final Map<IToken<?>, Long> deadlines = new HashMap<>();
    private final TreeMap<Long, Set<IToken<?>>> scheduled = new TreeMap<>();
    private long clock;
    private int currentAttempt = -1;
    private final HashMap<IToken<?>, Integer> assignedRequests = new HashMap<>();

    public StandardRetryingRequestResolver(final IFactoryController factoryController, final IRequestManager manager)
    {
        this.updateManager(manager);

        this.id = factoryController.getNewInstance(TypeConstants.ITOKEN, manager.getColony().getID() * CONST_RETRYING_ID_SCALE);
        this.location = factoryController.getNewInstance(TypeConstants.ILOCATION, manager.getColony().getCenter(), manager.getColony().getDimension());
    }

    public StandardRetryingRequestResolver(final IToken<?> id, final ILocation location)
    {
        this.id = id;
        this.location = location;
    }

    @Override
    public void updateManager(final IRequestManager manager)
    {
        this.manager = manager;
    }

    @Override
    public int getMaximalTries()
    {
        return MineColonies.getConfig().getServer().maximalRetries.get();
    }

    @Override
    public int getMaximalDelayBetweenRetriesInTicks()
    {
        return MineColonies.getConfig().getServer().delayBetweenRetries.get();
    }

    @Override
    public int getCurrentReassignmentAttempt()
    {
        return currentAttempt;
    }

    @Nullable
    @Override
    public IToken<?> getCurrentlyBeingReassignedRequest()
    {
        return current;
    }

    @Override
    public TypeToken<? extends IRetryable> getRequestType()
    {
        return TypeConstants.RETRYABLE;
    }

    @Override
    public boolean canResolveRequest(@NotNull final IRequestManager manager, final IRequest<? extends IRetryable> requestToCheck)
    {
        return !requestToCheck.getId().equals(current) || currentAttempt < getMaximalTries();
    }

    @Nullable
    @Override
    public List<IToken<?>> attemptResolveRequest(@NotNull final IRequestManager manager, @NotNull final IRequest<? extends IRetryable> request)
    {
        return ImmutableList.of();
    }

    @Override
    public void resolveRequest(@NotNull final IRequestManager manager, @NotNull final IRequest<? extends IRetryable> request) throws RuntimeException
    {
        final IToken<?> token = request.getId();
        if (assignedRequests.containsKey(token)) return;
        schedule(token, token.equals(current) ? currentAttempt + 1 : 1, getMaximalDelayBetweenRetriesInTicks());
    }

    @Nullable
    @Override
    public List<IRequest<?>> getFollowupRequestForCompletion(@NotNull final IRequestManager manager, @NotNull final IRequest<? extends IRetryable> completedRequest)
    {
        //Gets never called, since these will never get completed, only overruled or reassigned.
        return null;
    }

    @Nullable
    @Override
    public void onAssignedRequestBeingCancelled(@NotNull final IRequestManager manager, @NotNull final IRequest<? extends IRetryable> request)
    {
        forget(request.getId());
    }

    @Override
    public void onAssignedRequestCancelled(
      @NotNull final IRequestManager manager, @NotNull final IRequest<? extends IRetryable> request)
    {

    }

    @Override
    public int getPriority()
    {
        return CONST_RETRYING_RESOLVER_PRIORITY;
    }

    @Override
    public void tick()
    {
        if (scheduled.isEmpty() || isReassigning()) return;
        ++clock;
        while (!scheduled.isEmpty() && scheduled.firstKey() <= clock)
        {
            // Detach the bucket. Reassignment can remove siblings or schedule new work synchronously.
            final var bucket = scheduled.pollFirstEntry();
            for (final IToken<?> token : bucket.getValue())
            {
                if (!deadlines.remove(token, bucket.getKey())) continue;
                final int attempt = assignedRequests.getOrDefault(token, 1);
                current = token;
                currentAttempt = attempt;
                try
                {
                    final boolean last = attempt >= getMaximalTries();
                    final IToken<?> next = manager.reassignRequest(token, last ? ImmutableSet.of(id) : ImmutableSet.of());
                    if (!id.equals(next))
                    {
                        forget(token);
                    }
                    else if (!deadlines.containsKey(token))
                    {
                        schedule(token, attempt + 1, getMaximalDelayBetweenRetriesInTicks());
                    }
                }
                catch (final RuntimeException exception)
                {
                    // A request removed by a callback no longer belongs to this resolver.
                    final IRequest<?> request = manager.getRequestForToken(token);
                    if (request == null || !assignedRequests.containsKey(token))
                    {
                        forget(token);
                        continue;
                    }
                    Log.getLogger().warn("Could not reassign colony request {} on attempt {}", token, attempt, exception);
                    if (attempt < getMaximalTries())
                    {
                        schedule(token, attempt + 1, getMaximalDelayBetweenRetriesInTicks());
                    }
                    else
                    {
                        forget(token);
                        manager.updateRequestState(token, RequestState.FAILED);
                    }
                }
                finally
                {
                    setCurrent(null);
                }
            }
        }
    }

    private void schedule(final IToken<?> token, final int attempt, final int delay)
    {
        forget(token);
        final long due = clock + Math.max(1, delay);
        assignedRequests.put(token, Math.max(1, attempt));
        deadlines.put(token, due);
        scheduled.computeIfAbsent(due, ignored -> new LinkedHashSet<>()).add(token);
    }

    private void forget(final IToken<?> token)
    {
        assignedRequests.remove(token);
        final Long due = deadlines.remove(token);
        if (due == null) return;
        final Set<IToken<?>> bucket = scheduled.get(due);
        if (bucket != null && bucket.remove(token) && bucket.isEmpty()) scheduled.remove(due);
    }

    @Override
    public boolean hasAssignedRequests()
    {
        return !assignedRequests.isEmpty();
    }

    @Override
    public boolean hasAssignedRequest(final IToken<?> token)
    {
        return assignedRequests.containsKey(token);
    }

    @Override
    public ImmutableList<IToken<?>> getAllAssignedRequests()
    {
        return ImmutableList.copyOf(assignedRequests.keySet());
    }

    @Override
    public void onSystemReset()
    {
        deadlines.clear();
        scheduled.clear();
        assignedRequests.clear();
        clock = 0;
        setCurrent(null);
    }

    public void setCurrent(@Nullable final IToken<?> token)
    {
        current = token;
        currentAttempt = token == null ? -1 : assignedRequests.getOrDefault(token, 1);
    }

    @Override
    public IToken<?> getId()
    {
        return id;
    }

    @NotNull
    @Override
    public ILocation getLocation()
    {
        return location;
    }

    @Override
    public void onRequestedRequestComplete(@NotNull final IRequestManager manager, @NotNull final IRequest<?> request)
    {
        //Noop, we do not schedule child requests. So this is never called.
    }

    @Override
    public void onRequestedRequestCancelled(@NotNull final IRequestManager manager, @NotNull final IRequest<?> request)
    {
        //Noop, see onRequestComplete.
    }

    @NotNull
    @Override
    public MutableComponent getRequesterDisplayName(@NotNull final IRequestManager manager, @NotNull final IRequest<?> request)
    {
        return Component.literal("Player");
    }

    public void updateData(@NotNull final Map<IToken<?>, Integer> newAssignedRequests, @NotNull final Map<IToken<?>, Integer> newDelays)
    {
        onSystemReset();
        // Legacy saves can have a missing or already expired countdown. Retry those on the next tick.
        newAssignedRequests.forEach((token, tries) -> schedule(token, tries, newDelays.getOrDefault(token, 1)));
    }

    public Map<IToken<?>, Integer> getDelays()
    {
        final Map<IToken<?>, Integer> delays = new HashMap<>(deadlines.size());
        deadlines.forEach((token, due) -> delays.put(token, (int) Math.max(1L, due - clock)));
        return delays;
    }

    public Map<IToken<?>, Integer> getAssignedRequests()
    {
        return assignedRequests;
    }

    @Override
    public void onColonyUpdate(@NotNull final IRequestManager manager, @NotNull final Predicate<IRequest<?>> shouldTriggerReassign)
    {
        RequestReassignment.check(manager, shouldTriggerReassign, id, assignedRequests.keySet(), this::forget);
    }
}
