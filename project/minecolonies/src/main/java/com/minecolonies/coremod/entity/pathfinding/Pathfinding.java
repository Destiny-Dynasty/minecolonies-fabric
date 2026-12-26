package com.minecolonies.coremod.entity.pathfinding;

import com.minecolonies.api.util.Log;
import com.minecolonies.coremod.MineColonies;
import com.minecolonies.coremod.entity.pathfinding.pathjobs.AbstractPathJob;
import org.jetbrains.annotations.NotNull;
import java.util.concurrent.Future;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RunnableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * Static class the handles all the Pathfinding.
 */
public final class Pathfinding
{
    private static ThreadPoolExecutor executor;

    /**
     * Minecolonies specific thread factory.
     */
    public static class MinecoloniesThreadFactory implements ThreadFactory
    {
        /**
         * Ongoing thread IDs.
         */
        private static final AtomicInteger NEXT_ID = new AtomicInteger();

        @Override
        public Thread newThread(@NotNull final Runnable runnable)
        {
            final Thread thread = new Thread(runnable, "Minecolonies Pathfinding Worker #" + NEXT_ID.getAndIncrement());
            thread.setDaemon(true);

            thread.setUncaughtExceptionHandler((thread1, throwable) -> Log.getLogger().error("Minecolonies Pathfinding Thread errored! ", throwable));
            return thread;
        }
    }

    /**
     * Creates a new thread pool for pathfinding jobs
     *
     * @return the threadpool executor.
     */
    public static synchronized ThreadPoolExecutor getExecutor()
    {
        if (executor == null)
        {
            executor = createExecutor(MineColonies.getConfig().getServer().pathfindingMaxThreadCount.get());
        }
        return executor;
    }

    static ThreadPoolExecutor createExecutor(final int limit)
    {
        // An unbounded queue with a single core worker never starts the other
        // configured workers. Let the fixed upper bound go completely idle.
        final ThreadPoolExecutor pool = new ThreadPoolExecutor(limit, limit, 10, TimeUnit.SECONDS,
          new LinkedBlockingQueue<>(), new MinecoloniesThreadFactory())
        {
            @Override
            protected <T> RunnableFuture<T> newTaskFor(final Callable<T> task)
            {
                return new FutureTask<>(task)
                {
                    @Override
                    protected void done()
                    {
                        // Superseded orders should not wait behind a long route.
                        if (isCancelled() && !isShutdown()) remove(this);
                    }
                };
            }
        };
        pool.allowCoreThreadTimeOut(true);
        return pool;
    }

    /**
     * Stops all running threads in this thread pool
     */
    public static synchronized void shutdown()
    {
        AbstractPathJob.trackingMap.clear();
        if (executor != null)
        {
            // shutdownNow interrupts running searches. Tasks returned from the
            // queue never run, so their futures need to be completed explicitly.
            for (final Runnable pending : executor.shutdownNow())
            {
                if (pending instanceof Future<?> future)
                {
                    future.cancel(false);
                }
            }
            executor = null;
        }
    }

    private Pathfinding()
    {
        //Hides default constructor.
    }

    /**
     * Add a job to the queue for processing.
     *
     * @param job PathJob
     */
    public static void enqueue(@NotNull final AbstractPathJob job)
    {
        job.getResult().startJob(getExecutor());
    }
}
