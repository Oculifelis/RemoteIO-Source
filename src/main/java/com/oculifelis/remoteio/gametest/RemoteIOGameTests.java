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
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.RegisterGameTestsEvent;
import net.minecraftforge.energy.EnergyStorage;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** GameTests for Remote Interface binding, capability forwarding, loop/deny/unloaded guards, and utilities. */
public final class RemoteIOGameTests {
    private static final Map<String, Consumer<GameTestHelper>> TESTS = new LinkedHashMap<>();
    static final Map<BlockPos, EnergyStorage> TEST_ENERGY_CELLS = new HashMap<>();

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
    }

    public static void init(IEventBus modBus) {
        modBus.addListener(RemoteIOGameTests::onRegisterTests);
        String enabled = System.getProperty("forge.enabledGameTestNamespaces", "");
        if (enabled.contains(RemoteIO.MOD_ID)) {
            MinecraftForge.EVENT_BUS.addGenericListener(BlockEntity.class, RemoteIOGameTests::onAttachTestCapabilities);
        }
    }

    private static final ResourceLocation TEST_ENERGY_KEY = new ResourceLocation(RemoteIO.MOD_ID, "test_energy_cell");

    private static void onAttachTestCapabilities(AttachCapabilitiesEvent<BlockEntity> event) {
        // Test-only energy sink on the Enchanting Table during runGameTestServer to verify real FE capability proxying.
        BlockEntity be = event.getObject();
        if (!be.getBlockState().is(Blocks.ENCHANTING_TABLE)) {
            return;
        }
        event.addCapability(TEST_ENERGY_KEY, new ICapabilityProvider() {
            @Override
            public <T> LazyOptional<T> getCapability(Capability<T> cap, @Nullable net.minecraft.core.Direction side) {
                EnergyStorage cell = TEST_ENERGY_CELLS.get(be.getBlockPos());
                if (cap != ForgeCapabilities.ENERGY || cell == null) {
                    return LazyOptional.empty();
                }
                return LazyOptional.of(() -> cell).cast();
            }
        });
    }

    @Nullable
    static <T> T cap(ServerLevel level, BlockPos pos, Capability<T> cap, @Nullable net.minecraft.core.Direction side) {
        BlockEntity be = level.getBlockEntity(pos);
        return be == null ? null : be.getCapability(cap, side).resolve().orElse(null);
    }

    private static void onRegisterTests(RegisterGameTestsEvent event) {
        event.register(RemoteIOGameTests.class);
    }

    @GameTestGenerator
    public static Collection<TestFunction> generateTests() {
        List<TestFunction> functions = new ArrayList<>();
        TESTS.forEach((name, fn) -> functions.add(new TestFunction(
                RemoteIO.MOD_ID, RemoteIO.MOD_ID + "." + name, RemoteIO.id("platform").toString(), Rotation.NONE,
                120, 0L, true, fn)));
        return functions;
    }

    static int insertItems(IItemHandler handler, ItemStack stack) {
        ItemStack rest = ItemHandlerHelper.insertItem(handler, stack.copy(), false);
        return stack.getCount() - rest.getCount();
    }

    static int extractItems(IItemHandler handler, net.minecraft.world.item.Item item, int amount) {
        int taken = 0;
        for (int slot = 0; slot < handler.getSlots() && taken < amount; slot++) {
            if (handler.getStackInSlot(slot).is(item)) {
                taken += handler.extractItem(slot, amount - taken, false).getCount();
            }
        }
        return taken;
    }

    private static void bindingAndRecursionGuard(GameTestHelper helper) {
        BlockPos ifaceAPos = new BlockPos(1, 1, 1);
        BlockPos ifaceBPos = new BlockPos(3, 1, 1);
        BlockPos chestPos = new BlockPos(5, 1, 1);
        helper.setBlock(ifaceAPos, RemoteIORegistry.REMOTE_INTERFACE.get());
        helper.setBlock(ifaceBPos, RemoteIORegistry.REMOTE_INTERFACE.get());
        helper.setBlock(chestPos, Blocks.CHEST);

        ServerLevel level = helper.getLevel();
        RemoteInterfaceBlockEntity ifaceA = ((RemoteInterfaceBlockEntity) helper.getBlockEntity(ifaceAPos));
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
        RemoteInterfaceBlockEntity iface = ((RemoteInterfaceBlockEntity) helper.getBlockEntity(ifacePos));
        ChestBlockEntity chest = ((ChestBlockEntity) helper.getBlockEntity(chestPos));

        iface.bind(new BoundLocation(GlobalPos.of(level.dimension(), absChest), Direction.UP));

        // Without Item Transfer Chip, item capability must be null.
        helper.assertTrue(cap(level, absIface, ForgeCapabilities.ITEM_HANDLER, Direction.UP) == null,
                "item capability exposed without Item Transfer Chip");

        // Install Item Transfer Chip -> capability forwards into the remote chest.
        helper.assertTrue(iface.installChip(new ItemStack(RemoteIORegistry.ITEM_TRANSFER_CHIP.get()))
                        == RemoteInterfaceBlockEntity.InstallResult.INSTALLED,
                "failed to install Item Transfer Chip");

        IItemHandler handler = cap(level, absIface, ForgeCapabilities.ITEM_HANDLER, Direction.UP);
        helper.assertTrue(handler != null, "item capability was null after installing Item Transfer Chip");

        int inserted = insertItems(handler, new ItemStack(Items.DIAMOND, 5));
        helper.assertTrue(inserted == 5, "expected 5 diamonds inserted, got " + inserted);
        helper.assertTrue(chest.getItem(0).is(Items.DIAMOND) && chest.getItem(0).getCount() == 5,
                "chest did not receive 5 diamonds through Remote Interface");

        // Removing the chip invalidates capability immediately.
        iface.removeChipByCapability(ChipDefinition.CAP_ITEM);
        helper.assertTrue(cap(level, absIface, ForgeCapabilities.ITEM_HANDLER, Direction.UP) == null,
                "item capability remained after removing Item Transfer Chip");
        helper.succeed();
    }

    private static void energyCapabilityForwarding(GameTestHelper helper) {
        BlockPos ifacePos = new BlockPos(1, 1, 3);
        BlockPos cellPos = new BlockPos(5, 1, 3);
        helper.setBlock(ifacePos, RemoteIORegistry.REMOTE_INTERFACE.get());
        helper.setBlock(cellPos, Blocks.ENCHANTING_TABLE);

        ServerLevel level = helper.getLevel();
        BlockPos absIface = helper.absolutePos(ifacePos);
        BlockPos absCell = helper.absolutePos(cellPos);
        EnergyStorage cell = new EnergyStorage(10000, 1000);
        TEST_ENERGY_CELLS.put(absCell, cell);

        try {
            RemoteInterfaceBlockEntity iface = ((RemoteInterfaceBlockEntity) helper.getBlockEntity(ifacePos));
            iface.bind(new BoundLocation(GlobalPos.of(level.dimension(), absCell), Direction.UP));

            // No Energy Transfer Chip -> null.
            helper.assertTrue(cap(level, absIface, ForgeCapabilities.ENERGY, Direction.UP) == null,
                    "energy capability exposed without Energy Transfer Chip");

            iface.installChip(new ItemStack(RemoteIORegistry.ENERGY_TRANSFER_CHIP.get()));
            IEnergyStorage proxied = cap(level, absIface, ForgeCapabilities.ENERGY, Direction.UP);
            helper.assertTrue(proxied != null, "energy capability null after installing Energy Transfer Chip");

            int accepted = proxied.receiveEnergy(400, false);
            helper.assertTrue(accepted == 400, "expected 400 FE accepted, got " + accepted);
            helper.assertTrue(cell.getEnergyStored() == 400,
                    "target energy cell expected 400 FE, got " + cell.getEnergyStored());

            iface.removeChipByCapability(ChipDefinition.CAP_ENERGY);
            helper.assertTrue(cap(level, absIface, ForgeCapabilities.ENERGY, Direction.UP) == null,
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
        WaterReservoirBlockEntity reservoir = ((WaterReservoirBlockEntity) helper.getBlockEntity(reservoirPos));
        reservoir.refreshActive();
        helper.assertTrue(level.getBlockState(absReservoir).getValue(WaterReservoirBlock.ACTIVE),
                "Water Reservoir did not activate beside 2 water blocks");

        RemoteInterfaceBlockEntity iface = ((RemoteInterfaceBlockEntity) helper.getBlockEntity(ifacePos));
        iface.bind(new BoundLocation(GlobalPos.of(level.dimension(), absReservoir), Direction.UP));
        iface.installChip(new ItemStack(RemoteIORegistry.FLUID_TRANSFER_CHIP.get()));

        IFluidHandler fluid = cap(level, absIface, ForgeCapabilities.FLUID_HANDLER, Direction.UP);
        helper.assertTrue(fluid != null, "fluid capability null when proxying active Water Reservoir");
        int drained = fluid.drain(new FluidStack(Fluids.WATER, 1000), IFluidHandler.FluidAction.EXECUTE).getAmount();
        helper.assertTrue(drained == 1000, "expected 1000 mB water drained, got " + drained);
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
        RemoteInterfaceBlockEntity iface = ((RemoteInterfaceBlockEntity) helper.getBlockEntity(ifacePos));

        // Bedrock is in remoteio:proxy_denied; binding must be rejected.
        BoundLocation deniedLoc = new BoundLocation(GlobalPos.of(level.dimension(), absDenied), Direction.UP);
        helper.assertTrue(iface.bind(deniedLoc) == RemoteInterfaceBlockEntity.BindResult.DENIED,
                "binding to proxy_denied block (bedrock) should return DENIED");

        // Even if target was bound before being replaced with a denied block, capability lookup returns null.
        helper.setBlock(deniedPos, Blocks.CHEST);
        helper.assertTrue(iface.bind(deniedLoc) == RemoteInterfaceBlockEntity.BindResult.BOUND,
                "binding to chest before replacement failed");
        iface.installChip(new ItemStack(RemoteIORegistry.ITEM_TRANSFER_CHIP.get()));
        helper.assertTrue(cap(level, absIface, ForgeCapabilities.ITEM_HANDLER, Direction.UP) != null,
                "expected chest capability before replacing with bedrock");

        helper.setBlock(deniedPos, Blocks.BEDROCK);
        iface.invalidateProxyCapabilities();
        helper.assertTrue(cap(level, absIface, ForgeCapabilities.ITEM_HANDLER, Direction.UP) == null,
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
        RemoteInterfaceBlockEntity iface = ((RemoteInterfaceBlockEntity) helper.getBlockEntity(ifacePos));
        iface.installChip(new ItemStack(RemoteIORegistry.ITEM_TRANSFER_CHIP.get()));

        // Missing (air) target returns null safely.
        iface.bind(new BoundLocation(GlobalPos.of(level.dimension(), absAir), Direction.UP));
        helper.assertTrue(cap(level, absIface, ForgeCapabilities.ITEM_HANDLER, Direction.UP) == null,
                "air target must return null item capability");

        // Unloaded far chunk must return null without force-loading.
        BlockPos farUnloaded = new BlockPos(300000, 64, 300000);
        helper.assertTrue(!level.isLoaded(farUnloaded), "expected far test chunk to be unloaded");
        iface.bind(new BoundLocation(GlobalPos.of(level.dimension(), farUnloaded), Direction.UP));
        helper.assertTrue(cap(level, absIface, ForgeCapabilities.ITEM_HANDLER, Direction.UP) == null,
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

        RemoteInterfaceBlockEntity iface = ((RemoteInterfaceBlockEntity) helper.getBlockEntity(ifacePos));
        iface.bind(new BoundLocation(GlobalPos.of(level.dimension(), absSource), Direction.UP));
        helper.assertTrue(iface.getProxiedSignal(Direction.NORTH) == 0,
                "redstone signal forwarded without Redstone Transfer Chip");

        iface.installChip(new ItemStack(RemoteIORegistry.REDSTONE_TRANSFER_CHIP.get()));
        helper.assertTrue(iface.getProxiedSignal(Direction.NORTH) == 15,
                "redstone signal was not forwarded with Redstone Transfer Chip");

        // Skylight starts closed (opaque), opens when powered.
        BlockState closed = level.getBlockState(absSkylight);
        helper.assertTrue(!closed.getValue(SkylightBlock.OPEN) && !closed.propagatesSkylightDown(level, absSkylight),
                "unpowered skylight should be closed and block skylight");

        helper.setBlock(skylightPos.east(), Blocks.REDSTONE_BLOCK);
        BlockState open = level.getBlockState(absSkylight);
        helper.assertTrue(open.getValue(SkylightBlock.OPEN) && open.propagatesSkylightDown(level, absSkylight),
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
        LavaHeaterBlockEntity heater = ((LavaHeaterBlockEntity) helper.getBlockEntity(heaterPos));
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
