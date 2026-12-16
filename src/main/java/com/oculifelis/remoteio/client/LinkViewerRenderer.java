package com.oculifelis.remoteio.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.oculifelis.remoteio.RemoteIO;
import com.oculifelis.remoteio.RemoteIORegistry;
import com.oculifelis.remoteio.block.RemoteInterfaceBlockEntity;
import com.oculifelis.remoteio.data.BoundLocation;
import com.oculifelis.remoteio.item.LocationChipItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.jetbrains.annotations.Nullable;

/**
 * Link viewer: while the IO Tool is held, nearby Remote Interfaces show a thin line to their target and an outline
 * around it. A bound Location Chip outlines its stored block and links any interface bound to that block.
 */
@Mod.EventBusSubscriber(modid = RemoteIO.MOD_ID, value = Dist.CLIENT)
public final class LinkViewerRenderer {
    private static final double VIEW_RANGE = 64.0;
    private static final int COLOR = 0xE04FD8E8;

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        ClientLevel level = minecraft.level;
        if (player == null || level == null) {
            return;
        }
        boolean tool = holding(player, true) != null;
        ItemStack chip = holding(player, false);
        BlockPos chipTarget = null;
        if (chip != null) {
            BoundLocation location = LocationChipItem.getLocation(chip);
            if (location != null && location.dimension().equals(level.dimension())) {
                chipTarget = location.pos();
            }
        }
        if (!tool && chipTarget == null) {
            return;
        }

        Vec3 camera = minecraft.gameRenderer.getMainCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(-camera.x, -camera.y, -camera.z);
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        VertexConsumer lines = buffers.getBuffer(RenderType.lines());
        Matrix4f matrix = pose.last().pose();
        PoseStack.Pose last = pose.last();

        if (chipTarget != null) {
            box(matrix, last, lines, chipTarget);
        }
        double rangeSq = VIEW_RANGE * VIEW_RANGE;
        for (RemoteInterfaceBlockEntity iface : RemoteInterfaceBlockEntity.clientInterfaces()) {
            if (iface.isRemoved() || iface.getLevel() != level) {
                continue;
            }
            BoundLocation target = iface.target();
            if (target == null || !target.dimension().equals(level.dimension())) {
                continue;
            }
            BlockPos from = iface.getBlockPos();
            if (from.distToCenterSqr(player.position()) > rangeSq) {
                continue;
            }
            if (!tool && !target.pos().equals(chipTarget)) {
                continue;
            }
            line(matrix, last, lines, Vec3.atCenterOf(from), Vec3.atCenterOf(target.pos()));
            if (tool && !target.pos().equals(chipTarget)) {
                box(matrix, last, lines, target.pos());
            }
        }
        buffers.endBatch(RenderType.lines());
        pose.popPose();
    }

    @Nullable
    private static ItemStack holding(LocalPlayer player, boolean tool) {
        for (ItemStack stack : new ItemStack[] {player.getMainHandItem(), player.getOffhandItem()}) {
            if (tool ? stack.is(RemoteIORegistry.IO_TOOL.get()) : stack.is(RemoteIORegistry.LOCATION_CHIP.get())) {
                return stack;
            }
        }
        return null;
    }

    private static void line(Matrix4f matrix, PoseStack.Pose pose, VertexConsumer out, Vec3 a, Vec3 b) {
        Vec3 normal = b.subtract(a);
        if (normal.lengthSqr() < 1.0E-6) {
            return;
        }
        normal = normal.normalize();
        float nx = (float) normal.x, ny = (float) normal.y, nz = (float) normal.z;
        int alpha = COLOR >>> 24, red = (COLOR >> 16) & 0xFF, green = (COLOR >> 8) & 0xFF, blue = COLOR & 0xFF;
        out.vertex(matrix, (float) a.x, (float) a.y, (float) a.z).color(red, green, blue, alpha)
                .normal(pose.normal(), nx, ny, nz).endVertex();
        out.vertex(matrix, (float) b.x, (float) b.y, (float) b.z).color(red, green, blue, alpha)
                .normal(pose.normal(), nx, ny, nz).endVertex();
    }

    private static void box(Matrix4f matrix, PoseStack.Pose pose, VertexConsumer out, BlockPos pos) {
        double e = 0.002;
        double x0 = pos.getX() - e, y0 = pos.getY() - e, z0 = pos.getZ() - e;
        double x1 = pos.getX() + 1 + e, y1 = pos.getY() + 1 + e, z1 = pos.getZ() + 1 + e;
        Vec3[] c = {
                new Vec3(x0, y0, z0), new Vec3(x1, y0, z0), new Vec3(x1, y0, z1), new Vec3(x0, y0, z1),
                new Vec3(x0, y1, z0), new Vec3(x1, y1, z0), new Vec3(x1, y1, z1), new Vec3(x0, y1, z1)};
        int[][] edges = {{0, 1}, {1, 2}, {2, 3}, {3, 0}, {4, 5}, {5, 6}, {6, 7}, {7, 4}, {0, 4}, {1, 5}, {2, 6}, {3, 7}};
        for (int[] edge : edges) {
            line(matrix, pose, out, c[edge[0]], c[edge[1]]);
        }
    }

    private LinkViewerRenderer() {
    }
}
