package com.oculifelis.remoteio;

import com.oculifelis.remoteio.block.RemoteInterfaceBlockEntity;
import com.oculifelis.remoteio.block.WaterReservoirBlockEntity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;

/** Registers block capability providers for Remote Interface proxying and Water Reservoir fluid supply. */
public final class RemoteIOCapabilities {
    public static void init(IEventBus modBus) {
        modBus.addListener(RemoteIOCapabilities::onRegisterCapabilities);
    }

    private static void onRegisterCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(
                Capabilities.ItemHandler.BLOCK,
                RemoteIORegistry.REMOTE_INTERFACE_BE.get(),
                RemoteInterfaceBlockEntity::getProxiedItemHandler
        );
        event.registerBlockEntity(
                Capabilities.FluidHandler.BLOCK,
                RemoteIORegistry.REMOTE_INTERFACE_BE.get(),
                RemoteInterfaceBlockEntity::getProxiedFluidHandler
        );
        event.registerBlockEntity(
                Capabilities.EnergyStorage.BLOCK,
                RemoteIORegistry.REMOTE_INTERFACE_BE.get(),
                RemoteInterfaceBlockEntity::getProxiedEnergyHandler
        );
        if (RemoteIOConfig.REMOTE_INVENTORY) {
            event.registerBlockEntity(
                    Capabilities.ItemHandler.BLOCK,
                    RemoteIORegistry.REMOTE_INVENTORY_BE.get(),
                    com.oculifelis.remoteio.block.RemoteInventoryBlockEntity::getItemHandler
            );
            event.registerBlockEntity(
                    Capabilities.EnergyStorage.BLOCK,
                    RemoteIORegistry.REMOTE_INVENTORY_BE.get(),
                    com.oculifelis.remoteio.block.RemoteInventoryBlockEntity::getEnergyHandler
            );
        }
        if (RemoteIOConfig.ESSENTIA) {
            com.oculifelis.remoteio.compat.thaumaturge.EssentiaProxy.register(event);
        }
        if (RemoteIOConfig.WATER_RESERVOIR) {
            event.registerBlockEntity(
                    Capabilities.FluidHandler.BLOCK,
                    RemoteIORegistry.WATER_RESERVOIR_BE.get(),
                    WaterReservoirBlockEntity::getFluidHandler
            );
        }
    }

    private RemoteIOCapabilities() {
    }
}
