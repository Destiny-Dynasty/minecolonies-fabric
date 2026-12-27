package com.minecolonies.coremod.client.render.worldevent;

import net.minecraft.world.level.Level;
import net.minecraft.resources.ResourceKey;
import com.minecolonies.api.items.IBlockOverlayItem;
import com.ldtteam.structurize.util.WorldRenderMacros;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.IColonyView;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import com.minecolonies.fabric.client.event.RenderLevelStageEvent;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import org.jetbrains.annotations.Nullable;

/**
 * Main class for handling world rendering.
 * Also holds all possible values which may be needed during rendering.
 */
public class WorldEventContext
{
    public static final WorldEventContext INSTANCE = new WorldEventContext();

    private WorldEventContext()
    {
        // singleton
    }

    public RenderLevelStageEvent stageEvent;
    public WorldRenderContext renderContext;
    public BufferSource bufferSource;
    public PoseStack poseStack;
    public float partialTicks;
    public ClientLevel clientLevel;
    public LocalPlayer clientPlayer;
    public ItemStack mainHandItem;
    @Nullable
    public IColonyView nearestColony;
    private boolean resolvedColony;
    private ResourceKey<Level> lastDimension;

    /**
     * In chunks
     */
    int clientRenderDist;

    public void renderWorldLastEvent(final RenderLevelStageEvent event)
    {
        final Minecraft client = Minecraft.getInstance();
        if (client.level == null || client.player == null || event.getPoseStack() == null) return;
        if (lastDimension != client.level.dimension())
        {
            if (lastDimension != null) clear();
            lastDimension = client.level.dimension();
        }
        final boolean overlays = event.getStage() == RenderLevelStageEvent.Stage.AFTER_TRIPWIRE_BLOCKS;
        final ItemStack held = client.player.getMainHandItem();
        if (overlays && !(held.getItem() instanceof IBlockOverlayItem)
              && !HighlightManager.hasHighlights() && !ColonyBlueprintRenderer.hasBoxes()) return;

        final PoseStack stack = event.getPoseStack();
        stack.pushPose();
        try
        {
            stageEvent = event;
            renderContext = event.getWorldRenderContext();
            bufferSource = WorldRenderMacros.getBufferSource();
            poseStack = stack;
            partialTicks = event.getPartialTick();
            clientLevel = client.level;
            clientPlayer = client.player;
            mainHandItem = held;
            clientRenderDist = client.options.renderDistance().get();
            final Vec3 cameraPos = client.gameRenderer.getMainCamera().getPosition();
            stack.translate(-cameraPos.x(), -cameraPos.y(), -cameraPos.z());
            if (overlays)
            {
                ColonyBlueprintRenderer.renderBoxes(this);
                ItemOverlayBoxesRenderer.render(this);
                HighlightManager.render(this);
            }
            else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_CUTOUT_MIPPED_BLOCKS_BLOCKS)
            {
                ColonyBorderRenderer.render(this);
                ColonyBlueprintRenderer.renderBlueprints(this);
                ColonyWaypointRenderer.render(this);
                ColonyPatrolPointRenderer.render(this);
                GuardTowerRallyBannerRenderer.render(this);
                PathfindingDebugRenderer.render(this);
                CitizenAIDebugRenderer.render(this);
            }
            bufferSource.endBatch();
        }
        finally
        {
            // INSTANCE survives disconnects. All frame-owned references must end here.
            stageEvent = null;
            renderContext = null;
            bufferSource = null;
            poseStack = null;
            clientLevel = null;
            clientPlayer = null;
            mainHandItem = null;
            nearestColony = null;
            resolvedColony = false;
            stack.popPose();
        }
    }

    public void clear()
    {
        lastDimension = null;
        ColonyBorderRenderer.cleanup();
        ColonyBlueprintRenderer.cleanup();
        ColonyWaypointRenderer.cleanup();
        ColonyPatrolPointRenderer.cleanup();
        CitizenAIDebugRenderer.cleanup();
        PathfindingDebugRenderer.cleanup();
        HighlightManager.cleanup();
    }

    @Nullable
    public IColonyView getNearestColony()
    {
        if (!resolvedColony && clientLevel != null && clientPlayer != null)
        {
            nearestColony = IColonyManager.getInstance().getClosestColonyView(clientLevel, clientPlayer.blockPosition());
            resolvedColony = true;
        }
        return nearestColony;
    }

    boolean hasNearestColony()
    {
        return getNearestColony() != null;
    }
}
