package com.oculifelis.remoteio.compat.thaumaturge;

import com.leclowndu93150.thaumaturge.api.aspect.IAspect;
import com.leclowndu93150.thaumaturge.api.essentia.EssentiaCapabilities;
import com.leclowndu93150.thaumaturge.api.essentia.IEssentiaTransport;
import com.oculifelis.remoteio.RemoteIORegistry;
import com.oculifelis.remoteio.block.RemoteInterfaceBlockEntity;
import com.oculifelis.remoteio.data.BoundLocation;
import com.oculifelis.remoteio.data.ChipDefinition;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import org.jetbrains.annotations.Nullable;

/**
 * Essentia Transfer Chip: the Remote Interface hands out the bound block's Thaumaturge essentia transport and storage.
 * Every side of the interface maps to the face the target was bound on, so tubes on any side of the interface reach a
 * jar through its top. Suction values pass through unchanged. Loaded only when Thaumaturge is installed.
 */
public final class EssentiaProxy {
    public static void register(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(EssentiaCapabilities.TRANSPORT, RemoteIORegistry.REMOTE_INTERFACE_BE.get(),
                (iface, side) -> transport(iface));
        event.registerBlockEntity(EssentiaCapabilities.STORAGE, RemoteIORegistry.REMOTE_INTERFACE_BE.get(),
                (iface, side) -> iface.proxyOnBoundFace(ChipDefinition.CAP_ESSENTIA,
                        (level, pos) -> level.getCapability(EssentiaCapabilities.STORAGE, pos, face(iface))));
    }

    @Nullable
    public static IEssentiaTransport transport(RemoteInterfaceBlockEntity iface) {
        Direction face = face(iface);
        IEssentiaTransport inner = iface.proxyOnBoundFace(ChipDefinition.CAP_ESSENTIA,
                (level, pos) -> level.getCapability(EssentiaCapabilities.TRANSPORT, pos, face));
        return inner == null ? null : new Faced(inner, face);
    }

    private static Direction face(RemoteInterfaceBlockEntity iface) {
        BoundLocation target = iface.target();
        return target != null ? target.face() : Direction.UP;
    }

    /** Passes every call to the target with the side replaced by the bound face. */
    private record Faced(IEssentiaTransport inner, Direction face) implements IEssentiaTransport {
        @Override
        public int addEssentia(Holder<IAspect> type, int count, Direction side) {
            return inner.addEssentia(type, count, face);
        }

        @Override
        public int takeEssentia(Holder<IAspect> type, int count, Direction side) {
            return inner.takeEssentia(type, count, face);
        }

        @Override
        public int takeEssentia(Holder<IAspect> type, int count, Direction side, boolean simulate) {
            return inner.takeEssentia(type, count, face, simulate);
        }

        @Override
        public int addEssentia(Holder<IAspect> type, int count, Direction side, boolean simulate) {
            return inner.addEssentia(type, count, face, simulate);
        }

        @Override
        public int spaceFor(Holder<IAspect> type, Direction side) {
            return inner.spaceFor(type, face);
        }

        @Override
        public Holder<IAspect> getEssentiaType(Direction side) {
            return inner.getEssentiaType(face);
        }

        @Override
        public int getEssentiaAmount(Direction side) {
            return inner.getEssentiaAmount(face);
        }

        @Override
        public void setSuction(Holder<IAspect> type, int amount) {
            inner.setSuction(type, amount);
        }

        @Override
        public Holder<IAspect> getSuctionType(Direction side) {
            return inner.getSuctionType(face);
        }

        @Override
        public int getSuctionAmount(Direction side) {
            return inner.getSuctionAmount(face);
        }

        @Override
        public int getMinimumSuction() {
            return inner.getMinimumSuction();
        }

        @Override
        public boolean canOutputTo(Direction side) {
            return inner.canOutputTo(face);
        }

        @Override
        public boolean canInputFrom(Direction side) {
            return inner.canInputFrom(face);
        }

        @Override
        public boolean isConnectable(Direction side) {
            return inner.isConnectable(face);
        }
    }

    private EssentiaProxy() {
    }
}
