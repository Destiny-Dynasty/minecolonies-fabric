package com.minecolonies.fabric.config;

import com.minecolonies.fabric.util.LazyOptional;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CapabilityHandleTest
{
    @Test void castSharesInvalidationEvenAfterResolution()
    {
        final LazyOptional<String> original = LazyOptional.of(() -> "inventory");
        final LazyOptional<Object> view = original.cast();
        assertEquals("inventory", view.orElseThrow());
        original.invalidate();
        assertFalse(view.isPresent());
        assertTrue(view.resolve().isEmpty());
    }

    @Test void invalidationBeforeResolutionDoesNotConstructProvider()
    {
        final int[] constructions = {0};
        final LazyOptional<String> original = LazyOptional.of(() -> { constructions[0]++; return "inventory"; });
        original.invalidate();
        assertFalse(original.cast().isPresent());
        assertEquals(0, constructions[0]);
    }

    @Test void valueAndFactoryReleaseCapturedInventory() throws Exception
    {
        final var field = LazyOptional.class.getDeclaredField("factory");
        field.setAccessible(true);
        final Object inventory = new Object();
        final LazyOptional<Object> live = LazyOptional.of(() -> inventory);
        assertSame(inventory, live.orElseThrow());
        assertNull(field.get(live));
        final LazyOptional<Object> pending = LazyOptional.of(() -> inventory);
        pending.invalidate();
        assertNull(field.get(pending));
        final LazyOptional<Object> eager = LazyOptional.ofValue(inventory);
        assertNull(field.get(eager));
        assertSame(inventory, eager.orElseThrow());
        eager.invalidate();
        assertTrue(eager.resolve().isEmpty());
        assertSame(inventory, eager.orElseGet(() -> inventory));
        assertThrows(java.util.NoSuchElementException.class, eager::orElseThrow);
    }

    @Test void invalidatingWhileResolvingDoesNotResurrectValue()
    {
        final var holder = new java.util.concurrent.atomic.AtomicReference<LazyOptional<String>>();
        holder.set(LazyOptional.of(() ->
        {
            holder.get().invalidate();
            return "retired";
        }));
        assertTrue(holder.get().resolve().isEmpty());
        assertEquals("missing", holder.get().orElse("missing"));
    }
}
