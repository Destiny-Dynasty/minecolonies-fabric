package com.minecolonies.coremod.client.render.worldevent;

import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.storage.rendering.types.BlueprintPreviewData;
import com.ldtteam.structurize.util.PlacementSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;

/** A passive overlay. Structurize's editable preview sends changes to other players
 * when sharing is enabled. Rotating or refreshing a local overlay must stay local. */
final class LocalBlueprintPreview extends BlueprintPreviewData
{
    private final Rotation rotation;
    private final Mirror mirror;
    private boolean refresh;

    LocalBlueprintPreview(final Blueprint blueprint, final BlockPos position, final Rotation rotation, final boolean mirrored)
    {
        this.rotation = rotation;
        this.mirror = !mirrored ? Mirror.NONE : rotation.ordinal() % 2 == 0 ? Mirror.FRONT_BACK : Mirror.LEFT_RIGHT;
        setPos(position);
        setBlueprint(blueprint);
        blueprint.rotateWithMirror(rotation, mirror, Minecraft.getInstance().level);
        blueprint.setRenderSource(position);
    }

    @Override
    public void scheduleRefresh()
    {
        refresh = true;
    }

    @Override
    public boolean shouldRefresh()
    {
        final boolean result = refresh;
        refresh = false;
        return result;
    }

    @Override
    public Rotation getRotation()
    {
        return rotation;
    }

    @Override
    public Mirror getMirror()
    {
        return mirror;
    }

    @Override
    public PlacementSettings getPlacementSettings()
    {
        return new PlacementSettings(mirror, rotation);
    }
}
