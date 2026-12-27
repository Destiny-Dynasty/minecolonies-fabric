package com.ldtteam.structurize.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Immutable local-space geometry. Bake through the same model paths as the live
 * world, keeping translucent and custom renderers in the per-frame pass.
 */
final class PreviewGeometry implements AutoCloseable
{
    private static final int BLOCKS_PER_BATCH = 512;
    private static final long MAX_CACHED_BYTES = 16L << 20;

    private record Layer(RenderType type, VertexBuffer buffer) {}
    private record Dynamic(BlockPos pos, BlockState state) {}

    private final List<Layer> layers = new ArrayList<>();
    private final List<Dynamic> dynamic = new ArrayList<>();
    private final Matrix4f modelView = new Matrix4f();
    private long bytes;

    long bytes()
    {
        return bytes;
    }

    final class Builder implements MultiBufferSource
    {
        private final Map<RenderType, BufferBuilder> buffers = new LinkedHashMap<>();
        private final PoseStack local = new PoseStack();
        private int count;

        @Override
        public VertexConsumer getBuffer(final RenderType type)
        {
            final BufferBuilder builder = buffers.computeIfAbsent(type, key -> new BufferBuilder(8192));
            if (!builder.building()) builder.begin(type.mode(), type.format());
            return builder;
        }

        void add(final BlueprintBlockAccess access, final BlockState state, final BlockPos pos)
        {
            if (bytes >= MAX_CACHED_BYTES || ItemBlockRenderTypes.getChunkRenderType(state) == RenderType.translucent()
              || Minecraft.getInstance().getBlockRenderer().getBlockModel(state).isCustomRenderer())
            {
                dynamic.add(new Dynamic(pos, state));
                return;
            }
            renderBlock(access, state, pos, local, this);
            if (++count == BLOCKS_PER_BATCH) upload();
        }

        void upload()
        {
            count = 0;
            try
            {
                for (final Map.Entry<RenderType, BufferBuilder> entry : buffers.entrySet())
                {
                    final BufferBuilder builder = entry.getValue();
                    if (!builder.building()) continue;
                    final BufferBuilder.RenderedBuffer rendered = builder.endOrDiscardIfEmpty();
                    if (rendered == null) continue;
                    bytes += rendered.vertexBuffer().remaining();
                    final VertexBuffer buffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
                    layers.add(new Layer(entry.getKey(), buffer));
                    buffer.bind();
                    buffer.upload(rendered);
                }
            }
            finally
            {
                VertexBuffer.unbind();
            }
        }
    }

    private static void renderBlock(final BlueprintBlockAccess access, final BlockState state, final BlockPos pos,
                                    final PoseStack poses, final MultiBufferSource buffers)
    {
        poses.pushPose();
        try
        {
            poses.translate(pos.getX(), pos.getY(), pos.getZ());
            if (!FabricPreviewModelRenderer.render(access, state, pos, poses, buffers))
            {
                Minecraft.getInstance().getBlockRenderer().renderSingleBlock(state, poses, buffers,
                  LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
            }
        }
        finally
        {
            poses.popPose();
        }
    }

    void draw(final BlueprintBlockAccess access, final PoseStack poses, final MultiBufferSource buffers)
    {
        modelView.set(RenderSystem.getModelViewMatrix()).mul(poses.last().pose());
        for (int i = 0; i < layers.size(); i++)
        {
            final Layer layer = layers.get(i);
            layer.type.setupRenderState();
            try
            {
                layer.buffer.bind();
                layer.buffer.drawWithShader(modelView, RenderSystem.getProjectionMatrix(), RenderSystem.getShader());
            }
            finally
            {
                VertexBuffer.unbind();
                layer.type.clearRenderState();
            }
        }
        for (int i = 0; i < dynamic.size(); i++)
        {
            final Dynamic block = dynamic.get(i);
            renderBlock(access, block.state, block.pos, poses, buffers);
        }
    }

    @Override
    public void close()
    {
        for (final Layer layer : layers) layer.buffer.close();
        layers.clear();
        dynamic.clear();
        bytes = 0L;
    }
}
