package com.minecolonies.api.colony.requestsystem;

import java.util.concurrent.ConcurrentHashMap;
import com.google.common.collect.BiMap;
import com.google.common.collect.HashBiMap;
import com.google.common.reflect.TypeToken;
import com.minecolonies.api.colony.requestsystem.factory.FactoryVoidInput;
import com.minecolonies.api.colony.requestsystem.factory.IFactory;
import com.minecolonies.api.colony.requestsystem.factory.IFactoryController;
import com.minecolonies.api.colony.requestsystem.factory.ITypeOverrideHandler;
import com.minecolonies.api.util.Log;
import com.minecolonies.api.util.ReflectionUtils;
import com.minecolonies.api.util.constant.Suppression;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.*;

/**
 * Default implementation of a FactoryController Singleton.
 */
public final class StandardFactoryController implements IFactoryController
{

    ////// --------------------------- NBTConstants --------------------------- \\\\\\
    public static final String NBT_TYPE = "Type";
    public static final String NBT_DATA = "Data";
    ////// --------------------------- NBTConstants --------------------------- \\\\\\

    /**
     * Instance variable.
     */
    private static final StandardFactoryController              INSTANCE              = new StandardFactoryController();
    /**
     * Primary (main) INPUT mappings.
     */
    @NotNull
    private final        Map<TypeToken<?>, Set<IFactory<?, ?>>> primaryInputMappings  = new HashMap<>();
    /**
     * Primary (main) OUTPUT mappings.
     */
    @NotNull
    private final        Map<TypeToken<?>, Set<IFactory<?, ?>>> primaryOutputMappings = new HashMap<>();

    /**
     * Secondary (super) output mappings
     */
    @NotNull
    private final Map<TypeToken<?>, Set<IFactory<?, ?>>>                   secondaryOutputMappings = new HashMap<>();
    /**
     * A cache that holds all Mappers and their search secondary IO types. Filled during runtime to speed up searches to factories when both INPUT and OUTPUT type are secondary
     * types.
     */
    @NotNull
    private final Map<TypeToken<?>, Map<TypeToken<?>, IFactory<?, ?>>> secondaryMappingsCache = new ConcurrentHashMap<>();
    private final Deque<TypeToken<?>> inputOrder = new ArrayDeque<>();
    private static final int MAX_CACHED_INPUTS = 512;
    private static final int MAX_CACHED_OUTPUTS_PER_INPUT = 128;

    private void invalidateLookups()
    {
        secondaryMappingsCache.clear();
        inputOrder.clear();
    }

    // Use the two existing type tokens directly. A fresh Minecraft Tuple has
    // identity equality, so even repeated lookups used to retain another key.
    private static final ClassValue<TypeToken<?>> RAW_TYPES = new ClassValue<>()
    {
        @Override
        protected TypeToken<?> computeValue(final Class<?> type)
        {
            return TypeToken.of(type);
        }
    };

    /**
     * List of the override handlers.
     */
    @NotNull
    private final List<ITypeOverrideHandler<?>> typeOverrideHandlers = new ArrayList<>();

    /**
     * Map that handles class renamings during deserialization from older data.
     */
    @NotNull
    private final BiMap<String, String> classRenamingHandlers = HashBiMap.create();

    /**
     * Specific serialization mappings.
     */
    private final Map<Short, IFactory<?, ?>> serializationMappings = new HashMap<>();

    /**
     * Private constructor. Throws IllegalStateException if already created.
     * <p>
     * We suppress warning squid:S2583 which makes sure that no null checks are executed on notnull fields. In this case it makes sense since we need to make sure.
     */
    @SuppressWarnings("squid:S2583")
    private StandardFactoryController()
    {
        if (INSTANCE != null)
        {
            throw new IllegalStateException("StandardFactoryController");
        }
    }

    /**
     * Resets the FactoryController to the default values. Clears all registered Factories.
     * <p>
     * Only used for testing.
     */
    public static void reset()
    {
        synchronized (INSTANCE)
        {
            INSTANCE.primaryInputMappings.clear();
            INSTANCE.primaryOutputMappings.clear();
            INSTANCE.secondaryOutputMappings.clear();
            INSTANCE.serializationMappings.clear();
            INSTANCE.typeOverrideHandlers.clear();
            INSTANCE.classRenamingHandlers.clear();
            INSTANCE.invalidateLookups();
        }
    }

    /**
     * Method to get the current instance of the StandardFactoryController
     *
     * @return The current instance of the standard factory controller.
     */
    public static StandardFactoryController getInstance()
    {
        return INSTANCE;
    }

    @SuppressWarnings(Suppression.UNCHECKED)
    @Override
    public <INPUT, OUTPUT> IFactory<INPUT, OUTPUT> getFactoryForIO(@NotNull final TypeToken<? extends INPUT> inputClass, @NotNull final TypeToken<? extends OUTPUT> outputClass)
      throws IllegalArgumentException
    {
        final Map<TypeToken<?>, IFactory<?, ?>> outputs = secondaryMappingsCache.get(inputClass);
        final IFactory<?, ?> hit = outputs == null ? null : outputs.get(outputClass);
        return (IFactory<INPUT, OUTPUT>) (hit != null ? hit : findFactory(inputClass, outputClass));
    }

    private synchronized IFactory<?, ?> findFactory(final TypeToken<?> inputClass, final TypeToken<?> outputClass)
    {
        final Map<TypeToken<?>, IFactory<?, ?>> outputs = secondaryMappingsCache.get(inputClass);
        final IFactory<?, ?> cached = outputs == null ? null : outputs.get(outputClass);
        if (cached != null) return cached;
        final ITypeOverrideHandler<?> inputOverride = getMatchingOverrideHandler(inputClass);
        final ITypeOverrideHandler<?> outputOverride = getMatchingOverrideHandler(outputClass);
        final TypeToken<?> input = inputOverride != null ? inputOverride.getOutputType() : inputClass;
        final TypeToken<?> output = outputOverride != null ? outputOverride.getOutputType() : outputClass;
        for (final TypeToken<?> inputType : ReflectionUtils.getSuperClasses(input))
        {
            final Set<IFactory<?, ?>> factories = primaryInputMappings.get(inputType);
            if (factories == null) continue;
            for (final IFactory<?, ?> factory : factories)
            {
                if (ReflectionUtils.getSuperClasses(factory.getFactoryOutputType()).contains(output))
                {
                    // Publish complete buckets. Multiple client/server readers
                    // can use the hit path while a different pair is resolved.
                    if (outputs == null)
                    {
                        if (inputOrder.size() >= MAX_CACHED_INPUTS) secondaryMappingsCache.remove(inputOrder.removeFirst());
                        inputOrder.addLast(inputClass);
                    }
                    if (outputs == null || outputs.size() >= MAX_CACHED_OUTPUTS_PER_INPUT)
                    {
                        secondaryMappingsCache.put(inputClass, Map.of(outputClass, factory));
                    }
                    else
                    {
                        final Map<TypeToken<?>, IFactory<?, ?>> next = new HashMap<>(outputs);
                        next.put(outputClass, factory);
                        secondaryMappingsCache.put(inputClass, Map.copyOf(next));
                    }
                    return factory;
                }
            }
        }
        throw new IllegalArgumentException("No factory found for " + input + " -> " + output);
    }

    @Override
    public <INPUT> IFactory<INPUT, ?> getFactoryForInput(@NotNull final TypeToken<? extends INPUT> inputClass) throws IllegalArgumentException
    {
        final ITypeOverrideHandler<?> inputOverrideHandler = getMatchingOverrideHandler(inputClass);

        final TypeToken<?> input = inputOverrideHandler != null ? inputOverrideHandler.getOutputType() : inputClass;

        final Set<TypeToken<?>> secondaryInputSet = ReflectionUtils.getSuperClasses(input);

        for (final TypeToken<?> secondaryInputClass : secondaryInputSet)
        {
            final Set<IFactory<?, ?>> factories = primaryInputMappings.get(secondaryInputClass);

            if (factories != null && !factories.isEmpty())
            {
                return (IFactory<INPUT, ?>) factories.iterator().next();
            }
        }

        throw new IllegalArgumentException("The given input type is not a input of a factory.");
    }

    /**
     * Get a matching override handler from the types.
     * @param inputClass the input class to match.
     * @return the overridehandler or null.
     */
    @Nullable
    private ITypeOverrideHandler<?> getMatchingOverrideHandler(@NotNull final TypeToken<?> inputClass)
    {
        for (final ITypeOverrideHandler<?> handler : typeOverrideHandlers)
        {
            if (handler.matches(inputClass))
            {
                return handler;
            }
        }
        return null;
    }

    @Override
    public <OUTPUT> IFactory<?, OUTPUT> getFactoryForOutput(@NotNull final TypeToken<? extends OUTPUT> outputClass) throws IllegalArgumentException
    {
        final ITypeOverrideHandler<?> override = getMatchingOverrideHandler(outputClass);
        final TypeToken<?> output = override != null ? override.getOutputType() : outputClass;
        Set<IFactory<?, ?>> factories = primaryOutputMappings.get(output);
        if (factories == null || factories.isEmpty()) factories = secondaryOutputMappings.get(output);
        if (factories == null || factories.isEmpty()) throw new IllegalArgumentException("No output factory for " + output);
        return (IFactory<?, OUTPUT>) factories.iterator().next();
    }

    @Override
    public <OUTPUT> IFactory<?, OUTPUT> getFactoryForSerializationId(final short id) throws IllegalArgumentException
    {
        final IFactory<?, ?> factory = serializationMappings.get(id);
        if (factory == null) throw new IllegalArgumentException("Unknown request factory id " + id);
        return (IFactory<?, OUTPUT>) factory;
    }

    @Override
    public synchronized <INPUT, OUTPUT> void registerNewFactory(@NotNull final IFactory<INPUT, OUTPUT> factory) throws IllegalArgumentException
    {
        final short id = factory.getSerializationId();
        if (serializationMappings.containsKey(id))
        {
            throw new IllegalArgumentException("Cannot register two factories with serialization id " + id);
        }
        final TypeToken<?> input = factory.getFactoryInputType();
        final TypeToken<?> output = factory.getFactoryOutputType();
        final Set<IFactory<?, ?>> inputs = primaryInputMappings.computeIfAbsent(input, type -> new LinkedHashSet<>());
        final Set<IFactory<?, ?>> outputs = primaryOutputMappings.computeIfAbsent(output, type -> new LinkedHashSet<>());
        if (inputs.contains(factory) || outputs.contains(factory))
        {
            throw new IllegalArgumentException("Cannot register the same factory twice!");
        }
        serializationMappings.put(id, factory);
        inputs.add(factory);
        outputs.add(factory);
        for (final TypeToken<?> type : ReflectionUtils.getSuperClasses(output))
        {
            if (!type.equals(output)) secondaryOutputMappings.computeIfAbsent(type, ignored -> new LinkedHashSet<>()).add(factory);
        }
        invalidateLookups();
    }

    @Override
    @SuppressWarnings(Suppression.UNCHECKED)
    public <OUTPUT> CompoundTag serialize(@NotNull final OUTPUT object) throws IllegalArgumentException
    {
        final CompoundTag compound = new CompoundTag();

        final IFactory<?, OUTPUT> factory = getFactoryForOutput((TypeToken<? extends OUTPUT>) RAW_TYPES.get(object.getClass()));
        compound.putString(NBT_TYPE, object.getClass().getName());
        compound.put(NBT_DATA, factory.serialize(this, object));

        return compound;
    }

    @Override
    public <OUTPUT> OUTPUT deserialize(@NotNull final CompoundTag compound) throws IllegalArgumentException
    {
        String className = compound.getString(NBT_TYPE);
        className = processClassRenaming(className);

        final IFactory<?, OUTPUT> factory;

        try
        {
            factory = getFactoryForOutput(className);
        }
        catch (final IllegalArgumentException e)
        {
            throw (IllegalArgumentException) new IllegalArgumentException("The given compound holds an unknown output type for this Controller: " + className).initCause(e);
        }

        try
        {
            return factory.deserialize(this, compound.getCompound(NBT_DATA));
        }
        catch (Throwable throwable)
        {
            Log.getLogger().error(throwable);
            return null;
        }
    }

    private String processClassRenaming(@NotNull final String previousClassName)
    {
        String name = previousClassName;
        for (int remaining = classRenamingHandlers.size(); remaining > 0; --remaining)
        {
            final String next = classRenamingHandlers.get(name);
            if (next == null) return name;
            name = next;
        }
        if (classRenamingHandlers.containsKey(name)) throw new IllegalArgumentException("Cyclic request type rename for " + previousClassName);
        return name;
    }

    @Override
    public <OUTPUT> void serialize(@NotNull final FriendlyByteBuf buffer, @NotNull final OUTPUT object) throws IllegalArgumentException
    {
        final IFactory<?, OUTPUT> factory = getFactoryForOutput((TypeToken<? extends OUTPUT>) RAW_TYPES.get(object.getClass()));
        buffer.writeShort(factory.getSerializationId());
        factory.serialize(this, object, buffer);
    }

    @Override
    public <OUTPUT> OUTPUT deserialize(@NotNull final FriendlyByteBuf buffer) throws IllegalArgumentException
    {
        short classId = buffer.readShort();
        final IFactory<?, OUTPUT> factory;

        try
        {
            factory = getFactoryForOutput(classId);
        }
        catch (final IllegalArgumentException e)
        {
            throw (IllegalArgumentException) new IllegalArgumentException("The given compound holds an unknown output type for this Controller").initCause(e);
        }

        try
        {
            return factory.deserialize(this, buffer);
        }
        catch (Throwable throwable)
        {
            Log.getLogger().error(throwable);
            return null;
        }
    }

    @Override
    public <INPUT, OUTPUT> OUTPUT getNewInstance(@NotNull final TypeToken<? extends OUTPUT> requestedType, @NotNull final INPUT input, @NotNull final Object... context)
      throws IllegalArgumentException, ClassCastException
    {
        final TypeToken<? extends INPUT> inputToken = (TypeToken<? extends INPUT>) RAW_TYPES.get(input.getClass());
        final IFactory<INPUT, OUTPUT> factory = getFactoryForIO(inputToken, requestedType);

        return factory.getNewInstance(this, input, context);
    }

    @Override
    public <OUTPUT> OUTPUT getNewInstance(@NotNull final TypeToken<? extends OUTPUT> requestedType) throws IllegalArgumentException
    {
        //Creating a new instance with VoidInput.
        return getNewInstance(requestedType, FactoryVoidInput.INSTANCE);
    }

    @Override
    public synchronized <OUTPUT> void registerNewTypeOverrideHandler(@NotNull final ITypeOverrideHandler<OUTPUT> overrideHandler)
    {
        this.typeOverrideHandlers.add(overrideHandler);
        invalidateLookups();
    }

    @Override
    public void registerNewClassRenaming(@NotNull final String previousName, @NotNull final String newName)
    {
        this.classRenamingHandlers.put(previousName, newName);
    }
}
