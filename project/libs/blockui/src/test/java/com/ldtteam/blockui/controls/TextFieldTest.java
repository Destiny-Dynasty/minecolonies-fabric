package com.ldtteam.blockui.controls;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class TextFieldTest
{
    @Test
    public void clearingScrolledFieldResetsSelectionWithoutFontOrRenderer()
    {
        final TextField field = new TextField();
        field.setSize(80, 14);
        field.scrollOffset = 5;
        field.setText("");
        field.setSelectionEnd(25);
        assertEquals(0, field.getCursorPosition());
        assertEquals(0, field.getSelectionEnd());
        assertEquals(0, field.scrollOffset);
        field.drawSelf(null, 0, 0);

        field.setSize(0, 0);
        field.scrollOffset = 7;
        field.setTextIgnoreLength("");
        assertEquals(0, field.scrollOffset);
    }
}
