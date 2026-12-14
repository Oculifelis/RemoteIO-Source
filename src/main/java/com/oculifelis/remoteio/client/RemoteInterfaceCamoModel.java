package com.oculifelis.remoteio.client;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.oculifelis.remoteio.RemoteIORegistry;
import com.oculifelis.remoteio.block.RemoteInterfaceBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.block.dispatch.SingleVariant;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ResolvableModel;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.DynamicBlockStateModel;
import net.neoforged.neoforge.client.model.block.CustomUnbakedBlockStateModel;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Dynamic chunk-mesh model for the Remote Interface: delegates geometry, particles and material flags
 * to the active camouflage block state (stored in {@link RemoteInterfaceBlockEntity#CAMO_PROPERTY}),
 * giving proper world lighting, biome tinting and non-full block shapes without z-fighting.
 */
public class RemoteInterfaceCamoModel implements DynamicBlockStateModel {
    private final BlockStateModel base;

    public RemoteInterfaceCamoModel(BlockStateModel base) {
        this.base = base;
    }

    @Nullable
    private static BlockState camoOf(BlockAndTintGetter level, BlockPos pos) {
        BlockState camo = level.getModelData(pos).get(RemoteInterfaceBlockEntity.CAMO_PROPERTY);
        if (camo == null || camo.isAir() || camo.is(RemoteIORegistry.REMOTE_INTERFACE.get())) {
            return null;
        }
        return camo;
    }

    private static BlockStateModel camoModel(BlockState camo) {
        return Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(camo);
    }

    @Override
    public @Nullable Object createGeometryKey(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random) {
        BlockState camo = camoOf(level, pos);
        if (camo != null) {
            Object key = camoModel(camo).createGeometryKey(level, pos, camo, random);
            return key != null ? key : camo;
        }
        return base.createGeometryKey(level, pos, state, random);
    }

    @Override
    public void collectParts(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random,
                             List<BlockStateModelPart> parts) {
        BlockState camo = camoOf(level, pos);
        if (camo != null) {
            int before = parts.size();
            camoModel(camo).collectParts(level, pos, camo, random, parts);
            if (parts.size() > before) {
                return;
            }
        }
        base.collectParts(level, pos, state, random, parts);
    }

    @Override
    public Material.Baked particleMaterial() {
        return base.particleMaterial();
    }

    @Override
    public Material.Baked particleMaterial(BlockAndTintGetter level, BlockPos pos, BlockState state) {
        BlockState camo = camoOf(level, pos);
        if (camo != null) {
            return camoModel(camo).particleMaterial(level, pos, camo);
        }
        return base.particleMaterial(level, pos, state);
    }

    @BakedQuad.MaterialFlags
    @Override
    public int materialFlags() {
        return base.materialFlags();
    }

    @BakedQuad.MaterialFlags
    @Override
    public int materialFlags(BlockAndTintGetter level, BlockPos pos, BlockState state) {
        BlockState camo = camoOf(level, pos);
        if (camo != null) {
            return camoModel(camo).materialFlags(level, pos, camo);
        }
        return base.materialFlags(level, pos, state);
    }

    public record Unbaked(SingleVariant.Unbaked base) implements CustomUnbakedBlockStateModel {
        public static final MapCodec<Unbaked> CODEC = RecordCodecBuilder.mapCodec(inst -> inst.group(
                SingleVariant.Unbaked.CODEC.fieldOf("base").forGetter(Unbaked::base)
        ).apply(inst, Unbaked::new));

        @Override
        public MapCodec<? extends CustomUnbakedBlockStateModel> codec() {
            return CODEC;
        }

        @Override
        public BlockStateModel bake(ModelBaker baker) {
            return new RemoteInterfaceCamoModel(base.bake(baker));
        }

        @Override
        public void resolveDependencies(ResolvableModel.Resolver resolver) {
            base.resolveDependencies(resolver);
        }
    }
}
