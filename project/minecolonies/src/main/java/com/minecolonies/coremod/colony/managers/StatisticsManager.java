package com.minecolonies.coremod.colony.managers;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.managers.interfaces.IStatisticsManager;
import it.unimi.dsi.fastutil.ints.Int2IntLinkedOpenHashMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import org.jetbrains.annotations.NotNull;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import static com.minecolonies.api.util.constant.NbtTagConstants.*;

/**
 * Manager for colony related statistics.
 */
public class StatisticsManager implements IStatisticsManager
{
    /**
     * NBT tags.
     */
    private static final String TAG_STAT_MANAGER    = "stat_manager";
    private static final String TAG_STAT            = "stat";

    /**
     * Colony reference
     */
    private final IColony colony;

    /**
     * The current stats of the colony.
     */
    private final Map<String, History> stats = new HashMap<>();

    private static final class History
    {
        private final Int2IntLinkedOpenHashMap days;
        private int total;
        private boolean received;

        History(final int expected)
        {
            days = new Int2IntLinkedOpenHashMap(expected);
        }

        void replace(final int day, final int qty)
        {
            total += qty - days.put(day, qty);
        }

        void reset()
        {
            received = true;
            days.clear();
            total = 0;
        }
    }

    /**
     * Create a new stat manager.
     * @param colony the colony to check.
     */
    public StatisticsManager(final IColony colony)
    {
        this.colony = colony;
    }

    @Override
    public void increment(final @NotNull String id)
    {
        incrementBy(id, 1);
    }

    @Override
    public void incrementBy(final @NotNull String id, int qty)
    {
        final History history = stats.computeIfAbsent(id, k -> new History(4));
        history.days.addTo(colony.getDay(), qty);
        history.total += qty;
    }

    @Override
    public int getStatTotal(final @NotNull String id)
    {
        final History history = stats.get(id);
        return history == null ? 0 : history.total;
    }

    @Override
    public int getStatsInPeriod(final @NotNull String id, final int startDay, final int endDay)
    {
        final History history = stats.get(id);
        if (history == null || startDay > endDay) return 0;
        final Int2IntLinkedOpenHashMap days = history.days;
        int count = 0;
        // Keep the inclusive period ("since yesterday" includes today) and bound
        // reads by the number of recorded days even for old, sparse colonies.
        if ((long) endDay - startDay < days.size())
        {
            for (int day = startDay; ; day++)
            {
                count += days.get(day);
                if (day == endDay) return count;
            }
        }
        for (final var it = days.int2IntEntrySet().fastIterator(); it.hasNext(); )
        {
            final var entry = it.next();
            if (entry.getIntKey() >= startDay && entry.getIntKey() <= endDay) count += entry.getIntValue();
        }
        return count;
    }

    @Override
    public @NotNull Set<String> getStatTypes()
    {
        return stats.keySet();
    }

    @Override
    public void serialize(@NotNull final FriendlyByteBuf buf)
    {
        buf.writeVarInt(stats.size());
        for (final var dataEntry : stats.entrySet())
        {
            buf.writeUtf(dataEntry.getKey());
            final var days = dataEntry.getValue().days;
            buf.writeVarInt(days.size());
            for (final var it = days.int2IntEntrySet().fastIterator(); it.hasNext(); )
            {
                final var entry = it.next();
                buf.writeVarInt(entry.getIntKey());
                buf.writeVarInt(entry.getIntValue());
            }
        }
    }

    @Override
    public void deserialize(@NotNull final FriendlyByteBuf buf)
    {
        final int statSize = buf.readVarInt();
        if (statSize < 0 || statSize > buf.readableBytes() / 2) throw new IllegalArgumentException("Invalid number of colony statistics");
        for (final History history : stats.values()) history.received = false;
        for (int i = 0; i < statSize; i++)
        {
            final String id = buf.readUtf();
            final int count = buf.readVarInt();
            if (count < 0 || count > buf.readableBytes() / 2) throw new IllegalArgumentException("Invalid colony statistic length");
            History history = stats.get(id);
            if (history == null || history.days.size() > 256 && history.days.size() / 4 > count)
            {
                history = new History(count);
                stats.put(id, history);
            }
            history.reset();
            for (int j = 0; j < count; j++)
            {
                history.replace(buf.readVarInt(), buf.readVarInt());
            }
        }
        stats.values().removeIf(history -> !history.received);
    }

    @Override
    public void writeToNBT(@NotNull final CompoundTag compound)
    {
        final ListTag statManagerNBT = new ListTag();
        for (final var stat : stats.entrySet())
        {
            final CompoundTag statCompound = new CompoundTag();
            statCompound.putString(TAG_ID, stat.getKey());

            final ListTag statNBT = new ListTag();
            for (final var it = stat.getValue().days.int2IntEntrySet().fastIterator(); it.hasNext(); )
            {
                final var dailyStats = it.next();
                final CompoundTag timeStampTag = new CompoundTag();

                timeStampTag.putInt(TAG_TIME, dailyStats.getIntKey());
                timeStampTag.putInt(TAG_QUANTITY, dailyStats.getIntValue());

                statNBT.add(timeStampTag);
            }

            statCompound.put(TAG_STAT, statNBT);
            statManagerNBT.add(statCompound);
        }

        compound.put(TAG_STAT_MANAGER, statManagerNBT);
    }

    @Override
    public void readFromNBT(@NotNull final CompoundTag compound)
    {
        stats.clear();
        if (compound.contains(TAG_STAT_MANAGER))
        {
            final ListTag statsNbts = compound.getList(TAG_STAT_MANAGER, Tag.TAG_COMPOUND);
            for (int i = 0; i < statsNbts.size(); i++)
            {
                final CompoundTag statCompound = statsNbts.getCompound(i);
                final String id = statCompound.getString(TAG_ID);
                final ListTag timeStampNbts = statCompound.getList(TAG_STAT, Tag.TAG_COMPOUND);
                final History timeStamps = new History(timeStampNbts.size());
                for (int j = 0; j < timeStampNbts.size(); j++)
                {
                    final CompoundTag compoundTag = timeStampNbts.getCompound(j);
                    final int day = compoundTag.getInt(TAG_TIME);
                    final int qty = compoundTag.getInt(TAG_QUANTITY);

                    timeStamps.replace(day, qty);
                }

                stats.put(id, timeStamps);
            }
        }
    }
}
