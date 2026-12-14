package com.oculifelis.remoteio.gametest;

import com.mojang.authlib.GameProfile;
import com.oculifelis.remoteio.RemoteAccessSessions;
import com.oculifelis.remoteio.RemoteIORegistry;
import com.oculifelis.remoteio.RemoteInteraction;
import com.oculifelis.remoteio.block.IntelligentWorkbenchBlockEntity;
import com.oculifelis.remoteio.block.IntelligentWorkbenchMenu;
import com.oculifelis.remoteio.block.LavaHeaterBlockEntity;
import com.oculifelis.remoteio.block.RemoteInterfaceBlock;
import com.oculifelis.remoteio.block.RemoteInterfaceBlockEntity;
import com.oculifelis.remoteio.block.RemoteInterfaceMenu;
import com.oculifelis.remoteio.block.SkylightBlock;
import com.oculifelis.remoteio.block.WaterReservoirBlockEntity;
import com.oculifelis.remoteio.data.BoundLocation;
import com.oculifelis.remoteio.data.ChipDefinition;
import com.oculifelis.remoteio.item.LocationChipItem;
import com.oculifelis.remoteio.item.PocketGadgetItem;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.RepeaterBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import org.jetbrains.annotations.Nullable;

/** Interaction, machine, persistence and recipe GameTests. */
final class RemoteIOMoreGameTests {
    private static Map<String, Consumer<GameTestHelper>> tests;

    static void register(Map<String, Consumer<GameTestHelper>> into) {
        tests = into;
        into.put("item_extraction_through_interface", RemoteIOMoreGameTests::itemExtraction);
        into.put("redstone_follows_rotation", RemoteIOMoreGameTests::redstoneFollowsRotation);
        into.put("comparator_level_forwarded", RemoteIOMoreGameTests::comparatorForwarded);
        into.put("skylight_group_opens_and_closes", RemoteIOMoreGameTests::skylightGroup);
        into.put("remote_access_uses_target", RemoteIOMoreGameTests::remoteAccessUsesTarget);
        into.put("remote_access_needs_chip_and_no_sneak", RemoteIOMoreGameTests::remoteAccessRefusals);
        into.put("remote_camo_follows_target", RemoteIOMoreGameTests::remoteCamo);
        into.put("simple_camo_chip_stores_block", RemoteIOMoreGameTests::simpleCamo);
        into.put("simple_camo_refuses_denied_blocks", RemoteIOMoreGameTests::simpleCamoDenied);
        into.put("chip_installs_by_hand", RemoteIOMoreGameTests::chipInstallByHand);
        into.put("chip_slots_fill_and_allow_duplicates", RemoteIOMoreGameTests::chipSlotsFull);
        into.put("chips_drop_when_broken", RemoteIOMoreGameTests::chipsDrop);
        into.put("interface_save_round_trip", RemoteIOMoreGameTests::interfaceRoundTrip);
        into.put("io_tool_turns_sides", RemoteIOMoreGameTests::ioToolRotates);
        into.put("menu_buttons_turn_sides", RemoteIOMoreGameTests::menuButtons);
        into.put("menu_removes_and_installs_chips", RemoteIOMoreGameTests::menuQuickMove);
        into.put("menu_slots_take_matching_kind", RemoteIOMoreGameTests::menuSlotKinds);
        into.put("reservoir_needs_two_water", RemoteIOMoreGameTests::reservoirThreshold);
        into.put("reservoir_fills_cauldron", RemoteIOMoreGameTests::reservoirFillsCauldron);
        into.put("heater_needs_two_lava_and_lights_furnace", RemoteIOMoreGameTests::heaterThreshold);
        into.put("workbench_grid_saves", RemoteIOMoreGameTests::workbenchSaves);
        into.put("workbench_grid_drops", RemoteIOMoreGameTests::workbenchDrops);
        into.put("remote_accessor_range_rule", RemoteIOMoreGameTests::accessorRange);
        into.put("remote_accessor_uses_target", RemoteIOMoreGameTests::accessorUsesTarget);
        into.put("remote_accessor_bind_refusals", RemoteIOMoreGameTests::accessorBindRefusals);
        into.put("location_chip_binds_interface", RemoteIOMoreGameTests::locationChipBinds);
        into.put("workbench_menu_persists_and_no_dupe", RemoteIOMoreGameTests::workbenchMenuPersistsAndNoDupe);
        into.put("remote_container_valid_at_distance", RemoteIOMoreGameTests::remoteContainerValidAtDistance);
        into.put("menu_unbind_clears_target", RemoteIOMoreGameTests::menuUnbindClearsTarget);
        into.put("simple_camo_splits_stack", RemoteIOMoreGameTests::simpleCamoSplitsStack);
        into.put("remote_camo_stale_and_denied_guard", RemoteIOMoreGameTests::remoteCamoStaleAndDeniedGuard);

        recipe("blank_plate", new String[]{"III"}, new String[]{"I=minecraft:iron_ingot"}, "remoteio:blank_plate", 1);
        recipe("energy_transfer_chip", new String[]{" B ", "ICI"}, new String[]{"B=remoteio:blank_plate", "I=minecraft:redstone", "C=remoteio:location_chip"}, "remoteio:energy_transfer_chip", 1);
        recipe("fluid_transfer_chip", new String[]{" B ", "ICI"}, new String[]{"B=remoteio:blank_plate", "I=minecraft:bucket", "C=remoteio:location_chip"}, "remoteio:fluid_transfer_chip", 1);
        recipe("intelligent_workbench", new String[]{"AB"}, new String[]{"A=minecraft:crafting_table", "B=remoteio:location_chip"}, "remoteio:intelligent_workbench", 1);
        recipe("io_tool", new String[]{" I ", "RSI", "IR "}, new String[]{"I=minecraft:iron_ingot", "R=minecraft:redstone", "S=minecraft:stick"}, "remoteio:io_tool", 1);
        recipe("item_transfer_chip", new String[]{" B ", "ICI"}, new String[]{"B=remoteio:blank_plate", "I=minecraft:chest", "C=remoteio:location_chip"}, "remoteio:item_transfer_chip", 1);
        recipe("lava_heater", new String[]{"SIS", "ILI", "SIS"}, new String[]{"S=minecraft:stone", "I=minecraft:iron_bars", "L=minecraft:lava_bucket"}, "remoteio:lava_heater", 1);
        recipe("location_chip", new String[]{"R", "P", "G"}, new String[]{"R=minecraft:redstone", "P=minecraft:paper", "G=minecraft:gold_nugget"}, "remoteio:location_chip", 1);
        recipe("pocket_gadget", new String[]{" I ", "ECE", " T "}, new String[]{"I=remoteio:remote_interface", "E=minecraft:ender_pearl", "C=remoteio:location_chip", "T=remoteio:wireless_transmitter"}, "remoteio:pocket_gadget", 1);
        recipe("redstone_transfer_chip", new String[]{" B ", " C ", " I "}, new String[]{"B=remoteio:blank_plate", "I=minecraft:redstone_block", "C=remoteio:location_chip"}, "remoteio:redstone_transfer_chip", 1);
        recipe("remote_access_upgrade", new String[]{"B", "C", "R"}, new String[]{"B=remoteio:blank_plate", "C=remoteio:location_chip", "R=remoteio:wireless_transmitter"}, "remoteio:remote_access_upgrade", 1);
        recipe("remote_camouflage_upgrade", new String[]{" B ", "ICI"}, new String[]{"B=remoteio:blank_plate", "I=minecraft:ender_pearl", "C=remoteio:location_chip"}, "remoteio:remote_camouflage_upgrade", 1);
        recipe("remote_interface", new String[]{" E ", "RGR", "RRR"}, new String[]{"E=minecraft:ender_pearl", "R=minecraft:redstone", "G=minecraft:gold_block"}, "remoteio:remote_interface", 1);
        recipe("simple_camouflage_upgrade", new String[]{" B ", "GCG"}, new String[]{"B=remoteio:blank_plate", "G=minecraft:glass", "C=remoteio:location_chip"}, "remoteio:simple_camouflage_upgrade", 1);
        recipe("skylight", new String[]{"SGS", "GRG", "S S"}, new String[]{"S=minecraft:stone", "G=minecraft:glass", "R=minecraft:redstone"}, "remoteio:skylight", 1);
        recipe("water_reservoir", new String[]{"SGS", "GWG", "SGS"}, new String[]{"S=minecraft:stone", "G=minecraft:glass", "W=minecraft:water_bucket"}, "remoteio:water_reservoir", 1);
        recipe("wireless_transmitter", new String[]{" E ", "S  ", "IRI"}, new String[]{"E=minecraft:ender_pearl", "S=minecraft:stick", "I=minecraft:iron_ingot", "R=minecraft:redstone"}, "remoteio:wireless_transmitter", 1);
    }

    // ---- helpers ----

    private static BoundLocation at(GameTestHelper helper, BlockPos relative) {
        return new BoundLocation(GlobalPos.of(helper.getLevel().dimension(), helper.absolutePos(relative)), Direction.UP);
    }

    private static RemoteInterfaceBlockEntity iface(GameTestHelper helper, BlockPos relative) {
        helper.setBlock(relative, RemoteIORegistry.REMOTE_INTERFACE.get());
        return helper.getBlockEntity(relative, RemoteInterfaceBlockEntity.class);
    }

    private static BlockHitResult hit(GameTestHelper helper, BlockPos relative, Direction face) {
        BlockPos abs = helper.absolutePos(relative);
        return new BlockHitResult(Vec3.atCenterOf(abs), face, abs, false);
    }

    private static InteractionResult useItem(GameTestHelper helper, Player player, ItemStack stack, BlockPos relative) {
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        return stack.useOn(new UseOnContext(helper.getLevel(), player, InteractionHand.MAIN_HAND, stack,
                hit(helper, relative, Direction.UP)));
    }

    private static BlockState floorLever() {
        return Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.FLOOR);
    }

    private static boolean leverOn(GameTestHelper helper, BlockPos relative) {
        return helper.getBlockState(relative).getValue(LeverBlock.POWERED);
    }

    private static Item item(String id) {
        return BuiltInRegistries.ITEM.getValue(Identifier.parse(id));
    }

    private static void recipe(String name, String[] pattern, String[] keys, String result, int count) {
        tests.put("recipe_" + name, helper -> {
            Map<Character, Item> key = new HashMap<>();
            for (String k : keys) {
                key.put(k.charAt(0), item(k.substring(2)));
            }
            NonNullList<ItemStack> grid = NonNullList.withSize(9, ItemStack.EMPTY);
            for (int row = 0; row < pattern.length; row++) {
                for (int col = 0; col < pattern[row].length(); col++) {
                    Item ingredient = key.get(pattern[row].charAt(col));
                    if (ingredient != null) {
                        grid.set(row * 3 + col, new ItemStack(ingredient));
                    }
                }
            }
            ServerLevel level = helper.getLevel();
            CraftingInput input = CraftingInput.of(3, 3, grid);
            ItemStack out = level.recipeAccess().getRecipeFor(RecipeType.CRAFTING, input, level)
                    .map(h -> h.value().assemble(input)).orElse(ItemStack.EMPTY);
            helper.assertTrue(out.is(item(result)) && out.getCount() == count,
                    "recipe " + name + " gave " + out + " instead of " + count + " " + result);
            helper.succeed();
        });
    }

    // ---- forwarding ----

    private static void itemExtraction(GameTestHelper helper) {
        BlockPos chestPos = new BlockPos(5, 1, 2);
        helper.setBlock(chestPos, Blocks.CHEST);
        ChestBlockEntity chest = helper.getBlockEntity(chestPos, ChestBlockEntity.class);
        chest.setItem(0, new ItemStack(Items.IRON_INGOT, 10));
        RemoteInterfaceBlockEntity iface = iface(helper, new BlockPos(1, 1, 2));
        iface.bind(at(helper, chestPos));
        iface.installChip(new ItemStack(RemoteIORegistry.ITEM_TRANSFER_CHIP.get()));
        iface.rotate(1);
        ResourceHandler<ItemResource> handler = helper.getLevel().getCapability(Capabilities.Item.BLOCK,
                helper.absolutePos(new BlockPos(1, 1, 2)), Direction.EAST);
        helper.assertTrue(handler != null, "no item handler on the interface");
        try (Transaction tx = Transaction.openRoot()) {
            int taken = handler.extract(ItemResource.of(Items.IRON_INGOT), 4, tx);
            helper.assertTrue(taken == 4, "expected 4 ingots pulled through the interface, got " + taken);
            tx.commit();
        }
        helper.assertTrue(chest.getItem(0).getCount() == 6, "chest should hold 6 ingots after the pull");
        helper.succeed();
    }

    private static void redstoneFollowsRotation(GameTestHelper helper) {
        BlockPos repeaterPos = new BlockPos(5, 1, 4);
        BlockPos ifacePos = new BlockPos(1, 1, 4);
        helper.setBlock(repeaterPos, Blocks.REPEATER.defaultBlockState()
                .setValue(RepeaterBlock.FACING, Direction.NORTH).setValue(RepeaterBlock.POWERED, true));
        RemoteInterfaceBlockEntity iface = iface(helper, ifacePos);
        iface.bind(at(helper, repeaterPos));
        BlockPos absIface = helper.absolutePos(ifacePos);
        helper.assertFalse(helper.getBlockState(ifacePos).shouldRedstoneWireConnectTo(helper.getLevel(), absIface, Direction.NORTH),
                "redstone should not connect without Redstone Transfer Chip");
        iface.installChip(new ItemStack(RemoteIORegistry.REDSTONE_TRANSFER_CHIP.get()));
        helper.assertTrue(helper.getBlockState(ifacePos).shouldRedstoneWireConnectTo(helper.getLevel(), absIface, Direction.NORTH),
                "redstone should connect once Redstone Transfer Chip is installed");
        helper.assertTrue(iface.getProxiedSignal(Direction.NORTH) == 15, "unturned interface should pass north power");
        helper.assertTrue(iface.getProxiedSignal(Direction.EAST) == 0, "unturned interface should not pass east power");
        iface.rotate(1);
        helper.assertTrue(iface.getProxiedSignal(Direction.EAST) == 15, "a clockwise quarter turn should move north power to east");
        helper.assertTrue(iface.getProxiedSignal(Direction.NORTH) == 0, "a clockwise quarter turn should stop north power");
        helper.succeed();
    }

    private static void comparatorForwarded(GameTestHelper helper) {
        BlockPos chestPos = new BlockPos(5, 1, 2);
        helper.setBlock(chestPos, Blocks.CHEST);
        helper.getBlockEntity(chestPos, ChestBlockEntity.class).setItem(0, new ItemStack(Items.DIAMOND, 64));
        RemoteInterfaceBlockEntity iface = iface(helper, new BlockPos(1, 1, 2));
        iface.bind(at(helper, chestPos));
        helper.assertTrue(iface.getProxiedAnalogSignal(Direction.NORTH) == 0, "comparator level passed without chip");
        iface.installChip(new ItemStack(RemoteIORegistry.REDSTONE_TRANSFER_CHIP.get()));
        helper.assertTrue(iface.getProxiedAnalogSignal(Direction.NORTH) > 0, "chest comparator level not passed");
        helper.succeed();
    }

    private static void skylightGroup(GameTestHelper helper) {
        BlockPos a = new BlockPos(2, 2, 4);
        BlockPos b = a.east();
        BlockPos c = b.east();
        helper.setBlock(a, RemoteIORegistry.SKYLIGHT.get());
        helper.setBlock(b, RemoteIORegistry.SKYLIGHT.get());
        helper.setBlock(c, RemoteIORegistry.SKYLIGHT.get());
        helper.setBlock(a.west(), Blocks.REDSTONE_BLOCK);
        for (BlockPos p : new BlockPos[]{a, b, c}) {
            helper.assertTrue(helper.getBlockState(p).getValue(SkylightBlock.OPEN), "skylight at " + p + " did not open with its group");
        }
        helper.setBlock(a.west(), Blocks.AIR);
        for (BlockPos p : new BlockPos[]{a, b, c}) {
            helper.assertFalse(helper.getBlockState(p).getValue(SkylightBlock.OPEN), "skylight at " + p + " stayed open without power");
        }
        helper.succeed();
    }

    // ---- remote access ----

    private static void remoteAccessUsesTarget(GameTestHelper helper) {
        BlockPos leverPos = new BlockPos(5, 1, 4);
        BlockPos ifacePos = new BlockPos(1, 1, 4);
        helper.setBlock(leverPos, floorLever());
        RemoteInterfaceBlockEntity iface = iface(helper, ifacePos);
        iface.bind(at(helper, leverPos));
        iface.installChip(new ItemStack(RemoteIORegistry.REMOTE_ACCESS_UPGRADE.get()));
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        helper.getBlockState(ifacePos).useWithoutItem(helper.getLevel(), player, hit(helper, ifacePos, Direction.NORTH));
        helper.assertTrue(leverOn(helper, leverPos), "remote access did not pull the bound lever");
        helper.succeed();
    }

    private static void remoteAccessRefusals(GameTestHelper helper) {
        BlockPos leverPos = new BlockPos(5, 1, 4);
        BlockPos ifacePos = new BlockPos(1, 1, 4);
        helper.setBlock(leverPos, floorLever());
        RemoteInterfaceBlockEntity iface = iface(helper, ifacePos);
        iface.bind(at(helper, leverPos));
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        helper.getBlockState(ifacePos).useWithoutItem(helper.getLevel(), player, hit(helper, ifacePos, Direction.NORTH));
        helper.assertFalse(leverOn(helper, leverPos), "lever pulled without a Remote Access Upgrade");
        iface.installChip(new ItemStack(RemoteIORegistry.REMOTE_ACCESS_UPGRADE.get()));
        player.setShiftKeyDown(true);
        helper.getBlockState(ifacePos).useWithoutItem(helper.getLevel(), player, hit(helper, ifacePos, Direction.NORTH));
        helper.assertFalse(leverOn(helper, leverPos), "lever pulled while sneaking");
        helper.succeed();
    }

    // ---- camouflage ----

    private static void remoteCamo(GameTestHelper helper) {
        BlockPos targetPos = new BlockPos(5, 1, 4);
        helper.setBlock(targetPos, Blocks.OAK_PLANKS);
        RemoteInterfaceBlockEntity iface = iface(helper, new BlockPos(1, 1, 4));
        iface.bind(at(helper, targetPos));
        helper.assertTrue(iface.camo() == null, "camouflage shown without an upgrade");
        iface.installChip(new ItemStack(RemoteIORegistry.REMOTE_CAMOUFLAGE_UPGRADE.get()));
        helper.assertTrue(iface.camo() != null && iface.camo().is(Blocks.OAK_PLANKS), "remote camouflage did not copy the target");
        iface.serverTick();
        helper.setBlock(targetPos, Blocks.STONE);
        iface.serverTick();
        helper.assertTrue(iface.camo() != null && iface.camo().is(Blocks.STONE), "remote camouflage did not follow a target change");
        helper.setBlock(targetPos, Blocks.AIR);
        iface.serverTick();
        helper.assertTrue(iface.camo() == null, "remote camouflage stayed after the target was removed");
        helper.succeed();
    }

    private static void simpleCamo(GameTestHelper helper) {
        BlockPos stonePos = new BlockPos(5, 1, 4);
        helper.setBlock(stonePos, Blocks.BRICKS);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setShiftKeyDown(true);
        ItemStack chip = new ItemStack(RemoteIORegistry.SIMPLE_CAMOUFLAGE_UPGRADE.get());
        useItem(helper, player, chip, stonePos);
        BlockState stored = chip.get(RemoteIORegistry.CAMO_STATE.get());
        helper.assertTrue(stored != null && stored.is(Blocks.BRICKS), "simple camouflage chip did not store the block");
        RemoteInterfaceBlockEntity iface = iface(helper, new BlockPos(1, 1, 4));
        iface.installChip(chip);
        helper.assertTrue(iface.camo() != null && iface.camo().is(Blocks.BRICKS), "interface did not take the chip's camouflage");
        iface.removeChipByCapability(ChipDefinition.CAP_SIMPLE_CAMO);
        helper.assertTrue(iface.camo() == null, "camouflage stayed after the chip was removed");
        helper.succeed();
    }

    private static void simpleCamoDenied(GameTestHelper helper) {
        BlockPos spawnerPos = new BlockPos(5, 1, 4);
        BlockPos ifacePos = new BlockPos(2, 1, 4);
        helper.setBlock(spawnerPos, Blocks.SPAWNER);
        iface(helper, ifacePos);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setShiftKeyDown(true);
        ItemStack chip = new ItemStack(RemoteIORegistry.SIMPLE_CAMOUFLAGE_UPGRADE.get());
        useItem(helper, player, chip, spawnerPos);
        helper.assertTrue(chip.get(RemoteIORegistry.CAMO_STATE.get()) == null, "spawner accepted as camouflage");
        useItem(helper, player, chip, ifacePos);
        helper.assertTrue(chip.get(RemoteIORegistry.CAMO_STATE.get()) == null, "Remote Interface accepted as camouflage");
        helper.succeed();
    }

    // ---- chips ----

    private static void chipInstallByHand(GameTestHelper helper) {
        BlockPos ifacePos = new BlockPos(2, 1, 2);
        RemoteInterfaceBlockEntity iface = iface(helper, ifacePos);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack chips = new ItemStack(RemoteIORegistry.FLUID_TRANSFER_CHIP.get(), 3);
        player.setItemInHand(InteractionHand.MAIN_HAND, chips);
        helper.getBlockState(ifacePos).useItemOn(chips, helper.getLevel(), player, InteractionHand.MAIN_HAND,
                hit(helper, ifacePos, Direction.UP));
        helper.assertTrue(chips.getCount() == 2, "installing should use one chip, left " + chips.getCount());
        helper.assertTrue(iface.transferChips().getItem(0).is(RemoteIORegistry.FLUID_TRANSFER_CHIP.get()),
                "chip not in the first transfer slot");
        ItemStack upgrade = new ItemStack(RemoteIORegistry.REMOTE_ACCESS_UPGRADE.get());
        helper.getBlockState(ifacePos).useItemOn(upgrade, helper.getLevel(), player, InteractionHand.MAIN_HAND,
                hit(helper, ifacePos, Direction.UP));
        helper.assertTrue(iface.upgradeChips().getItem(0).is(RemoteIORegistry.REMOTE_ACCESS_UPGRADE.get()),
                "upgrade not in the first upgrade slot");
        helper.succeed();
    }

    private static void chipSlotsFull(GameTestHelper helper) {
        RemoteInterfaceBlockEntity iface = iface(helper, new BlockPos(2, 1, 2));
        for (int i = 0; i < RemoteInterfaceBlockEntity.CHIP_SLOTS; i++) {
            helper.assertTrue(iface.installChip(new ItemStack(RemoteIORegistry.ITEM_TRANSFER_CHIP.get()))
                    == RemoteInterfaceBlockEntity.InstallResult.INSTALLED, "duplicate chip " + i + " refused");
        }
        helper.assertTrue(iface.installChip(new ItemStack(RemoteIORegistry.ENERGY_TRANSFER_CHIP.get()))
                == RemoteInterfaceBlockEntity.InstallResult.FULL, "tenth transfer chip should be refused as FULL");
        helper.assertTrue(iface.installChip(new ItemStack(RemoteIORegistry.REMOTE_ACCESS_UPGRADE.get()))
                == RemoteInterfaceBlockEntity.InstallResult.INSTALLED, "upgrade slots should be separate from transfer slots");
        helper.assertTrue(iface.installChip(new ItemStack(Items.DIRT))
                == RemoteInterfaceBlockEntity.InstallResult.INVALID, "dirt accepted as a chip");
        helper.succeed();
    }

    private static void chipsDrop(GameTestHelper helper) {
        BlockPos ifacePos = new BlockPos(4, 1, 4);
        RemoteInterfaceBlockEntity iface = iface(helper, ifacePos);
        iface.installChip(new ItemStack(RemoteIORegistry.ITEM_TRANSFER_CHIP.get()));
        iface.installChip(new ItemStack(RemoteIORegistry.REMOTE_ACCESS_UPGRADE.get()));
        helper.destroyBlock(ifacePos);
        helper.assertItemEntityPresent(RemoteIORegistry.ITEM_TRANSFER_CHIP.get(), ifacePos, 2.0D);
        helper.assertItemEntityPresent(RemoteIORegistry.REMOTE_ACCESS_UPGRADE.get(), ifacePos, 2.0D);
        helper.succeed();
    }

    private static void interfaceRoundTrip(GameTestHelper helper) {
        BlockPos chestPos = new BlockPos(5, 1, 2);
        helper.setBlock(chestPos, Blocks.CHEST);
        RemoteInterfaceBlockEntity iface = iface(helper, new BlockPos(1, 1, 2));
        BoundLocation loc = at(helper, chestPos);
        iface.bind(loc);
        iface.installChip(new ItemStack(RemoteIORegistry.ITEM_TRANSFER_CHIP.get()));
        iface.installChip(new ItemStack(RemoteIORegistry.REMOTE_ACCESS_UPGRADE.get()));
        iface.setRotation(3);
        HolderLookup.Provider registries = helper.getLevel().registryAccess();
        CompoundTag tag = iface.saveCustomOnly(registries);
        RemoteInterfaceBlockEntity copy = new RemoteInterfaceBlockEntity(BlockPos.ZERO,
                RemoteIORegistry.REMOTE_INTERFACE.get().defaultBlockState());
        copy.loadCustomOnly(TagValueInput.create(ProblemReporter.DISCARDING, registries, tag));
        helper.assertTrue(loc.equals(copy.target()), "target lost on save");
        helper.assertTrue(copy.rotation() == 3, "rotation lost on save");
        helper.assertTrue(copy.transferChips().getItem(0).is(RemoteIORegistry.ITEM_TRANSFER_CHIP.get()), "transfer chip lost on save");
        helper.assertTrue(copy.upgradeChips().getItem(0).is(RemoteIORegistry.REMOTE_ACCESS_UPGRADE.get()), "upgrade chip lost on save");
        helper.succeed();
    }

    // ---- IO tool and menu ----

    private static void ioToolRotates(GameTestHelper helper) {
        BlockPos ifacePos = new BlockPos(2, 1, 2);
        RemoteInterfaceBlockEntity iface = iface(helper, ifacePos);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack tool = new ItemStack(RemoteIORegistry.IO_TOOL.get());
        useItem(helper, player, tool, ifacePos);
        helper.assertTrue(iface.rotation() == 1, "IO Tool did not turn the interface");
        for (int i = 0; i < 3; i++) {
            useItem(helper, player, tool, ifacePos);
        }
        helper.assertTrue(iface.rotation() == 0, "four turns should come back to the start, got " + iface.rotation());
        player.setShiftKeyDown(true);
        useItem(helper, player, tool, ifacePos);
        helper.assertTrue(iface.rotation() == 0, "sneak use should open the screen, not turn the interface");
        helper.succeed();
    }

    private static void menuButtons(GameTestHelper helper) {
        RemoteInterfaceBlockEntity iface = iface(helper, new BlockPos(2, 1, 2));
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        RemoteInterfaceMenu menu = new RemoteInterfaceMenu(1, player.getInventory(), iface);
        helper.assertTrue(menu.clickMenuButton(player, RemoteInterfaceMenu.BUTTON_ROTATE_RIGHT), "right button refused");
        helper.assertTrue(iface.rotation() == 1 && menu.rotation() == 1, "right button did not turn the interface");
        menu.clickMenuButton(player, RemoteInterfaceMenu.BUTTON_ROTATE_LEFT);
        menu.clickMenuButton(player, RemoteInterfaceMenu.BUTTON_ROTATE_LEFT);
        helper.assertTrue(iface.rotation() == 3, "left button should wrap to 3, got " + iface.rotation());
        helper.assertFalse(menu.clickMenuButton(player, 7), "unknown button accepted");
        helper.succeed();
    }

    private static void menuQuickMove(GameTestHelper helper) {
        BlockPos chestPos = new BlockPos(5, 1, 2);
        BlockPos ifacePos = new BlockPos(1, 1, 2);
        helper.setBlock(chestPos, Blocks.CHEST);
        RemoteInterfaceBlockEntity iface = iface(helper, ifacePos);
        iface.bind(at(helper, chestPos));
        iface.installChip(new ItemStack(RemoteIORegistry.ITEM_TRANSFER_CHIP.get()));
        ServerLevel level = helper.getLevel();
        BlockPos abs = helper.absolutePos(ifacePos);
        helper.assertTrue(level.getCapability(Capabilities.Item.BLOCK, abs, Direction.UP) != null, "no item handler before removal");
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.getInventory().clearContent();
        RemoteInterfaceMenu menu = new RemoteInterfaceMenu(1, player.getInventory(), iface);
        menu.quickMoveStack(player, 0);
        helper.assertTrue(iface.transferChips().getItem(0).isEmpty(), "chip still in the interface after shift-click");
        helper.assertTrue(player.getInventory().countItem(RemoteIORegistry.ITEM_TRANSFER_CHIP.get()) == 1,
                "chip did not reach the player");
        helper.assertTrue(level.getCapability(Capabilities.Item.BLOCK, abs, Direction.UP) == null,
                "item handler stayed after the chip was taken out");
        int hotbarZero = RemoteInterfaceBlockEntity.CHIP_SLOTS * 2 + 27;
        player.getInventory().clearContent();
        player.getInventory().setItem(0, new ItemStack(RemoteIORegistry.REMOTE_CAMOUFLAGE_UPGRADE.get()));
        menu.quickMoveStack(player, hotbarZero);
        helper.assertTrue(iface.upgradeChips().getItem(0).is(RemoteIORegistry.REMOTE_CAMOUFLAGE_UPGRADE.get()),
                "shift-click did not put the upgrade in the upgrade slots");
        helper.succeed();
    }

    private static void menuSlotKinds(GameTestHelper helper) {
        RemoteInterfaceBlockEntity iface = iface(helper, new BlockPos(2, 1, 2));
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        RemoteInterfaceMenu menu = new RemoteInterfaceMenu(1, player.getInventory(), iface);
        ItemStack transfer = new ItemStack(RemoteIORegistry.ENERGY_TRANSFER_CHIP.get());
        ItemStack upgrade = new ItemStack(RemoteIORegistry.REMOTE_ACCESS_UPGRADE.get());
        helper.assertTrue(menu.getSlot(0).mayPlace(transfer), "transfer slot refused a transfer chip");
        helper.assertFalse(menu.getSlot(0).mayPlace(upgrade), "transfer slot took an upgrade");
        helper.assertTrue(menu.getSlot(RemoteInterfaceBlockEntity.CHIP_SLOTS).mayPlace(upgrade), "upgrade slot refused an upgrade");
        helper.assertFalse(menu.getSlot(RemoteInterfaceBlockEntity.CHIP_SLOTS).mayPlace(transfer), "upgrade slot took a transfer chip");
        helper.assertFalse(menu.getSlot(0).mayPlace(new ItemStack(Items.STONE)), "chip slot took stone");
        helper.succeed();
    }

    // ---- machines ----

    private static void reservoirThreshold(GameTestHelper helper) {
        BlockPos pos = new BlockPos(4, 1, 4);
        helper.setBlock(pos, RemoteIORegistry.WATER_RESERVOIR.get());
        helper.setBlock(pos.east(), Blocks.WATER);
        WaterReservoirBlockEntity reservoir = helper.getBlockEntity(pos, WaterReservoirBlockEntity.class);
        reservoir.refreshActive();
        helper.assertFalse(reservoir.isActive(), "reservoir active beside one water block");
        helper.assertTrue(reservoir.getFluidHandler(Direction.UP) == null, "inactive reservoir offered water");
        helper.setBlock(pos.west(), Blocks.WATER);
        reservoir.refreshActive();
        helper.assertTrue(reservoir.isActive(), "reservoir inactive beside two water blocks");
        helper.assertTrue(reservoir.getFluidHandler(Direction.UP) != null, "active reservoir offered no water");
        helper.succeed();
    }

    private static void reservoirFillsCauldron(GameTestHelper helper) {
        BlockPos pos = new BlockPos(4, 1, 4);
        BlockPos cauldron = pos.north();
        helper.setBlock(cauldron, Blocks.CAULDRON);
        helper.setBlock(pos.east(), Blocks.WATER);
        helper.setBlock(pos.west(), Blocks.WATER);
        helper.setBlock(pos, RemoteIORegistry.WATER_RESERVOIR.get());
        helper.succeedWhen(() -> helper.assertBlockPresent(Blocks.WATER_CAULDRON, cauldron));
    }

    private static void heaterThreshold(GameTestHelper helper) {
        BlockPos pos = new BlockPos(4, 1, 4);
        BlockPos furnace = pos.north();
        helper.setBlock(furnace, Blocks.BLAST_FURNACE);
        helper.setBlock(pos, RemoteIORegistry.LAVA_HEATER.get());
        helper.setBlock(pos.east(), Blocks.LAVA);
        LavaHeaterBlockEntity heater = helper.getBlockEntity(pos, LavaHeaterBlockEntity.class);
        heater.refreshActive();
        helper.assertFalse(heater.isActive(), "heater active beside one lava block");
        helper.setBlock(pos.west(), Blocks.LAVA);
        helper.succeedWhen(() -> helper.assertTrue(
                helper.getBlockState(furnace).getValue(AbstractFurnaceBlock.LIT), "blast furnace not lit by the heater"));
    }

    // ---- workbench ----

    private static void workbenchSaves(GameTestHelper helper) {
        BlockPos pos = new BlockPos(2, 1, 2);
        helper.setBlock(pos, RemoteIORegistry.INTELLIGENT_WORKBENCH.get());
        IntelligentWorkbenchBlockEntity bench = helper.getBlockEntity(pos, IntelligentWorkbenchBlockEntity.class);
        bench.setGridItem(0, new ItemStack(Items.OAK_PLANKS, 3));
        bench.setGridItem(8, new ItemStack(Items.STICK));
        HolderLookup.Provider registries = helper.getLevel().registryAccess();
        CompoundTag tag = bench.saveCustomOnly(registries);
        IntelligentWorkbenchBlockEntity copy = new IntelligentWorkbenchBlockEntity(BlockPos.ZERO,
                RemoteIORegistry.INTELLIGENT_WORKBENCH.get().defaultBlockState());
        copy.loadCustomOnly(TagValueInput.create(ProblemReporter.DISCARDING, registries, tag));
        helper.assertTrue(copy.getGridItem(0).is(Items.OAK_PLANKS) && copy.getGridItem(0).getCount() == 3, "grid slot 0 lost on save");
        helper.assertTrue(copy.getGridItem(8).is(Items.STICK), "grid slot 8 lost on save");
        helper.assertTrue(copy.getGridItem(4).isEmpty(), "empty grid slot filled on load");
        helper.succeed();
    }

    private static void workbenchDrops(GameTestHelper helper) {
        BlockPos pos = new BlockPos(4, 1, 4);
        helper.setBlock(pos, RemoteIORegistry.INTELLIGENT_WORKBENCH.get());
        helper.getBlockEntity(pos, IntelligentWorkbenchBlockEntity.class).setGridItem(4, new ItemStack(Items.DIAMOND, 2));
        helper.destroyBlock(pos);
        helper.assertItemEntityPresent(Items.DIAMOND, pos, 2.0D);
        helper.succeed();
    }

    // ---- remote accessor and location chip ----

    private static void accessorRange(GameTestHelper helper) {
        BlockPos chestPos = new BlockPos(6, 1, 6);
        helper.setBlock(chestPos, Blocks.CHEST);
        ServerLevel level = helper.getLevel();
        BlockPos origin = helper.absolutePos(new BlockPos(1, 1, 1));
        BoundLocation loc = at(helper, chestPos);
        helper.assertTrue(RemoteInteraction.validate(level, origin, loc, 4, true, true) == RemoteInteraction.Status.OUT_OF_RANGE,
                "target 7 blocks away passed a 4 block range");
        helper.assertTrue(RemoteInteraction.validate(level, origin, loc, 10, true, true) == RemoteInteraction.Status.OK,
                "target 7 blocks away failed a 10 block range");
        helper.assertTrue(RemoteInteraction.validate(level, origin, loc, 0, true, true) == RemoteInteraction.Status.OK,
                "range 0 should mean unlimited");
        BoundLocation nether = new BoundLocation(GlobalPos.of(Level.NETHER, helper.absolutePos(chestPos)), Direction.UP);
        helper.assertTrue(RemoteInteraction.validate(level, origin, nether, 0, false, true) == RemoteInteraction.Status.OUT_OF_RANGE,
                "other dimension passed with cross-dimension off");
        helper.succeed();
    }

    private static void accessorUsesTarget(GameTestHelper helper) {
        BlockPos leverPos = new BlockPos(5, 1, 4);
        helper.setBlock(leverPos, floorLever());
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack accessor = new ItemStack(RemoteIORegistry.POCKET_GADGET.get());
        PocketGadgetItem.setLocation(accessor, at(helper, leverPos));
        player.setItemInHand(InteractionHand.MAIN_HAND, accessor);
        accessor.getItem().use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        helper.assertTrue(leverOn(helper, leverPos), "Remote Accessor did not pull the bound lever");
        helper.succeed();
    }

    private static void accessorBindRefusals(GameTestHelper helper) {
        BlockPos ifacePos = new BlockPos(2, 1, 2);
        BlockPos commandPos = new BlockPos(4, 1, 2);
        BlockPos chestPos = new BlockPos(6, 1, 2);
        iface(helper, ifacePos);
        helper.setBlock(commandPos, Blocks.COMMAND_BLOCK);
        helper.setBlock(chestPos, Blocks.CHEST);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setShiftKeyDown(true);
        ItemStack accessor = new ItemStack(RemoteIORegistry.POCKET_GADGET.get());
        useItem(helper, player, accessor, ifacePos);
        helper.assertTrue(PocketGadgetItem.getLocation(accessor) == null, "Remote Accessor bound to a Remote Interface");
        useItem(helper, player, accessor, commandPos);
        helper.assertTrue(PocketGadgetItem.getLocation(accessor) == null, "Remote Accessor bound to a command block");
        useItem(helper, player, accessor, chestPos);
        BoundLocation loc = PocketGadgetItem.getLocation(accessor);
        helper.assertTrue(loc != null && loc.pos().equals(helper.absolutePos(chestPos)), "Remote Accessor did not bind to a chest");
        helper.succeed();
    }

    private static void locationChipBinds(GameTestHelper helper) {
        BlockPos chestPos = new BlockPos(5, 1, 2);
        BlockPos ifacePos = new BlockPos(1, 1, 2);
        helper.setBlock(chestPos, Blocks.CHEST);
        RemoteInterfaceBlockEntity iface = iface(helper, ifacePos);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack chip = new ItemStack(RemoteIORegistry.LOCATION_CHIP.get());
        player.setShiftKeyDown(true);
        useItem(helper, player, chip, chestPos);
        helper.assertTrue(LocationChipItem.getLocation(chip) != null, "location chip did not store the chest");
        player.setShiftKeyDown(false);
        useItem(helper, player, chip, ifacePos);
        helper.assertTrue(iface.target() != null && iface.target().pos().equals(helper.absolutePos(chestPos)),
                "location chip did not bind the interface");
        helper.succeed();
    }

    // ---- audit regression tests ----

    private static ServerPlayer mockServerPlayer(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(
                new GameProfile(UUID.randomUUID(), "remoteio-test"), false);
        ServerPlayer player = new ServerPlayer(level.getServer(), level, cookie.gameProfile(), cookie.clientInformation());
        Connection conn = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(conn);
        new ServerGamePacketListenerImpl(level.getServer(), conn, player, cookie) {
            @Override
            public void send(Packet<?> packet, @Nullable ChannelFutureListener listener) {
            }
        };
        return player;
    }

    private static void workbenchMenuPersistsAndNoDupe(GameTestHelper helper) {
        BlockPos pos = new BlockPos(2, 1, 2);
        helper.setBlock(pos, RemoteIORegistry.INTELLIGENT_WORKBENCH.get());
        IntelligentWorkbenchBlockEntity bench = helper.getBlockEntity(pos, IntelligentWorkbenchBlockEntity.class);
        ServerLevel level = helper.getLevel();
        BlockPos absPos = helper.absolutePos(pos);
        ContainerLevelAccess access = ContainerLevelAccess.create(level, absPos);

        ServerPlayer playerA = mockServerPlayer(helper);
        ServerPlayer playerB = mockServerPlayer(helper);
        IntelligentWorkbenchMenu menuA = new IntelligentWorkbenchMenu(1, playerA.getInventory(), access, bench);
        IntelligentWorkbenchMenu menuB = new IntelligentWorkbenchMenu(2, playerB.getInventory(), access, bench);

        // Putting items in player A's menu syncs live to both the block entity and player B's open menu.
        menuA.getSlot(1).set(new ItemStack(Items.DIAMOND, 4));
        helper.assertTrue(bench.getGridItem(0).is(Items.DIAMOND) && bench.getGridItem(0).getCount() == 4,
                "grid did not sync from menuA to block entity");
        helper.assertTrue(menuB.getSlot(1).getItem().is(Items.DIAMOND) && menuB.getSlot(1).getItem().getCount() == 4,
                "grid did not sync live to second viewer menuB");

        // Taking items out in menuA immediately clears them in menuB (no 2x duplication).
        menuA.getSlot(1).set(ItemStack.EMPTY);
        helper.assertTrue(menuB.getSlot(1).getItem().isEmpty(),
                "second viewer kept phantom copy after first viewer removed item");

        // Closing menuA must NOT wipe persisted items from the workbench.
        menuA.getSlot(1).set(new ItemStack(Items.EMERALD, 3));
        menuA.removed(playerA);
        menuB.removed(playerB);
        helper.assertTrue(bench.getGridItem(0).is(Items.EMERALD) && bench.getGridItem(0).getCount() == 3,
                "closing IntelligentWorkbenchMenu wiped persisted grid items");

        IntelligentWorkbenchMenu reopened = new IntelligentWorkbenchMenu(3, playerA.getInventory(), access, bench);
        helper.assertTrue(reopened.getSlot(1).getItem().is(Items.EMERALD) && reopened.getSlot(1).getItem().getCount() == 3,
                "reopening IntelligentWorkbenchMenu did not restore persisted items");
        reopened.removed(playerA);
        helper.succeed();
    }

    private static void remoteContainerValidAtDistance(GameTestHelper helper) {
        BlockPos ifacePos = new BlockPos(1, 1, 2);
        RemoteInterfaceBlockEntity iface = iface(helper, ifacePos);
        ServerLevel level = helper.getLevel();
        BlockPos absIface = helper.absolutePos(ifacePos);
        // Place the target chest 24 blocks away (outside vanilla's ~8.5-block container reach).
        BlockPos absChest = absIface.offset(24, 0, 0);
        BlockState previousAtChest = level.getBlockState(absChest);
        level.setBlock(absChest, Blocks.CHEST.defaultBlockState(), 3);
        BoundLocation chestLoc = new BoundLocation(GlobalPos.of(level.dimension(), absChest), Direction.UP);
        iface.bind(chestLoc);
        iface.installChip(new ItemStack(RemoteIORegistry.REMOTE_ACCESS_UPGRADE.get()));

        ServerPlayer player = mockServerPlayer(helper);
        try {
            // Place player 30 blocks away from the chest, holding a bound Remote Accessor.
            player.setPos(absChest.getX() + 30.5D, absChest.getY() + 1.0D, absChest.getZ() + 0.5D);
            ItemStack gadget = new ItemStack(RemoteIORegistry.POCKET_GADGET.get());
            PocketGadgetItem.setLocation(gadget, chestLoc);
            player.setItemInHand(InteractionHand.MAIN_HAND, gadget);

            gadget.getItem().use(level, player, InteractionHand.MAIN_HAND);
            helper.assertTrue(player.containerMenu != player.inventoryMenu,
                    "Remote Accessor did not open remote chest menu");
            helper.assertTrue(player.containerMenu.stillValid(player),
                    "remote chest menu failed stillValid at 30 blocks distance");

            // Dropping/removing the Remote Accessor must invalidate the remote menu.
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            helper.assertFalse(player.containerMenu.stillValid(player),
                    "remote chest menu stayed valid after removing Remote Accessor");
            player.closeContainer();

            // Remote Interface + Remote Access Upgrade keeps chest 24 blocks away valid while standing by the interface.
            player.setPos(absIface.getX() + 0.5D, absIface.getY() + 1.0D, absIface.getZ() + 0.5D);
            helper.getBlockState(ifacePos).useWithoutItem(level, player, hit(helper, ifacePos, Direction.NORTH));
            helper.assertTrue(player.containerMenu != player.inventoryMenu,
                    "Remote Interface did not open remote chest menu");
            helper.assertTrue(player.containerMenu.stillValid(player),
                    "Remote Interface chest menu failed stillValid at 24 blocks distance");

            // Unbinding the interface must invalidate the remote menu immediately.
            iface.unbind();
            helper.assertFalse(player.containerMenu.stillValid(player),
                    "Remote Interface chest menu stayed valid after unbinding");
            player.closeContainer();
            helper.succeed();
        } finally {
            RemoteAccessSessions.clear(player);
            level.setBlock(absChest, previousAtChest, 3);
        }
    }

    private static void menuUnbindClearsTarget(GameTestHelper helper) {
        BlockPos chestPos = new BlockPos(5, 1, 2);
        BlockPos ifacePos = new BlockPos(1, 1, 2);
        helper.setBlock(chestPos, Blocks.CHEST);
        RemoteInterfaceBlockEntity iface = iface(helper, ifacePos);
        iface.bind(at(helper, chestPos));
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        RemoteInterfaceMenu menu = new RemoteInterfaceMenu(1, player.getInventory(), iface);
        helper.assertTrue(menu.isBound(), "menu did not report bound state");
        helper.assertTrue(menu.clickMenuButton(player, RemoteInterfaceMenu.BUTTON_UNBIND), "unbind button refused");
        helper.assertTrue(iface.target() == null && !menu.isBound(), "unbind button did not clear target");
        helper.assertFalse(helper.getBlockState(ifacePos).getValue(RemoteInterfaceBlock.BOUND),
                "unbind did not flip blockstate bound=false");
        helper.succeed();
    }

    private static void simpleCamoSplitsStack(GameTestHelper helper) {
        BlockPos bricksPos = new BlockPos(4, 1, 4);
        helper.setBlock(bricksPos, Blocks.BRICKS);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.getInventory().clearContent();
        player.setShiftKeyDown(true);
        ItemStack stack = new ItemStack(RemoteIORegistry.SIMPLE_CAMOUFLAGE_UPGRADE.get(), 3);
        useItem(helper, player, stack, bricksPos);
        helper.assertTrue(stack.getCount() == 2 && stack.get(RemoteIORegistry.CAMO_STATE.get()) == null,
                "remaining stack should stay size 2 and unimprinted");
        boolean foundImprinted = false;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack invStack = player.getInventory().getItem(i);
            BlockState camo = invStack.get(RemoteIORegistry.CAMO_STATE.get());
            if (invStack.is(RemoteIORegistry.SIMPLE_CAMOUFLAGE_UPGRADE.get()) && camo != null && camo.is(Blocks.BRICKS)) {
                foundImprinted = true;
                break;
            }
        }
        helper.assertTrue(foundImprinted, "imprinted single Simple Camouflage chip not given to player");
        helper.succeed();
    }

    private static void remoteCamoStaleAndDeniedGuard(GameTestHelper helper) {
        BlockPos targetPos = new BlockPos(5, 1, 4);
        helper.setBlock(targetPos, Blocks.OAK_PLANKS);
        RemoteInterfaceBlockEntity iface = iface(helper, new BlockPos(1, 1, 4));
        iface.bind(at(helper, targetPos));
        iface.installChip(new ItemStack(RemoteIORegistry.REMOTE_CAMOUFLAGE_UPGRADE.get()));
        helper.assertTrue(iface.camo() != null && iface.camo().is(Blocks.OAK_PLANKS), "initial remote camo missing");

        // Replacing target with proxy_denied (bedrock) must clear camo.
        helper.setBlock(targetPos, Blocks.BEDROCK);
        iface.serverTick();
        helper.assertTrue(iface.camo() == null, "remote camo did not reject proxy_denied block");

        // Reloading an interface with stale NBT camo whose target chunk is unloaded must clear camo on first tick.
        helper.setBlock(targetPos, Blocks.OAK_PLANKS);
        iface.serverTick();
        helper.assertTrue(iface.camo() != null && iface.camo().is(Blocks.OAK_PLANKS), "remote camo did not restore");
        BlockPos farUnloaded = new BlockPos(300000, 64, 300000);
        HolderLookup.Provider registries = helper.getLevel().registryAccess();
        CompoundTag saved = iface.saveCustomOnly(registries);
        iface.bind(new BoundLocation(GlobalPos.of(helper.getLevel().dimension(), farUnloaded), Direction.UP));
        // Re-inject stale Camo tag into a reloaded copy pointing at the unloaded chunk.
        CompoundTag stale = iface.saveCustomOnly(registries);
        stale.put("Camo", saved.get("Camo").copy());
        iface.loadCustomOnly(TagValueInput.create(ProblemReporter.DISCARDING, registries, stale));
        helper.assertTrue(iface.camo() != null, "test setup failed to inject stale camo");
        iface.serverTick();
        helper.assertTrue(iface.camo() == null, "first serverTick did not clear stale camo for unloaded target");
        helper.succeed();
    }

    private RemoteIOMoreGameTests() {
    }
}
