package com.ldtteam.structurize.client;

import com.ldtteam.structurize.blockentities.BlockEntityTagSubstitution;
import com.ldtteam.structurize.blocks.ModBlocks;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.blueprints.v1.BlueprintUtils;
import com.ldtteam.structurize.config.BlueprintRenderSettings;
import com.ldtteam.structurize.storage.rendering.types.BlueprintPreviewData;
import com.ldtteam.structurize.util.BlockUtils;
import com.ldtteam.structurize.util.BlueprintMissHitResult;
import com.ldtteam.structurize.util.WorldRenderMacros;
import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.ldtteam.structurize.api.util.constant.Constants.RENDER_PLACEHOLDERS;

/** Fabric model previews with separately cached geometry, entities and block entities. */
public class BlueprintRenderer implements AutoCloseable
{
    private static final Logger LOGGER = LogManager.getLogger();
    private final BlueprintBlockAccess blockAccess;
    private final PreviewGeometry geometry = new PreviewGeometry();
    private List<Entity> entities = List.of();
    private List<BlockEntity> tileEntities = List.of();
    private Rotation rotation;
    private Mirror mirror;
    private boolean placeholders;
    private BlockPos preparedAt;
    private boolean followsTerrain;
    long lastDraw;

    public static BlueprintRenderer buildRendererForBlueprint(final Blueprint blueprint)
    {
        return new BlueprintRenderer(new BlueprintBlockAccess(blueprint));
    }

    private BlueprintRenderer(final BlueprintBlockAccess blockAccess)
    {
        this.blockAccess = blockAccess;
    }

    public void updateBlueprint(final BlueprintPreviewData previewData)
    {
        final Blueprint blueprint = previewData == null ? null : previewData.getBlueprint();
        if (blueprint != null && blockAccess.getBlueprint() != blueprint)
        {
            close();
            blockAccess.setBlueprint(blueprint);
        }
    }

    long bytes()
    {
        return geometry.bytes();
    }

    private void init(final BlockPos anchorPos, final boolean showPlaceholders)
    {
        close();
        final Blueprint blueprint = blockAccess.getBlueprint();
        final Minecraft mc = Minecraft.getInstance();
        final var server = SharedConstants.IS_RUNNING_IN_IDE ? mc.getSingleplayerServer() : null;
        final Level serverLevel = server == null ? null : server.getLevel(mc.level.dimension());
        final BlockState fluid = BlockUtils.getFluidForDimension(serverLevel == null ? mc.level : serverLevel);
        placeholders = showPlaceholders;
        followsTerrain = false;
        rotation = blueprint.getRotation();
        mirror = blueprint.getMirror();
        entities = BlueprintUtils.instantiateEntities(blueprint, blockAccess);
        final List<BlockEntity> source = BlueprintUtils.instantiateTileEntities(blueprint, blockAccess, new HashMap<>());
        final Map<BlockPos, BlockState> replacements = new HashMap<>();
        final List<BlockEntity> prepared = new ArrayList<>(source.size());
        for (final BlockEntity tile : source)
        {
            if (!placeholders && tile instanceof BlockEntityTagSubstitution tag)
            {
                final var replacement = tag.getReplacement();
                if (replacement.isEmpty()) continue;
                replacements.put(tile.getBlockPos(), replacement.getBlockState());
                final BlockEntity replaced = replacement.createBlockEntity(tile.getBlockPos());
                if (replaced != null)
                {
                    replaced.setLevel(blockAccess);
                    prepared.add(replaced);
                }
            }
            else prepared.add(tile);
        }
        tileEntities = prepared;
        blockAccess.setPreviewBlockEntities(tileEntities);

        final var builder = geometry.new Builder();
        final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int y = 0; y < blueprint.getSizeY(); y++)
        {
            for (int z = 0; z < blueprint.getSizeZ(); z++)
            {
                for (int x = 0; x < blueprint.getSizeX(); x++)
                {
                    BlockState state = blueprint.getBlockState(cursor.set(x, y, z));
                    if (state.isAir()) continue;
                    if (!placeholders)
                    {
                        if (state.is(ModBlocks.blockSubstitution.get())) continue;
                        if (state.is(ModBlocks.blockTagSubstitution.get()))
                        {
                            state = replacements.getOrDefault(cursor, Blocks.AIR.defaultBlockState());
                        }
                        if (state.is(ModBlocks.blockFluidSubstitution.get())) state = fluid;
                        if (state.is(ModBlocks.blockSolidSubstitution.get()))
                        {
                            followsTerrain = true;
                            if (serverLevel != null)
                            {
                                final BlockState terrain = BlockUtils.getWorldgenBlock(serverLevel, anchorPos.offset(cursor),
                                  blueprint.getRawBlockStateFunction().compose(value -> value.subtract(anchorPos)));
                                if (terrain != null) state = terrain;
                            }
                        }
                    }
                    if (state.getRenderShape() == RenderShape.MODEL)
                    {
                        builder.add(blockAccess, state, cursor.immutable());
                    }
                }
            }
        }
        builder.upload();
        preparedAt = anchorPos;
    }

    public void draw(final BlueprintPreviewData previewData, final BlockPos pos, final WorldRenderContext context)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || pos == null || context.matrixStack() == null) return;
        updateBlueprint(previewData);
        final Blueprint blueprint = blockAccess.getBlueprint();
        if (blueprint == null) return;
        final BlockPos anchor = pos.subtract(blueprint.getPrimaryBlockOffset());
        final var frustum = context.frustum();
        if (frustum != null && !frustum.isVisible(new AABB(anchor.getX(), anchor.getY(), anchor.getZ(),
              anchor.getX() + blueprint.getSizeX(), anchor.getY() + blueprint.getSizeY(), anchor.getZ() + blueprint.getSizeZ()))) return;

        blockAccess.setWorldPos(anchor);
        final boolean showPlaceholders = Boolean.TRUE.equals(BlueprintRenderSettings.instance.renderSettings.get(RENDER_PLACEHOLDERS));
        if (previewData.shouldRefresh() || preparedAt == null || rotation != blueprint.getRotation() || mirror != blueprint.getMirror()
          || placeholders != showPlaceholders || (followsTerrain && !anchor.equals(preparedAt)))
        {
            init(anchor, showPlaceholders);
        }

        final PoseStack poses = context.matrixStack();
        final MultiBufferSource buffers = context.consumers() == null ? WorldRenderMacros.getBufferSource() : context.consumers();
        final Vec3 camera = context.camera().getPosition();
        poses.pushPose();
        try
        {
            poses.translate(anchor.getX() - camera.x(), anchor.getY() - camera.y(), anchor.getZ() - camera.z());
            geometry.draw(blockAccess, poses, buffers);
            if (!entities.isEmpty()) drawEntities(mc, context, anchor, poses, buffers);
            if (!tileEntities.isEmpty()) drawBlockEntities(mc, context, anchor, poses, buffers);
        }
        finally
        {
            poses.popPose();
        }
    }

    private void drawEntities(final Minecraft mc, final WorldRenderContext context, final BlockPos anchor,
                              final PoseStack poses, final MultiBufferSource buffers)
    {
        final var dispatcher = mc.getEntityRenderDispatcher();
        dispatcher.prepare(blockAccess, context.camera(), mc.crosshairPickEntity);
        try
        {
            for (final Entity entity : entities)
            {
                if (context.frustum() != null && !context.frustum().isVisible(entity.getBoundingBox().move(anchor))) continue;
                try
                {
                    dispatcher.render(entity, entity.getX(), entity.getY(), entity.getZ(), entity.getYRot(), context.tickDelta(),
                      poses, buffers, LightTexture.FULL_BRIGHT);
                }
                catch (final ClassCastException exception)
                {
                    LOGGER.debug("Skipping entity that cannot be preview-rendered", exception);
                }
            }
        }
        finally
        {
            dispatcher.prepare(mc.level, context.camera(), mc.crosshairPickEntity);
        }
    }

    private void drawBlockEntities(final Minecraft mc, final WorldRenderContext context, final BlockPos anchor,
                                   final PoseStack poses, final MultiBufferSource buffers)
    {
        final var dispatcher = mc.getBlockEntityRenderDispatcher();
        dispatcher.prepare(blockAccess, context.camera(), BlueprintMissHitResult.MISS);
        try
        {
            for (final BlockEntity tile : tileEntities)
            {
                final BlockPos pos = tile.getBlockPos();
                if (context.frustum() != null && !context.frustum().isVisible(new AABB(pos).move(anchor))) continue;
                poses.pushPose();
                try
                {
                    poses.translate(pos.getX(), pos.getY(), pos.getZ());
                    dispatcher.render(tile, context.tickDelta(), poses, buffers);
                }
                finally
                {
                    poses.popPose();
                }
            }
        }
        finally
        {
            dispatcher.prepare(mc.level, context.camera(), mc.hitResult);
        }
    }

    @Override
    public void close()
    {
        preparedAt = null;
        geometry.close();
        entities = List.of();
        tileEntities = List.of();
        blockAccess.setPreviewBlockEntities(tileEntities);
    }
}
