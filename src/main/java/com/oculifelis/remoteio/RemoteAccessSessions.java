package com.oculifelis.remoteio;

import com.oculifelis.remoteio.block.RemoteInterfaceBlockEntity;
import com.oculifelis.remoteio.data.BoundLocation;
import com.oculifelis.remoteio.data.ChipDefinition;
import com.oculifelis.remoteio.data.RemoteIORules;
import com.oculifelis.remoteio.item.PocketGadgetItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerContainerEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks containers opened remotely via a Remote Interface (Remote Access Upgrade) or Remote Accessor so
 * vanilla container reach checks stay satisfied while the remote link remains valid, then close immediately
 * if the link breaks, the target unloads, or the player leaves range.
 */
public final class RemoteAccessSessions {
    private static final double INTERFACE_REACH_SQR = 64.0D;

    private record Session(
            BoundLocation target,
            @Nullable GlobalPos interfacePos,
            AbstractContainerMenu menu
    ) {
    }

    private record Pending(UUID playerId, BoundLocation target) {
    }

    private static final Map<UUID, Session> ACTIVE = new ConcurrentHashMap<>();
    private static final ThreadLocal<Pending> PENDING = new ThreadLocal<>();

    public static void init() {
        MinecraftForge.EVENT_BUS.addListener(RemoteAccessSessions::onContainerClose);
        MinecraftForge.EVENT_BUS.addListener(RemoteAccessSessions::onPlayerLogout);
    }

    static void beginPending(Player player, BoundLocation target) {
        PENDING.set(new Pending(player.getUUID(), target));
    }

    static void endPending() {
        PENDING.remove();
    }

    static void register(Player player, BoundLocation target, @Nullable GlobalPos interfacePos, AbstractContainerMenu menu) {
        ACTIVE.put(player.getUUID(), new Session(target, interfacePos, menu));
    }

    public static void clear(Player player) {
        ACTIVE.remove(player.getUUID());
    }

    /**
     * Called from {@code PlayerRemoteReachMixin} when a container checks the player distance to a block centre.
     * Returns {@code true} only for a server player whose active remote-opened menu targets {@code pos}
     * (or an adjacent half of a double chest) and whose remote link is still valid.
     */
    public static boolean allowsRemoteReach(Player player, BlockPos pos) {
        Pending pending = PENDING.get();
        if (pending != null && pending.playerId().equals(player.getUUID())
                && pos.distManhattan(pending.target().pos()) <= 1) {
            return true;
        }
        if (!(player instanceof ServerPlayer sp)) {
            return false;
        }
        Session session = ACTIVE.get(sp.getUUID());
        if (session == null) {
            return false;
        }
        if (sp.containerMenu != session.menu()) {
            ACTIVE.remove(sp.getUUID(), session);
            return false;
        }
        if (pos.distManhattan(session.target().pos()) > 1) {
            return false;
        }
        if (!isSessionStillValid(sp, session)) {
            ACTIVE.remove(sp.getUUID(), session);
            return false;
        }
        return true;
    }

    private static boolean isSessionStillValid(ServerPlayer player, Session session) {
        MinecraftServer server = player.level().getServer();
        if (server == null) {
            return false;
        }
        BoundLocation target = session.target();
        GlobalPos ifaceGlobal = session.interfacePos();
        if (ifaceGlobal != null) {
            ServerLevel ifaceLevel = server.getLevel(ifaceGlobal.dimension());
            if (ifaceLevel == null || player.level() != ifaceLevel || !ifaceLevel.isLoaded(ifaceGlobal.pos())) {
                return false;
            }
            BlockPos ip = ifaceGlobal.pos();
            double dx = player.getX() - (ip.getX() + 0.5D);
            double dy = player.getY() - (ip.getY() + 0.5D);
            double dz = player.getZ() - (ip.getZ() + 0.5D);
            if (dx * dx + dy * dy + dz * dz > INTERFACE_REACH_SQR) {
                return false;
            }
            if (!(ifaceLevel.getBlockEntity(ip) instanceof RemoteInterfaceBlockEntity iface) || iface.isRemoved()) {
                return false;
            }
            if (!target.equals(iface.target())) {
                return false;
            }
            ChipDefinition accessChip = iface.findChip(ChipDefinition.CAP_REMOTE_ACCESS);
            if (accessChip == null) {
                return false;
            }
            return RemoteInteraction.validate(ifaceLevel, ip, target,
                    accessChip.maxRange(), accessChip.crossDimension(), false) == RemoteInteraction.Status.OK;
        }

        if (!hasBoundGadget(player, target)) {
            return false;
        }
        RemoteIORules.Rules rules = RemoteIORules.get();
        return RemoteInteraction.validate(player.serverLevel(), player.blockPosition(), target,
                rules.pocketMaxRange(), rules.pocketCrossDimension(), true) == RemoteInteraction.Status.OK;
    }

    private static boolean hasBoundGadget(Player player, BoundLocation target) {
        if (matchesGadget(player.getMainHandItem(), target) || matchesGadget(player.getOffhandItem(), target)) {
            return true;
        }
        Inventory inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (matchesGadget(inv.getItem(i), target)) {
                return true;
            }
        }
        return false;
    }

    private static boolean matchesGadget(ItemStack stack, BoundLocation target) {
        return RemoteIORegistry.POCKET_GADGET.isPresent()
                && stack.is(RemoteIORegistry.POCKET_GADGET.get())
                && target.equals(PocketGadgetItem.getLocation(stack));
    }

    private static void onContainerClose(PlayerContainerEvent.Close event) {
        Session session = ACTIVE.get(event.getEntity().getUUID());
        if (session != null && session.menu() == event.getContainer()) {
            ACTIVE.remove(event.getEntity().getUUID(), session);
        }
    }

    private static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        ACTIVE.remove(event.getEntity().getUUID());
    }

    private RemoteAccessSessions() {
    }
}
