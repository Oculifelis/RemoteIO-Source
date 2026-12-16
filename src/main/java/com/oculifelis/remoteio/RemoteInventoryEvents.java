package com.oculifelis.remoteio;

import com.oculifelis.remoteio.block.RemoteInventoryBlockEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;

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
        MinecraftForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> mark(e.getEntity()));
        MinecraftForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> mark(e.getEntity()));
        MinecraftForge.EVENT_BUS.addListener((PlayerEvent.PlayerRespawnEvent e) -> mark(e.getEntity()));
        MinecraftForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangedDimensionEvent e) -> mark(e.getEntity()));
        MinecraftForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangeGameModeEvent e) -> mark(e.getEntity()));
        MinecraftForge.EVENT_BUS.addListener((LivingDeathEvent e) -> {
            if (e.getEntity() instanceof Player player) {
                mark(player);
            }
        });
        MinecraftForge.EVENT_BUS.addListener((TickEvent.ServerTickEvent e) -> {
            if (e.phase != TickEvent.Phase.END || PENDING.isEmpty()) {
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
