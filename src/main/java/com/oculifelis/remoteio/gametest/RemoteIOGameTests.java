package com.oculifelis.remoteio.gametest;

import com.oculifelis.remoteio.RemoteIO;
import com.oculifelis.remoteio.RemoteIORegistry;
import com.oculifelis.remoteio.RemoteInteraction;
import com.oculifelis.remoteio.block.LavaHeaterBlock;
import com.oculifelis.remoteio.block.LavaHeaterBlockEntity;
import com.oculifelis.remoteio.block.RemoteInterfaceBlock;
import com.oculifelis.remoteio.block.RemoteInterfaceBlockEntity;
import com.oculifelis.remoteio.block.SkylightBlock;
import com.oculifelis.remoteio.block.WaterReservoirBlock;
import com.oculifelis.remoteio.block.WaterReservoirBlockEntity;
import com.oculifelis.remoteio.data.BoundLocation;
import com.oculifelis.remoteio.data.ChipDefinition;
import com.oculifelis.remoteio.data.ChipRules;
import com.oculifelis.remoteio.data.RemoteIORules;
import com.oculifelis.remoteio.item.LocationChipItem;
import com.oculifelis.remoteio.item.PocketGadgetItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.energy.SimpleEnergyHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** GameTests for Remote Interface binding, capability forwarding, loop/deny/unloaded guards, and utilities. */
public final class RemoteIOGameTests {
    private static final DeferredRegister<Consumer<GameTestHelper>> FUNCTIONS =
            DeferredRegister.create(Registries.TEST_FUNCTION, RemoteIO.MOD_ID);
    private static final Map<String, Consumer<GameTestHelper>> TESTS = new LinkedHashMap<>();
    static final Map<BlockPos, SimpleEnergyHandler> TEST_ENERGY_CELLS = new HashMap<>();

    static {
        TESTS.put("binding_and_recursion_guard", RemoteIOGameTests::bindingAndRecursionGuard);
        TESTS.put("item_capability_forwarding", RemoteIOGameTests::itemCapabilityForwarding);
        TESTS.put("energy_capability_forwarding", RemoteIOGameTests::energyCapabilityForwarding);
        TESTS.put("fluid_forwarding_and_reservoir", RemoteIOGameTests::fluidForwardingAndReservoir);
        TESTS.put("proxy_denied_tag_blocks_forwarding", RemoteIOGameTests::proxyDeniedBlocksForwarding);
        TESTS.put("unloaded_and_missing_target_safe", RemoteIOGameTests::unloadedAndMissingTargetSafe);
        TESTS.put("redstone_proxy_and_skylight", RemoteIOGameTests::redstoneProxyAndSkylight);
        TESTS.put("lava_heater_fuels_furnace", RemoteIOGameTests::lavaHeaterFuelsFurnace);
        TESTS.put("pocket_gadget_validation", RemoteIOGameTests::pocketGadgetValidation);
        RemoteIOMoreGameTests.register(TESTS);
        RemoteIONextGameTests.register(TESTS);
        if (com.oculifelis.remoteio.RemoteIOConfig.REMOTE_INVENTORY) {
            RemoteInventoryGameTests.register(TESTS);
        }
        if (com.oculifelis.remoteio.RemoteIOConfig.ESSENTIA) {
            com.oculifelis.remoteio.compat.thaumaturge.EssentiaGameTests.register(TESTS);
        }
    }

    public static void init(IEventBus modBus) {
        TESTS.forEach((name, fn) -> FUNCTIONS.register(name, () -> fn));
        FUNCTIONS.register(modBus);
        modBus.addListener(RemoteIOGameTests::onRegisterTests);
        String enabled = System.getProperty("neoforge.enabledGameTestNamespaces", "");
        if (enabled.contains(RemoteIO.MOD_ID)) {
            modBus.addListener(RemoteIOGameTests::onRegisterTestCapabilities);
        }
    }

    private static void onRegisterTestCapabilities(RegisterCapabilitiesEvent event) {
        // Test-only energy sink on Copper Block during runGameTestServer to verify real FE capability proxying.
        event.registerBlock(
                Capabilities.Energy.BLOCK,
                (level, pos, state, be, side) -> TEST_ENERGY_CELLS.get(pos),
                Blocks.COPPER_BLOCK
        );
    }

    private static void onRegisterTests(RegisterGameTestsEvent event) {
        Holder<TestEnvironmentDefinition<?>> env =
                event.registerEnvironment(RemoteIO.id("default"), new TestEnvironmentDefinition.AllOf(List.of()));
        for (String name : TESTS.keySet()) {
            event.registerTest(RemoteIO.id(name), new FunctionGameTestInstance(
                    ResourceKey.create(Registries.TEST_FUNCTION, RemoteIO.id(name)),
                    new TestData<>(env, RemoteIO.id("platform"), 120, 0, true)));
        }
    }

    private static void bindingAndRecursionGuard(GameTestHelper helper) {
        BlockPos ifaceAPos = new BlockPos(1, 1, 1);
        BlockPos ifaceBPos = new BlockPos(3, 1, 1);
        BlockPos chestPos = new BlockPos(5, 1, 1);
        helper.setBlock(ifaceAPos, RemoteIORegistry.REMOTE_INTERFACE.get());
        helper.setBlock(ifaceBPos, RemoteIORegistry.REMOTE_INTERFACE.get());
        helper.setBlock(chestPos, Blocks.CHEST);

        ServerLevel level = helper.getLevel();
        RemoteInterfaceBlockEntity ifaceA = helper.getBlockEntity(ifaceAPos, RemoteInterfaceBlockEntity.class);
        BlockPos absA = helper.absolutePos(ifaceAPos);
        BlockPos absB = helper.absolutePos(ifaceBPos);
        BlockPos absChest = helper.absolutePos(chestPos);

        // Self-binding must be rejected.
        BoundLocation selfLoc = new BoundLocation(GlobalPos.of(level.dimension(), absA), Direction.UP);
        helper.assertTrue(ifaceA.bind(selfLoc) == RemoteInterfaceBlockEntity.BindResult.LOOP,
                "self-binding should be rejected as LOOP");

        // Binding to another Remote Interface must be rejected.
        BoundLocation otherIfaceLoc = new BoundLocation(GlobalPos.of(level.dimension(), absB), Direction.UP);
        helper.assertTrue(ifaceA.bind(otherIfaceLoc) == RemoteInterfaceBlockEntity.BindResult.LOOP,
                "binding to another Remote Interface should be rejected as LOOP");

        // LocationChip stores BoundLocation and binds to a real chest.
        ItemStack chip = new ItemStack(RemoteIORegistry.LOCATION_CHIP.get());
        BoundLocation chestLoc = new BoundLocation(GlobalPos.of(level.dimension(), absChest), Direction.UP);
        LocationChipItem.setLocation(chip, chestLoc);
        helper.assertTrue(chestLoc.equals(LocationChipItem.getLocation(chip)),
                "location chip did not preserve BoundLocation");

        helper.assertTrue(ifaceA.bind(chestLoc) == RemoteInterfaceBlockEntity.BindResult.BOUND,
                "valid chest bind failed");
        helper.assertTrue(RemoteInterfaceBlock.isBound(level.getBlockState(absA)),
                "Remote Interface blockstate did not flip to status bound");
        helper.assertTrue(ChipRules.all().size() >= 7, "data-driven chip table did not load all default chips");
        helper.succeed();
    }

    private static void itemCapabilityForwarding(GameTestHelper helper) {
        BlockPos ifacePos = new BlockPos(1, 1, 2);
        BlockPos chestPos = new BlockPos(5, 1, 2);
        helper.setBlock(ifacePos, RemoteIORegistry.REMOTE_INTERFACE.get());
        helper.setBlock(chestPos, Blocks.CHEST);

        ServerLevel level = helper.getLevel();
        BlockPos absIface = helper.absolutePos(ifacePos);
        BlockPos absChest = helper.absolutePos(chestPos);
        RemoteInterfaceBlockEntity iface = helper.getBlockEntity(ifacePos, RemoteInterfaceBlockEntity.class);
        ChestBlockEntity chest = helper.getBlockEntity(chestPos, ChestBlockEntity.class);

        iface.bind(new BoundLocation(GlobalPos.of(level.dimension(), absChest), Direction.UP));

        // Without Item Transfer Chip, item capability must be null.
        helper.assertTrue(level.getCapability(Capabilities.Item.BLOCK, absIface, Direction.UP) == null,
                "item capability exposed without Item Transfer Chip");

        // Install Item Transfer Chip -> capability forwards into the remote chest.
        helper.assertTrue(iface.installChip(new ItemStack(RemoteIORegistry.ITEM_TRANSFER_CHIP.get()))
                        == RemoteInterfaceBlockEntity.InstallResult.INSTALLED,
                "failed to install Item Transfer Chip");

        ResourceHandler<ItemResource> handler = level.getCapability(Capabilities.Item.BLOCK, absIface, Direction.UP);
        helper.assertTrue(handler != null, "item capability was null after installing Item Transfer Chip");

        try (Transaction tx = Transaction.openRoot()) {
            int inserted = handler.insert(ItemResource.of(Items.DIAMOND), 5, tx);
            helper.assertTrue(inserted == 5, "expected 5 diamonds inserted, got " + inserted);
            tx.commit();
        }
        helper.assertTrue(chest.getItem(0).is(Items.DIAMOND) && chest.getItem(0).getCount() == 5,
                "chest did not receive 5 diamonds through Remote Interface");

        // Removing the chip invalidates capability immediately.
        iface.removeChipByCapability(ChipDefinition.CAP_ITEM);
        helper.assertTrue(level.getCapability(Capabilities.Item.BLOCK, absIface, Direction.UP) == null,
                "item capability remained after removing Item Transfer Chip");
        helper.succeed();
    }

    private static void energyCapabilityForwarding(GameTestHelper helper) {
        BlockPos ifacePos = new BlockPos(1, 1, 3);
        BlockPos cellPos = new BlockPos(5, 1, 3);
        helper.setBlock(ifacePos, RemoteIORegistry.REMOTE_INTERFACE.get());
        helper.setBlock(cellPos, Blocks.COPPER_BLOCK);

        ServerLevel level = helper.getLevel();
        BlockPos absIface = helper.absolutePos(ifacePos);
        BlockPos absCell = helper.absolutePos(cellPos);
        SimpleEnergyHandler cell = new SimpleEnergyHandler(10000, 1000);
        TEST_ENERGY_CELLS.put(absCell, cell);

        try {
            RemoteInterfaceBlockEntity iface = helper.getBlockEntity(ifacePos, RemoteInterfaceBlockEntity.class);
            iface.bind(new BoundLocation(GlobalPos.of(level.dimension(), absCell), Direction.UP));

            // No Energy Transfer Chip -> null.
            helper.assertTrue(level.getCapability(Capabilities.Energy.BLOCK, absIface, Direction.UP) == null,
                    "energy capability exposed without Energy Transfer Chip");

            iface.installChip(new ItemStack(RemoteIORegistry.ENERGY_TRANSFER_CHIP.get()));
            EnergyHandler proxied = level.getCapability(Capabilities.Energy.BLOCK, absIface, Direction.UP);
            helper.assertTrue(proxied != null, "energy capability null after installing Energy Transfer Chip");

            try (Transaction tx = Transaction.openRoot()) {
                int accepted = proxied.insert(400, tx);
                helper.assertTrue(accepted == 400, "expected 400 FE accepted, got " + accepted);
                tx.commit();
            }
            helper.assertTrue(cell.getAmountAsInt() == 400,
                    "target energy cell expected 400 FE, got " + cell.getAmountAsInt());

            iface.removeChipByCapability(ChipDefinition.CAP_ENERGY);
            helper.assertTrue(level.getCapability(Capabilities.Energy.BLOCK, absIface, Direction.UP) == null,
                    "energy capability remained after chip removal");
            helper.succeed();
        } finally {
            TEST_ENERGY_CELLS.remove(absCell);
        }
    }

    private static void fluidForwardingAndReservoir(GameTestHelper helper) {
        BlockPos reservoirPos = new BlockPos(4, 1, 3);
        BlockPos ifacePos = new BlockPos(1, 1, 3);
        helper.setBlock(reservoirPos.east(), Blocks.WATER);
        helper.setBlock(reservoirPos.west(), Blocks.WATER);
        helper.setBlock(reservoirPos, RemoteIORegistry.WATER_RESERVOIR.get());
        helper.setBlock(ifacePos, RemoteIORegistry.REMOTE_INTERFACE.get());

        ServerLevel level = helper.getLevel();
        BlockPos absReservoir = helper.absolutePos(reservoirPos);
        BlockPos absIface = helper.absolutePos(ifacePos);
        WaterReservoirBlockEntity reservoir = helper.getBlockEntity(reservoirPos, WaterReservoirBlockEntity.class);
        reservoir.refreshActive();
        helper.assertTrue(level.getBlockState(absReservoir).getValue(WaterReservoirBlock.ACTIVE),
                "Water Reservoir did not activate beside 2 water blocks");

        RemoteInterfaceBlockEntity iface = helper.getBlockEntity(ifacePos, RemoteInterfaceBlockEntity.class);
        iface.bind(new BoundLocation(GlobalPos.of(level.dimension(), absReservoir), Direction.UP));
        iface.installChip(new ItemStack(RemoteIORegistry.FLUID_TRANSFER_CHIP.get()));

        ResourceHandler<FluidResource> fluid = level.getCapability(Capabilities.Fluid.BLOCK, absIface, Direction.UP);
        helper.assertTrue(fluid != null, "fluid capability null when proxying active Water Reservoir");
        try (Transaction tx = Transaction.openRoot()) {
            int drained = fluid.extract(FluidResource.of(Fluids.WATER), 1000, tx);
            helper.assertTrue(drained == 1000, "expected 1000 mB water drained, got " + drained);
            tx.commit();
        }
        helper.succeed();
    }

    private static void proxyDeniedBlocksForwarding(GameTestHelper helper) {
        BlockPos ifacePos = new BlockPos(1, 1, 4);
        BlockPos deniedPos = new BlockPos(4, 1, 4);
        helper.setBlock(ifacePos, RemoteIORegistry.REMOTE_INTERFACE.get());
        helper.setBlock(deniedPos, Blocks.BEDROCK);

        ServerLevel level = helper.getLevel();
        BlockPos absIface = helper.absolutePos(ifacePos);
        BlockPos absDenied = helper.absolutePos(deniedPos);
        RemoteInterfaceBlockEntity iface = helper.getBlockEntity(ifacePos, RemoteInterfaceBlockEntity.class);

        // Bedrock is in remoteio:proxy_denied; binding must be rejected.
        BoundLocation deniedLoc = new BoundLocation(GlobalPos.of(level.dimension(), absDenied), Direction.UP);
        helper.assertTrue(iface.bind(deniedLoc) == RemoteInterfaceBlockEntity.BindResult.DENIED,
                "binding to proxy_denied block (bedrock) should return DENIED");

        // Even if target was bound before being replaced with a denied block, capability lookup returns null.
        helper.setBlock(deniedPos, Blocks.CHEST);
        helper.assertTrue(iface.bind(deniedLoc) == RemoteInterfaceBlockEntity.BindResult.BOUND,
                "binding to chest before replacement failed");
        iface.installChip(new ItemStack(RemoteIORegistry.ITEM_TRANSFER_CHIP.get()));
        helper.assertTrue(level.getCapability(Capabilities.Item.BLOCK, absIface, Direction.UP) != null,
                "expected chest capability before replacing with bedrock");

        helper.setBlock(deniedPos, Blocks.BEDROCK);
        level.invalidateCapabilities(absIface);
        helper.assertTrue(level.getCapability(Capabilities.Item.BLOCK, absIface, Direction.UP) == null,
                "capability must be null after target becomes proxy_denied");
        helper.succeed();
    }

    private static void unloadedAndMissingTargetSafe(GameTestHelper helper) {
        BlockPos ifacePos = new BlockPos(2, 1, 2);
        BlockPos airPos = new BlockPos(5, 2, 2);
        helper.setBlock(ifacePos, RemoteIORegistry.REMOTE_INTERFACE.get());
        helper.setBlock(airPos, Blocks.AIR);

        ServerLevel level = helper.getLevel();
        BlockPos absIface = helper.absolutePos(ifacePos);
        BlockPos absAir = helper.absolutePos(airPos);
        RemoteInterfaceBlockEntity iface = helper.getBlockEntity(ifacePos, RemoteInterfaceBlockEntity.class);
        iface.installChip(new ItemStack(RemoteIORegistry.ITEM_TRANSFER_CHIP.get()));

        // Missing (air) target returns null safely.
        iface.bind(new BoundLocation(GlobalPos.of(level.dimension(), absAir), Direction.UP));
        helper.assertTrue(level.getCapability(Capabilities.Item.BLOCK, absIface, Direction.UP) == null,
                "air target must return null item capability");

        // Unloaded far chunk must return null without force-loading.
        BlockPos farUnloaded = new BlockPos(300000, 64, 300000);
        helper.assertTrue(!level.isLoaded(farUnloaded), "expected far test chunk to be unloaded");
        iface.bind(new BoundLocation(GlobalPos.of(level.dimension(), farUnloaded), Direction.UP));
        helper.assertTrue(level.getCapability(Capabilities.Item.BLOCK, absIface, Direction.UP) == null,
                "unloaded target must return null item capability");
        helper.assertTrue(!level.isLoaded(farUnloaded), "proxy lookup must never force-load unloaded chunks");
        helper.succeed();
    }

    private static void redstoneProxyAndSkylight(GameTestHelper helper) {
        BlockPos sourcePos = new BlockPos(5, 1, 2);
        BlockPos ifacePos = new BlockPos(1, 1, 2);
        BlockPos skylightPos = new BlockPos(3, 2, 3);

        helper.setBlock(sourcePos, Blocks.REDSTONE_BLOCK);
        helper.setBlock(ifacePos, RemoteIORegistry.REMOTE_INTERFACE.get());
        helper.setBlock(skylightPos, RemoteIORegistry.SKYLIGHT.get());

        ServerLevel level = helper.getLevel();
        BlockPos absSource = helper.absolutePos(sourcePos);
        BlockPos absIface = helper.absolutePos(ifacePos);
        BlockPos absSkylight = helper.absolutePos(skylightPos);

        RemoteInterfaceBlockEntity iface = helper.getBlockEntity(ifacePos, RemoteInterfaceBlockEntity.class);
        iface.bind(new BoundLocation(GlobalPos.of(level.dimension(), absSource), Direction.UP));
        helper.assertTrue(iface.getProxiedSignal(Direction.NORTH) == 0,
                "redstone signal forwarded without Redstone Transfer Chip");

        iface.installChip(new ItemStack(RemoteIORegistry.REDSTONE_TRANSFER_CHIP.get()));
        helper.assertTrue(iface.getProxiedSignal(Direction.NORTH) == 15,
                "redstone signal was not forwarded with Redstone Transfer Chip");

        // Skylight starts closed (opaque), opens when powered.
        BlockState closed = level.getBlockState(absSkylight);
        helper.assertTrue(!closed.getValue(SkylightBlock.OPEN) && !closed.propagatesSkylightDown(),
                "unpowered skylight should be closed and block skylight");

        helper.setBlock(skylightPos.east(), Blocks.REDSTONE_BLOCK);
        BlockState open = level.getBlockState(absSkylight);
        helper.assertTrue(open.getValue(SkylightBlock.OPEN) && open.propagatesSkylightDown(),
                "powered skylight should open and propagate skylight");
        helper.succeed();
    }

    private static void lavaHeaterFuelsFurnace(GameTestHelper helper) {
        BlockPos heaterPos = new BlockPos(3, 1, 3);
        BlockPos furnacePos = heaterPos.north();
        helper.setBlock(heaterPos.east(), Blocks.LAVA);
        helper.setBlock(heaterPos.west(), Blocks.LAVA);
        helper.setBlock(furnacePos, Blocks.FURNACE);
        helper.setBlock(heaterPos, RemoteIORegistry.LAVA_HEATER.get());

        ServerLevel level = helper.getLevel();
        BlockPos absHeater = helper.absolutePos(heaterPos);
        BlockPos absFurnace = helper.absolutePos(furnacePos);
        LavaHeaterBlockEntity heater = helper.getBlockEntity(heaterPos, LavaHeaterBlockEntity.class);
        heater.refreshActive();
        helper.assertTrue(level.getBlockState(absHeater).getValue(LavaHeaterBlock.ACTIVE),
                "Lava Heater did not activate beside 2 lava blocks");

        heater.heatAdjacentFurnaces(RemoteIORules.get().heaterBurnTicks());
        helper.assertTrue(level.getBlockState(absFurnace).getValue(AbstractFurnaceBlock.LIT),
                "Lava Heater did not light adjacent furnace");
        helper.succeed();
    }

    private static void pocketGadgetValidation(GameTestHelper helper) {
        BlockPos chestPos = new BlockPos(2, 1, 2);
        BlockPos deniedPos = new BlockPos(4, 1, 2);
        BlockPos ifacePos = new BlockPos(3, 1, 4);
        helper.setBlock(chestPos, Blocks.CHEST);
        helper.setBlock(deniedPos, Blocks.COMMAND_BLOCK);
        helper.setBlock(ifacePos, RemoteIORegistry.REMOTE_INTERFACE.get());

        ServerLevel level = helper.getLevel();
        BlockPos origin = helper.absolutePos(new BlockPos(1, 1, 1));
        ItemStack gadget = new ItemStack(RemoteIORegistry.POCKET_GADGET.get());
        BoundLocation okLoc = new BoundLocation(GlobalPos.of(level.dimension(), helper.absolutePos(chestPos)), Direction.UP);
        PocketGadgetItem.setLocation(gadget, okLoc);
        helper.assertTrue(okLoc.equals(PocketGadgetItem.getLocation(gadget)), "Remote Accessor lost BoundLocation");

        helper.assertTrue(RemoteInteraction.validate(level, origin, okLoc, 0, true, true) == RemoteInteraction.Status.OK,
                "valid chest target failed Remote Accessor validation");

        BoundLocation deniedLoc = new BoundLocation(GlobalPos.of(level.dimension(), helper.absolutePos(deniedPos)), Direction.UP);
        helper.assertTrue(RemoteInteraction.validate(level, origin, deniedLoc, 0, true, true) == RemoteInteraction.Status.DENIED,
                "command block should be DENIED for Remote Accessor");

        BoundLocation loopLoc = new BoundLocation(GlobalPos.of(level.dimension(), helper.absolutePos(ifacePos)), Direction.UP);
        helper.assertTrue(RemoteInteraction.validate(level, origin, loopLoc, 0, true, true) == RemoteInteraction.Status.LOOP,
                "Remote Interface should be LOOP for Remote Accessor");

        BoundLocation farLoc = new BoundLocation(GlobalPos.of(level.dimension(), new BlockPos(300000, 64, 300000)), Direction.UP);
        helper.assertTrue(RemoteInteraction.validate(level, origin, farLoc, 0, true, true) == RemoteInteraction.Status.UNLOADED,
                "unloaded far target should be UNLOADED for Remote Accessor");
        helper.succeed();
    }

    private RemoteIOGameTests() {
    }
}
