package probe;

import com.minecolonies.api.entity.pathfinding.AbstractAdvancedPathNavigate.RestrictionType;
import com.minecolonies.coremod.entity.pathfinding.pathjobs.PathJobRandomPos;
import com.minecolonies.coremod.entity.pathfinding.Pathfinding;
import com.minecolonies.coremod.entity.pathfinding.pathjobs.AbstractPathJob;
import com.minecolonies.coremod.entity.pathfinding.pathjobs.PathJobMoveCloseToXNearY;
import com.minecolonies.coremod.entity.pathfinding.pathjobs.PathJobMoveToLocation;
import com.sun.management.ThreadMXBean;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;

import java.io.PrintWriter;
import java.lang.management.ManagementFactory;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.util.concurrent.Future;

/**
 * Test-only Fabric entrypoint. It reads an explicitly prepared obstacle course.
 * Job construction stays on the server, and search runs on the real path worker.
 */
public final class RouteProbe implements ModInitializer
{
    private static final ThreadMXBean BEAN = (ThreadMXBean) ManagementFactory.getThreadMXBean();
    private static final BlockPos START = new BlockPos(6400, 65, 6400);
    private static final int WARMUP = 48;
    private static final int ROUNDS = Integer.getInteger("probe.rounds", 120);
    private static final java.nio.file.Path START_FILE = java.nio.file.Path.of("measure-routes");
    private static final Route[] CASES = {
        new Route("local", -5, 0, 0, 32),
        new Route("diagonal", -20, 0, 17, 48),
        new Route("wall", 20, 0, 0, 48),
        new Route("builder", 15, 4, -6, 48),
        new Route("sealed", 17, 0, 17, 24),
        new Route("distant", 50000, 0, 50000, 20),
        new Route("wander", 0, 0, 0, 32),
        new Route("around", -17, 0, 9, 32),
        new Route("room", 3, 0, 3, 32),
        new Route("yard", 8, 0, 8, 32)
    };

    private record Route(String name, int x, int y, int z, int range) { }

    private PrintWriter csv;
    private Zombie mob;
    private Field visits;
    private Future<?> inFlight;
    private int round = -WARMUP;
    private boolean finished;

    @Override
    public void onInitialize()
    {
        if (Boolean.getBoolean("probe.routes")) ServerTickEvents.END_SERVER_TICK.register(this::tick);
    }

    private void tick(final MinecraftServer server)
    {
        if (finished) return;
        try
        {
            final ServerLevel level = server.overworld();
            if (csv == null)
            {
                if (!Files.isRegularFile(START_FILE) || !level.isPositionEntityTicking(START)) return;
                final var marker = java.nio.file.Path.of("codex-perf-temporary");
                if (!Files.readString(marker).equals(java.nio.file.Path.of("").toAbsolutePath().toString()))
                    throw new IllegalStateException("Expected a marked lab instance");
                csv = new PrintWriter(Files.newBufferedWriter(java.nio.file.Path.of("routes.csv"), java.nio.file.StandardOpenOption.CREATE_NEW));
                csv.println("round,case,buildNs,buildB,workerNs,workerCpuNs,workerB,visited,nodes,reachable,fingerprint,endX,endY,endZ");
                visits = AbstractPathJob.class.getDeclaredField("totalNodesVisited");
                visits.setAccessible(true);
                mob = new Zombie(level);
                mob.setPos(START.getX() + 0.5, START.getY(), START.getZ() + 0.5);
                System.out.println("ROUTES_WARMUP");
            }
            if (inFlight != null)
            {
                if (!inFlight.isDone()) return;
                inFlight.get();
            }
            if (round == 0) System.out.println("ROUTES_STARTED");
            if (round >= ROUNDS)
            {
                finished = true;
                csv.close();
                mob = null;
                inFlight = null;
                System.out.println("ROUTES_FINISHED");
                return;
            }
            final int iteration = round++;
            final AbstractPathJob[] jobs = new AbstractPathJob[CASES.length];
            final long[] bytes = new long[jobs.length], nanos = new long[jobs.length];
            for (int i = 0; i < CASES.length; ++i)
            {
                final Route route = CASES[i];
                final BlockPos end = START.offset(route.x, route.y, route.z);
                final long before = BEAN.getCurrentThreadAllocatedBytes();
                final long start = System.nanoTime();
                jobs[i] = switch (route.name)
                {
                    case "builder" -> new PathJobMoveCloseToXNearY(level, START, end, end.north(), 5, route.range, mob);
                    case "wander" -> new PathJobRandomPos(level, START, 10, route.range, mob);
                    case "around" -> new PathJobRandomPos(level, START, 3, route.range, 4, mob, end);
                    case "room", "yard" -> new PathJobRandomPos(level, START, 10, route.range, mob, START.offset(-route.x, 0, -route.z),
                      end, RestrictionType.XYZ);
                    default -> new PathJobMoveToLocation(level, START, end, route.range, mob);
                };
                nanos[i] = System.nanoTime() - start;
                bytes[i] = BEAN.getCurrentThreadAllocatedBytes() - before;
            }
            inFlight = Pathfinding.getExecutor().submit(() ->
            {
                for (int i = 0; i < jobs.length; ++i)
                {
                    final AbstractPathJob job = jobs[i];
                    final long before = BEAN.getCurrentThreadAllocatedBytes();
                    final long cpu = BEAN.getCurrentThreadCpuTime();
                    final long start = System.nanoTime();
                    final Path path = job.call();
                    final long elapsed = System.nanoTime() - start;
                    final long used = BEAN.getCurrentThreadCpuTime() - cpu;
                    final long allocated = BEAN.getCurrentThreadAllocatedBytes() - before;
                    if (path == null) throw new AssertionError("Aborted route " + CASES[i].name);
                    long hash = 1;
                    for (int j = 0; j < path.getNodeCount(); ++j)
                    {
                        final Node node = path.getNode(j);
                        hash = 31 * hash + BlockPos.asLong(node.x, node.y, node.z);
                    }
                    if (iteration >= 0)
                    {
                        csv.println(iteration + "," + CASES[i].name + "," + nanos[i] + "," + bytes[i] + "," + elapsed + ","
                          + used + "," + allocated + "," + visits.getInt(job) + "," + path.getNodeCount() + "," + path.canReach() + "," + hash
                          + "," + (path.getEndNode().x - START.getX()) + "," + (path.getEndNode().y - START.getY())
                          + "," + (path.getEndNode().z - START.getZ()));
                    }
                }
                return null;
            });
        }
        catch (final Exception e)
        {
            if (csv != null) csv.close();
            finished = true;
            System.out.println("ROUTES_FAILED " + e);
            e.printStackTrace();
        }
    }
}
