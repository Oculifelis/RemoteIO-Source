package com.oculifelis.remoteio;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/** Grants the advancements that no vanilla trigger can see. */
public final class RemoteIOAdvancements {
    public static final String CROSS_DIMENSION = "cross_dimension_link";

    /** Awards every criterion of remoteio:&lt;path&gt;; quiet when the advancement is missing (removed by a datapack). */
    public static void award(Player player, String path) {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        AdvancementHolder holder = serverPlayer.level().getServer().getAdvancements()
                .get(ResourceLocation.fromNamespaceAndPath(RemoteIO.MOD_ID, path));
        if (holder == null) {
            return;
        }
        for (String criterion : holder.value().criteria().keySet()) {
            serverPlayer.getAdvancements().award(holder, criterion);
        }
    }

    private RemoteIOAdvancements() {
    }
}
