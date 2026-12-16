package com.oculifelis.remoteio;

import com.oculifelis.remoteio.compat.RemoteIOViews;
import com.oculifelis.remoteio.data.ChipRules;
import com.oculifelis.remoteio.data.RemoteIORules;
import com.oculifelis.remoteio.gametest.RemoteIOGameTests;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;

/**
 * RemoteIO: Remote Interface blocks, Location Chips, Transfer and Upgrade Chips,
 * Remote Accessor, and safe utility blocks built on Fundamentum data tables.
 */
@Mod(RemoteIO.MOD_ID)
public class RemoteIO {
    public static final String MOD_ID = "remoteio";

    public RemoteIO(IEventBus modBus) {
        RemoteIOConfig.init();
        RemoteIOEvents.init();
        RemoteIORegistry.register(modBus);
        ChipRules.init();
        RemoteIORules.init();
        RemoteAccessSessions.init();
        RemoteIOCapabilities.init(modBus);
        if (RemoteIOConfig.REMOTE_INVENTORY) {
            RemoteInventoryEvents.init();
        }
        RemoteIOViews.init();
        RemoteIOGameTests.init(modBus);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
