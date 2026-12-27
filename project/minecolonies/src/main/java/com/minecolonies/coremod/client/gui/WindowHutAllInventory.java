package com.minecolonies.coremod.client.gui;

import com.ldtteam.blockui.Pane;
import com.ldtteam.blockui.controls.*;
import com.ldtteam.blockui.views.BOWindow;
import com.ldtteam.blockui.views.ScrollingList;
import com.minecolonies.api.colony.buildings.views.IBuildingView;
import com.minecolonies.api.crafting.ItemStorage;
import com.minecolonies.api.tileentities.TileEntityRack;
import com.minecolonies.api.util.MessageUtils;
import com.minecolonies.api.util.Utils;
import com.minecolonies.api.util.constant.Constants;
import com.minecolonies.coremod.client.render.worldevent.HighlightManager;
import com.minecolonies.coremod.client.render.worldevent.highlightmanager.TimedBoxRenderData;
import com.minecolonies.coremod.colony.buildings.AbstractBuilding;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.NotNull;

import java.time.Duration;
import java.util.*;

import static com.minecolonies.api.util.constant.TranslationConstants.MESSAGE_LOCATING_ITEMS;
import static com.minecolonies.api.util.constant.WindowConstants.*;

/**
 * BOWindow for a hut name entry.
 */
public class WindowHutAllInventory extends AbstractWindowSkeleton
{

    /**
     * List of all item stacks in the warehouse.
     */
    private final List<InventoryRow> allItems = new ArrayList<>();

    private record InventoryRow(ItemStorage item, String name, int distance) {}

    /**
     * Resource scrolling list.
     */
    private final ScrollingList stackList;

    /**
     * The filter for the resource list.
     */
    private String filter = "";

    /**
     * The sortDescriptor so how we want to sort
     */
    private int sortDescriptor = 0;

    /**
     * The building associated to the GUI.
     */
    private final IBuildingView building;

    /**
     * The previous window.
     */
    private final BOWindow prev;

    /**
     * Update delay.
     */
    private int tick;

    /**
     * Constructor for a hut rename entry window.
     *
     * @param b    {@link AbstractBuilding}
     * @param prev the previous window.
     */
    public WindowHutAllInventory(final IBuildingView b, final BOWindow prev)
    {
        super(Constants.MOD_ID + HUT_ALL_INVENTORY_SUFFIX);
        this.building = b;
        registerButton(BUTTON_SORT, this::setSortFlag);
        registerButton(BUTTON_BACK, this::back);
        this.stackList = findPaneOfTypeByID(LIST_ALLINVENTORY, ScrollingList.class);
        updateResources();
        registerButton(LOCATE, this::locate);
        this.prev = prev;

        window.findPaneOfTypeByID("names", TextField.class).setHandler(input -> {
            final String newFilter = input.getText();
            if (!newFilter.equals(filter))
            {
                filter = newFilter;
                this.tick = 10;
            }
        });
    }

    @Override
    public void onUpdate()
    {
        super.onUpdate();
        if (tick > 0 && --tick == 0)
        {
            updateResources();
        }
    }

    private void locate(final Button button)
    {
        final int row = stackList.getListElementIndexByPane(button);
        if (row < 0 || row >= allItems.size() || Minecraft.getInstance().level == null) return;
        final ItemStorage storage = allItems.get(row).item();
        final Set<BlockPos> containerList = new HashSet<>(building.getContainerList());
        containerList.add(building.getID());
        HighlightManager.clearHighlightsForKey("inventoryHighlight");

        MessageUtils.format(MESSAGE_LOCATING_ITEMS).sendTo(Minecraft.getInstance().player);
        close();

        for (BlockPos blockPos : containerList)
        {
            if (!Minecraft.getInstance().level.hasChunkAt(blockPos)) continue;
            final BlockEntity rack = Minecraft.getInstance().level.getBlockEntity(blockPos);
            if (rack instanceof TileEntityRack)
            {
                int count = ((TileEntityRack) rack).getCount(storage.getItemStack(), storage.ignoreDamageValue(), false);
                if (count > 0)
                {
                    // Varies the color between red(1 pc) over yellow(32 pcs) to green(64+ pcs)
                    // mixing equation: alpha | red part | green part 
                    final int color = 0x80000000 | (Mth.clamp((int) (0xff * (2.0f - count / 32.0f)), 0, 255) << 16)
                        | (Mth.clamp((int) (0xff * count / 32.0f), 0, 255) << 8);
                    HighlightManager.addHighlight("inventoryHighlight" + blockPos,
                      new TimedBoxRenderData(blockPos)
                        .setDuration(Duration.ofSeconds(60))
                        .addText("" + count)
                        .setColor(color));
                }
            }
        }
    }

    /**
     * On prev clicked.
     */
    private void back()
    {
        this.close();
        this.prev.open();
    }

    /**
     * Increments the sortDescriptor and sets the GUI Button accordingly Valid Stages 0 - 4 NO_SORT 0   No Sorting, like wysiwyg ASC_SORT 1   Name Ascending DESC_SORT 2   Name
     * Descending COUNT_ASC_SORT 3   Itemcount Ascending COUNT_DESC_SORT 4   Itemcount Descending
     **/
    private void setSortFlag()
    {
        sortDescriptor++;
        if (sortDescriptor > 4)
        {
            sortDescriptor = NO_SORT;
        }
        switch (sortDescriptor)
        {
            case NO_SORT:
                findPaneOfTypeByID(BUTTON_SORT, ButtonImage.class).setText(Component.literal("v^"));
                break;
            case ASC_SORT:
                findPaneOfTypeByID(BUTTON_SORT, ButtonImage.class).setText(Component.literal("A^"));
                break;
            case DESC_SORT:
                findPaneOfTypeByID(BUTTON_SORT, ButtonImage.class).setText(Component.literal("Av"));
                break;
            case COUNT_ASC_SORT:
                findPaneOfTypeByID(BUTTON_SORT, ButtonImage.class).setText(Component.literal("1^"));
                break;
            case COUNT_DESC_SORT:
                findPaneOfTypeByID(BUTTON_SORT, ButtonImage.class).setText(Component.literal("1v"));
                break;
            default:
                break;
        }

        updateResources();
    }

    /**
     * Update the item list.
     */
    private void updateResources()
    {
        final Level world = building.getColony().getWorld();
        if (world == null) return;
        final Set<BlockPos> positions = new HashSet<>(building.getContainerList());
        positions.add(building.getPosition());
        final Map<ItemStorage, Integer> storedItems = new HashMap<>();
        for (final BlockPos pos : positions)
        {
            if (world.hasChunkAt(pos) && world.getBlockEntity(pos) instanceof TileEntityRack rack)
            {
                rack.getAllContent().forEach((item, count) -> storedItems.merge(item, count, Integer::sum));
            }
        }

        final String query = filter.toLowerCase(Locale.ROOT);
        allItems.clear();
        for (final Map.Entry<ItemStorage, Integer> entry : storedItems.entrySet())
        {
            final ItemStack stack = entry.getKey().getItemStack();
            if (!query.isEmpty() && !stack.getDescriptionId().toLowerCase(Locale.ROOT).contains(query)
              && !getString(stack).toLowerCase(Locale.ROOT).contains(query)) continue;
            // The map keys also hold each rack's physical slot counts. A combined GUI total
            // must never be written to one of those keys.
            final ItemStorage item = new ItemStorage(stack.copyWithCount(1), entry.getValue(), false);
            final String name = stack.getHoverName().getString();
            final int distance = sortDescriptor == NO_SORT && !query.isEmpty() ? StringUtils.getLevenshteinDistance(name, filter) : 0;
            allItems.add(new InventoryRow(item, name, distance));
        }

        final Comparator<InventoryRow> name = Comparator.comparing(InventoryRow::name);
        final Comparator<InventoryRow> amount = Comparator.comparingInt(row -> row.item().getAmount());
        switch (sortDescriptor)
        {
            case ASC_SORT -> allItems.sort(name);
            case DESC_SORT -> allItems.sort(name.reversed());
            case COUNT_ASC_SORT -> allItems.sort(amount);
            case COUNT_DESC_SORT -> allItems.sort(amount.reversed());
            default ->
            {
                if (!query.isEmpty()) allItems.sort(Comparator.comparingInt(InventoryRow::distance));
            }
        }
        updateResourceList();
    }

    /**
     * Get identifying string from itemstack.
     * @param stack the stack to gen the string from.
     * @return a single string.
     */
    private static String getString(final ItemStack stack)
    {
        final StringBuilder output = new StringBuilder();
        for (final Component comp : stack.getTooltipLines(Minecraft.getInstance().player, TooltipFlag.Default.NORMAL))
        {
            output.append(comp.getString()).append(" ");
        }
        return output.toString();
    }

    /**
     * Updates the resource list in the GUI with the info we need.
     */
    private void updateResourceList()
    {
        stackList.enable();

        stackList.setDataProvider(new ScrollingList.DataProvider()
        {
            private double scrollY = stackList.getScrollY();
            private int width = stackList.getWidth();
            private int height = stackList.getHeight();
            private boolean exact = Screen.hasShiftDown();

            @Override
            public boolean shouldUpdate()
            {
                if (scrollY == stackList.getScrollY() && width == stackList.getWidth() && height == stackList.getHeight()
                  && exact == Screen.hasShiftDown()) return false;
                scrollY = stackList.getScrollY();
                width = stackList.getWidth();
                height = stackList.getHeight();
                exact = Screen.hasShiftDown();
                return true;
            }

            /**
             * The number of rows of the list.
             * @return the number.
             */
            @Override
            public int getElementCount()
            {
                return allItems.size();
            }

            /**
             * Inserts the elements into each row.
             * @param index the index of the row/list element.
             * @param rowPane the parent Pane for the row, containing the elements to update.
             */
            @Override
            public void updateElement(final int index, @NotNull final Pane rowPane)
            {
                final InventoryRow row = allItems.get(index);
                final String name = row.name();
                rowPane.findPaneOfTypeByID("ressourceStackName", Text.class).setText(Component.literal(name.substring(0, Math.min(17, name.length()))));
                final int count = row.item().getAmount();
                rowPane.findPaneOfTypeByID("quantities", Text.class).setText(Component.literal(exact ? Integer.toString(count) : Utils.format(count)));
                final ItemIcon image = rowPane.findPaneOfTypeByID(RESOURCE_ICON, ItemIcon.class);
                if (image.getItem() != row.item().getItemStack()) image.setItem(row.item().getItemStack());
            }
        });
    }
}
