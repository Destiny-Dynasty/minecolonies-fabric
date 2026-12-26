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
    void configuredParallelismAndCancellationAreEffective() throws Exception
    {
        final ThreadPoolExecutor pool = Pathfinding.createExecutor(2);
        final CountDownLatch started = new CountDownLatch(2);
        final CountDownLatch release = new CountDownLatch(1);
        try
        {
            for (int i = 0; i < 2; ++i)
            {
                pool.submit(() -> { started.countDown(); release.await(); return null; });
            }
            assertTrue(started.await(5, TimeUnit.SECONDS), "Configured workers must be able to run concurrently");
            final PathResult<Callable<Path>> queued = new PathResult<>();
            queued.setJob(() -> { throw new AssertionError("Cancelled job ran"); });
            queued.startJob(pool);
            queued.startJob(pool);
            assertEquals(1, pool.getQueue().size(), "One calculation per result");
            assertEquals(2, pool.getLargestPoolSize());
            assertTrue(pool.allowsCoreThreadTimeOut());
            queued.cancel();
            assertTrue(pool.getQueue().isEmpty());
            assertTrue(queued.isCancelled() && queued.isDone() && queued.failedToReachDestination());
            assertFalse(queued.isPathReachingDestination());
            assertEquals(0, queued.getPathLength());
            queued.startJob(pool);
            assertTrue(pool.getQueue().isEmpty(), "A cancelled capture is not reusable");
        }
        finally
        {
            release.countDown();
            pool.shutdownNow();
            assertTrue(pool.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    @Test
    void submittingDuringShutdownCannotLeaveAnUnfinishedResult()
    {
        final ThreadPoolExecutor pool = Pathfinding.createExecutor(1);
        pool.shutdown();
        final PathResult<Callable<Path>> result = new PathResult<>();
        result.setJob(() -> null);
        result.startJob(pool);
        assertTrue(result.isDone() && result.isCancelled());
    }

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
