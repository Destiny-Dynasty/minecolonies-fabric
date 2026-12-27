package com.minecolonies.coremod.client.gui;

import com.ldtteam.blockui.controls.Text;
import com.ldtteam.structurize.Network;
import com.ldtteam.structurize.config.BlueprintRenderSettings;
import com.ldtteam.structurize.network.messages.SyncPreviewCacheToServer;
import com.ldtteam.structurize.client.gui.AbstractBlueprintManipulationWindow;
import com.ldtteam.structurize.client.gui.WindowSwitchPack;
import com.ldtteam.structurize.network.messages.BuildToolPlacementMessage;
import com.ldtteam.structurize.placement.handlers.placement.PlacementError;
import com.ldtteam.structurize.storage.ClientFutureProcessor;
import com.ldtteam.structurize.storage.StructurePacks;
import com.ldtteam.structurize.storage.rendering.RenderingCache;
import com.ldtteam.structurize.storage.rendering.types.BlueprintPreviewData;
import com.minecolonies.api.util.MessageUtils;
import com.minecolonies.api.util.constant.Constants;
import com.minecolonies.coremod.client.render.worldevent.HighlightManager;
import com.minecolonies.coremod.client.render.worldevent.highlightmanager.TimedBoxRenderData;
import com.minecolonies.coremod.items.ItemSupplyCampDeployer;
import com.minecolonies.coremod.items.ItemSupplyChestDeployer;
import com.minecolonies.coremod.placementhandlers.main.SuppliesHandler;
import com.minecolonies.coremod.placementhandlers.main.SupplyBlueprint;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static com.ldtteam.structurize.api.util.constant.Constants.GROUNDSTYLE_LEGACY_CAMP;
import static com.ldtteam.structurize.api.util.constant.Constants.GROUNDSTYLE_LEGACY_SHIP;
import static com.ldtteam.structurize.api.util.constant.Constants.SHARE_PREVIEWS;
import static com.ldtteam.structurize.api.util.constant.GUIConstants.BUTTON_SWITCH_STYLE;
import static com.minecolonies.api.util.constant.TranslationConstants.PARTIAL_WARNING_SUPPLY_BUILDING_ERROR;
import static com.minecolonies.api.util.constant.TranslationConstants.WARNING_SUPPLY_BUILDING_BAD_BLOCKS;
import static com.minecolonies.api.util.constant.WindowConstants.SUPPLIES_RESOURCE_SUFFIX;

/**
 * Adjust the supply tool window.
 */
public class WindowSupplies extends AbstractBlueprintManipulationWindow
{
    /**
     *  The displayed boxes category
     */
    private static final String RENDER_BOX_CATEGORY = "placement";

    private static long selection;
    private static String previousType;
    private final String type;
    private final SupplyBlueprint supply;

    /**
     * Create a new supply tool window.
     * @param pos the pos its initiated at.
     */
    public WindowSupplies(@Nullable final BlockPos pos, final String type)
    {
        super(Constants.MOD_ID + SUPPLIES_RESOURCE_SUFFIX, pos, (type.equals("supplycamp") ? GROUNDSTYLE_LEGACY_CAMP : GROUNDSTYLE_LEGACY_SHIP), "supplies");

        registerButton(BUTTON_SWITCH_STYLE, this::switchPackClicked);
        this.type = type;
        if (!type.equals(previousType))
        {
            HighlightManager.clearGroup(RENDER_BOX_CATEGORY);
            RenderingCache.removeBlueprint("supplies");
        }
        previousType = type;
        final long request = ++selection;
        final BlueprintPreviewData preview = RenderingCache.getOrCreateBlueprintPreviewData("supplies");
        if (pos != null)
        {
            preview.clearPosition();
            preview.setPos(pos.immutable());
        }

        supply = SupplyBlueprint.resolve(StructurePacks.selectedPack, type);
        final var old = preview.getBlueprint();
        if (supply == null || preview.getPos() == null)
        {
            preview.setBlueprint(null);
            return;
        }
        if (old != null && supply.pack().getName().equals(old.getPackName())
          && supply.path().endsWith("/" + old.getFileName() + ".blueprint"))
        {
            selectBlueprint(old);
            findPaneOfTypeByID("tip", Text.class).setVisible(false);
            return;
        }
        preview.setBlueprint(null);
        ClientFutureProcessor.queueBlueprint(new ClientFutureProcessor.BlueprintProcessingData(
          StructurePacks.getBlueprintFuture(supply.pack().getName(), supply.path()), blueprint -> {
              // A delayed load must not resurrect a cancelled placement or replace a newer selection.
              if (request != selection || RenderingCache.getBlueprintPreviewData("supplies") != preview
                || StructurePacks.getStructurePack(supply.pack().getName()) != supply.pack()) return;
              if (blueprint == null)
              {
                  if (Minecraft.getInstance().screen == getScreen()) cancelClicked();
                  return;
              }
              selectBlueprint(blueprint);
              findPaneOfTypeByID("tip", Text.class).setVisible(false);
          }));
    }

    private void switchPackClicked()
    {
        selection++;
        HighlightManager.clearGroup(RENDER_BOX_CATEGORY);
        new WindowSwitchPack(() -> new WindowSupplies(null, type), pack -> SupplyBlueprint.forPack(pack, type) != null).open();
    }

    @Override
    protected void cancelClicked()
    {
        selection++;
        HighlightManager.clearGroup(RENDER_BOX_CATEGORY);
        final BlueprintPreviewData preview = RenderingCache.removeBlueprint("supplies");
        if (preview != null && Boolean.TRUE.equals(BlueprintRenderSettings.instance.renderSettings.get(SHARE_PREVIEWS)))
        {
            Network.getNetwork().sendToServer(new SyncPreviewCacheToServer(new BlueprintPreviewData()));
        }
        close();
    }

    @Override
    protected void confirmClicked()
    {
        handlePlacement(BuildToolPlacementMessage.HandlerType.Survival, SuppliesHandler.ID);
    }

    @Override
    protected void handlePlacement(final BuildToolPlacementMessage.HandlerType handlerType, final String handlerId)
    {
        final BlueprintPreviewData previewData = RenderingCache.getOrCreateBlueprintPreviewData("supplies");
        if (supply == null || previewData.getBlueprint() == null || previewData.getPos() == null)
        {
            return;
        }

        final List<PlacementError> placementErrorList = new ArrayList<>();
        if (type.equals("supplycamp"))
        {
            if (ItemSupplyCampDeployer.canCampBePlaced(Minecraft.getInstance().level, previewData.getPos(),
              placementErrorList,
              Minecraft.getInstance().player))
            {
                Network.getNetwork()
                  .sendToServer(new BuildToolPlacementMessage(handlerType, handlerId,
                          supply.pack().getName(), supply.path(),
                    previewData.getPos(),
                    previewData.getRotation(),
                    previewData.getMirror()));
                cancelClicked();
                return;
            }
        }
        else
        {
            if (ItemSupplyChestDeployer.canShipBePlaced(Minecraft.getInstance().level, previewData.getPos(),
              previewData.getBlueprint(),
              placementErrorList,
              Minecraft.getInstance().player))
            {
                Network.getNetwork()
                  .sendToServer(new BuildToolPlacementMessage(handlerType, handlerId,
                          supply.pack().getName(), supply.path(),
                    previewData.getPos(),
                    previewData.getRotation(),
                    previewData.getMirror()));
                cancelClicked();
                return;
            }
        }

        HighlightManager.clearGroup(RENDER_BOX_CATEGORY);
        MessageUtils.format(WARNING_SUPPLY_BUILDING_BAD_BLOCKS).sendTo(Minecraft.getInstance().player);
        if (!placementErrorList.isEmpty())
        {

            int i = 0;
            for (final PlacementError error : placementErrorList)
            {
                HighlightManager.addToGroup(RENDER_BOX_CATEGORY, i++, new TimedBoxRenderData(error.getPos())
                  .addText(Component.translatable(PARTIAL_WARNING_SUPPLY_BUILDING_ERROR + error.getType().toString().toLowerCase()).getString())
                  .setColor(0x80FF0000)
                  .setDuration(Duration.ofSeconds(60)));
            }
        }
    }
}
