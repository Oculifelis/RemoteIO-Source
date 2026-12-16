package com.oculifelis.remoteio.gametest;

import com.fundamentum.event.FEvents;
import com.oculifelis.remoteio.RemoteIOEvents;
import com.oculifelis.remoteio.RemoteIORegistry;
import com.oculifelis.remoteio.block.RemoteInterfaceBlockEntity;
import com.oculifelis.remoteio.data.BoundLocation;
import com.oculifelis.remoteio.crafting.LocationChipCopyRecipe;
import com.oculifelis.remoteio.item.LocationChipItem;
import com.oculifelis.remoteio.item.PocketGadgetItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.inventory.ContainerLevelAccess;
import com.oculifelis.remoteio.block.IntelligentWorkbenchBlockEntity;
import com.oculifelis.remoteio.block.IntelligentWorkbenchMenu;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import net.neoforged.neoforge.transfer.energy.SimpleEnergyHandler;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** GameTests for the 3.1.0 features. */
final class RemoteIONextGameTests {
    /** Events heard while a test is listening; null when no test listens. */
    private static List<Record> heard;
    /** When true, the listener cancels every cancellable RemoteIO event it hears. */
    private static boolean cancelAll;
    private static boolean listening;

    static void register(Map<String, Consumer<GameTestHelper>> into) {
        into.put("event_interface_bound_fires_once", RemoteIONextGameTests::eventBoundOnce);
        into.put("event_remote_access_can_be_cancelled", RemoteIONextGameTests::eventRemoteAccessCancel);
        into.put("event_accessor_use_can_be_cancelled", RemoteIONextGameTests::eventAccessorCancel);
        into.put("event_chip_installed_fires", RemoteIONextGameTests::eventChipInstalled);
        into.put("location_chip_copy_recipe", RemoteIONextGameTests::locationChipCopy);
        into.put("energy_push_splits_at_rate", RemoteIONextGameTests::energyPushRate);
        into.put("energy_push_off_and_unloaded_move_nothing", RemoteIONextGameTests::energyPushOff);
        into.put("energy_push_menu_button", RemoteIONextGameTests::energyPushButton);
        into.put("workbench_cycles_matching_recipes", RemoteIONextGameTests::workbenchCycles);
        into.put("workbench_grid_drops_on_break", RemoteIONextGameTests::workbenchDrops);
        into.put("held_bucket_fills_from_far_cauldron", RemoteIONextGameTests::heldBucketInterface);
        into.put("accessor_passes_offhand_item", RemoteIONextGameTests::heldBucketAccessor);
        into.put("denied_held_item_uses_empty_hand", RemoteIONextGameTests::heldDenied);
        into.put("held_item_out_of_range_refused", RemoteIONextGameTests::heldOutOfRange);
        into.put("interface_status_follows_target", RemoteIONextGameTests::statusLook);
    }

    // ---- helpers ----

    static BoundLocation at(GameTestHelper helper, BlockPos relative) {
        return new BoundLocation(GlobalPos.of(helper.getLevel().dimension(), helper.absolutePos(relative)), Direction.UP);
    }

    static RemoteInterfaceBlockEntity iface(GameTestHelper helper, BlockPos relative) {
        helper.setBlock(relative, RemoteIORegistry.REMOTE_INTERFACE.get());
        return helper.getBlockEntity(relative, RemoteInterfaceBlockEntity.class);
    }

    static BlockHitResult hit(GameTestHelper helper, BlockPos relative, Direction face) {
        BlockPos abs = helper.absolutePos(relative);
        return new BlockHitResult(Vec3.atCenterOf(abs), face, abs, false);
    }

    static InteractionResult useItem(GameTestHelper helper, Player player, ItemStack stack, BlockPos relative) {
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        return stack.useOn(new UseOnContext(helper.getLevel(), player, InteractionHand.MAIN_HAND, stack,
                hit(helper, relative, Direction.UP)));
    }

    static BlockState floorLever() {
        return Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.FLOOR);
    }

    static boolean leverOn(GameTestHelper helper, BlockPos relative) {
        return helper.getBlockState(relative).getValue(LeverBlock.POWERED);
    }

    private static synchronized void ensureListening() {
        if (listening) {
            return;
        }
        listening = true;
        RemoteIOEvents.init();
        FEvents.Listener<Record> l = (e, call) -> {
            if (heard != null) {
                heard.add(e);
                if (cancelAll && FEvents.type(e.getClass()).cancellable()) {
                    call.cancel();
                }
            }
        };
        FEvents.listen(RemoteIOEvents.InterfaceBound.class, l);
        FEvents.listen(RemoteIOEvents.RemoteAccess.class, l);
        FEvents.listen(RemoteIOEvents.AccessorUsed.class, l);
        FEvents.listen(RemoteIOEvents.ChipInstalled.class, l);
    }

    /** Runs the body with a fresh event list; the list holds every RemoteIO event the body posted. */
    private static List<Record> capture(boolean cancel, Runnable body) {
        ensureListening();
        List<Record> list = new ArrayList<>();
        heard = list;
        cancelAll = cancel;
        try {
            body.run();
        } finally {
            heard = null;
            cancelAll = false;
        }
        return list;
    }

    // ---- C11 events ----

    private static void eventBoundOnce(GameTestHelper helper) {
        BlockPos chestPos = new BlockPos(5, 1, 2);
        BlockPos ifacePos = new BlockPos(1, 1, 2);
        helper.setBlock(chestPos, Blocks.CHEST);
        RemoteInterfaceBlockEntity iface = iface(helper, ifacePos);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack chip = new ItemStack(RemoteIORegistry.LOCATION_CHIP.get());
        player.setShiftKeyDown(true);
        useItem(helper, player, chip, chestPos);
        player.setShiftKeyDown(false);
        List<Record> events = capture(false, () -> useItem(helper, player, chip, ifacePos));
        helper.assertTrue(iface.target() != null, "location chip did not bind the interface");
        long bound = events.stream().filter(e -> e instanceof RemoteIOEvents.InterfaceBound).count();
        helper.assertTrue(bound == 1, "interface_bound fired " + bound + " times");
        RemoteIOEvents.InterfaceBound e = (RemoteIOEvents.InterfaceBound) events.stream()
                .filter(x -> x instanceof RemoteIOEvents.InterfaceBound).findFirst().orElseThrow();
        helper.assertTrue(e.pos().equals(helper.absolutePos(ifacePos)), "interface_bound has the wrong interface pos");
        helper.assertTrue(e.targetPos().equals(helper.absolutePos(chestPos)), "interface_bound has the wrong target");
        helper.assertTrue(e.targetDimension().equals(helper.getLevel().dimension().identifier().toString()),
                "interface_bound has the wrong dimension");
        helper.succeed();
    }

    private static void eventRemoteAccessCancel(GameTestHelper helper) {
        BlockPos leverPos = new BlockPos(5, 1, 4);
        BlockPos ifacePos = new BlockPos(1, 1, 4);
        helper.setBlock(leverPos, floorLever());
        RemoteInterfaceBlockEntity iface = iface(helper, ifacePos);
        iface.bind(at(helper, leverPos));
        iface.installChip(new ItemStack(RemoteIORegistry.REMOTE_ACCESS_UPGRADE.get()));
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        List<Record> events = capture(true, () -> helper.getBlockState(ifacePos)
                .useWithoutItem(helper.getLevel(), player, hit(helper, ifacePos, Direction.NORTH)));
        helper.assertTrue(events.stream().anyMatch(e -> e instanceof RemoteIOEvents.RemoteAccess),
                "remote_access did not fire");
        helper.assertFalse(leverOn(helper, leverPos), "cancelled remote access still pulled the lever");
        capture(false, () -> helper.getBlockState(ifacePos)
                .useWithoutItem(helper.getLevel(), player, hit(helper, ifacePos, Direction.NORTH)));
        helper.assertTrue(leverOn(helper, leverPos), "remote access did not pull the lever when not cancelled");
        helper.succeed();
    }

    private static void eventAccessorCancel(GameTestHelper helper) {
        BlockPos leverPos = new BlockPos(5, 1, 4);
        helper.setBlock(leverPos, floorLever());
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack accessor = new ItemStack(RemoteIORegistry.POCKET_GADGET.get());
        PocketGadgetItem.setLocation(accessor, at(helper, leverPos));
        player.setItemInHand(InteractionHand.MAIN_HAND, accessor);
        List<Record> events = capture(true, () -> accessor.getItem().use(helper.getLevel(), player, InteractionHand.MAIN_HAND));
        helper.assertTrue(events.stream().anyMatch(e -> e instanceof RemoteIOEvents.AccessorUsed),
                "accessor_used did not fire");
        helper.assertFalse(leverOn(helper, leverPos), "cancelled Remote Accessor use still pulled the lever");
        helper.succeed();
    }

    private static void eventChipInstalled(GameTestHelper helper) {
        BlockPos ifacePos = new BlockPos(2, 1, 2);
        iface(helper, ifacePos);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack chip = new ItemStack(RemoteIORegistry.ITEM_TRANSFER_CHIP.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, chip);
        List<Record> events = capture(false, () -> helper.getBlockState(ifacePos).useItemOn(chip, helper.getLevel(),
                player, InteractionHand.MAIN_HAND, hit(helper, ifacePos, Direction.UP)));
        RemoteIOEvents.ChipInstalled e = (RemoteIOEvents.ChipInstalled) events.stream()
                .filter(x -> x instanceof RemoteIOEvents.ChipInstalled).findFirst().orElse(null);
        helper.assertTrue(e != null, "chip_installed did not fire");
        helper.assertTrue("item".equals(e.capability()), "chip_installed has capability " + e.capability());
        helper.assertTrue(e.chip().getCount() == 1, "chip_installed stack count is not 1");
        helper.succeed();
    }

    // ---- C1 copy recipe ----

    private static CraftingInput grid(ItemStack... stacks) {
        List<ItemStack> items = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            items.add(i < stacks.length ? stacks[i] : ItemStack.EMPTY);
        }
        return CraftingInput.of(3, 3, items);
    }

    private static void locationChipCopy(GameTestHelper helper) {
        LocationChipCopyRecipe r = LocationChipCopyRecipe.INSTANCE;
        BoundLocation loc = at(helper, new BlockPos(3, 1, 3));
        ItemStack bound = new ItemStack(RemoteIORegistry.LOCATION_CHIP.get());
        LocationChipItem.setLocation(bound, loc);
        ItemStack blank = new ItemStack(RemoteIORegistry.LOCATION_CHIP.get());
        ItemStack bound2 = bound.copy();

        CraftingInput good = grid(bound, ItemStack.EMPTY, blank);
        helper.assertTrue(r.matches(good, helper.getLevel()), "bound + blank did not match");
        ItemStack out = r.assemble(good);
        helper.assertTrue(loc.equals(LocationChipItem.getLocation(out)) && out.getCount() == 1, "copy has a different target");
        var rest = r.getRemainingItems(good);
        helper.assertTrue(loc.equals(LocationChipItem.getLocation(rest.get(0))), "original bound chip was not kept");
        helper.assertTrue(rest.get(2).isEmpty(), "blank chip was kept");
        helper.assertFalse(r.matches(grid(blank, blank.copy()), helper.getLevel()), "blank + blank matched");
        helper.assertFalse(r.matches(grid(bound, bound2), helper.getLevel()), "bound + bound matched");
        helper.assertFalse(r.matches(grid(bound), helper.getLevel()), "bound alone matched");
        helper.assertFalse(r.matches(grid(bound, blank, blank.copy()), helper.getLevel()), "bound + two blanks matched");
        helper.assertFalse(r.matches(grid(bound, new ItemStack(net.minecraft.world.item.Items.PAPER)), helper.getLevel()),
                "bound + paper matched");
        var loaded = helper.getLevel().getServer().getRecipeManager()
                .byKey(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.RECIPE,
                        com.oculifelis.remoteio.RemoteIO.id("location_chip_copy")));
        helper.assertTrue(loaded.isPresent(), "location_chip_copy recipe JSON did not load");
        helper.succeed();
    }

    // ---- C4 energy push ----

    private static SimpleEnergyHandler cell(GameTestHelper helper, BlockPos relative, int stored) {
        helper.setBlock(relative, Blocks.COPPER_BLOCK.weathering().unaffected());
        SimpleEnergyHandler h = new SimpleEnergyHandler(1_000_000, 1_000_000, 1_000_000, stored);
        RemoteIOGameTests.TEST_ENERGY_CELLS.put(helper.absolutePos(relative), h);
        return h;
    }

    private static void dropCells(GameTestHelper helper, BlockPos... rel) {
        for (BlockPos p : rel) {
            RemoteIOGameTests.TEST_ENERGY_CELLS.remove(helper.absolutePos(p));
        }
    }

    private static void energyPushRate(GameTestHelper helper) {
        BlockPos ifacePos = new BlockPos(2, 1, 2);
        BlockPos sourcePos = new BlockPos(6, 1, 6);
        BlockPos sinkA = new BlockPos(1, 1, 2);
        BlockPos sinkB = new BlockPos(3, 1, 2);
        try {
            SimpleEnergyHandler source = cell(helper, sourcePos, 50_000);
            SimpleEnergyHandler a = cell(helper, sinkA, 0);
            SimpleEnergyHandler b = cell(helper, sinkB, 0);
            RemoteInterfaceBlockEntity iface = iface(helper, ifacePos);
            iface.bind(at(helper, sourcePos));
            iface.installChip(new ItemStack(RemoteIORegistry.ENERGY_TRANSFER_CHIP.get()));
            iface.setEnergyPush(true);
            int moved = iface.pushEnergy();
            helper.assertTrue(moved == 1000, "push moved " + moved + " FE, expected the 1000 FE/t chip rate");
            helper.assertTrue(a.getAmountAsInt() == 500 && b.getAmountAsInt() == 500,
                    "push split " + a.getAmountAsInt() + "/" + b.getAmountAsInt() + ", expected 500/500");
            helper.assertTrue(source.getAmountAsInt() == 49_000, "source holds " + source.getAmountAsInt());
            source.set(300);
            moved = iface.pushEnergy();
            helper.assertTrue(moved == 300 && source.getAmountAsInt() == 0, "push of a nearly empty source moved " + moved);
        } finally {
            dropCells(helper, sourcePos, sinkA, sinkB);
        }
        helper.succeed();
    }

    private static void energyPushOff(GameTestHelper helper) {
        BlockPos ifacePos = new BlockPos(2, 1, 2);
        BlockPos sourcePos = new BlockPos(6, 1, 6);
        BlockPos sinkA = new BlockPos(1, 1, 2);
        try {
            cell(helper, sourcePos, 50_000);
            SimpleEnergyHandler a = cell(helper, sinkA, 0);
            RemoteInterfaceBlockEntity iface = iface(helper, ifacePos);
            iface.bind(at(helper, sourcePos));
            iface.installChip(new ItemStack(RemoteIORegistry.ENERGY_TRANSFER_CHIP.get()));
            helper.assertTrue(iface.pushEnergy() == 0 && a.getAmountAsInt() == 0, "push moved FE while off");
            iface.setEnergyPush(true);
            BlockPos far = helper.absolutePos(sourcePos).offset(40_000, 0, 40_000);
            iface.bind(new BoundLocation(GlobalPos.of(helper.getLevel().dimension(), far), Direction.UP));
            helper.assertTrue(iface.pushEnergy() == 0 && a.getAmountAsInt() == 0, "push moved FE from an unloaded target");
        } finally {
            dropCells(helper, sourcePos, sinkA);
        }
        helper.succeed();
    }

    private static void energyPushButton(GameTestHelper helper) {
        BlockPos ifacePos = new BlockPos(2, 1, 2);
        RemoteInterfaceBlockEntity iface = iface(helper, ifacePos);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        var menu = new com.oculifelis.remoteio.block.RemoteInterfaceMenu(1, player.getInventory(), iface);
        helper.assertFalse(menu.clickMenuButton(player, com.oculifelis.remoteio.block.RemoteInterfaceMenu.BUTTON_ENERGY_PUSH),
                "push toggled without an Energy Transfer Chip");
        helper.assertTrue(menu.pushState() == 0, "push state shown without an Energy Transfer Chip");
        iface.installChip(new ItemStack(RemoteIORegistry.ENERGY_TRANSFER_CHIP.get()));
        helper.assertTrue(menu.clickMenuButton(player, com.oculifelis.remoteio.block.RemoteInterfaceMenu.BUTTON_ENERGY_PUSH),
                "push button refused with an Energy Transfer Chip");
        helper.assertTrue(iface.energyPush() && menu.pushState() == 2, "push did not turn on");
        net.minecraft.nbt.CompoundTag tag = iface.saveWithoutMetadata(helper.getLevel().registryAccess());
        helper.assertTrue(tag.getBooleanOr("EnergyPush", false), "push setting not saved");
        helper.succeed();
    }

    // ---- C2 workbench cycling ----

    private static net.minecraft.world.item.crafting.RecipeHolder<net.minecraft.world.item.crafting.CraftingRecipe> testRecipe(
            String path, net.minecraft.world.item.Item result) {
        var recipe = new net.minecraft.world.item.crafting.ShapelessRecipe(
                new net.minecraft.world.item.crafting.Recipe.CommonInfo(false),
                new net.minecraft.world.item.crafting.CraftingRecipe.CraftingBookInfo(
                        net.minecraft.world.item.crafting.CraftingBookCategory.MISC, ""),
                new net.minecraft.world.item.ItemStackTemplate(result),
                List.of(net.minecraft.world.item.crafting.Ingredient.of(Items.DEAD_BUSH)));
        return new net.minecraft.world.item.crafting.RecipeHolder<>(
                net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.RECIPE,
                        com.oculifelis.remoteio.RemoteIO.id(path)), recipe);
    }

    private static void workbenchCycles(GameTestHelper helper) {
        BlockPos pos = new BlockPos(2, 1, 2);
        helper.setBlock(pos, RemoteIORegistry.INTELLIGENT_WORKBENCH.get());
        var bench = (IntelligentWorkbenchBlockEntity) helper.getBlockEntity(pos, IntelligentWorkbenchBlockEntity.class);
        var first = testRecipe("test_cycle_a", Items.DIAMOND);
        var second = testRecipe("test_cycle_b", Items.EMERALD);
        IntelligentWorkbenchMenu.TEST_RECIPES.add(first);
        IntelligentWorkbenchMenu.TEST_RECIPES.add(second);
        try {
            bench.setGridItem(0, new ItemStack(Items.DEAD_BUSH, 2));
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            player.getInventory().clearContent();
            var menu = new IntelligentWorkbenchMenu(1, player.getInventory(),
                    ContainerLevelAccess.create(helper.getLevel(), helper.absolutePos(pos)), bench);
            helper.assertTrue(menu.recipeCount() == 2, "expected 2 matching recipes, got " + menu.recipeCount());
            helper.assertTrue(menu.getSlot(0).getItem().is(Items.DIAMOND), "first match not offered first");
            helper.assertTrue(menu.clickMenuButton(player, IntelligentWorkbenchMenu.BUTTON_NEXT), "next refused");
            helper.assertTrue(menu.getSlot(0).getItem().is(Items.EMERALD) && menu.recipeIndex() == 1, "next did not cycle");
            menu.clickMenuButton(player, IntelligentWorkbenchMenu.BUTTON_NEXT);
            helper.assertTrue(menu.getSlot(0).getItem().is(Items.DIAMOND) && menu.recipeIndex() == 0, "next did not wrap");
            menu.clickMenuButton(player, IntelligentWorkbenchMenu.BUTTON_PREVIOUS);
            helper.assertTrue(menu.getSlot(0).getItem().is(Items.EMERALD), "previous did not wrap");

            menu.clicked(0, 0, net.minecraft.world.inventory.ContainerInput.PICKUP, player);
            helper.assertTrue(menu.getCarried().is(Items.EMERALD) && menu.getCarried().getCount() == 1,
                    "taking the result gave " + menu.getCarried());
            helper.assertTrue(bench.getGridItem(0).getCount() == 1, "grid not used once: " + bench.getGridItem(0));
            helper.assertTrue(menu.getSlot(0).getItem().is(Items.EMERALD), "chosen recipe not kept after crafting");

            menu.clicked(0, 0, net.minecraft.world.inventory.ContainerInput.QUICK_MOVE, player);
            int emeralds = player.getInventory().countItem(Items.EMERALD) + (menu.getCarried().is(Items.EMERALD) ? menu.getCarried().getCount() : 0);
            helper.assertTrue(emeralds == 2, "two dead bushes made " + emeralds + " emeralds");
            helper.assertTrue(player.getInventory().countItem(Items.DIAMOND) == 0, "shift-click made the other result");
            helper.assertTrue(bench.getGridItem(0).isEmpty() && menu.getSlot(0).getItem().isEmpty(), "grid not empty after shift-click");
            helper.assertTrue(menu.recipeCount() == 0, "matches left on an empty grid");
            menu.removed(player);
        } finally {
            IntelligentWorkbenchMenu.TEST_RECIPES.remove(first);
            IntelligentWorkbenchMenu.TEST_RECIPES.remove(second);
        }
        helper.succeed();
    }

    private static void workbenchDrops(GameTestHelper helper) {
        BlockPos pos = new BlockPos(2, 1, 2);
        helper.setBlock(pos, RemoteIORegistry.INTELLIGENT_WORKBENCH.get());
        var bench = (IntelligentWorkbenchBlockEntity) helper.getBlockEntity(pos, IntelligentWorkbenchBlockEntity.class);
        bench.setGridItem(4, new ItemStack(Items.DEAD_BUSH, 3));
        var tag = bench.getUpdateTag(helper.getLevel().registryAccess());
        helper.assertTrue(tag.contains("Grid"), "grid missing from the client update");
        helper.destroyBlock(pos);
        helper.assertItemEntityPresent(Items.DEAD_BUSH, pos, 2.0D);
        helper.succeed();
    }

    // ---- C3 held item ----

    private static BlockState fullWaterCauldron() {
        return Blocks.WATER_CAULDRON.defaultBlockState()
                .setValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL, 3);
    }

    private static void heldBucketInterface(GameTestHelper helper) {
        BlockPos cauldronPos = new BlockPos(5, 1, 4);
        BlockPos ifacePos = new BlockPos(1, 1, 4);
        helper.setBlock(cauldronPos, fullWaterCauldron());
        RemoteInterfaceBlockEntity iface = iface(helper, ifacePos);
        iface.bind(at(helper, cauldronPos));
        iface.installChip(new ItemStack(RemoteIORegistry.REMOTE_ACCESS_UPGRADE.get()));
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack bucket = new ItemStack(Items.BUCKET);
        player.setItemInHand(InteractionHand.MAIN_HAND, bucket);
        InteractionResult result = helper.getBlockState(ifacePos).useItemOn(bucket, helper.getLevel(), player,
                InteractionHand.MAIN_HAND, hit(helper, ifacePos, Direction.NORTH));
        helper.assertTrue(result.consumesAction(), "bucket use on the interface returned " + result);
        helper.assertTrue(player.getMainHandItem().is(Items.WATER_BUCKET), "hand holds " + player.getMainHandItem());
        helper.assertBlockPresent(Blocks.CAULDRON, cauldronPos);
        helper.succeed();
    }

    private static void heldBucketAccessor(GameTestHelper helper) {
        BlockPos cauldronPos = new BlockPos(5, 1, 4);
        helper.setBlock(cauldronPos, fullWaterCauldron());
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack accessor = new ItemStack(RemoteIORegistry.POCKET_GADGET.get());
        PocketGadgetItem.setLocation(accessor, at(helper, cauldronPos));
        player.setItemInHand(InteractionHand.MAIN_HAND, accessor);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.BUCKET));
        accessor.getItem().use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        helper.assertTrue(player.getOffhandItem().is(Items.WATER_BUCKET), "offhand holds " + player.getOffhandItem());
        helper.assertTrue(player.getMainHandItem().is(RemoteIORegistry.POCKET_GADGET.get()), "accessor left the hand");
        helper.assertBlockPresent(Blocks.CAULDRON, cauldronPos);
        helper.succeed();
    }

    private static void heldDenied(GameTestHelper helper) {
        BlockPos leverPos = new BlockPos(5, 1, 4);
        BlockPos ifacePos = new BlockPos(1, 1, 4);
        helper.setBlock(leverPos, floorLever());
        RemoteInterfaceBlockEntity iface = iface(helper, ifacePos);
        iface.bind(at(helper, leverPos));
        iface.installChip(new ItemStack(RemoteIORegistry.REMOTE_ACCESS_UPGRADE.get()));
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack pearl = new ItemStack(Items.ENDER_PEARL, 4);
        player.setItemInHand(InteractionHand.MAIN_HAND, pearl);
        InteractionResult result = helper.getBlockState(ifacePos).useItemOn(pearl, helper.getLevel(), player,
                InteractionHand.MAIN_HAND, hit(helper, ifacePos, Direction.NORTH));
        helper.assertTrue(result instanceof InteractionResult.TryEmptyHandInteraction,
                "denied item was not sent back to the empty-hand use: " + result);
        helper.assertFalse(leverOn(helper, leverPos), "denied item reached the target");

        ItemStack accessor = new ItemStack(RemoteIORegistry.POCKET_GADGET.get());
        PocketGadgetItem.setLocation(accessor, at(helper, leverPos));
        player.setItemInHand(InteractionHand.MAIN_HAND, accessor);
        player.setItemInHand(InteractionHand.OFF_HAND, pearl);
        accessor.getItem().use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        helper.assertTrue(leverOn(helper, leverPos), "accessor with a denied offhand item did not use the target empty-handed");
        helper.assertTrue(player.getOffhandItem().getCount() == 4, "denied pearl was used");
        helper.succeed();
    }

    private static void heldOutOfRange(GameTestHelper helper) {
        BlockPos cauldronPos = new BlockPos(5, 1, 4);
        BlockPos origin = new BlockPos(1, 1, 4);
        helper.setBlock(cauldronPos, fullWaterCauldron());
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BUCKET));
        InteractionResult result = com.oculifelis.remoteio.RemoteInteraction.activate(helper.getLevel(),
                helper.absolutePos(origin), player, at(helper, cauldronPos), Direction.UP, 2, true, false, null,
                InteractionHand.MAIN_HAND);
        helper.assertTrue(result == InteractionResult.FAIL, "out-of-range use returned " + result);
        helper.assertTrue(player.getMainHandItem().is(Items.BUCKET), "out-of-range use filled the bucket");
        helper.assertBlockPresent(Blocks.WATER_CAULDRON, cauldronPos);
        helper.succeed();
    }

    // ---- C10 status look ----

    private static RemoteInterfaceBlockEntity.Status status(GameTestHelper helper, BlockPos ifacePos) {
        return helper.getBlockState(ifacePos).getValue(com.oculifelis.remoteio.block.RemoteInterfaceBlock.STATUS);
    }

    private static void statusLook(GameTestHelper helper) {
        BlockPos targetPos = new BlockPos(5, 1, 4);
        BlockPos ifacePos = new BlockPos(1, 1, 4);
        helper.setBlock(targetPos, Blocks.STONE);
        RemoteInterfaceBlockEntity iface = iface(helper, ifacePos);
        helper.assertTrue(status(helper, ifacePos) == RemoteInterfaceBlockEntity.Status.UNBOUND, "new interface not unbound");
        iface.bind(at(helper, targetPos));
        helper.assertTrue(status(helper, ifacePos) == RemoteInterfaceBlockEntity.Status.BOUND,
                "bound interface shows " + status(helper, ifacePos));
        helper.setBlock(targetPos, Blocks.AIR);
        helper.runAfterDelay(12, () -> {
            helper.assertTrue(status(helper, ifacePos) == RemoteInterfaceBlockEntity.Status.MISSING,
                    "missing target shows " + status(helper, ifacePos));
            helper.setBlock(targetPos, Blocks.BEDROCK);
            helper.runAfterDelay(12, () -> {
                helper.assertTrue(status(helper, ifacePos) == RemoteInterfaceBlockEntity.Status.REFUSED,
                        "refused target shows " + status(helper, ifacePos));
                helper.setBlock(targetPos, Blocks.STONE);
                helper.runAfterDelay(12, () -> {
                    helper.assertTrue(status(helper, ifacePos) == RemoteInterfaceBlockEntity.Status.BOUND,
                            "restored target shows " + status(helper, ifacePos));
                    iface.unbind();
                    helper.assertTrue(status(helper, ifacePos) == RemoteInterfaceBlockEntity.Status.UNBOUND,
                            "unbound interface shows " + status(helper, ifacePos));
                    helper.succeed();
                });
            });
        });
    }

    private RemoteIONextGameTests() {
    }
}
