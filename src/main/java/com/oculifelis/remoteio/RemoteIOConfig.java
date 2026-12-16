package com.oculifelis.remoteio;

import com.fundamentum.config.ConfigValue;
import com.fundamentum.config.FConfig;
import com.fundamentum.port.FId;

/**
 * Startup switches, in config/fundamentum/remoteio/common.json5. A switch that is off registers nothing for its
 * group. All are on by default. Recipes, chip rules and tags stay datapack data.
 */
public final class RemoteIOConfig {
    private static final FConfig CFG = FConfig.create(FId.of(RemoteIO.MOD_ID, "common"));

    private static final ConfigValue<Boolean> REMOTE_ACCESS_V = feature("remote_access");
    private static final ConfigValue<Boolean> CAMOUFLAGE_V = feature("camouflage");
    private static final ConfigValue<Boolean> FLUID_TRANSFER_V = feature("fluid_transfer");
    private static final ConfigValue<Boolean> ENERGY_TRANSFER_V = feature("energy_transfer");
    private static final ConfigValue<Boolean> REDSTONE_TRANSFER_V = feature("redstone_transfer");
    private static final ConfigValue<Boolean> REMOTE_INVENTORY_V = feature("remote_inventory");
    private static final ConfigValue<Boolean> SKYLIGHT_V = block("skylight");
    private static final ConfigValue<Boolean> WATER_RESERVOIR_V = block("water_reservoir");
    private static final ConfigValue<Boolean> LAVA_HEATER_V = block("lava_heater");
    private static final ConfigValue<Boolean> INTELLIGENT_WORKBENCH_V = block("intelligent_workbench");
    private static final ConfigValue<Boolean> JADE_V = compat("jade");
    private static final ConfigValue<Boolean> THAUMATURGE_V = compat("thaumaturge");

    /** Pocket Gadget and Remote Access Upgrade. */
    public static final boolean REMOTE_ACCESS = REMOTE_ACCESS_V.get();
    /** Remote and Simple Camouflage Upgrades. */
    public static final boolean CAMOUFLAGE = CAMOUFLAGE_V.get();
    public static final boolean FLUID_TRANSFER = FLUID_TRANSFER_V.get();
    public static final boolean ENERGY_TRANSFER = ENERGY_TRANSFER_V.get();
    public static final boolean REDSTONE_TRANSFER = REDSTONE_TRANSFER_V.get();
    /** Remote Inventory block and Wireless Transmitter binding. */
    public static final boolean REMOTE_INVENTORY = REMOTE_INVENTORY_V.get();
    public static final boolean SKYLIGHT = SKYLIGHT_V.get();
    public static final boolean WATER_RESERVOIR = WATER_RESERVOIR_V.get();
    public static final boolean LAVA_HEATER = LAVA_HEATER_V.get();
    public static final boolean INTELLIGENT_WORKBENCH = INTELLIGENT_WORKBENCH_V.get();
    /** Jade overlay lines. */
    public static final boolean JADE = JADE_V.get();
    /** Essentia Transfer Chip; also needs Thaumaturge installed. */
    public static final boolean ESSENTIA = THAUMATURGE_V.get()
            && net.neoforged.fml.ModList.get().isLoaded("thaumaturge");

    public static void init() {
    }

    private static ConfigValue<Boolean> feature(String key) {
        return CFG.bool(key, true).side(FConfig.Side.STARTUP).category("features");
    }

    private static ConfigValue<Boolean> block(String key) {
        return CFG.bool(key, true).side(FConfig.Side.STARTUP).category("blocks");
    }

    private static ConfigValue<Boolean> compat(String key) {
        return CFG.bool(key, true).side(FConfig.Side.STARTUP).category("compat");
    }

    private RemoteIOConfig() {
    }
}
