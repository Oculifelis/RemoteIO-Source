package com.oculifelis.remoteio;

import com.oculifelis.remoteio.block.RemoteInventoryBlockEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Refreshes Remote Inventories when their player logs in or out, dies, respawns, changes dimension or game mode.
 * The handlers already check the player on every access; this only updates the look and neighbour caches, one tick
 * later so the player list has settled.
 */
public final class RemoteInventoryEvents {
    private static final Set<UUID> PENDING = ConcurrentHashMap.newKeySet();

    public static void init() {
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> mark(e.getEntity()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> mark(e.getEntity()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerRespawnEvent e) -> mark(e.getEntity()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangedDimensionEvent e) -> mark(e.getEntity()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangeGameModeEvent e) -> mark(e.getEntity()));
        NeoForge.EVENT_BUS.addListener((LivingDeathEvent e) -> {
            if (e.getEntity() instanceof Player player) {
                mark(player);
            }
        });
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> {
            if (PENDING.isEmpty()) {
                return;
            }
            for (UUID id : Set.copyOf(PENDING)) {
                PENDING.remove(id);
                RemoteInventoryBlockEntity.refreshFor(id);
            }
        });
    }

    private static void mark(Player player) {
        if (!player.level().isClientSide()) {
            PENDING.add(player.getUUID());
        }
    }

    private RemoteInventoryEvents() {
    }
}
