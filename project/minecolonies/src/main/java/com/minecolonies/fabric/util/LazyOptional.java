package com.minecolonies.fabric.util;

import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/** Small Optional-like capability handle with Forge-compatible call shapes. */
public final class LazyOptional<T>
{
    private static final Object UNRESOLVED = new Object();
    private static final LazyOptional<?> EMPTY = new LazyOptional<>(null, null);

    private Supplier<? extends T> factory;
    /** One read per lookup. Null is an empty or invalidated handle. */
    private volatile Object state;

    private LazyOptional(final Supplier<? extends T> factory, final Object state)
    {
        this.factory = factory;
        this.state = state;
    }

    /** Use for an already constructed capability without retaining a capturing lambda. */
    public static <T> LazyOptional<T> ofValue(final T value)
    {
        return value == null ? empty() : new LazyOptional<>(null, value);
    }

    public static <T> LazyOptional<T> of(final Supplier<? extends T> factory)
    {
        return new LazyOptional<>(Objects.requireNonNull(factory), UNRESOLVED);
    }

    public static <T> LazyOptional<T> empty()
    {
        return EMPTY.cast();
    }

    @SuppressWarnings("unchecked")
    private T value()
    {
        final Object current = state;
        return current == UNRESOLVED ? initialize() : (T) current;
    }

    @SuppressWarnings("unchecked")
    private synchronized T initialize()
    {
        if (state == UNRESOLVED)
        {
            final T result = factory.get();
            factory = null;
            // A provider may have invalidated itself while initializing.
            if (state == UNRESOLVED) state = result;
        }
        return (T) state;
    }

    public boolean isPresent()
    {
        return value() != null;
    }

    public T orElse(final T fallback)
    {
        final T snapshot = value();
        return snapshot == null ? fallback : snapshot;
    }

    public T orElseGet(final Supplier<? extends T> fallback)
    {
        final T snapshot = value();
        return snapshot != null || fallback == null ? snapshot : fallback.get();
    }

    public Optional<T> resolve()
    {
        return Optional.ofNullable(value());
    }

    public <U> Optional<U> map(final Function<? super T, ? extends U> mapper)
    {
        return resolve().map(mapper);
    }

    public T orElseThrow()
    {
        final T snapshot = value();
        if (snapshot == null) throw new NoSuchElementException("Empty LazyOptional");
        return snapshot;
    }

    public void ifPresent(final Consumer<? super T> consumer)
    {
        final T snapshot = value();
        if (snapshot != null) consumer.accept(snapshot);
    }

    @SuppressWarnings("unchecked")
    public <U> LazyOptional<U> cast()
    {
        // A generic view must retain the original handle's invalidation state.
        return (LazyOptional<U>) (LazyOptional<?>) this;
    }

    public <U> LazyOptional<U> lazyMap(final Function<? super T, ? extends U> mapper)
    {
        return LazyOptional.of(() ->
        {
            final T snapshot = value();
            return snapshot == null ? null : mapper.apply(snapshot);
        });
    }

    public synchronized void invalidate()
    {
        if (this == EMPTY) return;
        factory = null;
        state = null;
    }
}
