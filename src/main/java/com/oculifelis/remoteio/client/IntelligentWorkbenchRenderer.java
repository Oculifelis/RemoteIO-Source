package com.oculifelis.remoteio.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.oculifelis.remoteio.block.IntelligentWorkbenchBlockEntity;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/** Draws the nine stored grid items small and flat on top of the Intelligent Workbench. */
public class IntelligentWorkbenchRenderer implements BlockEntityRenderer<IntelligentWorkbenchBlockEntity> {
    private static final float CELL = 0.25F;
    private static final float SCALE = 0.2F;
    private final ItemRenderer itemRenderer;

    public IntelligentWorkbenchRenderer(BlockEntityRendererProvider.Context context) {
        this.itemRenderer = context.getItemRenderer();
    }

    @Override
    public void render(IntelligentWorkbenchBlockEntity blockEntity, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffers, int packedLight, int packedOverlay) {
        int seed = (int) blockEntity.getBlockPos().asLong();
        int light = blockEntity.getLevel() != null
                ? LevelRenderer.getLightColor(blockEntity.getLevel(), blockEntity.getBlockPos().above())
                : packedLight;
        for (int slot = 0; slot < IntelligentWorkbenchBlockEntity.GRID_SIZE; slot++) {
            ItemStack stack = blockEntity.getGridItem(slot);
            if (stack.isEmpty()) {
                continue;
            }
            int column = slot % 3;
            int row = slot / 3;
            poseStack.pushPose();
            poseStack.translate(0.25F + column * CELL, 1.005F, 0.25F + row * CELL);
            poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
            poseStack.scale(SCALE, SCALE, SCALE);
            itemRenderer.renderStatic(stack, ItemDisplayContext.FIXED, light, OverlayTexture.NO_OVERLAY,
                    poseStack, buffers, blockEntity.getLevel(), seed + slot);
            poseStack.popPose();
        }
    }
}
