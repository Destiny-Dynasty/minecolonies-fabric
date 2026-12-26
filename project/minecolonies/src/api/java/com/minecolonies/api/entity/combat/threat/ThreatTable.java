package com.minecolonies.api.entity.combat.threat;

import net.minecraft.world.entity.LivingEntity;

import java.util.ArrayList;
import java.util.List;

import static com.minecolonies.api.util.constant.Constants.TICKS_SECOND;

/**
 * Threat table class, basically a list of entities with an associated threat value
 */
public class ThreatTable<T extends LivingEntity & IThreatTableEntity>
{
    /**
     * Melee range sq
     */
    private static final int MELEE_RANGE = 8;

    /**
     * Max tracking time
     */
    private static final int MAX_TRACKING_TICKS = TICKS_SECOND * 120;

    /**
     * Max distance bonus threat
     */
    private static final int MAX_DIST_THREAT = 7;

    /**
     * Max health bonus threat
     */
    private static final int MAX_HEALTH_THREAT = 2;

    /**
     * List holding the threat entries
     */
    private final List<ThreatTableEntry> threatList = new ArrayList<>();

    /**
     * Currently targeted entity
     */
    private int currentTargetIndex = 0;

    /**
     * The owner entity of this table
     */
    private final T owner;

    public ThreatTable(final T owner)
    {
        this.owner = owner;
    }

    /**
     * Adds X threat to the given entity
     *
     * @param attacker         entity to add the value to
     * @param additionalThreat threat value to add
     */
    public void addThreat(final LivingEntity attacker, final int additionalThreat)
    {
        if (attacker == owner || attacker.level() != owner.level() || !attacker.isAlive()) return;
        ThreatTableEntry threatTableEntry = null;
        int index = threatList.size();

        for (int i = 0; i < index; i++)
        {
            final ThreatTableEntry entry = threatList.get(i);
            if (entry.getEntity() == attacker)
            {
                threatTableEntry = entry;
                index = i;
                break;
            }
        }

        if (threatTableEntry == null)
        {
            if (additionalThreat < 0) return;
            threatTableEntry = new ThreatTableEntry(attacker);
            threatList.add(threatTableEntry);
            threatTableEntry.addThreat(Math.max(0, MAX_DIST_THREAT - (owner.blockPosition().distManhattan(attacker.blockPosition()) / 4)));
            threatTableEntry.addThreat((int) Math.max(0, MAX_HEALTH_THREAT - (3 * (attacker.getHealth() / attacker.getMaxHealth()))));
        }

        threatTableEntry.addThreat(additionalThreat);
        adaptTableToThreat(index);
    }

    /**
     * Get the threat value for the given entity
     *
     * @param attacker entity
     * @return threat value
     */
    public int getThreatFor(final LivingEntity attacker)
    {
        for (int i = 0; i < threatList.size(); i++)
        {
            final ThreatTableEntry entry = threatList.get(i);
            if (entry.getEntity() == attacker)
            {
                return entry.getThreat();
            }
        }

        return 0;
    }

    /**
     * Resorts the given index after its threat value changed
     *
     * @param index
     */
    private void adaptTableToThreat(final int index)
    {
        // Keep the selected entity, even when it crosses another entry in either direction.
        // Equal scores retain insertion order. Only getTarget() applies the switching threshold.
        final ThreatTableEntry changed = threatList.get(index);
        int slot = index;
        while (slot > 0 && threatList.get(slot - 1).getThreat() < changed.getThreat())
        {
            threatList.set(slot, threatList.get(slot - 1));
            slot--;
        }
        while (slot + 1 < threatList.size() && threatList.get(slot + 1).getThreat() > changed.getThreat())
        {
            threatList.set(slot, threatList.get(slot + 1));
            slot++;
        }
        if (slot == index) return;
        threatList.set(slot, changed);
        if (currentTargetIndex == index) currentTargetIndex = slot;
        else if (slot <= currentTargetIndex && currentTargetIndex < index) currentTargetIndex++;
        else if (index < currentTargetIndex && currentTargetIndex <= slot) currentTargetIndex--;
    }

    /**
     * Get the current target
     *
     * @return target or null
     */
    public ThreatTableEntry getTarget()
    {
        if (threatList.isEmpty()) return null;
        removeInvalidEntries();
        if (threatList.isEmpty()) return null;

        final ThreatTableEntry top = threatList.get(0);
        if (top.getThreat() < 0) return null;
        if (currentTargetIndex == 0) return top;

        final ThreatTableEntry current = threatList.get(currentTargetIndex);
        final double threshold = top.getEntity().distanceToSqr(owner) > MELEE_RANGE ? 1.3 : 1.1;
        if (top.getThreat() > current.getThreat() * threshold)
        {
            currentTargetIndex = 0;
            return top;
        }
        return current;
    }

    /**
     * Remove dead, unloaded, or expired entries, including entries that are
     * not currently selected. Keep the selected index valid as entries move.
     */
    private void removeInvalidEntries()
    {
        final long gameTime = owner.level().getGameTime();
        for (int i = threatList.size() - 1; i >= 0; i--)
        {
            final ThreatTableEntry entry = threatList.get(i);
            if (entry.getEntity().level() != owner.level() || !entry.getEntity().isAlive()
                  || Math.abs(gameTime - entry.getLastSeen()) > MAX_TRACKING_TICKS)
            {
                threatList.remove(i);
                if (i < currentTargetIndex)
                {
                    currentTargetIndex--;
                }
                else if (i == currentTargetIndex)
                {
                    currentTargetIndex = 0;
                }
            }
        }
    }

    /**
     * Only gets the currently targeted mob
     *
     * @return
     */
    public LivingEntity getTargetMob()
    {
        final ThreatTableEntry entry = getTarget();
        if (entry == null)
        {
            return null;
        }
        return entry.getEntity();
    }

    /**
     * Reset current target threat to 0
     */
    public void resetCurrentTargetThreat()
    {
        if (threatList.isEmpty()) return;
        final ThreatTableEntry entry = threatList.get(currentTargetIndex);
        if (entry.getThreat() > 0)
        {
            entry.setThreat(0);
            adaptTableToThreat(currentTargetIndex);
            currentTargetIndex = 0;
        }
    }

    /**
     * Sets the current target to be invalid until it does a threatening action again
     */
    public void markInvalidTarget()
    {
        if (threatList.isEmpty())
        {
            return;
        }

        final ThreatTableEntry entry = threatList.get(currentTargetIndex);
        if (!entry.getEntity().isAlive())
        {
            removeCurrentTarget();
            return;
        }

        if (entry.getThreat() != -1)
        {
            entry.setThreat(-1);
            threatList.remove(currentTargetIndex);
            currentTargetIndex = 0;
            threatList.add(entry);
        }
    }

    /**
     * Reset current target threat to 0
     */
    public void removeCurrentTarget()
    {
        if (threatList.isEmpty())
        {
            return;
        }

        threatList.remove(currentTargetIndex);
        currentTargetIndex = 0;
    }

    /**
     * Reset all entries in the table
     */
    public void resetTable()
    {
        threatList.clear();
        currentTargetIndex = 0;
    }
}
