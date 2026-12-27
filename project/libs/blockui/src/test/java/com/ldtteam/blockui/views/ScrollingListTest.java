package com.ldtteam.blockui.views;

import com.ldtteam.blockui.Loader;
import com.ldtteam.blockui.Pane;
import com.ldtteam.blockui.PaneParams;
import org.junit.Test;
import org.xml.sax.InputSource;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.StringReader;

import static org.junit.Assert.*;

public class ScrollingListTest
{
    private static PaneParams template() throws Exception
    {
        final var xml = new InputSource(new StringReader("<view size='100% 10'><view id='inner' size='12 6'/></view>"));
        return new PaneParams(DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(xml).getDocumentElement());
    }

    private static ScrollingList list(final PaneParams template, final int width)
    {
        final var list = new ScrollingList();
        list.setSize(width + 8, 55);
        list.setMaxHeight(55);
        ((ScrollingListContainer) list.getContainer()).setListNodeParams(template);
        return list;
    }

    @Test
    public void callbacksCanChangeOrderWithoutBreakingTraversalOrLookups()
    {
        class Target extends View {}
        final View root = new View();
        final View container = new View();
        final View top = new Target();
        final View replacement = new Target();
        top.setID("target");
        replacement.setID("target");
        container.addChild(top);
        root.addChild(container);
        root.addChild(replacement);
        assertSame(top, root.findPaneByID("target"));
        assertSame(top, root.findPaneByType(Target.class));
        final int[] visited = new int[1];
        root.mouseEventProcessor(0, 0, (p, x, y) -> true, (p, x, y) -> {
            if (visited[0]++ == 0)
            {
                assertSame(replacement, p);
                root.removeChild(replacement);
                root.addChild(replacement, 0);
            }
            else assertSame(container, p);
            return false;
        }, (p, x, y) -> false);
        assertEquals(2, visited[0]);
        assertSame(replacement, root.findPaneByID("target"));
        assertSame(replacement, root.findPaneByType(Target.class));
        final View removing = new View()
        {
            @Override public void drawHidden() { root.removeChild(this); }
        };
        root.addChild(removing);
        root.drawHidden();
        root.drawHidden();
        assertEquals(2, root.getChildren().size());
        root.getChildren().set(0, new View());
        assertSame(top, root.findPaneByID("target"));
        assertSame(top, root.findPaneByType(Target.class));
        assertNull(root.findPaneByID("missing"));
    }

    @Test
    public void jumpsScrollingAndFilteringKeepLogicalIndicesAndBoundedPanes() throws Exception
    {
        final var template = template();
        final var list = list(template, 100);
        final var rows = list.getContainer().getChildren();
        final int[] count = {10_000};
        list.setDataProvider(new ScrollingList.DataProvider()
        {
            @Override public int getElementCount() { return count[0]; }
            @Override public boolean shouldUpdate() { return false; }
            @Override public boolean shouldUpdate(final int index) { return false; }
            @Override public void updateElement(final int index, final Pane pane)
            {
                assertEquals(index, list.getListElementIndexByPane(pane.findPaneByID("inner")));
                assertEquals(index * 10, pane.getY());
                assertEquals(100, pane.getWidth());
                pane.setID(Integer.toString(index));
            }
        });
        assertEquals(100_000, list.getContentHeight());
        assertEquals(6, rows.size());
        final var first = rows.get(0);
        Pane.setFocus(first.findPaneByID("inner"));
        try
        {
            for (final int index : new int[] {8000, 123, 9999, 34, 36, 33, 9, 9234})
            {
                list.setScrollY(index * 10 + 0.5);
                list.refreshElementPanes(false);
                assertTrue(rows.size() <= 7);
                assertTrue(rows.stream().anyMatch(row -> Integer.toString(index).equals(row.getID())));
                for (int i = 1; i < rows.size(); ++i) assertEquals(rows.get(i - 1).getY() + 10, rows.get(i).getY());
            }
            assertNull(Pane.getFocus());
            assertNull(first.getParent());
            assertEquals(-1, list.getListElementIndexByPane(first));
            assertNull(template.getParentView());
            assertNull(template.getChildren().get(0).getParentView());
            count[0] = 2;
            list.refreshElementPanes();
            assertEquals(0, list.getScrollY(), 0);
            assertEquals(2, rows.size());
            assertEquals(1, list.getListElementIndexByPane(rows.get(1)));
            count[0] = 0;
            list.refreshElementPanes();
            assertEquals(0, list.getContentHeight());
            assertEquals(1, rows.size());
            assertEquals(-1, list.getListElementIndexByPane(rows.get(0)));
        }
        finally
        {
            Pane.clearFocus();
        }
    }

    @Test
    public void customHeightsAndSpacingAreClampedBeforeRefresh() throws Exception
    {
        final var list = list(template(), 100);
        list.childSpacing = 2;
        final boolean[] large = {true};
        list.setDataProvider(new ScrollingList.DataProvider()
        {
            @Override public int getElementCount() { return 1000; }
            @Override public void modifyRowSize(final int index, final ScrollingListContainer.RowSizeModifier modifier)
            {
                if (large[0] && (index & 1) == 1) modifier.setHeight(20);
            }
            @Override public void updateElement(final int index, final Pane pane)
            {
                assertEquals(index, list.getListElementIndexByPane(pane));
                assertEquals(large[0] && (index & 1) != 0 ? 20 : 10, pane.getHeight());
                assertEquals(index * 12 + (large[0] ? (index / 2) * 10 : 0), pane.getY());
            }
        });
        assertEquals(16998, list.getContentHeight());
        list.setScrollY(17000);
        list.refreshElementPanes();
        large[0] = false;
        list.refreshElementPanes();
        assertEquals(11998, list.getContentHeight());
        assertEquals(11998 - 55, list.getScrollY(), 0);
        final var rows = list.getContainer().getChildren();
        assertEquals(999, list.getListElementIndexByPane(rows.get(rows.size() - 1)));
        large[0] = true;
        list.setScrollY(0);
        list.refreshElementPanes();
        assertEquals(20, rows.get(1).getHeight());
        list.setDataProvider(() -> 20, (index, pane) -> assertEquals(10, pane.getHeight()));
        assertEquals(10, rows.get(1).getHeight());
    }

    @Test
    public void childMutationTakesEffectOnNextTick()
    {
        final View view = new View();
        final int[] ticks = new int[3];
        final View replacement = new View() { @Override public void onUpdate() { ++ticks[2]; } };
        final View second = new View() { @Override public void onUpdate() { ++ticks[1]; } };
        final View first = new View()
        {
            @Override public void onUpdate()
            {
                if (++ticks[0] == 2)
                {
                    view.removeChild(second);
                    view.addChild(replacement);
                }
            }
        };
        view.addChild(first);
        view.addChild(second);
        view.onUpdate();
        view.onUpdate();
        assertArrayEquals(new int[] {2, 2, 0}, ticks);
        view.onUpdate();
        assertArrayEquals(new int[] {3, 2, 1}, ticks);
        view.getChildren().set(1, second);
        view.onUpdate();
        assertArrayEquals(new int[] {4, 3, 1}, ticks);
    }

    @Test
    public void templatesDoNotRetainTheirLastParentOrScale() throws Exception
    {
        final PaneParams params = template();
        final var parent = new View();
        parent.setSize(98, 40);
        assertEquals(98, Loader.createFromPaneParams(params, parent).getWidth());
        parent.setSize(203, 40);
        assertEquals(203, Loader.createFromPaneParams(params, parent).getWidth());
        assertNull(params.getParentView());
        assertNull(params.getChildren().get(0).getParentView());
        assertEquals(80, params.getScaledInteger("size", 80, 0));
        assertEquals(25, params.getScaledInteger("size", 25, 0));
    }
}
