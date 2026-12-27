package com.minecolonies.fabric.client;

import com.minecolonies.api.blocks.AbstractBlockMinecoloniesRack;
import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.blocks.types.RackType;
import com.minecolonies.api.tileentities.TileEntityRack;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelModifier;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientBlockEntityEvents;
import net.fabricmc.fabric.api.renderer.v1.RendererAccess;
import net.fabricmc.fabric.api.renderer.v1.material.BlendMode;
import net.fabricmc.fabric.api.renderer.v1.material.RenderMaterial;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.renderer.v1.model.ForwardingBakedModel;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/** Fabric equivalent of the materially_textured loader on MineColonies' weighted rack models. */
public final class RackBakedModel extends ForwardingBakedModel
{
    private static final Direction[] FACES = Direction.values();
    private final Map<Block, Material> materials;

    private record Material(TextureAtlasSprite sprite, RenderMaterial layer) {}

    private RackBakedModel(final BakedModel model, final Map<Block, Material> materials)
    {
        this.wrapped = model;
        this.materials = materials;
    }

    public static void register()
    {
        ClientBlockEntityEvents.BLOCK_ENTITY_LOAD.register((tile, level) -> {
            if (tile instanceof TileEntityRack rack && tile.getBlockState().is(ModBlocks.blockRack)) rack.refreshClientRack();
        });
        ModelLoadingPlugin.register(context -> {
            // Resource reloads replace the atlas. This cache lives exactly as long as the models.
            final Map<Block, Material> materials = new ConcurrentHashMap<>();
            final ResourceLocation rack = BuiltInRegistries.BLOCK.getKey(ModBlocks.blockRack);
            context.modifyModelAfterBake().register(ModelModifier.WRAP_PHASE, (model, bake) -> {
                if (model != null && bake.id() instanceof ModelResourceLocation id
                    && id.getNamespace().equals(rack.getNamespace()) && id.getPath().equals(rack.getPath())
                    && !id.getVariant().equals("inventory") && !(model instanceof RackBakedModel))
                {
                    return new RackBakedModel(model, materials);
                }
                return model;
            });
        });
    }

    @Override
    public boolean isVanillaAdapter()
    {
        return false;
    }

    @Override
    public void emitBlockQuads(final BlockAndTintGetter level, final BlockState state, final BlockPos pos,
      final Supplier<RandomSource> random, final RenderContext context)
    {
        final RackType type = state.getValue(AbstractBlockMinecoloniesRack.VARIANT);
        final Map<ResourceLocation, Block> contents = (type == RackType.FULL || type == RackType.FULLDOUBLE)
          && level.getBlockEntity(pos) instanceof TileEntityRack rack
          ? rack.getTextureData().getTexturedComponents() : Map.of();

        // A blueprint supplies its own RenderContext. Indigo's default implementation
        // of emitBlockQuads casts that context to its private world renderer. Encode
        // vanilla faces here even for empty racks and previews without a block entity.
        if (contents.isEmpty() && !wrapped.isVanillaAdapter())
        {
            super.emitBlockQuads(level, state, pos, random, context);
            return;
        }
        final var renderer = RendererAccess.INSTANCE.getRenderer();
        if (renderer == null)
        {
            context.bakedModelConsumer().accept(wrapped, state);
            return;
        }
        final RenderMaterial standard = renderer.materialById(RenderMaterial.MATERIAL_STANDARD);
        final QuadEmitter emitter = context.getEmitter();
        for (final Direction face : FACES)
        {
            emit(wrapped.getQuads(state, face, random.get()), face, contents, emitter, standard);
        }
        emit(wrapped.getQuads(state, null, random.get()), null, contents, emitter, standard);
    }

    private void emit(final List<BakedQuad> quads, final Direction face, final Map<ResourceLocation, Block> contents, final QuadEmitter emitter, final RenderMaterial standard)
    {
        if (contents.isEmpty())
        {
            for (int i = 0; i < quads.size(); ++i)
            {
                emitter.fromVanilla(quads.get(i), standard, face).emit();
            }
            return;
        }
        for (int i = 0; i < quads.size(); ++i)
        {
            final BakedQuad quad = quads.get(i);
            final TextureAtlasSprite source = quad.getSprite();
            final Block block = contents.get(source.contents().name());
            if (block == Blocks.AIR) continue;
            if (block == null)
            {
                emitter.fromVanilla(quad, standard, face).emit();
                continue;
            }
            final Material material = materials.computeIfAbsent(block, RackBakedModel::material);
            emitter.fromVanilla(quad, material.layer(), face);
            final TextureAtlasSprite target = material.sprite();
            final float width = source.getU1() - source.getU0();
            final float height = source.getV1() - source.getV0();
            if (target != source && width != 0 && height != 0)
            {
                // Remap the emitter's private copy. Avoid a cloned vertex array and a new
                // BakedQuad per face, and leave the shared baked geometry untouched.
                final float u = (target.getU1() - target.getU0()) / width;
                final float v = (target.getV1() - target.getV0()) / height;
                for (int vertex = 0; vertex < 4; ++vertex)
                {
                    emitter.uv(vertex, target.getU0() + (emitter.u(vertex) - source.getU0()) * u,
                        target.getV0() + (emitter.v(vertex) - source.getV0()) * v);
                }
            }
            emitter.emit();
        }
    }

    private static Material material(final Block block)
    {
        final BlockState state = block.defaultBlockState();
        final BakedModel model = Minecraft.getInstance().getBlockRenderer().getBlockModel(state);
        final BlendMode mode = BlendMode.fromRenderLayer(ItemBlockRenderTypes.getChunkRenderType(state));
        final RenderMaterial layer = RendererAccess.INSTANCE.getRenderer().materialFinder().blendMode(mode).find();
        final RandomSource random = RandomSource.create(42L);
        for (final Direction face : FACES)
        {
            final var quads = model.getQuads(state, face, random);
            if (!quads.isEmpty()) return new Material(quads.get(0).getSprite(), layer);
        }
        final var general = model.getQuads(state, null, random);
        return new Material(general.isEmpty() ? model.getParticleIcon() : general.get(0).getSprite(), layer);
    }
}
