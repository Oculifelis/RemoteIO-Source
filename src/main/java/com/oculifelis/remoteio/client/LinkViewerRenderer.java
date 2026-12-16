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
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
import java.util.ArrayList;
import java.util.List;
import org.joml.Matrix4f;
import org.jetbrains.annotations.Nullable;

/**
 * Link viewer: while the IO Tool is held, nearby Remote Interfaces show a thin line to their target and an outline
 * around it. A bound Location Chip outlines its stored block and links any interface bound to that block.
 */
@EventBusSubscriber(modid = RemoteIO.MOD_ID, value = Dist.CLIENT)
public final class LinkViewerRenderer {
    private static final double VIEW_RANGE = 64.0;
    private static final int COLOR = 0xE04FD8E8;
    private static final float WIDTH = 2.0F;

    @SubscribeEvent
    public static void render(SubmitCustomGeometryEvent event) {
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

        List<Vec3[]> segments = new ArrayList<>();
        if (chipTarget != null) {
            box(segments, chipTarget);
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
            segments.add(new Vec3[] {Vec3.atCenterOf(from), Vec3.atCenterOf(target.pos())});
            if (tool && !target.pos().equals(chipTarget)) {
                box(segments, target.pos());
            }
        }
        if (segments.isEmpty()) {
            return;
        }

        Vec3 camera = event.getLevelRenderState().cameraRenderState.pos;
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(-camera.x, -camera.y, -camera.z);
        event.getSubmitNodeCollector().submitCustomGeometry(pose, RenderTypes.lines(), (last, lines) -> {
            Matrix4f matrix = last.pose();
            for (Vec3[] segment : segments) {
                line(matrix, last, lines, segment[0], segment[1]);
            }
        });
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
        out.addVertex(matrix, (float) a.x, (float) a.y, (float) a.z).setColor(COLOR).setNormal(pose, nx, ny, nz)
                .setLineWidth(WIDTH);
        out.addVertex(matrix, (float) b.x, (float) b.y, (float) b.z).setColor(COLOR).setNormal(pose, nx, ny, nz)
                .setLineWidth(WIDTH);
    }

    private static void box(List<Vec3[]> out, BlockPos pos) {
        double e = 0.002;
        double x0 = pos.getX() - e, y0 = pos.getY() - e, z0 = pos.getZ() - e;
        double x1 = pos.getX() + 1 + e, y1 = pos.getY() + 1 + e, z1 = pos.getZ() + 1 + e;
        Vec3[] c = {
                new Vec3(x0, y0, z0), new Vec3(x1, y0, z0), new Vec3(x1, y0, z1), new Vec3(x0, y0, z1),
                new Vec3(x0, y1, z0), new Vec3(x1, y1, z0), new Vec3(x1, y1, z1), new Vec3(x0, y1, z1)};
        int[][] edges = {{0, 1}, {1, 2}, {2, 3}, {3, 0}, {4, 5}, {5, 6}, {6, 7}, {7, 4}, {0, 4}, {1, 5}, {2, 6}, {3, 7}};
        for (int[] edge : edges) {
            out.add(new Vec3[] {c[edge[0]], c[edge[1]]});
        }
    }

    private LinkViewerRenderer() {
    }
}
