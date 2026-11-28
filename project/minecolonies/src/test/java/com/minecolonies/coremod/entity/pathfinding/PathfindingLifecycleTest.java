package com.minecolonies.coremod.entity.pathfinding;

import com.minecolonies.api.entity.pathfinding.PathResult;
import net.minecraft.world.level.pathfinder.Path;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

class PathfindingLifecycleTest
{
    @Test
    void serverStopInterruptsRunningWorkAndCompletesQueuedResults() throws Exception
    {
        // Exercise the server-stop entrypoint in JUnit's isolated JVM, without
        // interrupting navigation jobs from unrelated in-world GameTests.
        final Field activePool = Pathfinding.class.getDeclaredField("executor");
        activePool.setAccessible(true);
        assertNull(activePool.get(null));
        final ThreadPoolExecutor pool = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS, new LinkedBlockingQueue<>());
        final CountDownLatch started = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);
        final AtomicBoolean interrupted = new AtomicBoolean();
        final PathResult<Callable<Path>> queued = new PathResult<>();
        try
        {
            activePool.set(null, pool);
            pool.execute(() ->
            {
                started.countDown();
                try
                {
                    release.await();
                }
                catch (final InterruptedException expected)
                {
                    interrupted.set(true);
                    Thread.currentThread().interrupt();
                }
            });
            assertTrue(started.await(5, TimeUnit.SECONDS));
            queued.setJob(() -> { throw new AssertionError("Queued path ran after shutdown"); });
            queued.startJob(pool);
            Pathfinding.shutdown();
            assertTrue(pool.isShutdown());
            assertTrue(pool.awaitTermination(5, TimeUnit.SECONDS));
            assertTrue(interrupted.get());
            assertTrue(queued.isDone());
            assertTrue(queued.isCancelled());
            assertFalse(queued.isInProgress());
            assertNull(activePool.get(null), "The next server must create its own executor");
        }
        finally
        {
            release.countDown();
            pool.shutdownNow();
            activePool.set(null, null);
        }
    }
}
