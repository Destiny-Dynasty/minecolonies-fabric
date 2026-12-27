package com.minecolonies.coremod.client.gui.map;

import com.minecolonies.coremod.colony.ColonyView;
import java.util.Objects;
import java.util.Set;
import com.minecolonies.api.client.render.modeltype.ModModelTypes;
import com.ldtteam.blockui.BOScreen;
import com.ldtteam.blockui.Pane;
import com.ldtteam.blockui.PaneBuilders;
import com.ldtteam.blockui.controls.AbstractTextBuilder;
import com.ldtteam.blockui.controls.Image;
import com.ldtteam.blockui.controls.ItemIcon;
import com.ldtteam.blockui.controls.Text;
import com.ldtteam.blockui.views.View;
import com.ldtteam.structurize.util.LanguageHandler;
import com.minecolonies.api.client.render.modeltype.ISimpleModelType;
import com.minecolonies.api.client.render.modeltype.registry.IModelTypeRegistry;
import com.minecolonies.api.colony.ICitizenDataView;
import com.minecolonies.api.colony.IColonyView;
import com.minecolonies.api.colony.buildings.views.IBuildingView;
import com.minecolonies.api.util.constant.Constants;
import com.minecolonies.coremod.Network;
import com.minecolonies.coremod.client.gui.AbstractWindowSkeleton;
import com.minecolonies.coremod.colony.buildings.workerbuildings.BuildingTownHall;
import com.minecolonies.coremod.entity.citizen.EntityCitizen;
import com.minecolonies.coremod.network.messages.client.colony.ColonyListMessage;
import com.minecolonies.coremod.network.messages.server.colony.OpenInventoryMessage;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.minecolonies.api.research.util.ResearchConstants.COLOR_TEXT_FULFILLED;
import static com.minecolonies.api.util.constant.WindowConstants.BUTTON_EXIT;
import static com.minecolonies.api.util.constant.WindowConstants.BUTTON_INVENTORY;

public class WindowColonyMap extends AbstractWindowSkeleton
{
    /**
     * Link to the xml file of the window.
     */
    private static final String WINDOW_RESOURCE = ":gui/map/windowcolonymap.xml";

    /**
     * Scale at which colonies stop showing details
     */
    private static final double COLONY_DETAIL_SCALE = 0.3;

    private record CitizenIcon(View pane, String name, String job, ResourceLocation texture, ResourceLocation interaction) {}
    private record BuildingIcon(ItemIcon pane, int level, Set<Integer> assigned) {}

    private final BlockPos playerPos;
    private final ZoomDragMap dragView = new ZoomDragMap();
    private final BuildingTownHall.View building;
    private final Map<ICitizenDataView, CitizenIcon> citizens = new HashMap<>();
    private final Map<IBuildingView, BuildingIcon> buildings = new HashMap<>();
    private final List<View> colonyImages = new ArrayList<>();
    private final List<MinecraftMap> maps = new ArrayList<>();
    private final Image center = new Image();
    private final DecimalFormat scaleFormat = new DecimalFormat("0.##");

    private List<ColonyListMessage.ColonyInfo> colonies = List.of();
    private List<MapItemSavedData> lastMaps;
    private double currentScale;
    private double units;
    private long buildingRevision = -1;

    public WindowColonyMap(final IBuildingView building)
    {
        super(Constants.MOD_ID + WINDOW_RESOURCE);
        this.building = (BuildingTownHall.View) building;
        playerPos = mc.player.blockPosition();
        final View parent = findPaneOfTypeByID("dragView", View.class);
        dragView.setSize(parent.getWidth(), parent.getHeight());
        parent.addChild(dragView);
        center.setImage(new ResourceLocation(Constants.MOD_ID, "textures/gui/red_wax_home.png"), false);
        center.setSize(16, 16);
        dragView.addChild(center);
        place(center, playerPos);

        registerButton(BUTTON_EXIT, () -> building.openGui(false));
        registerButton(BUTTON_INVENTORY, () -> Network.getNetwork().sendToServer(new OpenInventoryMessage(building)));
    }

    @Override
    public void onOpened()
    {
        super.onOpened();
        refreshMap();
        Network.getNetwork().sendToServer(new ColonyListMessage());
    }

    /** Ignore late responses after closing the window or leaving the server. */
    public static void setColonies(final List<ColonyListMessage.ColonyInfo> colonyInfo)
    {
        if (Minecraft.getInstance().screen instanceof BOScreen screen && screen.getWindow() instanceof WindowColonyMap map)
        {
            for (final View pane : map.colonyImages) map.removeIcon(pane);
            map.colonyImages.clear();
            map.colonies = List.copyOf(colonyInfo);
            map.refreshColonies();
        }
    }

    @Override
    public void onUpdate()
    {
        super.onUpdate();
        refreshMap();
    }

    private void refreshMap()
    {
        final IColonyView colony = building.getColony();
        final List<MapItemSavedData> data = building.getMapDataList();
        final boolean changed = data != lastMaps;
        final boolean zoom = currentScale != dragView.getMapScale();
        if (zoom)
        {
            currentScale = dragView.getMapScale();
            units = 4 * currentScale / dragView.getScale();
            findPaneOfTypeByID("scale", Text.class).setText(Component.literal(scaleFormat.format(1 / currentScale) + "x"));
        }
        if (changed || zoom)
        {
            layoutMaps(data, changed);
            lastMaps = data;
            refreshColonies();
            if (maps.isEmpty() || currentScale < COLONY_DETAIL_SCALE)
            {
                for (final CitizenIcon icon : citizens.values()) icon.pane.off();
                for (final BuildingIcon icon : buildings.values()) icon.pane.off();
                return;
            }
        }
        if (maps.isEmpty() || currentScale < COLONY_DETAIL_SCALE) return;

        final long revision = colony instanceof ColonyView view ? view.getPreviewRevision() : buildingRevision + 1;
        if (zoom || changed || revision != buildingRevision)
        {
            refreshBuildings(colony);
            buildingRevision = revision;
        }
        refreshCitizens(colony);
    }

    private void layoutMaps(final List<MapItemSavedData> data, final boolean changed)
    {
        int index = 0;
        for (final MapItemSavedData map : data)
        {
            if (map.scale != 0 || !map.dimension.equals(mc.level.dimension())) continue;
            if (index == maps.size())
            {
                final MinecraftMap tile = new MinecraftMap();
                dragView.addChildFirst(tile);
                maps.add(tile);
            }
            final MinecraftMap tile = maps.get(index++);
            if (changed)
            {
                tile.setID("map" + map.centerX + "-" + map.centerZ);
                tile.setMapData(map);
            }
            // Round shared edges only once so adjacent tiles stay contiguous at fractional zoom.
            final int x = xAt(map.centerX - 64);
            final int y = yAt(map.centerZ - 64);
            tile.setPosition(x, y);
            tile.setSize(xAt(map.centerX + 64) - x, yAt(map.centerZ + 64) - y);
        }
        while (maps.size() > index)
        {
            final MinecraftMap tile = maps.remove(maps.size() - 1);
            dragView.removeChild(tile);
            tile.close();
        }
        findPaneByID("warning").setVisible(maps.isEmpty());
        center.setVisible(!maps.isEmpty());
    }

    private void refreshColonies()
    {
        if (maps.isEmpty() || currentScale >= COLONY_DETAIL_SCALE)
        {
            for (final View pane : colonyImages) pane.off();
            return;
        }
        if (colonyImages.isEmpty())
        {
            for (final ColonyListMessage.ColonyInfo colonyInfo : colonies)
            {
                final View colonyPane = ColonySize.createViewForInfo(colonyInfo);
                colonyPane.setID(colonyInfo.getId() + colonyInfo.getOwner());
                dragView.addChild(colonyPane);
                colonyImages.add(colonyPane);
                PaneBuilders.tooltipBuilder().hoverPane(colonyPane)
                  .append(Component.literal("Owner:" + colonyInfo.getOwner()))
                  .appendNL(Component.literal("Coordinates: " + colonyInfo.getCenter().getX() + "X, " + colonyInfo.getCenter().getZ() + "Z"))
                  .appendNL(Component.literal("Citizens: " + colonyInfo.getCitizencount()))
                  .build();
            }
        }
        for (int i = 0; i < colonyImages.size(); ++i)
        {
            final View pane = colonyImages.get(i);
            place(pane, colonies.get(i).getCenter());
            pane.on();
        }
    }

    private void refreshBuildings(final IColonyView colony)
    {
        buildings.entrySet().removeIf(entry -> {
            if (colony.getBuilding(entry.getKey().getID()) == entry.getKey()) return false;
            removeIcon(entry.getValue().pane);
            return true;
        });
        for (final IBuildingView view : colony.getBuildings())
        {
            final Set<Integer> assigned = view.getAllAssignedCitizens();
            BuildingIcon icon = buildings.get(view);
            if (icon == null || icon.level != view.getBuildingLevel() || !icon.assigned.equals(assigned))
            {
                if (icon != null) removeIcon(icon.pane);
                icon = createBuildingIcon(view, assigned);
                buildings.put(view, icon);
            }
            icon.pane.on();
            place(icon.pane, view.getID());
        }
    }

    private BuildingIcon createBuildingIcon(final IBuildingView buildingView, final Set<Integer> assigned)
    {
        final ItemIcon uiBuilding = new ItemIcon();

        uiBuilding.setID(buildingView.getID().toShortString());
        uiBuilding.setSize(11 + buildingView.getBuildingLevel(), 11 + buildingView.getBuildingLevel());
        final ItemStack item = buildingView.getBuildingType().getBuildingBlock().asItem().getDefaultInstance();
        uiBuilding.setItem(item);
        dragView.addChild(uiBuilding);

        AbstractTextBuilder.TooltipBuilder tooltip = PaneBuilders.tooltipBuilder();
        tooltip.hoverPane(uiBuilding)
          .append(BOScreen.getTooltipFromItem(mc, item).get(0)).append(Component.literal(" : " + buildingView.getBuildingLevel()))
          .appendNL(Component.literal("Coordinates: " + buildingView.getID().getX() + "X, " + buildingView.getID().getZ() + "Z"))
          .appendNL(Component.literal("Citizens: " + assigned.size()));

        for (int id : assigned)
        {
            final ICitizenDataView dataView = building.getColony().getCitizen(id);
            if (dataView != null)
            {
                tooltip.appendNL(Component.literal(dataView.getName()));
            }
        }
        tooltip.build();

        uiBuilding.setVisible(true);
        return new BuildingIcon(uiBuilding, buildingView.getBuildingLevel(), assigned);
    }

    private void refreshCitizens(final IColonyView colony)
    {
        final var world = colony.getWorld();
        final var residents = colony.getCitizens();
        if (citizens.size() > 0)
        {
            final var iterator = citizens.entrySet().iterator();
            while (iterator.hasNext())
            {
                final var entry = iterator.next();
                if (residents.get(entry.getKey().getId()) != entry.getKey())
                {
                    removeIcon(entry.getValue().pane);
                    iterator.remove();
                }
            }
        }
        for (final ICitizenDataView data : residents.values())
        {
            CitizenIcon icon = citizens.get(data);
            if (world == null || !(world.getEntity(data.getEntityId()) instanceof EntityCitizen citizen)
                  || citizen.getCivilianID() != data.getId() || citizen.getCitizenColonyHandler().getColonyId() != colony.getID())
            {
                if (icon != null) icon.pane.off();
                continue;
            }
            final ResourceLocation interaction = data.hasVisibleInteractions() ? data.getInteractionIcon() : null;
            final ResourceLocation texture = citizen.getTexture();
            if (icon == null || !Objects.equals(icon.interaction, interaction) || !Objects.equals(icon.texture, texture)
                  || !Objects.equals(icon.job, data.getJob()) || !Objects.equals(icon.name, data.getName()))
            {
                if (icon != null) removeIcon(icon.pane);
                icon = createCitizenIcon(data, citizen, texture, interaction);
                citizens.put(data, icon);
            }
            icon.pane.on();
            place(icon.pane, citizen.blockPosition());
        }
    }

    private CitizenIcon createCitizenIcon(final ICitizenDataView data, final EntityCitizen citizen,
      final ResourceLocation texture, final ResourceLocation interaction)
    {
        final View citizenView = new View();

        final Image citizenImage = new Image();
        final var type = IModelTypeRegistry.getInstance().getModelType(citizen.getModelType());
        final var icon = type instanceof ISimpleModelType simple ? simple : (ISimpleModelType) ModModelTypes.SETTLER;
        citizenImage.setImage(icon.getTextureIcon(citizen), false);
        citizenImage.setSize(4, 4);
        citizenView.addChild(citizenImage);

        dragView.addChild(citizenView);
        final AbstractTextBuilder.TooltipBuilder builder = PaneBuilders.tooltipBuilder().hoverPane(citizenView).paragraphBreak().append(citizen.getDisplayName());
        if (!data.getJob().isEmpty())
        {
            citizenImage.setSize(8, 8);
            builder.newLine().append(Component.translatable("com.minecolonies.coremod.gui.citizen.job.label", LanguageHandler.format(data.getJob())));
        }
        builder.color(COLOR_TEXT_FULFILLED).build();
        citizenView.setSize(citizenImage.getWidth(), citizenImage.getHeight());

        if (interaction != null)
        {
            final Image interactionImage = new Image();
            interactionImage.setImage(interaction, false);
            interactionImage.setSize(6, 6);
            citizenImage.setPosition(5, 0);
            citizenView.addChild(interactionImage);
            citizenView.setSize(citizenView.getWidth() + 6, citizenView.getHeight() + 6);
        }
        return new CitizenIcon(citizenView, data.getName(), data.getJob(), texture, interaction);
    }

    private void removeIcon(final Pane pane)
    {
        pane.setHoverPane(null);
        dragView.removeChild(pane);
    }

    private void place(final Pane pane, final BlockPos pos)
    {
        pane.setPosition(xAt(pos.getX()) - pane.getWidth() / 2, yAt(pos.getZ()) - pane.getHeight() / 2);
    }

    private int xAt(final int x)
    {
        return dragView.getWidth() / 2 + (int) Math.round((x - playerPos.getX()) * units);
    }

    private int yAt(final int z)
    {
        return dragView.getHeight() / 2 + (int) Math.round((z - playerPos.getZ()) * units);
    }

    @Override
    public void onClosed()
    {
        super.onClosed();
        for (final MinecraftMap tile : maps)
        {
            dragView.removeChild(tile);
            tile.close();
        }
        maps.clear();
        lastMaps = null;
    }
}
