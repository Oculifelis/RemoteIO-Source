package com.oculifelis.remoteio;

import com.oculifelis.remoteio.block.IntelligentWorkbenchBlock;
import com.oculifelis.remoteio.block.IntelligentWorkbenchBlockEntity;
import com.oculifelis.remoteio.block.LavaHeaterBlock;
import com.oculifelis.remoteio.block.LavaHeaterBlockEntity;
import com.oculifelis.remoteio.block.RemoteInterfaceBlock;
import com.oculifelis.remoteio.block.RemoteInterfaceBlockEntity;
import com.oculifelis.remoteio.block.RemoteInterfaceMenu;
import com.oculifelis.remoteio.block.SkylightBlock;
import com.oculifelis.remoteio.block.WaterReservoirBlock;
import com.oculifelis.remoteio.block.WaterReservoirBlockEntity;
import com.oculifelis.remoteio.item.ChipItem;
import com.oculifelis.remoteio.item.IOToolItem;
import com.oculifelis.remoteio.item.LocationChipItem;
import com.oculifelis.remoteio.item.PocketGadgetItem;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

public final class RemoteIORegistry {
    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, RemoteIO.MOD_ID);
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, RemoteIO.MOD_ID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, RemoteIO.MOD_ID);
    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, RemoteIO.MOD_ID);
    public static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(ForgeRegistries.MENU_TYPES, RemoteIO.MOD_ID);

    public static final RegistryObject<MenuType<RemoteInterfaceMenu>> REMOTE_INTERFACE_MENU =
            MENUS.register("remote_interface", () -> new MenuType<>(RemoteInterfaceMenu::new, FeatureFlags.DEFAULT_FLAGS));
    public static final RegistryObject<MenuType<com.oculifelis.remoteio.block.IntelligentWorkbenchMenu>> INTELLIGENT_WORKBENCH_MENU =
            !RemoteIOConfig.INTELLIGENT_WORKBENCH
            ? RegistryObject.create(RemoteIO.id("intelligent_workbench"), ForgeRegistries.MENU_TYPES)
            : MENUS.register("intelligent_workbench",
                    () -> new MenuType<>(com.oculifelis.remoteio.block.IntelligentWorkbenchMenu::new, FeatureFlags.DEFAULT_FLAGS));

    // Core block
    public static final RegistryObject<RemoteInterfaceBlock> REMOTE_INTERFACE = block(true,
            "remote_interface",
            RemoteInterfaceBlock::new,
            () -> BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(5.0F, 3.0F)
                    .sound(SoundType.METAL)
                    .requiresCorrectToolForDrops()
                    .noOcclusion());

    // Safe extras
    public static final RegistryObject<SkylightBlock> SKYLIGHT = block(RemoteIOConfig.SKYLIGHT,
            "skylight",
            SkylightBlock::new,
            () -> BlockBehaviour.Properties.of()
                    .mapColor(MapColor.STONE)
                    .strength(2.0F, 1.2F)
                    .sound(SoundType.GLASS)
                    .noOcclusion());

    public static final RegistryObject<WaterReservoirBlock> WATER_RESERVOIR = block(RemoteIOConfig.WATER_RESERVOIR,
            "water_reservoir",
            WaterReservoirBlock::new,
            () -> BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(5.0F, 3.0F)
                    .sound(SoundType.METAL)
                    .requiresCorrectToolForDrops());

    public static final RegistryObject<LavaHeaterBlock> LAVA_HEATER = block(RemoteIOConfig.LAVA_HEATER,
            "lava_heater",
            LavaHeaterBlock::new,
            () -> BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(5.0F, 3.0F)
                    .sound(SoundType.METAL)
                    .requiresCorrectToolForDrops()
                    .lightLevel(state -> state.getValue(LavaHeaterBlock.ACTIVE) ? 13 : 0));

    public static final RegistryObject<IntelligentWorkbenchBlock> INTELLIGENT_WORKBENCH = block(RemoteIOConfig.INTELLIGENT_WORKBENCH,
            "intelligent_workbench",
            IntelligentWorkbenchBlock::new,
            () -> BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(5.0F, 3.0F)
                    .sound(SoundType.METAL)
                    .requiresCorrectToolForDrops());

    public static final RegistryObject<com.oculifelis.remoteio.block.RemoteInventoryBlock> REMOTE_INVENTORY = block(RemoteIOConfig.REMOTE_INVENTORY,
            "remote_inventory",
            com.oculifelis.remoteio.block.RemoteInventoryBlock::new,
            () -> BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(5.0F, 3.0F)
                    .sound(SoundType.METAL)
                    .requiresCorrectToolForDrops()
                    .lightLevel(state -> state.getValue(com.oculifelis.remoteio.block.RemoteInventoryBlock.ACTIVE) ? 7 : 0));

    // Block items
    public static final RegistryObject<BlockItem> REMOTE_INTERFACE_ITEM = blockItem(true, "remote_interface", REMOTE_INTERFACE);
    public static final RegistryObject<BlockItem> SKYLIGHT_ITEM = blockItem(RemoteIOConfig.SKYLIGHT, "skylight", SKYLIGHT);
    public static final RegistryObject<BlockItem> WATER_RESERVOIR_ITEM = blockItem(RemoteIOConfig.WATER_RESERVOIR, "water_reservoir", WATER_RESERVOIR);
    public static final RegistryObject<BlockItem> LAVA_HEATER_ITEM = blockItem(RemoteIOConfig.LAVA_HEATER, "lava_heater", LAVA_HEATER);
    public static final RegistryObject<com.oculifelis.remoteio.item.RemoteInventoryItem> REMOTE_INVENTORY_ITEM = item(RemoteIOConfig.REMOTE_INVENTORY, "remote_inventory",
            () -> new com.oculifelis.remoteio.item.RemoteInventoryItem(REMOTE_INVENTORY.get(), new Item.Properties()));
    public static final RegistryObject<BlockItem> INTELLIGENT_WORKBENCH_ITEM = blockItem(RemoteIOConfig.INTELLIGENT_WORKBENCH, "intelligent_workbench", INTELLIGENT_WORKBENCH);

    // Core items & components
    public static final RegistryObject<Item> BLANK_PLATE = ITEMS.register("blank_plate", () -> new Item(new Item.Properties()));
    public static final RegistryObject<com.oculifelis.remoteio.item.WirelessTransmitterItem> WIRELESS_TRANSMITTER = ITEMS.register(
            "wireless_transmitter", () -> new com.oculifelis.remoteio.item.WirelessTransmitterItem(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<LocationChipItem> LOCATION_CHIP = ITEMS.register(
            "location_chip", () -> new LocationChipItem(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<PocketGadgetItem> POCKET_GADGET = item(RemoteIOConfig.REMOTE_ACCESS,
            "pocket_gadget", () -> new PocketGadgetItem(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<IOToolItem> IO_TOOL = ITEMS.register(
            "io_tool", () -> new IOToolItem(new Item.Properties().stacksTo(1)));

    // Transfer chips
    public static final RegistryObject<ChipItem> ITEM_TRANSFER_CHIP = chip(true, "item_transfer_chip");
    public static final RegistryObject<ChipItem> FLUID_TRANSFER_CHIP = chip(RemoteIOConfig.FLUID_TRANSFER, "fluid_transfer_chip");
    public static final RegistryObject<ChipItem> ENERGY_TRANSFER_CHIP = chip(RemoteIOConfig.ENERGY_TRANSFER, "energy_transfer_chip");
    public static final RegistryObject<ChipItem> REDSTONE_TRANSFER_CHIP = chip(RemoteIOConfig.REDSTONE_TRANSFER, "redstone_transfer_chip");

    // Upgrade chips
    public static final RegistryObject<ChipItem> REMOTE_ACCESS_UPGRADE = chip(RemoteIOConfig.REMOTE_ACCESS, "remote_access_upgrade");
    public static final RegistryObject<ChipItem> REMOTE_CAMOUFLAGE_UPGRADE = chip(RemoteIOConfig.CAMOUFLAGE, "remote_camouflage_upgrade");
    public static final RegistryObject<ChipItem> SIMPLE_CAMOUFLAGE_UPGRADE = chip(RemoteIOConfig.CAMOUFLAGE, "simple_camouflage_upgrade");

    // Block entities
    public static final RegistryObject<BlockEntityType<RemoteInterfaceBlockEntity>> REMOTE_INTERFACE_BE =
            BLOCK_ENTITIES.register("remote_interface",
                    () -> BlockEntityType.Builder.of(RemoteInterfaceBlockEntity::new, REMOTE_INTERFACE.get()).build(null));
    public static final RegistryObject<BlockEntityType<WaterReservoirBlockEntity>> WATER_RESERVOIR_BE = !RemoteIOConfig.WATER_RESERVOIR
            ? RegistryObject.create(RemoteIO.id("water_reservoir"), ForgeRegistries.BLOCK_ENTITY_TYPES)
            : BLOCK_ENTITIES.register("water_reservoir",
                    () -> BlockEntityType.Builder.of(WaterReservoirBlockEntity::new, WATER_RESERVOIR.get()).build(null));
    public static final RegistryObject<BlockEntityType<LavaHeaterBlockEntity>> LAVA_HEATER_BE = !RemoteIOConfig.LAVA_HEATER
            ? RegistryObject.create(RemoteIO.id("lava_heater"), ForgeRegistries.BLOCK_ENTITY_TYPES)
            : BLOCK_ENTITIES.register("lava_heater",
                    () -> BlockEntityType.Builder.of(LavaHeaterBlockEntity::new, LAVA_HEATER.get()).build(null));
    public static final RegistryObject<BlockEntityType<IntelligentWorkbenchBlockEntity>> INTELLIGENT_WORKBENCH_BE = !RemoteIOConfig.INTELLIGENT_WORKBENCH
            ? RegistryObject.create(RemoteIO.id("intelligent_workbench"), ForgeRegistries.BLOCK_ENTITY_TYPES)
            : BLOCK_ENTITIES.register("intelligent_workbench",
                    () -> BlockEntityType.Builder.of(IntelligentWorkbenchBlockEntity::new, INTELLIGENT_WORKBENCH.get()).build(null));
    public static final RegistryObject<BlockEntityType<com.oculifelis.remoteio.block.RemoteInventoryBlockEntity>> REMOTE_INVENTORY_BE = !RemoteIOConfig.REMOTE_INVENTORY
            ? RegistryObject.create(RemoteIO.id("remote_inventory"), ForgeRegistries.BLOCK_ENTITY_TYPES)
            : BLOCK_ENTITIES.register("remote_inventory",
                    () -> BlockEntityType.Builder.of(com.oculifelis.remoteio.block.RemoteInventoryBlockEntity::new, REMOTE_INVENTORY.get()).build(null));

    public static final DeferredRegister<net.minecraft.world.item.crafting.RecipeSerializer<?>> RECIPE_SERIALIZERS =
            DeferredRegister.create(ForgeRegistries.RECIPE_SERIALIZERS, RemoteIO.MOD_ID);
    public static final RegistryObject<net.minecraft.world.item.crafting.RecipeSerializer<com.oculifelis.remoteio.crafting.LocationChipCopyRecipe>>
            LOCATION_CHIP_COPY = RECIPE_SERIALIZERS.register("location_chip_copy",
                    () -> com.oculifelis.remoteio.crafting.LocationChipCopyRecipe.SERIALIZER);
    public static final RegistryObject<net.minecraft.world.item.crafting.RecipeSerializer<com.oculifelis.remoteio.crafting.RemoteInventoryRecipe>>
            REMOTE_INVENTORY_RECIPE = !RemoteIOConfig.REMOTE_INVENTORY
            ? RegistryObject.create(RemoteIO.id("remote_inventory"), ForgeRegistries.RECIPE_SERIALIZERS)
            : RECIPE_SERIALIZERS.register("remote_inventory",
                    () -> com.oculifelis.remoteio.crafting.RemoteInventoryRecipe.SERIALIZER);

    public static final RegistryObject<CreativeModeTab> TAB = TABS.register("remoteio",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.remoteio"))
                    .icon(() -> new ItemStack(REMOTE_INTERFACE_ITEM.get()))
                    .displayItems((params, output) -> {
                        for (RegistryObject<? extends Item> item : List.of(
                                REMOTE_INTERFACE_ITEM,
                                LOCATION_CHIP,
                                ITEM_TRANSFER_CHIP,
                                FLUID_TRANSFER_CHIP,
                                ENERGY_TRANSFER_CHIP,
                                REDSTONE_TRANSFER_CHIP,
                                REMOTE_ACCESS_UPGRADE,
                                REMOTE_CAMOUFLAGE_UPGRADE,
                                SIMPLE_CAMOUFLAGE_UPGRADE,
                                POCKET_GADGET,
                                IO_TOOL,
                                BLANK_PLATE,
                                WIRELESS_TRANSMITTER,
                                REMOTE_INVENTORY_ITEM,
                                SKYLIGHT_ITEM,
                                WATER_RESERVOIR_ITEM,
                                LAVA_HEATER_ITEM,
                                INTELLIGENT_WORKBENCH_ITEM
                        )) {
                            if (item.isPresent()) {
                                output.accept(item.get());
                            }
                        }
                    })
                    .build());

    // A switched-off entry gets a holder that stays empty, so nothing is registered for it.
    private static <B extends Block> RegistryObject<B> block(boolean on, String name, Function<BlockBehaviour.Properties, B> factory,
                                                             Supplier<BlockBehaviour.Properties> properties) {
        return on ? BLOCKS.register(name, () -> factory.apply(properties.get()))
                : RegistryObject.create(RemoteIO.id(name), ForgeRegistries.BLOCKS);
    }

    private static <I extends Item> RegistryObject<I> item(boolean on, String name, Supplier<I> factory) {
        return on ? ITEMS.register(name, factory) : RegistryObject.create(RemoteIO.id(name), ForgeRegistries.ITEMS);
    }

    private static RegistryObject<BlockItem> blockItem(boolean on, String name, RegistryObject<? extends Block> block) {
        return item(on, name, () -> new BlockItem(block.get(), new Item.Properties()));
    }

    private static RegistryObject<ChipItem> chip(boolean on, String name) {
        return item(on, name, () -> new ChipItem(new Item.Properties()));
    }

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        TABS.register(modBus);
        MENUS.register(modBus);
        RECIPE_SERIALIZERS.register(modBus);
    }

    private RemoteIORegistry() {
    }
}
