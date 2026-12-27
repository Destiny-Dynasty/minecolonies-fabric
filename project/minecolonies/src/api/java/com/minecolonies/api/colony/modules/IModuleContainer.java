package com.minecolonies.api.colony.modules;

import org.jetbrains.annotations.Nullable;
import com.minecolonies.api.colony.buildings.modules.IBuildingModule;
import com.minecolonies.api.colony.buildings.modules.IBuildingModuleView;
import com.minecolonies.api.colony.buildings.registry.BuildingEntry;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.function.Predicate;

/**
 * Default interface for objects that contain module instances.
 */
public interface IModuleContainer<T>
{
    /**
     * Check if the object has a particular module.
     *
     * @param clazz the class or interface of the module to check.
     * @return true if so.
     */
    boolean hasModule(final Class<? extends T> clazz);

    /**
     * Check if the object has a particular module.
     *
     * @param producer the module producer for the module
     * @return true if so.
     */
    boolean hasModule(final BuildingEntry.ModuleProducer producer);

    /**
     * Get the first module with a particular class or interface.
     *
     * @param clazz the module's class or interface.
     * @return the module or empty if not existent.
     */
    <T2 extends T> T2 getFirstModuleOccurance(Class<T2> clazz);

    /** First matching module, or null for buildings without this optional feature. */
    @Nullable
    default <M extends T> M getModuleIfPresent(final Class<M> type)
    {
        final List<M> matches = getModuleSnapshot(type);
        return matches.isEmpty() ? null : matches.get(0);
    }

    /**
     * Get the first module with a particular class or interface.
     *
     * @return the module or empty if not existent.
     */
     <M extends IBuildingModule, V extends IBuildingModuleView> M getModule(final BuildingEntry.ModuleProducer<M,V> producer);

    /**
     * Get the first module with a particular class or interface.
     *
     * @return the module or empty if not existent.
     */
    IBuildingModule getModule(final int id);

    /**
     * Get a module matching a certain predicate.
     *
     * @param modulePredicate the predicate to match.
     * @param <T2>            the module type.
     * @return the first matching module.
     * @throws IllegalArgumentException if your condition does not match any modules
     */
    <T2 extends T> T2 getModuleMatching(Class<T2> clazz, Predicate<? super T2> modulePredicate);

    /**
     * Get all modules with a particular class or interface.
     *
     * @param clazz the module's interface (or class, but prefer getModule in that case)
     * @return the list of modules or empty if none match.
     */
    @NotNull <T2 extends T> List<T2> getModulesByType(Class<T2> clazz);

    /** Read-only module list in registration order. A new registration leaves older snapshots intact. */
    default <M extends T> List<M> getModuleSnapshot(final Class<M> type)
    {
        return List.copyOf(getModulesByType(type));
    }

    /**
     * Register a specific module to the object.
     *
     * @param module the module to register.
     */
    void registerModule(@NotNull final T module);
}
