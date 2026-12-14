package com.oculifelis.remoteio.mixin;

import com.oculifelis.remoteio.RemoteAccessSessions;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Allows vanilla container reach checks to pass for a player's active remotely-opened block menu. */
@Mixin(Player.class)
public abstract class PlayerRemoteReachMixin {
    @Inject(method = "isWithinBlockInteractionRange(Lnet/minecraft/core/BlockPos;D)Z", at = @At("HEAD"), cancellable = true)
    private void remoteio$allowRemoteContainerReach(BlockPos pos, double buffer, CallbackInfoReturnable<Boolean> cir) {
        Player self = (Player) (Object) this;
        if (RemoteAccessSessions.allowsRemoteReach(self, pos)) {
            cir.setReturnValue(true);
        }
    }
}
