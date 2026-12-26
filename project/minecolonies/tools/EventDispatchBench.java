import com.minecolonies.fabric.common.MinecraftForge.EventBus;
import com.minecolonies.fabric.event.Event;
import com.minecolonies.fabric.event.EventPriority;
import com.minecolonies.fabric.event.SubscribeEvent;
import com.sun.management.ThreadMXBean;

import java.lang.management.ManagementFactory;
import java.util.Locale;

/**
 * Same benchmark class can run against either remapped Fabric JAR without starting Minecraft.
 * Reuses event instances to count the dispatcher's allocations separately from event construction.
 * This is an allocation and ordering probe, not a prediction of FPS or MSPT.
 */
public final class EventDispatchBench
{
    private static long calls;

    static class LevelTick extends Event {}
    static class Render extends Event {}
    static class Other extends Event {}
    static class Base
    {
        @SubscribeEvent(priority = EventPriority.LOW) private void all(Event event) { calls++; }
        @SubscribeEvent public void hidden(LevelTick event) { calls += 100; }
    }

    static final class Listener extends Base
    {
        @Override public void hidden(LevelTick event) { calls += 100; }
        @SubscribeEvent private void tick(LevelTick event) { calls++; }
        @SubscribeEvent private void render(Render event) { calls++; }
        @SubscribeEvent private void ignored(Other event) { calls += 100; }
    }

    public static void main(String[] args)
    {
        final int listeners = Integer.parseInt(args[0]);
        final int count = Integer.parseInt(args[1]);
        final ThreadMXBean bean = (ThreadMXBean) ManagementFactory.getThreadMXBean();
        bean.setThreadAllocatedMemoryEnabled(true);
        bean.setThreadCpuTimeEnabled(true);
        final long id = Thread.currentThread().getId();
        final EventBus bus = new EventBus();
        bus.addListener(event -> calls++);
        for (int i = 0; i < listeners; ++i) bus.register(new Listener());
        final Object[] events = {new LevelTick(), new Render()};
        for (int round = 0; round < 5; ++round)
        {
            calls = 0;
            long bytes = bean.getThreadAllocatedBytes(id);
            long cpu = bean.getCurrentThreadCpuTime();
            long wall = System.nanoTime();
            for (int i = 0; i < count; ++i) bus.post(events[i & 1]);
            wall = System.nanoTime() - wall;
            cpu = bean.getCurrentThreadCpuTime() - cpu;
            bytes = bean.getThreadAllocatedBytes(id) - bytes;
            if (calls != (2L * listeners + 1) * count) throw new AssertionError("Calls: " + calls);
            if (round >= 2)
            {
                System.out.printf(Locale.ROOT, "%d,%d,%d,%.3f,%.2f,%.2f%n",
                  listeners, count, calls, bytes / (double) count, cpu / (double) count, wall / (double) count);
            }
        }
    }
}
