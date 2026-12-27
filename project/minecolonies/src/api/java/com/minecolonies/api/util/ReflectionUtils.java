package com.minecolonies.api.util;

import java.util.concurrent.ConcurrentHashMap;
import com.google.common.reflect.TypeToken;
import org.apache.logging.log4j.core.config.AppenderControl;

import java.lang.reflect.Field;
import java.util.*;

/**
 * Utility class with methods regarding reflection.
 */
public final class ReflectionUtils
{
    /**
     * Caching the reflection calls.
     */
    private static final Map<TypeToken<?>, Set<TypeToken<?>>> SUPERTYPES = new ConcurrentHashMap<>();

    /**
     * Private constructor to hide the implicit public one.
     */
    private ReflectionUtils()
    {
    }

    /**
     * Method to get all Super types of a given Class.
     *
     * @param token The type to get the Supertypes for.
     * @param <T>   The type to get the super types for.
     * @return A set with the super types of the given type.
     */
    public static <T> Set<TypeToken<?>> getSuperClasses(final TypeToken<T> token)
    {
        return SUPERTYPES.computeIfAbsent(token, type ->
        {
            final Set<TypeToken<?>> types = new LinkedHashSet<>();
            for (final TypeToken<?> parent : type.getTypes())
            {
                types.add(parent);
                types.add(TypeToken.of(parent.getRawType()));
            }
            return Collections.unmodifiableSet(types);
        });
    }

    public static void setFMLLoggingLevelOnConsoleToDebug(final AppenderControl control)
      throws NoSuchFieldException, IllegalAccessException
    {
        final Field levelField = control.getClass().getField("level");
        levelField.setAccessible(true);
        levelField.set(control, Integer.MAX_VALUE);
    }
}
