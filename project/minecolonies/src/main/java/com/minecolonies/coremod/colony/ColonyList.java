package com.minecolonies.coremod.colony;

import com.google.common.annotations.VisibleForTesting;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.util.Log;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

import static com.minecolonies.api.util.constant.Suppression.UNCHECKED;

/**
 * Data structure for storing colonies, optimized for performance.
 *
 * @param <T> Type of IColony (Colony or ColonyView)
 * @author Colton
 */
public final class ColonyList<T extends IColony> implements Iterable<T>
{
    @VisibleForTesting
    static final  int           INITIAL_SIZE = 16;
    private final ArrayDeque<Integer> nullIndices = new ArrayDeque<>();
    @Nullable private List<T> snapshot = List.of();
    private       IColony[]     list         = new IColony[INITIAL_SIZE];
    private       int           topID        = 0;

    private int size = 0;

    /**
     * Creates a new Colony, adds it to the list, and returns it.
     *
     * @param world    The world for the Colony.
     * @param position The position for the Colony center.
     * @return The newly created Colony.
     */
    public Colony create(final Level world, final BlockPos position)
    {
        final int colonyID = getNextColonyID();
        if (colonyID >= list.length)
        {
            expandList();
        }

        if (list[colonyID] != null)
        {
            Log.getLogger().error(String.format("Already a colony registered to id=%d, colony=%s, not creating new colony", colonyID, list[colonyID].getName()), new Exception());
            return null;
        }

        final Colony colony = new Colony(colonyID, world, position);
        size++;
        snapshot = null;
        list[colony.getID()] = colony;
        return colony;
    }

    private int getNextColonyID()
    {
        if (nullIndices.isEmpty())
        {
            return ++topID;
        }

        return nullIndices.removeFirst();
    }

    private void expandList()
    {
        final IColony[] newList = new IColony[list.length * 2];
        System.arraycopy(list, 0, newList, 0, list.length);
        list = newList;
    }

    /**
     * Add a new Colony to the List.
     *
     * @param colony colony to add to the list.
     */
    public void add(final T colony)
    {
        final int id = colony.getID();
        if (id < 1)
        {
            Log.getLogger().warn("Ignoring colony with invalid id {}", id);
            return;
        }
        final T existingColony = get(id);
        if (existingColony == colony) return;
        if (existingColony != null)
        {
            Log.getLogger().error(String.format("Already a colony registered to id=%d, colony=%s, not changing to colony=%s",
              colony.getID(),
              existingColony.getName(),
              colony.getName()), new Exception());
            return;
        }

        while (colony.getID() >= list.length)
        {
            expandList();
        }

        // Client views can arrive in any order. Only newly exposed gaps are free,
        // and filling one must remove it from the allocator.
        if (id > topID)
        {
            for (int gap = id - 1; gap > topID; --gap) nullIndices.addLast(gap);
            topID = id;
        }
        else
        {
            nullIndices.removeFirstOccurrence(id);
        }

        size++;
        list[id] = colony;
        snapshot = null;
    }

    /**
     * Get the Colony with the provided colony id.
     *
     * @param index colony id.
     * @return The Colony associated with the provided id.
     */
    @Nullable
    @SuppressWarnings(UNCHECKED)
    public T get(final int index)
    {
        if (index < 1 || index >= list.length)
        {
            return null;
        }

        return (T) list[index];
    }

    /**
     * Remove the Colony from the list.
     *
     * @param colony the Colony to remove.
     */
    public void remove(final T colony)
    {
        remove(colony.getID());
    }

    /**
     * Remove the colony with the provided id from the list.
     *
     * @param id colony id to remove.
     */
    public void remove(final int id)
    {
        if (get(id) == null) return;

        size--;
        list[id] = null;
        nullIndices.addLast(id);
        snapshot = null;
    }

    /**
     * Empty the list.
     */
    public void clear()
    {
        Arrays.fill(list, null);
        snapshot = List.of();
        nullIndices.clear();

        topID = 0;
        size = 0;
    }

    /**
     * Get the top colony id.
     *
     * @return the top id.
     */
    public int getTopID()
    {
        return topID;
    }

    /**
     * Return the number of Colonies in the list.
     *
     * @return number of Colonies in the list.
     */
    public int getSize()
    {
        return size;
    }

    /**
     * Checks if there are Colonies in the list.
     *
     * @return true if there are no Colonies.
     */
    public boolean isEmpty()
    {
        return size == 0;
    }

    /**
     * Copy all of the colonies to a List. Because this does a copy, it should only be used when really needed.
     *
     * @return List of Colonies.
     */
    @NotNull
    public List<T> getCopyAsList()
    {
        return new ArrayList<>(getSnapshot());
    }

    /** Immutable membership in ID order. An active tick keeps its snapshot if a callback removes a colony. */
    @NotNull
    List<T> getSnapshot()
    {
        if (snapshot == null)
        {
            final List<T> current = new ArrayList<>(size);
            for (final T colony : this) current.add(colony);
            snapshot = List.copyOf(current);
        }
        return snapshot;
    }

    /**
     * Makes an iterator for the list.
     *
     * @return an iterator for the colonies.
     */
    @Override
    public Iterator<T> iterator()
    {
        return new Iterator<T>()
        {
            private int nextIndex = getNextIndex(0);

            @Override
            public boolean hasNext()
            {
                return nextIndex < list.length;
            }

            @Override
            public T next()
            {
                final int index = nextIndex;
                nextIndex = getNextIndex(nextIndex);
                if (index >= list.length)
                {
                    throw new NoSuchElementException();
                }
                return get(index);
            }
        };
    }

    private int getNextIndex(final int startingIndex)
    {
        int index = startingIndex + 1;
        while (index < list.length)
        {
            if (list[index] != null)
            {
                return index;
            }

            index++;
        }

        return index;
    }

    /**
     * Create a Stream of Colonies.
     *
     * @return a Colony Stream.
     */
    public Stream<T> stream()
    {
        return StreamSupport.stream(spliterator(), false);
    }
}
