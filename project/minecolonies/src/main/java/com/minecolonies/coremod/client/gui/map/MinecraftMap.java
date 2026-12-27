package com.minecolonies.coremod.client.gui.map;

import java.util.Arrays;
import com.ldtteam.blockui.BOGuiGraphics;
import com.ldtteam.blockui.Pane;
import com.ldtteam.blockui.PaneParams;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

/**
 * Simple minecraft map element.
 */
public class MinecraftMap extends Pane implements AutoCloseable
{
    private DynamicTexture texture;
    private byte[] colors;
    private ResourceLocation textureResLoc;

    /**
     * Default Constructor.
     */
    public MinecraftMap()
    {
        super();
    }

    /**
     * Constructor used by the xml loader.
     *
     * @param params PaneParams loaded from the xml.
     */
    public MinecraftMap(final PaneParams params)
    {
        super(params);
    }

    /**
     * Set the fitting map data.
     * @param mapData the mapData to set.
     */
    public void setMapData(final MapItemSavedData mapData)
    {
        // A town hall update replaces every MapItemSavedData, even when only a permission changed.
        if (Arrays.equals(colors, mapData.colors)) return;
        if (texture == null)
        {
            texture = new DynamicTexture(128, 128, false);
        }

        final var pixels = texture.getPixels();
        for (int i = 0; i < 128 * 128; ++i)
        {
            if (colors == null || colors[i] != mapData.colors[i])
            {
                pixels.setPixelRGBA(i & 127, i >> 7, MapColor.getColorFromPackedId(mapData.colors[i]));
            }
        }

        texture.upload();
        if (textureResLoc == null)
        {
            textureResLoc = mc.getTextureManager().register("minecolonies_map", texture);
        }
        colors = mapData.colors.clone();
    }

    /**
     * Draw this image on the GUI.
     *
     * @param mx Mouse x (relative to parent)
     * @param my Mouse y (relative to parent)
     */
    @Override
    public void drawSelf(final BOGuiGraphics ms, final double mx, final double my)
    {
        if (textureResLoc != null)
        {
            blit(ms.pose(), textureResLoc, x, y, width, height);
        }
    }

    @Override
    public void close()
    {
        if (textureResLoc != null)
        {
            // TextureManager.release also closes the registered dynamic texture.
            mc.getTextureManager().release(textureResLoc);
        }
        else if (texture != null)
        {
            texture.close();
        }
        textureResLoc = null;
        texture = null;
        colors = null;
    }
}
