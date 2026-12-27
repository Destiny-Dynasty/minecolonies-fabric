package com.minecolonies.coremod.client.gui;

import com.ldtteam.blockui.Pane;
import com.ldtteam.blockui.views.ScrollingList;
import com.minecolonies.api.colony.buildings.views.IBuildingView;
import com.minecolonies.api.colony.requestsystem.requestable.deliveryman.Delivery;
import com.minecolonies.api.colony.requestsystem.token.IToken;
import com.minecolonies.coremod.colony.buildings.moduleviews.BuildingResourcesModuleView;
import com.minecolonies.coremod.colony.buildings.utils.BuildingBuilderResource;
import com.minecolonies.coremod.colony.buildings.utils.BuildingBuilderResource.RessourceAvailability;
import com.minecolonies.fabric.inventory.InvWrapper;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.ObjIntConsumer;

/** Per-window data provider shared by the builder hut and the resource scroll. */
public final class BuilderResourceList implements ScrollingList.DataProvider
{
    private final List<BuildingBuilderResource> rows = new ArrayList<>();
    private final BuildingBuilderResource.ResourceComparator order;
    private final ObjIntConsumer<Pane> render;
    private final ArrayDeque<IToken<?>> pending = new ArrayDeque<>();
    private final Set<IToken<?>> visited = new HashSet<>();
    private ScrollingList list;
    private int[] previous = new int[0];
    private BuildingResourcesModuleView source;
    private int revision;
    private Inventory inventory;
    private InvWrapper items;
    private boolean changed = true;
    private int width;
    private int height;
    private double scrollY = -1;

    public BuilderResourceList(final ObjIntConsumer<Pane> render, final RessourceAvailability... order)
    {
        this.render = render;
        this.order = new BuildingBuilderResource.ResourceComparator(order);
    }

    public void bind(final ScrollingList list)
    {
        this.list = list;
        list.setDataProvider(this);
    }

    public BuildingBuilderResource get(final int index)
    {
        return rows.get(index);
    }

    @Override
    public int getElementCount()
    {
        return rows.size();
    }

    @Override
    public boolean shouldUpdate()
    {
        if (!changed && list.getScrollY() == scrollY && list.getWidth() == width && list.getHeight() == height) return false;
        scrollY = list.getScrollY();
        width = list.getWidth();
        height = list.getHeight();
        changed = false;
        return true;
    }

    @Override
    public void updateElement(final int index, final Pane rowPane)
    {
        if (index >= 0 && index < rows.size()) render.accept(rowPane, index);
    }

    public void invalidate()
    {
        changed = true;
    }

    /** Recount without allocating an inventory wrapper or copying every request tree for every row. */
    public boolean update(final BuildingResourcesModuleView view, final Player player, @Nullable final IBuildingView deliveries)
    {
        boolean dirty = source != view || revision != view.getRevision();
        if (dirty)
        {
            source = view;
            revision = view.getRevision();
            rows.clear();
            rows.addAll(view.getResources().values());
            if (previous.length < rows.size() * 2) previous = new int[rows.size() * 2];
        }
        if (!dirty)
        {
            for (int i = 0; i < rows.size(); ++i)
            {
                final var row = rows.get(i);
                previous[2 * i] = row.getPlayerAmount();
                previous[2 * i + 1] = row.getAmountInDelivery();
            }
        }
        if (inventory != player.getInventory())
        {
            inventory = player.getInventory();
            items = new InvWrapper(inventory);
        }
        view.countPlayerItems(items, player.isCreative());
        if (deliveries != null && !rows.isEmpty()) countDeliveries(deliveries);
        for (int i = 0; !dirty && i < rows.size(); ++i)
        {
            final var row = rows.get(i);
            dirty = previous[2 * i] != row.getPlayerAmount() || previous[2 * i + 1] != row.getAmountInDelivery();
        }
        if (dirty)
        {
            rows.sort(order);
            invalidate();
        }
        return dirty;
    }

    private void countDeliveries(final IBuildingView building)
    {
        final var byCitizen = building.getOpenRequestsByCitizen();
        if (byCitizen.isEmpty()) return;
        final var manager = building.getColony().getRequestManager();
        pending.clear();
        visited.clear();
        for (final var tokens : byCitizen.values()) pending.addAll(tokens);
        while (!pending.isEmpty())
        {
            final var token = pending.removeFirst();
            if (!visited.add(token)) continue;
            final var request = manager.getRequestForToken(token);
            if (request == null) continue;
            if (request.getRequest() instanceof Delivery delivery && delivery.getTarget().getInDimensionLocation().equals(building.getID()))
            {
                source.addDelivery(delivery.getStack());
            }
            if (request.hasChildren()) pending.addAll(request.getChildren());
        }
        visited.clear();
    }
}
