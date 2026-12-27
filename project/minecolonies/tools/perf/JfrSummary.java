import jdk.jfr.consumer.RecordedEvent;
import jdk.jfr.consumer.RecordedFrame;
import jdk.jfr.consumer.RecordedMethod;
import jdk.jfr.consumer.RecordedThread;
import jdk.jfr.consumer.RecordingFile;

import java.io.IOException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Stream JFR recordings without loading them into memory. Use ThreadMXBean in the recorder
 * for actual bytes/tick. JFR weights below are estimates for locating hot call sites.
 */
public final class JfrSummary
{
    private final Map<String, Long> allocated = new HashMap<>();
    private final Map<String, Long> dispatch = new HashMap<>();
    private final Map<String, Long> activity = new HashMap<>();
    private final Map<String, Long> byThread = new HashMap<>();
    private final Map<String, Long> renderSites = new HashMap<>();
    private final Map<String, Long> serverSites = new HashMap<>();
    private final Set<Long> warmedThreads = new HashSet<>();
    private long reflected, inDispatch, samples, gcPauses;
    private double pauseMs, maxPauseMs;

    public static void main(final String[] paths) throws IOException
    {
        if (paths.length == 0) throw new IllegalArgumentException("Provide one or more JFR files");
        for (final String path : paths)
        {
            final JfrSummary summary = new JfrSummary();
            try (RecordingFile file = new RecordingFile(Path.of(path)))
            {
                while (file.hasMoreEvents()) summary.add(file.readEvent());
            }
            summary.print(path);
        }
    }

    private void add(final RecordedEvent event)
    {
        final String name = event.getEventType().getName();
        if (name.equals("jdk.GCPhasePause"))
        {
            final double duration = event.getDuration().toNanos() / 1e6;
            gcPauses++;
            pauseMs += duration;
            maxPauseMs = Math.max(maxPauseMs, duration);
            return;
        }

        final boolean allocation = name.equals("jdk.ObjectAllocationSample");
        if (!allocation && !name.equals("jdk.ExecutionSample") && !name.equals("jdk.NativeMethodSample")) return;
        final RecordedThread thread = allocation ? event.getThread() : event.getThread("sampledThread");
        if (thread == null || thread.getJavaName() == null || event.getStackTrace() == null) return;

        boolean post = false;
        boolean reflection = false;
        String site = null;
        String leaf = null;
        String callee = null;
        for (final RecordedFrame frame : event.getStackTrace().getFrames())
        {
            final RecordedMethod method = frame.getMethod();
            if (method == null) continue;
            final String type = method.getType().getName();
            final String current = type.substring(type.lastIndexOf('.') + 1) + "." + method.getName();
            if (leaf == null) leaf = current;
            if (site == null && (type.startsWith("com.minecolonies.") || type.startsWith("com.ldtteam.")))
            {
                site = current + (callee == null ? "" : " -> " + callee);
            }
            post |= current.equals("MinecraftForge$EventBus.post");
            reflection |= current.contains("getDeclaredMethods") || current.startsWith("Method.") || current.startsWith("Arrays.toString");
            callee = current;
        }

        if (allocation)
        {
            if (post)
            {
                inDispatch++;
                if (reflection) reflected++;
                dispatch.merge(event.getClass("objectClass").getName(), 1L, Long::sum);
            }
            // The first weight may include bytes allocated before recording started.
            if (warmedThreads.add(thread.getJavaThreadId()) || site == null) return;
            allocated.merge(site, event.getLong("weight"), Long::sum);
        }
        else
        {
            samples++;
            if (site != null) activity.merge(site, 1L, Long::sum);
            final String threadName = thread.getJavaName();
            byThread.merge(threadName, 1L, Long::sum);
            if (leaf != null)
            {
                final String label = site == null ? "other: " + leaf : site;
                if (threadName.equals("Render thread")) renderSites.merge(label, 1L, Long::sum);
                if (threadName.equals("Server thread")) serverSites.merge(label, 1L, Long::sum);
            }
        }
    }

    private void print(final String path)
    {
        System.out.printf(Locale.ROOT,
          "%s%nCPU samples %d, GC pauses %d (%.2f ms, max %.2f ms), dispatch allocation samples %d, with reflection %d%n",
          path, samples, gcPauses, pauseMs, maxPauseMs, inDispatch, reflected);
        top("Allocated bytes (estimated)", allocated);
        top("Allocations inside post (samples)", dispatch);
        top("Execution (samples)", activity);
        top("Execution by thread (samples)", byThread);
        top("Render thread (port call site or other leaf)", renderSites);
        top("Server thread (port call site or other leaf)", serverSites);
    }

    private static void top(final String label, final Map<String, Long> entries)
    {
        if (entries.isEmpty()) return;
        System.out.println(label);
        entries.entrySet().stream()
          .sorted(Map.Entry.<String, Long>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
          .limit(10)
          .forEach(entry -> System.out.println("  " + entry.getValue() + " " + entry.getKey()));
    }
}
