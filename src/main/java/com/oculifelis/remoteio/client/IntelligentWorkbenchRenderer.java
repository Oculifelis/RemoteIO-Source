package com.oculifelis.remoteio.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.oculifelis.remoteio.block.IntelligentWorkbenchBlockEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Draws the nine stored grid items small and flat on top of the Intelligent Workbench. */
public class IntelligentWorkbenchRenderer
        implements BlockEntityRenderer<IntelligentWorkbenchBlockEntity, IntelligentWorkbenchRenderer.State> {
    private static final float CELL = 0.25F;
    private static final float SCALE = 0.2F;
    private final ItemModelResolver itemModelResolver;

    public IntelligentWorkbenchRenderer(BlockEntityRendererProvider.Context context) {
        this.itemModelResolver = context.itemModelResolver();
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(IntelligentWorkbenchBlockEntity blockEntity, State state, float partialTicks,
                                   Vec3 cameraPosition, ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(blockEntity, state, partialTicks, cameraPosition, breakProgress);
        int seed = (int) blockEntity.getBlockPos().asLong();
        state.any = false;
        for (int slot = 0; slot < IntelligentWorkbenchBlockEntity.GRID_SIZE; slot++) {
            ItemStack stack = blockEntity.getGridItem(slot);
            ItemStackRenderState itemState = state.items[slot];
            if (stack.isEmpty()) {
                itemState.clear();
            } else {
                itemModelResolver.updateForTopItem(itemState, stack, ItemDisplayContext.FIXED, blockEntity.getLevel(), null, seed + slot);
                state.any = true;
            }
        }
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        if (!state.any) {
            return;
        }
        for (int slot = 0; slot < IntelligentWorkbenchBlockEntity.GRID_SIZE; slot++) {
            ItemStackRenderState itemState = state.items[slot];
            if (itemState.isEmpty()) {
                continue;
            }
            int column = slot % 3;
            int row = slot / 3;
            poseStack.pushPose();
            poseStack.translate(0.25F + column * CELL, 1.005F, 0.25F + row * CELL);
            poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
            poseStack.scale(SCALE, SCALE, SCALE);
            itemState.submit(poseStack, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
            poseStack.popPose();
        }
    }

    /** Render state holding one item state per grid slot. */
    public static class State extends BlockEntityRenderState {
        final ItemStackRenderState[] items = new ItemStackRenderState[IntelligentWorkbenchBlockEntity.GRID_SIZE];
        boolean any;

        State() {
            for (int i = 0; i < items.length; i++) {
                items[i] = new ItemStackRenderState();
            }
        }
    }
}
