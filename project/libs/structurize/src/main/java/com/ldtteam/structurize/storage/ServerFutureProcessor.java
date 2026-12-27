package com.ldtteam.structurize.storage;

import com.ldtteam.structurize.api.util.Log;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayDeque;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.function.Consumer;

/** Processes completed IO on the server thread of the level that requested it. */
public final class ServerFutureProcessor
{
    private static final Map<ServerLevel, ArrayDeque<Pending<?>>> pending = new IdentityHashMap<>();
    private static boolean registered;

    private ServerFutureProcessor()
    {
    }

    public static synchronized void register()
    {
        if (registered) return;
        registered = true;
        ServerTickEvents.END_WORLD_TICK.register(ServerFutureProcessor::processCompleted);
        ServerWorldEvents.UNLOAD.register((server, level) -> pending.remove(level));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> pending.keySet().removeIf(level -> level.getServer() == server));
    }

    public static void queueBlueprint(@NotNull final BlueprintProcessingData data)
    {
        enqueue(data.level(), data.blueprintFuture(), data.consumer());
    }

    /** Call failure on the owning server thread when a cancelled or failed read has no result. */
    public static void queueBlueprint(@NotNull final BlueprintProcessingData data, @NotNull final Runnable failure)
    {
        enqueue(data.level(), data.blueprintFuture(), data.consumer(), failure);
    }

    public static void queueBlueprintList(@NotNull final BlueprintListProcessingData data)
    {
        enqueue(data.level(), data.blueprintFuture(), data.consumer());
    }

    public static void queueBlueprintData(@NotNull final BlueprintDataProcessingData data)
    {
        enqueue(data.level(), data.blueprintDataFuture(), data.consumer());
    }

    private static <T> void enqueue(final Level world, final Future<T> future, final Consumer<T> consumer)
    {
        enqueue(world, future, consumer, null);
    }

    private static <T> void enqueue(final Level world, final Future<T> future, final Consumer<T> consumer, final Runnable failure)
    {
        if (!(world instanceof ServerLevel level)) return;
        final var server = level.getServer();
        if (!server.isSameThread())
        {
            server.execute(() -> {
                if (server.getLevel(level.dimension()) == level) enqueue(level, future, consumer, failure);
            });
            return;
        }
        pending.computeIfAbsent(level, ignored -> new ArrayDeque<>()).addLast(new Pending<>(future, consumer, failure));
    }

    private static void processCompleted(final ServerLevel level)
    {
        final ArrayDeque<Pending<?>> queue = pending.get(level);
        if (queue == null) return;
        // Leave work submitted by a callback to the next tick, even for an already-completed future.
        for (int remaining = queue.size(); remaining > 0; --remaining)
        {
            final Pending<?> task = queue.removeFirst();
            if (task.future().isDone()) task.accept();
            else queue.addLast(task);
        }
        if (queue.isEmpty()) pending.remove(level);
    }

    private record Pending<T>(Future<T> future, Consumer<T> consumer, Runnable failure)
    {
        void accept()
        {
            try
            {
                final T value;
                try
                {
                    value = future.get();
                }
                catch (final InterruptedException e)
                {
                    Thread.currentThread().interrupt();
                    if (failure != null) failure.run();
                    return;
                }
                catch (final CancellationException e)
                {
                    if (failure != null) failure.run();
                    return;
                }
                catch (final ExecutionException e)
                {
                    Log.getLogger().error("Unable to read a structure", e.getCause());
                    if (failure != null) failure.run();
                    return;
                }
                consumer.accept(value);
            }
            catch (final RuntimeException e)
            {
                Log.getLogger().error("Unable to process a structure request", e);
            }
        }
    }

    public record BlueprintProcessingData(Future<Blueprint> blueprintFuture, Level level, Consumer<Blueprint> consumer) { }
    public record BlueprintDataProcessingData(Future<byte[]> blueprintDataFuture, Level level, Consumer<byte[]> consumer) { }
    public record BlueprintListProcessingData(Future<List<Blueprint>> blueprintFuture, Level level, Consumer<List<Blueprint>> consumer) { }
}
