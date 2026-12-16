package com.oculifelis.remoteio;

import com.fundamentum.event.FEvents;
import com.fundamentum.port.FId;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * Fundamentum events RemoteIO posts. Scripts (KubeJS through FundamentumEvents.event) and Fundamentum event rules in
 * data hear them by id. Remote access and Remote Accessor use can be cancelled.
 */
public final class RemoteIOEvents {
    /** A Location Chip bound a Remote Interface to a target. */
    public record InterfaceBound(Player player, ServerLevel level, BlockPos pos, String targetDimension, BlockPos targetPos) { }

    /** A player is about to use a far block through a Remote Access Upgrade. Cancel to stop the use. */
    public record RemoteAccess(Player player, ServerLevel level, BlockPos pos, String targetDimension, BlockPos targetPos) { }

    /** A player is about to use a far block through a Remote Accessor. Cancel to stop the use. */
    public record AccessorUsed(Player player, ServerLevel level, String targetDimension, BlockPos targetPos) { }

    /** A player put a chip into a Remote Interface. */
    public record ChipInstalled(Player player, ServerLevel level, BlockPos pos, ItemStack chip, String capability) { }

    private static boolean registered;

    public static synchronized void init() {
        if (registered) {
            return;
        }
        registered = true;
        FEvents.register(FId.of(RemoteIO.MOD_ID, "interface_bound"), InterfaceBound.class, false);
        FEvents.register(FId.of(RemoteIO.MOD_ID, "remote_access"), RemoteAccess.class, true);
        FEvents.register(FId.of(RemoteIO.MOD_ID, "accessor_used"), AccessorUsed.class, true);
        FEvents.register(FId.of(RemoteIO.MOD_ID, "chip_installed"), ChipInstalled.class, false);
    }

    /** Posts the event on the server. Returns true when a listener cancelled it. */
    public static boolean post(Record event) {
        init();
        return FEvents.post(event);
    }

    private RemoteIOEvents() {
    }
}
