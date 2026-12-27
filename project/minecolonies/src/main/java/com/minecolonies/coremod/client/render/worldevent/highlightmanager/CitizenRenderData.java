package com.minecolonies.coremod.client.render.worldevent.highlightmanager;

import com.minecolonies.api.colony.ICitizenDataView;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.IColonyView;
import com.minecolonies.coremod.client.render.worldevent.WorldEventContext;
import com.minecolonies.coremod.entity.citizen.EntityCitizen;

import java.lang.ref.WeakReference;
import java.time.Duration;

/**
 * Highlight render data for marking a citizen.
 */
public class CitizenRenderData implements IHighlightRenderData
{
    private final int colonyId;
    private final int citizenId;
    private final Duration duration;
    private WeakReference<EntityCitizen> highlighted;
    private long nextLookup;

    public CitizenRenderData(final int citizenId, final Duration duration)
    {
        this(0, citizenId, duration);
    }

    public CitizenRenderData(final int colonyId, final int citizenId, final Duration duration)
    {
        this.colonyId = colonyId;
        this.citizenId = citizenId;
        this.duration = duration;
    }

    @Override
    public void render(final WorldEventContext context)
    {
        final EntityCitizen current = highlighted == null ? null : highlighted.get();
        if (current != null && !current.isRemoved() && current.level() == context.clientLevel) return;
        final long now = context.clientLevel.getGameTime();
        if (now < nextLookup && nextLookup - now <= 20) return;
        discard();
        nextLookup = now + 20;

        final IColonyView colony = colonyId == 0 ? context.getNearestColony()
          : IColonyManager.getInstance().getColonyView(colonyId, context.clientLevel.dimension());
        if (colony == null) return;
        final ICitizenDataView citizen = colony.getCitizen(citizenId);
        if (citizen != null && context.clientLevel.getEntity(citizen.getEntityId()) instanceof EntityCitizen entity
              && entity.getCivilianID() == citizenId && entity.getCitizenColonyHandler().getColonyId() == colony.getID())
        {
            highlighted = new WeakReference<>(entity);
            entity.setQuestHighlighted(true);
        }
    }

    @Override
    public void discard()
    {
        final EntityCitizen entity = highlighted == null ? null : highlighted.get();
        if (entity != null) entity.setQuestHighlighted(false);
        highlighted = null;
        nextLookup = 0;
    }

    @Override
    public Duration getDuration()
    {
        return duration;
    }
}
