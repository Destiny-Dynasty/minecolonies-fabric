package com.ldtteam.structurize.storage.rendering.types;

import com.ldtteam.structurize.Network;
import com.ldtteam.structurize.api.util.Log;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.config.BlueprintRenderSettings;
import com.ldtteam.structurize.network.messages.SyncPreviewCacheToServer;
import com.ldtteam.structurize.storage.StructurePacks;
import com.ldtteam.structurize.util.PlacementSettings;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;

import static com.ldtteam.structurize.api.util.constant.Constants.SHARE_PREVIEWS;

/**
 * Necessary data for blueprint preview.
 */
public class BlueprintPreviewData
{
    /**
     * The rotation of the preview.
     */
    @NotNull
    private Rotation rotation = Rotation.NONE;

    /**
     * The mirror of the preview.
     */
    @NotNull
    private Mirror mirror = Mirror.NONE;

    /**
     * The position of the preview.
     */
    @Nullable
    private BlockPos pos;

    /**
     * The offset to the ground.
     */
    private int groundOffset  = 0;

    /**
     * If data has to be refreshed.
     */
    private boolean shouldRefresh = false;

    /**
     * Holds the blueprint to be rendered that is still loading.
     */
    private Future<Blueprint> blueprintFuture;

    /**
     * Holds the blueprint to be rendered.
     */
    private Blueprint blueprint;

    /**
     * Data for syncing.
     */
    private String blueprintPath = "";
    private String packName = "";

    /**
     * Default constructor to create a new setup.
     */
    public BlueprintPreviewData()
    {
        // Intentionally left empty.
    }

    /**
     * Create blueprint preview data from byteBuf.
     * @param byteBuf the buffer data.
     */
    public BlueprintPreviewData(final FriendlyByteBuf byteBuf)
    {
        pos = byteBuf.readBlockPos();
        final String pack = byteBuf.readUtf(32767);
        final String path = byteBuf.readUtf(32767).replace('\\', '/');
        final int rotationIndex = byteBuf.readInt();
        final int mirrorIndex = byteBuf.readInt();
        if (rotationIndex < 0 || rotationIndex >= Rotation.values().length
          || mirrorIndex < 0 || mirrorIndex >= Mirror.values().length) return;
        rotation = Rotation.values()[rotationIndex];
        mirror = Mirror.values()[mirrorIndex];
        // A move is only a description. The receiver decides whether a file load is needed.
        if (!pack.isBlank() && isRelativeBlueprint(path))
        {
            packName = pack;
            blueprintPath = path;
        }
    }

    /**
     * Write this preview cache to bytebuf.
     * @param byteBuf the buf to write it to.
     */
    public void writeToBuf(final FriendlyByteBuf byteBuf)
    {
        byteBuf.writeBlockPos(pos == null ? BlockPos.ZERO : pos);
        if (blueprint == null)
        {
            byteBuf.writeUtf(packName);
            byteBuf.writeUtf(blueprintPath);
        }
        else
        {
            final var source = StructurePacks.getStructurePack(blueprint.getPackName());
            final var pack = source == null ? StructurePacks.selectedPack : source;
            final String path = pack == null || blueprint.getFilePath() == null || blueprint.getFileName() == null ? ""
              : pack.getSubPath(blueprint.getFilePath().resolve(blueprint.getFileName() + ".blueprint")).replace('\\', '/');
            final boolean valid = isRelativeBlueprint(path);
            byteBuf.writeUtf(valid ? pack.getName() : "");
            byteBuf.writeUtf(valid ? path : "");
        }
        byteBuf.writeInt(rotation.ordinal());
        byteBuf.writeInt(mirror.ordinal());
    }

    private static boolean isRelativeBlueprint(final String path)
    {
        if (!path.endsWith(".blueprint") || path.startsWith("/") || path.indexOf(':') >= 0 || path.indexOf('\0') >= 0) return false;
        for (final String segment : path.split("/"))
        {
            if (segment.isEmpty() || segment.equals(".") || segment.equals("..")) return false;
        }
        return true;
    }

    /** Includes a decoded preview whose model has not yet been requested. */
    public boolean hasSharedSelection()
    {
        return !packName.isEmpty() && !blueprintPath.isEmpty();
    }

    @Environment(EnvType.CLIENT)
    public boolean loadSharedBlueprint()
    {
        if (!hasSharedSelection() || !StructurePacks.hasPack(packName)) return false;
        blueprintFuture = StructurePacks.getBlueprintFuture(packName, blueprintPath);
        return true;
    }

    @Environment(EnvType.CLIENT)
    public boolean updateSharedPosition(final BlueprintPreviewData change)
    {
        if (!hasSharedSelection() || !packName.equals(change.packName) || !blueprintPath.equals(change.blueprintPath)
          || (blueprintFuture == null && blueprint == null)) return false;
        pos = change.pos;
        if (rotation != change.rotation || mirror != change.mirror)
        {
            rotation = change.rotation;
            mirror = change.mirror;
            if (blueprint != null)
            {
                blueprint.rotateWithMirror(rotation, mirror, Minecraft.getInstance().level);
                shouldRefresh = true;
            }
        }
        return true;
    }

    /**
     * Set the blueprint future.
     * @param blueprintFuture the future.
     */
    public void setBlueprintFuture(final Future<Blueprint> blueprintFuture)
    {
        this.blueprintFuture = blueprintFuture;
    }

    /** A loaded or pending selection belongs to the placement the player is already adjusting. */
    public boolean hasBlueprintSelection()
    {
        return blueprint != null || blueprintFuture != null;
    }

    /**
     * set the y offset between current and original position
     * this also actually adjusts the position -- ensure that's set first
     * @param offset the new offset
     */
    public void setGroundOffset(final int offset)
    {
        if (pos == null || groundOffset == offset) return;
        pos = pos.above(offset - groundOffset);
        groundOffset = offset;
    }

    /**
     * Get the current blueprint to render.
     * @return the blueprint or null if not ready yet.
     */
    @Environment(EnvType.CLIENT)
    public Blueprint getBlueprint()
    {
        if (pos == null) return null;
        if (blueprintFuture != null && blueprintFuture.isDone())
        {
            final Future<Blueprint> completed = blueprintFuture;
            // A failed or missing selection must not retry or log on every rendered frame.
            blueprintFuture = null;
            try
            {
                final Blueprint loaded = completed.get();
                if (loaded != null)
                {
                    loaded.rotateWithMirror(rotation, mirror, Minecraft.getInstance().level);
                    blueprint = loaded;
                    shouldRefresh = true;
                }
            }
            catch (final InterruptedException interrupted)
            {
                Thread.currentThread().interrupt();
            }
            catch (final ExecutionException | CancellationException failed)
            {
                Log.getLogger().debug("Could not load preview {}", blueprintPath, failed);
            }
        }
        return blueprint;
    }

    /**
     * Set a blueprint that is alreayd loaded.
     * @param blueprint the blueprint to set.
     */
    @Environment(EnvType.CLIENT)
    public void setBlueprint(final Blueprint blueprint)
    {
        this.blueprintFuture = null;
        packName = "";
        blueprintPath = "";
        if (blueprint != null && blueprint != this.blueprint)
        {
            this.blueprint = blueprint;
            this.blueprint.rotateWithMirror(this.rotation, this.mirror, Minecraft.getInstance().level);
            scheduleRefresh();
        }
        else
        {
            this.blueprint = blueprint;
        }
    }

    /**
     * Mirror the blueprint.
     */
    @Environment(EnvType.CLIENT)
    public void mirror()
    {
        if (blueprint == null)
        {
            return;
        }

        if (mirror == Mirror.NONE)
        {
            mirror = this.rotation.ordinal() % 2 == 0 ? Mirror.FRONT_BACK : Mirror.LEFT_RIGHT;
        }
        else
        {
            mirror = Mirror.NONE;
        }
        this.blueprint.rotateWithMirror(this.rotation, this.mirror, Minecraft.getInstance().level);

        syncChangesToServer();
    }

    /**
     * Rotate the preview by a certain quantity.
     * @param rotation the rotation factor.
     */
    @Environment(EnvType.CLIENT)
    public void rotate(final Rotation rotation)
    {
        this.rotation = this.rotation.getRotated(rotation);
        if (blueprint != null)
        {
            blueprint.rotateWithMirror(this.rotation, this.mirror, Minecraft.getInstance().level);
        }
        syncChangesToServer();
    }

    /**
     * Sync the changes to the server.
     */
    private void syncChangesToServer()
    {
        if (!hasSharedSelection() && Boolean.TRUE.equals(BlueprintRenderSettings.instance.renderSettings.get(SHARE_PREVIEWS))
          && (blueprint == null || blueprint.getName() != null))
        {
            Network.getNetwork().sendToServer(new SyncPreviewCacheToServer(this));
        }
    }

    /**
     * Move this preview by an offset.
     * @param pos the offset to move it by.
     */
    public void move(final BlockPos pos)
    {
        if (this.pos != null)
        {
            this.pos = this.pos.offset(pos);
            syncChangesToServer();
        }
    }

    /**
     * Check if the blueprint rendered should refresh the cache.
     * @return true if so.
     */
    public boolean shouldRefresh()
    {
        final boolean ret = shouldRefresh;
        shouldRefresh = false;
        return ret;
    }

    /**
     * Tell the structurize renderer to refresh the cache.
     */
    public void scheduleRefresh()
    {
        shouldRefresh = true;
        syncChangesToServer();
    }

    /**
     * Get the placement settings for this instance.
     * @return the placement settings with mirror and rotation.
     */
    public PlacementSettings getPlacementSettings()
    {
        return new PlacementSettings(mirror, rotation);
    }

    /**
     * Check if this is an invalid preview data object.
     * @return true if so.
     */
    public boolean isEmpty()
    {
        return blueprintFuture == null && blueprint == null;
    }

    /**
     * Get the rotation of the preview.
     * @return the rotation.
     */
    public Rotation getRotation()
    {
        return rotation;
    }

    /**
     * Get the mirror of the preview.
     * @return the mirror.
     */
    public Mirror getMirror()
    {
        return mirror;
    }

    /**
     * Get the pos of the preview.
     * @return the pos.
     */
    public BlockPos getPos()
    {
        return pos;
    }

    /**
     * Set the position of the preview.
     * @param pos the pos to set.
     */
    public void setPos(final BlockPos pos)
    {
        this.pos = pos;
    }

    /** Start a fresh placement while retaining the selected blueprint and its orientation. */
    /** Position before adjusting for the current blueprint, also after manual movement. */
    @Nullable
    public BlockPos getGroundPosition()
    {
        return pos == null ? null : pos.below(groundOffset);
    }

    public void clearPosition()
    {
        pos = null;
        groundOffset = 0;
    }
}
