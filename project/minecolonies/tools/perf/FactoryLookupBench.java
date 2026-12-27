package probe;

import com.google.common.cache.Cache;
import com.google.common.reflect.TypeToken;
import com.minecolonies.api.colony.requestsystem.StandardFactoryController;
import com.minecolonies.api.colony.requestsystem.factory.IFactory;
import com.minecolonies.api.colony.requestsystem.factory.IFactoryController;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;

import java.lang.management.ManagementFactory;
import java.util.Arrays;

/** Run in a fresh standalone JVM on the named runtime classpath. No Minecraft bootstrap required. */
public final class FactoryLookupBench
{
    private static final TypeToken<String> INPUT = TypeToken.of(String.class);
    private static final TypeToken<Integer> OUTPUT = TypeToken.of(Integer.class);
    private static final class Parser implements IFactory<String, Integer>
    {
        @Override public TypeToken<String> getFactoryInputType() { return INPUT; }
        @Override public TypeToken<Integer> getFactoryOutputType() { return OUTPUT; }
        @Override public short getSerializationId() { return 100; }
        @Override public Integer getNewInstance(final IFactoryController factory, final String input, final Object... args)
        {
            return Integer.parseInt(input);
        }
        @Override public CompoundTag serialize(IFactoryController c, Integer v) { throw new UnsupportedOperationException(); }
        @Override public Integer deserialize(IFactoryController c, CompoundTag v) { throw new UnsupportedOperationException(); }
        @Override public void serialize(IFactoryController c, Integer v, FriendlyByteBuf b) { throw new UnsupportedOperationException(); }
        @Override public Integer deserialize(IFactoryController c, FriendlyByteBuf b) { throw new UnsupportedOperationException(); }
    }

    private static long entries(final Object cache)
    {
        if (cache instanceof Cache<?, ?> old) return old.size();
        return ((java.util.Map<?, ?>) cache).values().stream()
          .mapToLong(bucket -> ((java.util.Map<?, ?>) bucket).size()).sum();
    }

    public static void main(final String[] args) throws Exception
    {
        final var counter = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
        final long thread = Thread.currentThread().getId();
        final StandardFactoryController manager = StandardFactoryController.getInstance();
        final Parser parser = new Parser();
        manager.registerNewFactory(parser);
        final var field = StandardFactoryController.class.getDeclaredField("secondaryMappingsCache");
        field.setAccessible(true);
        final Object cache = field.get(manager);
        final int iterations = 1000;
        final long[] allocated = new long[31], nanos = new long[31];
        final long initial = entries(cache);
        for (int sample = -9; sample < allocated.length; sample++)
        {
            final long startBytes = counter.getThreadAllocatedBytes(thread);
            final long start = System.nanoTime();
            for (int i = 0; i < iterations; ++i)
            {
                if (manager.getFactoryForIO(INPUT, OUTPUT) != parser) throw new AssertionError("Changed factory");
            }
            final long end = System.nanoTime();
            final long endBytes = counter.getThreadAllocatedBytes(thread);
            if (sample >= 0)
            {
                nanos[sample] = (end - start) / iterations;
                allocated[sample] = (endBytes - startBytes) / iterations;
            }
        }
        Arrays.sort(allocated);
        Arrays.sort(nanos);
        System.out.println("FACTORY_REPORT 40000 " + (entries(cache) - initial) + " " + allocated[15] + " " + nanos[15]);
    }
}
