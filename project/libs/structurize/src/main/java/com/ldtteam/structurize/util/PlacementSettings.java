package com.ldtteam.structurize.util;

import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;

/**
 * Placement settings for the blueprints.
 */
public class PlacementSettings
{
    /**
     * The currently used mirror of the settings.
     */
    public Mirror mirror = Mirror.NONE;

    /**
     * The currently used rotation of the settings.
     */
    public Rotation rotation = Rotation.NONE;


    /**
     * Create a new empty placement settings object.
     */
    public PlacementSettings()
    {
        /*
         * Nothing to do here.
         */
    }

    /**
     * Create a new placement settings object with specific setting.
     * @param mirror the mirror.
     * @param rotation the rotation.
     */
    public PlacementSettings(final Mirror mirror, final Rotation rotation)
    {
        this.mirror = mirror;
        this.rotation = rotation;
    }

    /**
     * Several consumers persist a single mirror bit. For the second reflection
     * axis, rotate by half a turn as well so the placed footprint stays identical.
     */
    public static PlacementSettings forPlacement(final Mirror mirror, final Rotation rotation)
    {
        return mirror == Mirror.LEFT_RIGHT
          ? new PlacementSettings(Mirror.FRONT_BACK, rotation.getRotated(Rotation.CLOCKWISE_180))
          : new PlacementSettings(mirror, rotation);
    }

    public Mirror getMirror()
    {
        return mirror;
    }

    public void setMirror(final Mirror mirror)
    {
        this.mirror = mirror;
    }

    public Rotation getRotation()
    {
        return rotation;
    }

    public void setRotation(final Rotation rotation)
    {
        this.rotation = rotation;
    }
}
