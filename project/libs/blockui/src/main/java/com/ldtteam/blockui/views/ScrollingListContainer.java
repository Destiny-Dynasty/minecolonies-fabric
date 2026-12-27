package com.ldtteam.blockui.views;

import com.ldtteam.blockui.Alignment;
import com.ldtteam.blockui.Loader;
import com.ldtteam.blockui.Pane;
import com.ldtteam.blockui.PaneParams;
import com.ldtteam.blockui.controls.Text;
import com.ldtteam.blockui.util.SafeError;
import com.ldtteam.blockui.util.records.SizeI;
import com.ldtteam.blockui.views.ScrollingList.DataProvider;
import net.minecraft.network.chat.MutableComponent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * A Blockout pane that contains a scrolling line of other panes.
 */
public class ScrollingListContainer extends ScrollingContainer
{
    /**
     * The reference to the empty text label, if it exists.
     */
    @NotNull
    private final Text emptyTextComponent;

    /**
     * The xml parameters for the row panes.
     */
    @Nullable
    private PaneParams listNodeParams;

    /**
     * The template size for the rows.
     */
    private SizeI templateSize = new SizeI(0, 0);

    // A scrollbar jump can skip thousands of rows. Only mounted rows have a pane.
    private final Map<Pane, Integer> rowIndices = new IdentityHashMap<>();
    private double lastScroll = -1;
    private int lastHeight = -1;
    private int lastSpacing;
    private boolean lastCustom;
    private int[] offsets = new int[0];
    private int[] widths = new int[0];
    private final RowSizeModifier modifier = new RowSizeModifier();

    // Respect third-party providers which already override the optional row layout hook.
    private static final ClassValue<Boolean> CUSTOM_SIZES = new ClassValue<>()
    {
        @Override
        protected Boolean computeValue(final Class<?> type)
        {
            try
            {
                return type.getMethod("modifyRowSize", int.class, RowSizeModifier.class).getDeclaringClass() != DataProvider.class;
            }
            catch (final ReflectiveOperationException | SecurityException e)
            {
                return true;
            }
        }
    };

    ScrollingListContainer(final ScrollingList owner)
    {
        super(owner);

        emptyTextComponent = new Text();
        emptyTextComponent.setSize(this.width, this.height);
        emptyTextComponent.setTextAlignment(Alignment.MIDDLE);
    }

    /**
     * Set the text shown when there are no items in the data provider.
     *
     * @param emptyText the list of components.
     */
    public void setEmptyText(final List<MutableComponent> emptyText)
    {
        emptyTextComponent.setText(emptyText);
    }

    /**
     * Set the text color for the empty text.
     *
     * @param emptyTextColor the color.
     */
    public void setEmptyTextColor(final int emptyTextColor)
    {
        emptyTextComponent.setColors(emptyTextColor);
    }

    /**
     * Set the text scale for the empty text.
     *
     * @param emptyTextScale the text scale.
     */
    public void setEmptyTextScale(final double emptyTextScale)
    {
        emptyTextComponent.setTextScale(emptyTextScale);
    }

    /**
     * Set the new xml parameters for the row panes.
     *
     * @param listNodeParams the new xml parameters.
     */
    public void setListNodeParams(final @NotNull PaneParams listNodeParams)
    {
        this.listNodeParams = listNodeParams;

        listNodeParams.getScaledInteger("size", getInteriorWidth(), getInteriorHeight(), a -> {
            this.templateSize = new SizeI(a.get(0), a.get(1));
        });
    }

    /**
     * Creates, deletes, and updates existing Panes for elements in the list based on the DataProvider.
     *
     * @param dataProvider data provider object, shouldn't be null.
     * @param height       the maximum height of the parent.
     * @param childSpacing the spacing between each row.
     * @param force        should the list be forcefully updated.
     */
    public void refreshElementPanes(final DataProvider dataProvider, final int height, final int childSpacing, final boolean force)
    {
        if (dataProvider == null)
        {
            return;
        }

        if (listNodeParams == null)
        {
            SafeError.throwInDev(new IllegalStateException("Template size is not defined. Does the scrolling list have a child?"));
            return;
        }

        final int viewport = Math.max(height, getHeight());
        final boolean update = force || dataProvider.shouldUpdate();
        if (!update && lastScroll == scrollY && lastHeight == viewport && lastSpacing == childSpacing)
        {
            return;
        }

        final int count = Math.max(0, dataProvider.getElementCount());
        final int rowHeight = templateSize.height();
        final int stride = rowHeight + childSpacing;
        final boolean custom = CUSTOM_SIZES.get(dataProvider.getClass()) || stride <= 0;
        if (count == 0)
        {
            setContentHeight(0);
        }
        else if (custom)
        {
            layoutRows(dataProvider, count, childSpacing);
        }
        else
        {
            setContentHeight((int) Math.min(Integer.MAX_VALUE, (long) count * stride - childSpacing));
        }

        // Clamp the scroll offset before deciding which panes are visible after filtering.
        if (lastCustom != custom && !rowIndices.isEmpty()) discardOutside(0, 0);
        lastCustom = custom;
        lastScroll = scrollY;
        lastHeight = viewport;
        lastSpacing = childSpacing;
        if (count == 0)
        {
            if (emptyTextComponent.getParent() == null)
            {
                discardOutside(0, 0);
                addChild(emptyTextComponent);
            }
            if (this.width != emptyTextComponent.getWidth() || this.height != emptyTextComponent.getHeight())
            {
                emptyTextComponent.setSize(this.width, this.height);
            }
            return;
        }
        if (emptyTextComponent.getParent() != null)
        {
            removeChild(emptyTextComponent);
        }

        int first = 0;
        int end = count;
        if (custom)
        {
            while (first < count && offsets[first + 1] - childSpacing < scrollY)
            {
                first++;
            }
            while (end > first && offsets[end - 1] > scrollY + viewport)
            {
                end--;
            }
        }
        else
        {
            first = Math.max(0, (int) Math.ceil((scrollY - rowHeight) / stride));
            end = Math.min(count, (int) (1 + Math.floor((scrollY + viewport) / stride)));
        }

        discardOutside(first, end);
        int position = 0;
        for (int i = first; i < end; ++i)
        {
            Pane row = position < children.size() ? children.get(position) : null;
            final boolean create = row == null || rowIndices.get(row) != i;
            if (create)
            {
                row = Loader.createFromPaneParams(listNodeParams, this);
                if (row == null)
                {
                    continue;
                }
                // The loader appends. Keep input and draw order when scrolling up.
                if (position != children.size() - 1)
                {
                    children.remove(children.size() - 1);
                    children.add(position, row);
                }
                rowIndices.put(row, i);
            }
            ++position;
            row.setPosition(0, custom ? offsets[i] : i * stride);
            if (custom)
            {
                final int h = offsets[i + 1] - offsets[i] - childSpacing;
                if (row.getWidth() != widths[i] || row.getHeight() != h)
                {
                    row.setSize(widths[i], h);
                }
            }

            if (create || force || (update && dataProvider.shouldUpdate(i)))
            {
                dataProvider.updateElement(i, row);
            }
        }
    }

    private void layoutRows(final DataProvider provider, final int count, final int spacing)
    {
        if (offsets.length <= count)
        {
            offsets = new int[count + 1];
            widths = new int[count];
        }
        for (int i = 0; i < count; ++i)
        {
            modifier.reset(templateSize.width(), templateSize.height());
            provider.modifyRowSize(i, modifier);
            widths[i] = modifier.width;
            offsets[i + 1] = offsets[i] + modifier.height + spacing;
        }
        setContentHeight(Math.max(0, offsets[count] - spacing));
    }

    private void discardOutside(final int first, final int end)
    {
        for (int index = children.size() - 1; index >= 0; --index)
        {
            final Pane row = children.get(index);
            final Integer logical = rowIndices.get(row);
            if (logical == null || logical < first || logical >= end)
            {
                rowIndices.remove(row);
                row.releaseListRow();
                removeChild(row);
            }
        }
    }

    /**
     * Returns the element list index for the given pane.
     *
     * @param pane the pane to find the index of.
     * @return the index.
     */
    public int getListElementIndexByPane(final Pane pane)
    {
        Pane parentPane = pane;
        while (parentPane != null && parentPane.getParent() != this)
        {
            parentPane = parentPane.getParent();
        }

        if (parentPane == null)
        {
            return -1;
        }

        return rowIndices.getOrDefault(parentPane, -1);
    }

    /**
     * Class for modifying row item size.
     */
    public static class RowSizeModifier
    {
        /**
         * The width for the row item.
         */
        private int width;

        /**
         * The height for the row item.
         */
        private int height;

        /**
         * Get the current width of the row item.
         *
         * @return the width.
         */
        public int getWidth()
        {
            return width;
        }

        /**
         * Set a new width for this row item.
         *
         * @param width the new width.
         */
        public void setWidth(int width)
        {
            setSize(width, this.height);
        }

        /**
         * Get the current height of the row item.
         *
         * @return the height.
         */
        public int getHeight()
        {
            return height;
        }

        /**
         * Set a new height for this row item.
         *
         * @param height the new height.
         */
        public void setHeight(int height)
        {
            setSize(this.width, height);
        }

        /**
         * Adjust the existing size by a given offset.
         *
         * @param diffW the difference in width.
         * @param diffH the difference in height.
         */
        public void adjustSize(int diffW, int diffH)
        {
            setSize(this.width + diffW, this.height + diffH);
        }

        /**
         * Set a new width and height for this row item.
         *
         * @param height the new height.
         */
        public void setSize(int width, int height)
        {
            this.width = width;
            this.height = height;
        }

        /**
         * Resets the modifier back to initial state.
         *
         * @param width  the initial width.
         * @param height the initial height.
         */
        void reset(final int width, final int height)
        {
            this.width = width;
            this.height = height;
        }
    }
}
