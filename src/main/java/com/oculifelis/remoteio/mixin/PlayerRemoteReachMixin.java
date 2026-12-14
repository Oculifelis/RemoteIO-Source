package com.oculifelis.remoteio.mixin;

import com.oculifelis.remoteio.RemoteAccessSessions;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Allows vanilla container reach checks to pass for a player's active remotely-opened block menu.
 * Container menus check the distance from the player to the block centre, so only block-centre
 * distance queries from players are looked at.
 */
@Mixin(Entity.class)
public abstract class PlayerRemoteReachMixin {
    @Inject(method = "distanceToSqr(DDD)D", at = @At("HEAD"), cancellable = true)
    private void remoteio$allowRemoteContainerReach(double x, double y, double z, CallbackInfoReturnable<Double> cir) {
        if (!((Object) this instanceof Player player) || !isBlockCentre(x) || !isBlockCentre(y) || !isBlockCentre(z)) {
            return;
        }
        if (RemoteAccessSessions.allowsRemoteReach(player, BlockPos.containing(x, y, z))) {
            cir.setReturnValue(0.0D);
        }
    }

    private static boolean isBlockCentre(double v) {
        return v - Math.floor(v) == 0.5D;
    }
}
