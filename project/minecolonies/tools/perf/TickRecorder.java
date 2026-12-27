package probe;

import com.sun.management.ThreadMXBean;

import java.io.IOException;
import java.io.PrintWriter;
import java.lang.management.ManagementFactory;
import java.lang.management.ThreadInfo;
import java.util.HashMap;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Companion test mod for TickAgent. Bounded windows per render or server thread.
 * Inclusive event time and bytes, including subscribers. Nested calls count once in totals.
 */
public final class TickRecorder
{
    private static final ThreadMXBean BEAN = (ThreadMXBean) ManagementFactory.getThreadMXBean();
    private static final ThreadLocal<TickRecorder> LOCAL = ThreadLocal.withInitial(TickRecorder::new);

    private record Sample(long start, long elapsed, long cpu, long bytes, int posts, int misses, long busNanos, long busBytes,
                          int plans, int invalidations, int maxPlans, int paths, int encodes, long encoded, int sends, long sent) {}
    private static final class Counter { long posts; long nanos; long bytes; }

    private final long thread = Thread.currentThread().getId();
    private final Map<Class<?>, Counter> counts = new IdentityHashMap<>();
    private final long[] postNanos = new long[128];
    private final long[] postBytes = new long[128];
    private Path trigger;
    private Sample[] samples;
    private int index, check, posts, misses, depth;
    private long start, cpu, bytes, busNanos, busBytes;
    private boolean active, finished;
    private int plans, invalidations, maxPlans, paths, encodes, sends;
    private long encoded, sent;
    private record Worker(long cpu, long allocated) {}
    private final Map<Long, Worker> workers = new HashMap<>();
    private long wallStart, gcStart, gcTimeStart, workerCpu, workerBytes;
    // Include between-tick work in a separate CPU measure. A short tick can fit entirely
    // between adjacent operating system thread-time counter increments on Windows.
    private static final com.sun.management.OperatingSystemMXBean OS =
      (com.sun.management.OperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean();
    private long windowCpuStart, processCpuStart;
    private int activeWorkers;

    private static long collections(boolean duration)
    {
        long total = 0;
        for (final var bean : ManagementFactory.getGarbageCollectorMXBeans())
        {
            total += Math.max(0L, duration ? bean.getCollectionTime() : bean.getCollectionCount());
        }
        return total;
    }

    /** Only sample the worker pool at the boundaries. Terminated threads are omitted. */
    private void sampleWorkers(boolean begin)
    {
        if (begin)
        {
            workers.clear();
            workerCpu = workerBytes = activeWorkers = 0;
        }
        if (!trigger.toString().equals("measure-server")) return;
        for (final ThreadInfo info : BEAN.getThreadInfo(BEAN.getAllThreadIds(), 0))
        {
            if (info == null || !info.getThreadName().startsWith("Minecolonies Pathfinding Worker")) continue;
            final long id = info.getThreadId();
            final long time = BEAN.getThreadCpuTime(id);
            final long allocated = BEAN.getThreadAllocatedBytes(id);
            if (time < 0 || allocated < 0) continue;
            if (begin) workers.put(id, new Worker(time, allocated));
            else
            {
                final Worker old = workers.get(id);
                ++activeWorkers;
                workerCpu += time - (old == null ? 0L : old.cpu);
                workerBytes += allocated - (old == null ? 0L : old.allocated);
            }
        }
    }

    private static final boolean REPEAT = Boolean.getBoolean("probe.repeat");

    public static void submitted() { ++LOCAL.get().paths; }
    public static void invalidate() { ++LOCAL.get().invalidations; }
    public static void plan(int size)
    {
        final TickRecorder recorder = LOCAL.get();
        ++recorder.plans;
        recorder.maxPlans = Math.max(size, recorder.maxPlans);
    }
    private static final class PacketCounts
    {
        int count;
        int repeated;
        long total;
        long repeatedBytes;
        byte[] last;
    }

    private final Map<Class<?>, PacketCounts> packets = new IdentityHashMap<>();

    public static void encoded(final byte[] bytes, final Object message)
    {
        final TickRecorder recorder = LOCAL.get();
        ++recorder.encodes;
        recorder.encoded += bytes.length;
        if (!recorder.active) return;
        final PacketCounts data = recorder.packets.computeIfAbsent(message.getClass(), ignored -> new PacketCounts());
        data.count++;
        data.total += bytes.length;
        // A lower bound on identical encodings, including intentional broadcasts to new players.
        if (java.util.Arrays.equals(bytes, data.last))
        {
            data.repeated++;
            data.repeatedBytes += bytes.length;
        }
        data.last = bytes.length <= 65536 ? bytes : null;
    }
    public static void sent(int bytes)
    {
        final TickRecorder recorder = LOCAL.get();
        ++recorder.sends;
        recorder.sent += bytes;
    }

    public static void tickStart() { LOCAL.get().begin("server"); }
    public static void tickEnd() { LOCAL.get().end(); }
    public static void frameStart() { LOCAL.get().begin("client"); }
    public static void frameEnd() { LOCAL.get().end(); }

    public static void miss()
    {
        final TickRecorder recorder = LOCAL.get();
        if (recorder.active) ++recorder.misses;
    }

    public static void postStart(Object event)
    {
        final TickRecorder recorder = LOCAL.get();
        if (!recorder.active) return;
        ++recorder.posts;
        final int pos = recorder.depth++;
        if (pos >= recorder.postNanos.length) return;
        recorder.postBytes[pos] = BEAN.getThreadAllocatedBytes(recorder.thread);
        recorder.postNanos[pos] = System.nanoTime();
    }

    public static void postEnd(Object event)
    {
        final TickRecorder recorder = LOCAL.get();
        if (!recorder.active) return;
        final int pos = --recorder.depth;
        if (pos < 0 || pos >= recorder.postNanos.length) return;
        long elapsed = System.nanoTime() - recorder.postNanos[pos];
        long allocated = BEAN.getThreadAllocatedBytes(recorder.thread) - recorder.postBytes[pos];
        if (pos == 0)
        {
            recorder.busNanos += elapsed;
            recorder.busBytes += allocated;
        }
        Class<?> type = event == null ? void.class : event.getClass();
        Counter counter = recorder.counts.get(type);
        if (counter == null) recorder.counts.put(type, counter = new Counter());
        ++counter.posts;
        counter.nanos += elapsed;
        counter.bytes += allocated;
    }

    // Collect bounded primitive snapshots. No world, entity, event or subscriber is retained.
    private record Recovery(int tick, int actor, long pos, long goal, int stage, boolean recovery, int node, String kind) {}
    private Recovery[] issues;
    private int issueCount;

    public static void navigation(int actor, long pos, long goal, int stage, boolean recovery, int node, String kind)
    {
        final TickRecorder recorder = LOCAL.get();
        if (!recorder.active || recorder.issues == null || recorder.issueCount >= recorder.issues.length) return;
        recorder.issues[recorder.issueCount++] = new Recovery(recorder.index, actor, pos, goal, stage, recovery, node, kind);
    }

    private void begin(String mode)
    {
        if (finished) return;
        if (samples == null)
        {
            if (check++ % 10 != 0) return;
            if (trigger == null) trigger = Path.of("measure-" + mode);
            if (!Files.exists(trigger)) return;
            if (REPEAT)
            {
                try { Files.deleteIfExists(trigger); }
                catch (IOException e) { throw new IllegalStateException(e); }
            }
            samples = new Sample[Integer.getInteger("probe." + mode, 600)];
            if (Boolean.getBoolean("probe.colony"))
            {
                issues = new Recovery[4096];
                issueCount = 0;
            }
            sampleWorkers(true);
            gcStart = collections(false);
            gcTimeStart = collections(true);
            wallStart = System.currentTimeMillis();
            System.out.println("PROBE_STARTED " + trigger);
            processCpuStart = OS.getProcessCpuTime();
            windowCpuStart = BEAN.getCurrentThreadCpuTime();
        }
        depth = posts = misses = 0;
        busBytes = busNanos = 0;
        plans = invalidations = maxPlans = paths = encodes = sends = 0;
        encoded = sent = 0;
        active = true;
        bytes = BEAN.getThreadAllocatedBytes(thread);
        cpu = BEAN.getCurrentThreadCpuTime();
        start = System.nanoTime();
    }

    private void end()
    {
        if (!active) return;
        long now = System.nanoTime();
        active = false;
        long allocated = BEAN.getThreadAllocatedBytes(thread) - bytes;
        long used = BEAN.getCurrentThreadCpuTime() - cpu;
        if (depth != 0) throw new IllegalStateException("Unbalanced EventBus posts");
        samples[index++] = new Sample(start, now - start, used, allocated, posts, misses, busNanos, busBytes,
          plans, invalidations, maxPlans, paths, encodes, encoded, sends, sent);
        if (index != samples.length) return;
        finished = true;
        final long threadTotal = BEAN.getCurrentThreadCpuTime() - windowCpuStart;
        final long processTotal = OS.getProcessCpuTime() - processCpuStart;
        final long wallEnd = System.currentTimeMillis();
        final long gcCount = collections(false) - gcStart;
        final long gcMs = collections(true) - gcTimeStart;
        sampleWorkers(false);
        try (PrintWriter ticks = new PrintWriter(Files.newBufferedWriter(Path.of(trigger + ".csv")));
             PrintWriter events = new PrintWriter(Files.newBufferedWriter(Path.of(trigger + "-events.csv"))))
        {
            ticks.println("startNs,elapsedNs,cpuNs,bytes,posts,misses,dispatchNs,dispatchBytes,plans,invalidations,maxPlans,paths,encodes,encodedB,sends,sentB,windowMsStart,windowMsEnd,gcCount,gcMs,workers,workerCpuNs,workerBytes,windowCpuNs,processCpuNs");
            final String totals = "," + wallStart + "," + wallEnd + "," + gcCount + "," + gcMs + "," + activeWorkers + "," + workerCpu + "," + workerBytes + "," + threadTotal + "," + processTotal;
            for (Sample s : samples)
            {
                ticks.println(s.start + "," + s.elapsed + "," + s.cpu + "," + s.bytes + "," + s.posts + "," + s.misses + "," + s.busNanos + "," + s.busBytes
                  + "," + s.plans + "," + s.invalidations + "," + s.maxPlans + "," + s.paths + "," + s.encodes + "," + s.encoded + "," + s.sends + "," + s.sent + totals);
            }
            events.println("event,posts,inclusiveNs,inclusiveBytes");
            packets.forEach((type, c) -> System.out.println("PACKET_TOTAL " + trigger + " " + type.getSimpleName() + " "
              + c.count + " " + c.total + " " + c.repeated + " " + c.repeatedBytes));
            packets.clear();
            if (issues != null)
            {
                try (PrintWriter log = new PrintWriter(Files.newBufferedWriter(Path.of(trigger + "-recovery.csv"))))
                {
                    log.println("tick,actor,pos,goal,stage,recovery,node,kind");
                    for (int i = 0; i < issueCount; ++i)
                    {
                        final var r = issues[i];
                        log.println(r.tick + "," + r.actor + "," + r.pos + "," + r.goal + "," + r.stage
                            + "," + r.recovery + "," + r.node + "," + r.kind);
                    }
                }
                issues = null;
            }
            counts.forEach((t, c) -> events.println(t.getName() + "," + c.posts + "," + c.nanos + "," + c.bytes));
        }
        catch (IOException e)
        {
            throw new IllegalStateException(e);
        }
        if (REPEAT)
        {
            index = 0;
            counts.clear();
            samples = null;
            finished = false;
        }
        System.out.println("PROBE_FINISHED " + trigger);
    }
}
