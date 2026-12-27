package com.minecolonies.api.colony.requestsystem;

import com.google.common.reflect.TypeToken;
import com.minecolonies.api.colony.requestsystem.factory.IFactory;
import com.minecolonies.api.colony.requestsystem.factory.IFactoryController;
import com.minecolonies.api.colony.requestsystem.factory.ITypeOverrideHandler;
import com.minecolonies.api.util.ReflectionUtils;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class FactoryLookupTest
{
    private final StandardFactoryController controller = StandardFactoryController.getInstance();

    @AfterEach
    void reset()
    {
        StandardFactoryController.reset();
    }

    @Test
    void equivalentKeysAreHitsAcrossBothLogicalSides() throws Exception
    {
        final Parser<String, Integer> parser = new Parser<>(1, String.class, Integer.class, 1);
        controller.registerNewFactory(parser);
        final int previous = parser.queries.get();
        final var readers = Executors.newFixedThreadPool(3);
        try
        {
            final List<Callable<Void>> tasks = new ArrayList<>();
            for (int side = 0; side < 3; ++side)
            {
                tasks.add(() ->
                {
                    for (int i = 0; i < 3000; ++i)
                    {
                        assertSame(parser, controller.getFactoryForIO(TypeToken.of(String.class), TypeToken.of(Integer.class)));
                    }
                    return null;
                });
            }
            for (final var result : readers.invokeAll(tasks)) result.get();
        }
        finally
        {
            readers.shutdownNow();
        }
        assertEquals(previous + 1, parser.queries.get(), "The pair of types should have been resolved once");
    }

    @Test
    void registrationOverridesAndResetInvalidateWarmEntries()
    {
        final Parser<CharSequence, Integer> fallback = new Parser<>(1, CharSequence.class, Integer.class, 1);
        final Parser<String, Integer> specific = new Parser<>(2, String.class, Integer.class, 2);
        controller.registerNewFactory(fallback);
        assertEquals(1, controller.getNewInstance(TypeToken.of(Integer.class), "a").intValue());
        controller.registerNewFactory(specific);
        assertEquals(2, controller.getNewInstance(TypeToken.of(Integer.class), "a").intValue());
        assertEquals(2, controller.getNewInstance(TypeToken.of(Number.class), "a").intValue());
        final Parser<String, Double> fraction = new Parser<>(3, String.class, Double.class, 3.5);
        controller.registerNewFactory(fraction);
        controller.registerNewTypeOverrideHandler(new ITypeOverrideHandler<Double>()
        {
            @Override public boolean matches(final TypeToken<?> input) { return input.getRawType() == Number.class; }
            @Override public TypeToken<Double> getOutputType() { return TypeToken.of(Double.class); }
        });
        assertEquals(3.5, controller.getNewInstance(TypeToken.of(Number.class), "a").doubleValue());
        assertThrows(IllegalArgumentException.class, () -> controller.registerNewFactory(specific));
        assertSame(specific, controller.getFactoryForSerializationId((short) 2));
        assertThrows(IllegalArgumentException.class, () -> controller.getFactoryForSerializationId((short) 4));
        StandardFactoryController.reset();
        assertThrows(IllegalArgumentException.class, () -> controller.getNewInstance(TypeToken.of(Number.class), "a"));
        controller.registerNewFactory(fallback);
        assertEquals(1, controller.getNewInstance(TypeToken.of(Number.class), "a").intValue());
    }

    @Test
    void cachedTypeHierarchyCannotBeModifiedByOneResolver()
    {
        final var seen = ReflectionUtils.getSuperClasses(TypeToken.of(String.class));
        assertTrue(seen.contains(TypeToken.of(Object.class)));
        assertThrows(UnsupportedOperationException.class, () -> seen.remove(TypeToken.of(Object.class)));
        assertSame(seen, ReflectionUtils.getSuperClasses(TypeToken.of(String.class)));
    }

    private static final class Parser<I, O> implements IFactory<I, O>
    {
        private final TypeToken<I> input;
        private final TypeToken<O> output;
        private final O value;
        private final short id;
        private final AtomicInteger queries = new AtomicInteger();

        Parser(final int id, final Class<I> input, final Class<O> output, final O value)
        {
            this.input = TypeToken.of(input);
            this.output = TypeToken.of(output);
            this.value = value;
            this.id = (short) id;
        }

        @Override public short getSerializationId() { return id; }
        @Override public TypeToken<I> getFactoryInputType() { return input; }
        @Override public TypeToken<O> getFactoryOutputType() { queries.incrementAndGet(); return output; }
        @Override public O getNewInstance(IFactoryController factory, I input, Object... context) { return value; }
        @Override public CompoundTag serialize(IFactoryController factory, O input) { throw new UnsupportedOperationException(); }
        @Override public O deserialize(IFactoryController factory, CompoundTag tag) { throw new UnsupportedOperationException(); }
        @Override public void serialize(IFactoryController factory, O input, FriendlyByteBuf buffer) { throw new UnsupportedOperationException(); }
        @Override public O deserialize(IFactoryController factory, FriendlyByteBuf buffer) { throw new UnsupportedOperationException(); }
    }
}
