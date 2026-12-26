package com.minecolonies.fabric.common;

import com.minecolonies.fabric.common.MinecraftForge.EventBus;
import com.minecolonies.fabric.event.Event;
import com.minecolonies.fabric.event.EventPriority;
import com.minecolonies.fabric.event.SubscribeEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class EventBusTest
{
    static class Message extends Event
    {
        final List<String> calls = new ArrayList<>();
    }

    static final class Child extends Message { }

    static class Parent
    {
        @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
        private void last(Message event) { event.calls.add("last"); }

        @SubscribeEvent
        public void hidden(Message event) { event.calls.add("parent"); }

        @SubscribeEvent(priority = EventPriority.LOW, receiveCanceled = true)
        public void onEvent(Message event) { event.calls.add("base"); }
    }

    static final class Listener extends Parent
    {
        @Override public void hidden(Message event) { event.calls.add("override"); }

        @SubscribeEvent(priority = EventPriority.HIGHEST)
        private void onEvent(Child event)
        {
            event.calls.add("cancel");
            event.setCanceled(true);
        }

        @SubscribeEvent private void normal(Message event) { event.calls.add("normal"); }
        @SubscribeEvent public void invalid(Child event, int arg) { event.calls.add("invalid"); }
    }

    static final class StaticListener
    {
        @SubscribeEvent(priority = EventPriority.HIGH, receiveCanceled = true)
        private static int high(Message event)
        {
            event.calls.add("static");
            return 1;
        }
    }

    @Test
    void cachesByConcreteTypeAndPreservesInheritancePriorityAndCancellation() throws Exception
    {
        final EventBus bus = new EventBus();
        final Listener receiver = new Listener();
        bus.register(receiver);
        bus.register(StaticListener.class);
        final AtomicInteger count = new AtomicInteger();
        bus.addListener(value ->
        {
            count.incrementAndGet();
            if (value instanceof Message event) event.calls.add("consumer");
        });
        for (int i = 0; i < 100; ++i)
        {
            final Child child = new Child();
            assertTrue(bus.post(child));
            assertEquals(List.of("cancel", "static", "consumer", "base", "last"), child.calls);
            final Message other = new Message();
            assertFalse(bus.post(other));
            assertEquals(List.of("static", "consumer", "normal", "base", "last"), other.calls);
            assertFalse(bus.post(null));
            assertFalse(bus.post("plain"));
        }
        assertEquals(400, count.get());
        final Map<?, ?> original = plans(bus);
        assertEquals(4, original.size());
        bus.register(receiver);
        bus.unregister(new Listener());
        assertSame(original, plans(bus));
        bus.unregister(receiver);
        assertTrue(plans(bus).isEmpty());
        final Child next = new Child();
        assertFalse(bus.post(next));
        assertEquals(List.of("static", "consumer"), next.calls);
        bus.addListener(value -> ((Message) value).calls.add("later"));
        assertTrue(plans(bus).isEmpty());
        final Child later = new Child();
        bus.post(later);
        assertEquals(List.of("static", "consumer", "later"), later.calls);
    }

    @Test
    void cancellationIsEvaluatedAtEachCallAndTiesFollowRegistrationOrder()
    {
        final EventBus bus = new EventBus();
        bus.register(new Listener());
        bus.register(new Object()
        {
            @SubscribeEvent(priority = EventPriority.HIGH, receiveCanceled = true)
            public void allow(Child event) { event.setCanceled(false); }
        });
        bus.register(new Object()
        {
            @SubscribeEvent public void after(Message event) { event.calls.add("after"); }
        });
        final Child event = new Child();
        assertFalse(bus.post(event));
        assertEquals(List.of("cancel", "normal", "after", "base", "last"), event.calls);
    }

    @Test
    void reentrantPostsSeeChangesWhileTheOuterPostFinishesItsSnapshot()
    {
        final EventBus bus = new EventBus();
        final EventBus independent = new EventBus();
        final Listener old = new Listener();
        final Message inner = new Message();
        final Message outer = new Message();
        bus.register(old);
        independent.register(old);
        bus.addListener(event ->
        {
            if (event == outer)
            {
                bus.unregister(old);
                bus.register(StaticListener.class);
                bus.addListener(nested -> ((Message) nested).calls.add("new"));
                bus.post(inner);
            }
        });
        bus.post(outer);
        assertEquals(List.of("normal", "base", "last"), outer.calls);
        assertEquals(List.of("static", "new"), inner.calls);
        final Message other = new Message();
        independent.post(other);
        assertEquals(outer.calls, other.calls);
    }

    @Test
    void annotatedFailuresAreIsolatedButConsumerExceptionsStillPropagate()
    {
        final EventBus bus = new EventBus();
        bus.register(new Object()
        {
            @SubscribeEvent(priority = EventPriority.HIGH)
            public void fail(Message event) { throw new IllegalStateException("expected test failure"); }
        });
        bus.register(new Listener());
        final Message event = new Message();
        bus.post(event);
        assertEquals(List.of("normal", "base", "last"), event.calls);
        final RuntimeException expected = new RuntimeException();
        bus.addListener(x -> { throw expected; });
        assertSame(expected, assertThrows(RuntimeException.class, () -> bus.post(event)));
    }

    @Test
    @Timeout(20)
    void aBlockedCallbackDoesNotLockOutChangesOrCrossContaminatePosts() throws Exception
    {
        final EventBus bus = new EventBus();
        final Listener old = new Listener();
        final Message first = new Message();
        final CountDownLatch inside = new CountDownLatch(1);
        final CountDownLatch proceed = new CountDownLatch(1);
        bus.register(old);
        bus.addListener(event ->
        {
            if (event == first)
            {
                inside.countDown();
                try { proceed.await(); }
                catch (InterruptedException ex) { throw new AssertionError(ex); }
            }
        });
        final var pool = Executors.newFixedThreadPool(2);
        try
        {
            final Future<?> post = pool.submit(() -> bus.post(first));
            inside.await();
            pool.submit(() -> bus.unregister(old)).get();
            final Message next = new Message();
            bus.post(next);
            assertTrue(next.calls.isEmpty());
            proceed.countDown();
            post.get();
            assertEquals(List.of("normal", "base", "last"), first.calls);
        }
        finally
        {
            proceed.countDown();
            pool.shutdownNow();
        }
    }

    @Test
    @Timeout(20)
    void concurrentPostsDoNotLoseCallsOrRestoreRemovedReceivers() throws Exception
    {
        final EventBus bus = new EventBus();
        final AtomicInteger observed = new AtomicInteger();
        bus.addListener(event -> observed.incrementAndGet());
        final Listener listener = new Listener();
        final var pool = Executors.newFixedThreadPool(4);
        final CountDownLatch start = new CountDownLatch(1);
        try
        {
            final List<Future<?>> work = new ArrayList<>();
            for (int i = 0; i < 3; ++i)
            {
                work.add(pool.submit(() ->
                {
                    start.await();
                    for (int j = 0; j < 3000; ++j)
                    {
                        final Message event = new Message();
                        bus.post(event);
                        if (!event.calls.isEmpty()) assertEquals(List.of("normal", "base", "last"), event.calls);
                    }
                    return null;
                }));
            }
            work.add(pool.submit(() ->
            {
                start.await();
                for (int i = 0; i < 500; ++i)
                {
                    bus.register(listener);
                    bus.unregister(listener);
                }
                return null;
            }));
            start.countDown();
            for (final Future<?> future : work) future.get();
            assertEquals(9000, observed.get());
            final Message after = new Message();
            bus.post(after);
            assertTrue(after.calls.isEmpty());
        }
        finally
        {
            pool.shutdownNow();
        }
    }

    private static Map<?, ?> plans(EventBus bus) throws Exception
    {
        final Field field = EventBus.class.getDeclaredField("plans");
        field.setAccessible(true);
        return (Map<?, ?>) field.get(bus);
    }
}
