package com.oculifelis.remoteio;

import com.oculifelis.remoteio.block.RemoteInterfaceMenu;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import com.oculifelis.remoteio.block.IntelligentWorkbenchBlock;
import com.oculifelis.remoteio.block.IntelligentWorkbenchBlockEntity;
import com.oculifelis.remoteio.block.LavaHeaterBlock;
import com.oculifelis.remoteio.block.LavaHeaterBlockEntity;
import com.oculifelis.remoteio.block.RemoteInterfaceBlock;
import com.oculifelis.remoteio.block.RemoteInterfaceBlockEntity;
import com.oculifelis.remoteio.block.SkylightBlock;
import com.oculifelis.remoteio.block.WaterReservoirBlock;
import com.oculifelis.remoteio.block.WaterReservoirBlockEntity;
import com.oculifelis.remoteio.data.BoundLocation;
import com.oculifelis.remoteio.item.ChipItem;
import com.oculifelis.remoteio.item.IOToolItem;
import com.oculifelis.remoteio.item.LocationChipItem;
import com.oculifelis.remoteio.item.PocketGadgetItem;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.List;
import java.util.function.Supplier;

public final class RemoteIORegistry {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(RemoteIO.MOD_ID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(RemoteIO.MOD_ID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, RemoteIO.MOD_ID);
    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, RemoteIO.MOD_ID);
    public static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, RemoteIO.MOD_ID);

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<BoundLocation>> BOUND_LOCATION =
            COMPONENTS.registerComponentType("bound_location",
                    b -> b.persistent(BoundLocation.CODEC).networkSynchronized(BoundLocation.STREAM_CODEC));
    /** Block state stored on a Simple Camouflage Upgrade. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<BlockState>> CAMO_STATE =
            RemoteIOConfig.CAMOUFLAGE
                    ? COMPONENTS.registerComponentType("camo_state",
                            b -> b.persistent(BlockState.CODEC).networkSynchronized(ByteBufCodecs.idMapper(Block.BLOCK_STATE_REGISTRY)))
                    : DeferredHolder.create(Registries.DATA_COMPONENT_TYPE, RemoteIO.id("camo_state"));

    public static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, RemoteIO.MOD_ID);
    public static final DeferredHolder<MenuType<?>, MenuType<RemoteInterfaceMenu>> REMOTE_INTERFACE_MENU =
            MENUS.register("remote_interface", () -> new MenuType<>(RemoteInterfaceMenu::new, FeatureFlags.DEFAULT_FLAGS));

    // Core block
    public static final DeferredBlock<RemoteInterfaceBlock> REMOTE_INTERFACE = BLOCKS.registerBlock(
            "remote_interface",
            RemoteInterfaceBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(5.0F, 3.0F)
                    .sound(SoundType.METAL)
                    .requiresCorrectToolForDrops()
                    .noOcclusion());

    // Safe extras
    public static final DeferredBlock<SkylightBlock> SKYLIGHT = !RemoteIOConfig.SKYLIGHT
            ? DeferredBlock.createBlock(RemoteIO.id("skylight"))
            : BLOCKS.registerBlock(
            "skylight",
            SkylightBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.STONE)
                    .strength(2.0F, 1.2F)
                    .sound(SoundType.GLASS)
                    .noOcclusion());

    public static final DeferredBlock<WaterReservoirBlock> WATER_RESERVOIR = !RemoteIOConfig.WATER_RESERVOIR
            ? DeferredBlock.createBlock(RemoteIO.id("water_reservoir"))
            : BLOCKS.registerBlock(
            "water_reservoir",
            WaterReservoirBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(5.0F, 3.0F)
                    .sound(SoundType.METAL)
                    .requiresCorrectToolForDrops());

    public static final DeferredBlock<LavaHeaterBlock> LAVA_HEATER = !RemoteIOConfig.LAVA_HEATER
            ? DeferredBlock.createBlock(RemoteIO.id("lava_heater"))
            : BLOCKS.registerBlock(
            "lava_heater",
            LavaHeaterBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(5.0F, 3.0F)
                    .sound(SoundType.METAL)
                    .requiresCorrectToolForDrops()
                    .lightLevel(state -> state.getValue(LavaHeaterBlock.ACTIVE) ? 13 : 0));

    public static final DeferredBlock<IntelligentWorkbenchBlock> INTELLIGENT_WORKBENCH = !RemoteIOConfig.INTELLIGENT_WORKBENCH
            ? DeferredBlock.createBlock(RemoteIO.id("intelligent_workbench"))
            : BLOCKS.registerBlock(
            "intelligent_workbench",
            IntelligentWorkbenchBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(5.0F, 3.0F)
                    .sound(SoundType.METAL)
                    .requiresCorrectToolForDrops());

    // Block items
    public static final DeferredItem<BlockItem> REMOTE_INTERFACE_ITEM = ITEMS.registerSimpleBlockItem(REMOTE_INTERFACE);
    public static final DeferredItem<BlockItem> SKYLIGHT_ITEM = item(RemoteIOConfig.SKYLIGHT, "skylight", () -> ITEMS.registerSimpleBlockItem(SKYLIGHT));
    public static final DeferredItem<BlockItem> WATER_RESERVOIR_ITEM = item(RemoteIOConfig.WATER_RESERVOIR, "water_reservoir", () -> ITEMS.registerSimpleBlockItem(WATER_RESERVOIR));
    public static final DeferredItem<BlockItem> LAVA_HEATER_ITEM = item(RemoteIOConfig.LAVA_HEATER, "lava_heater", () -> ITEMS.registerSimpleBlockItem(LAVA_HEATER));
    public static final DeferredItem<BlockItem> INTELLIGENT_WORKBENCH_ITEM = item(RemoteIOConfig.INTELLIGENT_WORKBENCH, "intelligent_workbench", () -> ITEMS.registerSimpleBlockItem(INTELLIGENT_WORKBENCH));

    // Core items & components
    public static final DeferredItem<Item> BLANK_PLATE = ITEMS.registerSimpleItem("blank_plate");
    public static final DeferredItem<Item> WIRELESS_TRANSMITTER = ITEMS.registerItem(
            "wireless_transmitter", Item::new, new Item.Properties().stacksTo(1));
    public static final DeferredItem<LocationChipItem> LOCATION_CHIP = ITEMS.registerItem(
            "location_chip", LocationChipItem::new, new Item.Properties().stacksTo(1));
    public static final DeferredItem<PocketGadgetItem> POCKET_GADGET = item(RemoteIOConfig.REMOTE_ACCESS, "pocket_gadget",
            () -> ITEMS.registerItem("pocket_gadget", PocketGadgetItem::new, new Item.Properties().stacksTo(1)));
    public static final DeferredItem<IOToolItem> IO_TOOL = ITEMS.registerItem(
            "io_tool", IOToolItem::new, new Item.Properties().stacksTo(1));

    // Transfer chips
    public static final DeferredItem<ChipItem> ITEM_TRANSFER_CHIP = ITEMS.registerItem(
            "item_transfer_chip", ChipItem::new);
    public static final DeferredItem<ChipItem> FLUID_TRANSFER_CHIP = item(RemoteIOConfig.FLUID_TRANSFER, "fluid_transfer_chip",
            () -> ITEMS.registerItem("fluid_transfer_chip", ChipItem::new));
    public static final DeferredItem<ChipItem> ENERGY_TRANSFER_CHIP = item(RemoteIOConfig.ENERGY_TRANSFER, "energy_transfer_chip",
            () -> ITEMS.registerItem("energy_transfer_chip", ChipItem::new));
    public static final DeferredItem<ChipItem> REDSTONE_TRANSFER_CHIP = item(RemoteIOConfig.REDSTONE_TRANSFER, "redstone_transfer_chip",
            () -> ITEMS.registerItem("redstone_transfer_chip", ChipItem::new));

    // Upgrade chips
    public static final DeferredItem<ChipItem> REMOTE_ACCESS_UPGRADE = item(RemoteIOConfig.REMOTE_ACCESS, "remote_access_upgrade",
            () -> ITEMS.registerItem("remote_access_upgrade", ChipItem::new));
    public static final DeferredItem<ChipItem> REMOTE_CAMOUFLAGE_UPGRADE = item(RemoteIOConfig.CAMOUFLAGE, "remote_camouflage_upgrade",
            () -> ITEMS.registerItem("remote_camouflage_upgrade", ChipItem::new));
    public static final DeferredItem<ChipItem> SIMPLE_CAMOUFLAGE_UPGRADE = item(RemoteIOConfig.CAMOUFLAGE, "simple_camouflage_upgrade",
            () -> ITEMS.registerItem("simple_camouflage_upgrade", ChipItem::new));

    // Block entities
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RemoteInterfaceBlockEntity>> REMOTE_INTERFACE_BE =
            BLOCK_ENTITIES.register("remote_interface",
                    () -> BlockEntityType.Builder.of(RemoteInterfaceBlockEntity::new, REMOTE_INTERFACE.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<WaterReservoirBlockEntity>> WATER_RESERVOIR_BE =
            !RemoteIOConfig.WATER_RESERVOIR
            ? DeferredHolder.create(Registries.BLOCK_ENTITY_TYPE, RemoteIO.id("water_reservoir"))
            : BLOCK_ENTITIES.register("water_reservoir",
                    () -> BlockEntityType.Builder.of(WaterReservoirBlockEntity::new, WATER_RESERVOIR.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<LavaHeaterBlockEntity>> LAVA_HEATER_BE =
            !RemoteIOConfig.LAVA_HEATER
            ? DeferredHolder.create(Registries.BLOCK_ENTITY_TYPE, RemoteIO.id("lava_heater"))
            : BLOCK_ENTITIES.register("lava_heater",
                    () -> BlockEntityType.Builder.of(LavaHeaterBlockEntity::new, LAVA_HEATER.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<IntelligentWorkbenchBlockEntity>> INTELLIGENT_WORKBENCH_BE =
            !RemoteIOConfig.INTELLIGENT_WORKBENCH
            ? DeferredHolder.create(Registries.BLOCK_ENTITY_TYPE, RemoteIO.id("intelligent_workbench"))
            : BLOCK_ENTITIES.register("intelligent_workbench",
                    () -> BlockEntityType.Builder.of(IntelligentWorkbenchBlockEntity::new, INTELLIGENT_WORKBENCH.get()).build(null));

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = TABS.register("remoteio",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.remoteio"))
                    .icon(() -> new ItemStack(REMOTE_INTERFACE_ITEM.get()))
                    .displayItems((params, output) -> {
                        for (DeferredItem<?> item : List.of(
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
                                SKYLIGHT_ITEM,
                                WATER_RESERVOIR_ITEM,
                                LAVA_HEATER_ITEM,
                                INTELLIGENT_WORKBENCH_ITEM
                        )) {
                            if (item.isBound()) {
                                output.accept(item.get());
                            }
                        }
                    })
                    .build());

    /** Registers the item when its switch is on; otherwise a holder that stays empty. */
    private static <T extends Item> DeferredItem<T> item(boolean on, String name, Supplier<DeferredItem<T>> register) {
        return on ? register.get() : DeferredItem.createItem(RemoteIO.id(name));
    }

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        TABS.register(modBus);
        COMPONENTS.register(modBus);
        MENUS.register(modBus);
    }

    private RemoteIORegistry() {
    }
}
