package com.ldtteam.structurize.util;

import com.ldtteam.structurize.api.util.Log;
import org.jetbrains.annotations.NotNull;

import java.util.concurrent.*;

/**
 * Class handling our IO pool.
 */
public final class IOPool
{
    /**
     * Holds the specific executor for the queue.
     */
    private static ThreadPoolExecutor executor;

    /**
     * Structurize specific thread factory.
     */
    public static class StructurizeThreadFactory implements ThreadFactory
    {
        /**
         * Ongoing thread IDs.
         */
        public static int id;

        @Override
        public Thread newThread(@NotNull final Runnable runnable)
        {
            final Thread thread = new Thread(runnable, "Structurize IO Worker #" + (id++));
            thread.setDaemon(true);

            thread.setUncaughtExceptionHandler((thread1, throwable) -> Log.getLogger().error("Structurize IO Thread errored! ", throwable));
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
            executor = new ThreadPoolExecutor(1, 1, 10, TimeUnit.SECONDS, new LinkedBlockingQueue<>(), new StructurizeThreadFactory());
            executor.allowCoreThreadTimeOut(true);
        }
        return executor;
    }

    /**
     * Stops all running threads in this thread pool
     */
    public static synchronized void shutdown()
    {
        if (executor == null) return;
        for (final Runnable pending : executor.shutdownNow())
        {
            if (pending instanceof Future<?> future) future.cancel(false);
        }
        executor = null;
    }

    private IOPool()
    {
        //Hides default constructor.
    }

    /**
     * Submit a task for processing tothe pool.
     * @param task the task to run.
     * @return the future.
     */
    public static synchronized <T> Future<T> submit(@NotNull final Callable<T> task)
    {
        return getExecutor().submit(task);
    }


    /**
     * Execute a task to be processed in the pool.
     * @param task the task to run.
     */
    public static synchronized void execute(@NotNull final Runnable task)
    {
        getExecutor().execute(task);
    }
}
