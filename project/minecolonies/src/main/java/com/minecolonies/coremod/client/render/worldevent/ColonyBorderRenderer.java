package com.minecolonies.coremod.client.render.worldevent;

import com.ldtteam.structurize.items.ModItems;
import com.ldtteam.structurize.util.WorldRenderMacros;
import com.minecolonies.api.IMinecoloniesAPI;
import com.minecolonies.api.colony.IColonyView;
import com.minecolonies.fabric.capability.CapabilityHooks;
import it.unimi.dsi.fastutil.longs.LongSet;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;

import java.awt.*;
import java.util.HashMap;
import java.util.Map;

import java.util.Set;

public class ColonyBorderRenderer
{
    private static final int RENDER_DIST_THRESHOLD = 3;
    private static final int CHUNK_SIZE = 16;
    private static final int PLAYER_CHUNK_STEP = CHUNK_SIZE / 4;
    private static VertexBuffer border;
    private static ChunkPos lastPlayerChunkPos;
    private static IColonyView lastColony;
    private static Set<Long> lastTickets;
    private static int lastRadius;
    private static boolean useColonyColour;
    private static boolean dirty;

    public static void invalidate(final ChunkPos chunk)
    {
        if (lastPlayerChunkPos != null && Math.abs(chunk.x - lastPlayerChunkPos.x) <= lastRadius
              && Math.abs(chunk.z - lastPlayerChunkPos.z) <= lastRadius)
        {
            dirty = true;
        }
    }

    static void render(final WorldEventContext ctx)
    {
        if (ctx.mainHandItem.getItem() != ModItems.buildTool.get() || !ctx.hasNearestColony())
        {
            if (lastPlayerChunkPos != null) cleanup();
            return;
        }

        final ChunkPos center = ctx.clientPlayer.chunkPosition();
        final int radius = Math.max(ctx.clientRenderDist - RENDER_DIST_THRESHOLD, 2);
        final Set<Long> tickets = Screen.hasControlDown() ? ctx.nearestColony.getTicketedChunks() : null;
        final boolean team = IMinecoloniesAPI.getInstance().getConfig().getClient().colonyteamborders.get();
        if (dirty || lastColony != ctx.nearestColony || !center.equals(lastPlayerChunkPos)
              || radius != lastRadius || lastTickets != tickets || useColonyColour != team)
        {
            cleanup();
            lastColony = ctx.nearestColony;
            lastPlayerChunkPos = center;
            lastRadius = radius;
            lastTickets = tickets;
            useColonyColour = team;
            dirty = false;
            if (tickets != null && tickets.isEmpty()) return;

            // Draw the selected layer only. Include one row of neighbours outside each drawn edge.
            final int width = radius * 2 + 1;
            final int[] ids = new int[width * width];
            final int colonyId = lastColony.getID();
            for (int z = 0; z < width; ++z)
            {
                for (int x = 0; x < width; ++x)
                {
                    final LevelChunk chunk = ctx.clientLevel.getChunkSource().getChunkNow(center.x + x - radius, center.z + z - radius);
                    if (chunk == null || chunk.isEmpty()) continue;
                    if (tickets == null)
                    {
                        ids[z * width + x] = CapabilityHooks.getOwningColony(chunk);
                    }
                    else
                    {
                        final long key = chunk.getPos().toLong();
                        if (tickets instanceof LongSet keys ? keys.contains(key) : tickets.contains(key))
                        {
                            ids[z * width + x] = colonyId;
                        }
                    }
                }
            }

            final BufferBuilder builder = Tesselator.getInstance().getBuilder();
            border = draw(builder, ids, colonyId, center, radius, ctx.clientLevel.getMinBuildHeight(), ctx.clientLevel.getMaxBuildHeight());
            builder.unsetDefaultColor();
        }
        if (border == null) return;
        pushShaderMVstack(ctx.poseStack);
        WorldRenderMacros.LINES.setupRenderState();
        try
        {
            border.bind();
            border.drawWithShader(RenderSystem.getModelViewMatrix(), RenderSystem.getProjectionMatrix(), GameRenderer.getPositionColorShader());
        }
        finally
        {
            VertexBuffer.unbind();
            WorldRenderMacros.LINES.clearRenderState();
            popShaderMVstack();
        }
    }

    private static void pushShaderMVstack(final PoseStack pushWith)
    {
        final PoseStack ps = RenderSystem.getModelViewStack();
        ps.pushPose();
        ps.last().pose().mul(pushWith.last().pose());
        ps.last().normal().mul(pushWith.last().normal());
        RenderSystem.applyModelViewMatrix();
    }

    private static void popShaderMVstack()
    {
        RenderSystem.getModelViewStack().popPose();
        RenderSystem.applyModelViewMatrix();
    }

    private static VertexBuffer draw(final BufferBuilder bufferbuilder, final int[] ids, final int playerColonyId,
        final ChunkPos center, final int radius, final int minY, final int maxY)
    {
        final int width = radius * 2 + 1;
        final Map<Integer, Color> colonyColours = new HashMap<>();
        bufferbuilder.begin(WorldRenderMacros.LINES.mode(), WorldRenderMacros.LINES.format());
        for (int i = width + 1; i < ids.length - width - 1; ++i)
        {
            final int colonyId = ids[i];
            if (colonyId == 0 || i % width == 0 || i % width == width - 1) continue;
            final boolean north = ids[i - width] != colonyId;
            final boolean south = ids[i + width] != colonyId;
            final boolean west = ids[i - 1] != colonyId;
            final boolean east = ids[i + 1] != colonyId;
            if (!north && !south && !west && !east) continue;

            final int x = center.x + i % width - radius;
            final int z = center.z + i / width - radius;
            final boolean isPlayerChunkX = colonyId == playerColonyId && x == center.x;
            final boolean isPlayerChunkZ = colonyId == playerColonyId && z == center.z;
            final float minX = x * CHUNK_SIZE;
            final float maxX = minX + CHUNK_SIZE;
            final float minZ = z * CHUNK_SIZE;
            final float maxZ = minZ + CHUNK_SIZE;
            if (useColonyColour)
            {
                final Color colour = colonyColours.computeIfAbsent(colonyId, id ->
                {
                    final IColonyView colony = IMinecoloniesAPI.getInstance().getColonyManager().getColonyView(id, Minecraft.getInstance().level.dimension());
                    final ChatFormatting team = colony != null ? colony.getTeamColonyColor()
                            : id == playerColonyId ? ChatFormatting.WHITE : ChatFormatting.RED;
                    return team == null || team.getColor() == null ? Color.WHITE : new Color(team.getColor());
                });

                bufferbuilder.defaultColor(colour.getRed(), colour.getGreen(), colour.getBlue(), colour.getAlpha());
            }
            else if (colonyId == playerColonyId)
            {
                bufferbuilder.defaultColor(255, 255, 255, 255);
            }
            else
            {
                bufferbuilder.defaultColor(255, 70, 70, 255);
            }

            if (north || west)
            {
                bufferbuilder.vertex(minX, minY, minZ).endVertex();
                bufferbuilder.vertex(minX, maxY, minZ).endVertex();
            }
            if (north || east)
            {
                bufferbuilder.vertex(maxX, minY, minZ).endVertex();
                bufferbuilder.vertex(maxX, maxY, minZ).endVertex();
            }
            if (south || west)
            {
                bufferbuilder.vertex(minX, minY, maxZ).endVertex();
                bufferbuilder.vertex(minX, maxY, maxZ).endVertex();
            }
            if (south || east)
            {
                bufferbuilder.vertex(maxX, minY, maxZ).endVertex();
                bufferbuilder.vertex(maxX, maxY, maxZ).endVertex();
            }

            // horizontal lines
            if (north) edge(bufferbuilder, minX, minZ, true, isPlayerChunkX, minY, maxY);
            if (south) edge(bufferbuilder, minX, maxZ, true, isPlayerChunkX, minY, maxY);
            if (west) edge(bufferbuilder, minX, minZ, false, isPlayerChunkZ, minY, maxY);
            if (east) edge(bufferbuilder, maxX, minZ, false, isPlayerChunkZ, minY, maxY);
        }

        final BufferBuilder.RenderedBuffer renderedBuffer = bufferbuilder.endOrDiscardIfEmpty();
        if (renderedBuffer == null)
        {
            return null;
        }
        // create bytebuffer copy since buffer builder uses slice
        final VertexBuffer vertexBuffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
        vertexBuffer.bind();
        vertexBuffer.upload(renderedBuffer);
        VertexBuffer.unbind();
        return vertexBuffer;
    }

    private static void edge(final BufferBuilder builder, final float x, final float z, final boolean alongX,
        final boolean detailed, final int minY, final int maxY)
    {
        final int step = detailed ? PLAYER_CHUNK_STEP : CHUNK_SIZE;
        for (int shift = step; shift < CHUNK_SIZE; shift += step)
        {
            final float sx = alongX ? x + shift : x;
            final float sz = alongX ? z : z + shift;
            builder.vertex(sx, minY, sz).endVertex();
            builder.vertex(sx, maxY, sz).endVertex();
        }
        for (int y = minY + step; y < maxY; y += step)
        {
            builder.vertex(x, y, z).endVertex();
            builder.vertex(alongX ? x + CHUNK_SIZE : x, y, alongX ? z : z + CHUNK_SIZE).endVertex();
        }
    }

    public static void cleanup()
    {
        if (border != null) border.close();
        border = null;
        lastColony = null;
        lastPlayerChunkPos = null;
        lastTickets = null;
    }
}
