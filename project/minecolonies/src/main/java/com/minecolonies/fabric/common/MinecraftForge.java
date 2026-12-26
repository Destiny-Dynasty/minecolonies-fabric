package com.minecolonies.fabric.common;

import com.minecolonies.api.util.Log;
import com.minecolonies.fabric.event.Event;
import com.minecolonies.fabric.event.EventPriority;
import com.minecolonies.fabric.event.SubscribeEvent;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/** Lightweight in-process event bus used by the Fabric port. */
public final class MinecraftForge
{
    public static final EventBus EVENT_BUS = new EventBus();

    private MinecraftForge()
    {
    }

    public static final class EventBus
    {
        // Only class metadata is shared. In particular, this cache must never bind a colony instance.
        private static final ClassValue<List<Subscriber>> SUBSCRIBERS = new ClassValue<>()
        {
            @Override
            protected List<Subscriber> computeValue(final Class<?> type)
            {
                final List<Subscriber> result = new ArrayList<>();
                final Set<Signature> seen = new HashSet<>();
                for (Class<?> current = type; current != null && current != Object.class; current = current.getSuperclass())
                {
                    for (final Method method : current.getDeclaredMethods())
                    {
                        if (method.getParameterCount() != 1) continue;
                        final Class<?> parameter = method.getParameterTypes()[0];
                        // An unannotated override also hides a subscribed superclass method.
                        if (!seen.add(new Signature(method.getName(), parameter))) continue;
                        final SubscribeEvent annotation = method.getAnnotation(SubscribeEvent.class);
                        if (annotation != null)
                        {
                            result.add(new Subscriber(parameter, annotation.priority(), annotation.receiveCanceled(), method, adapt(method)));
                        }
                    }
                }
                return List.copyOf(result);
            }
        };

        // Mutations and cache misses share this bus's monitor. Publishing a new table leaves
        // in-flight arrays intact and releases removed receivers after the last such post.
        private final List<Object> listeners = new ArrayList<>();
        private final List<Consumer<Object>> consumers = new ArrayList<>();
        private volatile ConcurrentHashMap<Class<?>, DispatchEntry[]> plans = new ConcurrentHashMap<>();

        public synchronized void register(final Object listener)
        {
            if (!listeners.contains(listener))
            {
                listeners.add(listener);
                plans = new ConcurrentHashMap<>();
            }
        }

        public synchronized void unregister(final Object listener)
        {
            if (listeners.remove(listener)) plans = new ConcurrentHashMap<>();
        }

        @SuppressWarnings("unchecked")
        public synchronized <T> void addListener(final Consumer<T> listener)
        {
            consumers.add((Consumer<Object>) listener);
            plans = new ConcurrentHashMap<>();
        }

        public boolean post(final Object event)
        {
            final Class<?> type = event == null ? void.class : event.getClass();
            final DispatchEntry[] cached = plans.get(type);
            final DispatchEntry[] entries = cached == null ? prepare(type) : cached;
            // No lock or iterator while calling user code. Reentrant posts see any intervening changes.
            for (final DispatchEntry entry : entries)
            {
                if (entry.receiveCanceled || !(event instanceof Event forgeEvent) || !forgeEvent.isCanceled())
                {
                    entry.action.accept(event);
                }
            }
            return event instanceof Event forgeEvent && forgeEvent.isCanceled();
        }

        private synchronized DispatchEntry[] prepare(final Class<?> type)
        {
            // Re-read the current generation under the writer lock, including after a racing miss.
            final DispatchEntry[] cached = plans.get(type);
            if (cached != null) return cached;
            final List<DispatchEntry> entries = new ArrayList<>();
            for (final Consumer<Object> consumer : consumers)
            {
                entries.add(new DispatchEntry(EventPriority.NORMAL, true, consumer));
            }
            if (type != void.class)
            {
                for (final Object listener : listeners)
                {
                    final Class<?> owner = listener instanceof Class<?> clazz ? clazz : listener.getClass();
                    for (final Subscriber subscriber : SUBSCRIBERS.get(owner))
                    {
                        if (subscriber.parameter.isAssignableFrom(type))
                        {
                            entries.add(new DispatchEntry(subscriber.priority, subscriber.receiveCanceled,
                              event -> subscriber.invoke(listener, event)));
                        }
                    }
                }
            }
            // List.sort is stable. Consumers precede annotated methods of equal priority, as before.
            entries.sort(Comparator.comparing(DispatchEntry::priority));
            final DispatchEntry[] plan = entries.toArray(DispatchEntry[]::new);
            plans.put(type, plan);
            return plan;
        }

        /** Uniform (receiver, event) signature avoids Method.invoke's argument array on every tick. */
        private static MethodHandle adapt(final Method method)
        {
            try
            {
                method.setAccessible(true);
                MethodHandle handle = MethodHandles.lookup().unreflect(method).asFixedArity();
                if (Modifier.isStatic(method.getModifiers()))
                {
                    handle = MethodHandles.dropArguments(handle, 0, Object.class);
                }
                return handle.asType(MethodType.methodType(void.class, Object.class, Object.class));
            }
            catch (final IllegalAccessException exception)
            {
                throw new IllegalStateException("Cannot access Fabric event listener " + method, exception);
            }
        }

        private record Signature(String name, Class<?> parameter) { }

        private record DispatchEntry(EventPriority priority, boolean receiveCanceled, Consumer<Object> action) { }

        private record Subscriber(Class<?> parameter, EventPriority priority, boolean receiveCanceled, Method method, MethodHandle target)
        {
            void invoke(final Object listener, final Object event)
            {
                try
                {
                    target.invokeExact(listener, event);
                }
                catch (final Throwable cause)
                {
                    // Match the former InvocationTargetException boundary. Plain Consumers still propagate.
                    Log.getLogger().error("Fabric event listener {} failed for {}", method, event.getClass().getName(), cause);
                }
            }
        }
    }
}
