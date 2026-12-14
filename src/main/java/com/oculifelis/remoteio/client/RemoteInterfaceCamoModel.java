package com.oculifelis.remoteio.client;

import com.oculifelis.remoteio.RemoteIORegistry;
import com.oculifelis.remoteio.block.RemoteInterfaceBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.common.util.TriState;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Chunk-mesh model for the Remote Interface: delegates geometry, particles and render types
 * to the active camouflage block state (stored in {@link RemoteInterfaceBlockEntity#CAMO_PROPERTY}),
 * giving proper world lighting, biome tinting and non-full block shapes without z-fighting.
 */
public class RemoteInterfaceCamoModel extends BakedModelWrapper<BakedModel> {
    public RemoteInterfaceCamoModel(BakedModel base) {
        super(base);
    }

    @Nullable
    private static BlockState camoOf(ModelData data) {
        BlockState camo = data.get(RemoteInterfaceBlockEntity.CAMO_PROPERTY);
        if (camo == null || camo.isAir() || camo.is(RemoteIORegistry.REMOTE_INTERFACE.get())) {
            return null;
        }
        return camo;
    }

    private static BakedModel camoModel(BlockState camo) {
        return Minecraft.getInstance().getBlockRenderer().getBlockModel(camo);
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand,
                                    ModelData extraData, @Nullable RenderType renderType) {
        BlockState camo = camoOf(extraData);
        if (camo != null) {
            BakedModel model = camoModel(camo);
            if (renderType == null || model.getRenderTypes(camo, rand, ModelData.EMPTY).contains(renderType)) {
                return model.getQuads(camo, side, rand, ModelData.EMPTY, renderType);
            }
            return List.of();
        }
        return super.getQuads(state, side, rand, extraData, renderType);
    }

    @Override
    public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource rand, ModelData data) {
        BlockState camo = camoOf(data);
        if (camo != null) {
            return camoModel(camo).getRenderTypes(camo, rand, ModelData.EMPTY);
        }
        return super.getRenderTypes(state, rand, data);
    }

    @Override
    public TextureAtlasSprite getParticleIcon(ModelData data) {
        BlockState camo = camoOf(data);
        if (camo != null) {
            return camoModel(camo).getParticleIcon(ModelData.EMPTY);
        }
        return super.getParticleIcon(data);
    }

    @Override
    public TriState useAmbientOcclusion(BlockState state, ModelData data, RenderType renderType) {
        BlockState camo = camoOf(data);
        if (camo != null) {
            return camoModel(camo).useAmbientOcclusion(camo, ModelData.EMPTY, renderType);
        }
        return super.useAmbientOcclusion(state, data, renderType);
    }
}
