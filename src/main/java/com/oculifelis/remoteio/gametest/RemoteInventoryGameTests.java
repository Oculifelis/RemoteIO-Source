package com.oculifelis.remoteio.gametest;

import com.mojang.authlib.GameProfile;
import com.oculifelis.remoteio.RemoteIORegistry;
import com.oculifelis.remoteio.block.RemoteInventoryBlockEntity;
import com.oculifelis.remoteio.crafting.RemoteInventoryRecipe;
import com.oculifelis.remoteio.data.BoundPlayer;
import com.oculifelis.remoteio.data.RemoteIORules;
import com.oculifelis.remoteio.item.WirelessTransmitterItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/** GameTests for the Remote Inventory: access, every refusal case, the binding recipe and drops. */
final class RemoteInventoryGameTests {
    private static final BlockPos INV = new BlockPos(2, 1, 2);

    static void register(Map<String, Consumer<GameTestHelper>> into) {
        into.put("remote_inventory_reaches_player", RemoteInventoryGameTests::reaches);
        into.put("remote_inventory_refuses_unavailable_player", RemoteInventoryGameTests::refuses);
        into.put("remote_inventory_rules_range_and_dimension", RemoteInventoryGameTests::rules);
        into.put("remote_inventory_recipe_binds_owner", RemoteInventoryGameTests::recipe);
        into.put("remote_inventory_drop_keeps_owner", RemoteInventoryGameTests::dropKeepsOwner);
    }

    private static Player mock(Level level, UUID id, GameType mode) {
        return new Player(level, new GameProfile(id, "inv-test")) {
            @Override
            public GameType gameMode() {
                return mode;
            }

            @Override
            public boolean isClientAuthoritative() {
                return false;
            }
        };
    }

    /** A survival player beside the block, carrying a transmitter bound to them, standing in as online. */
    private static Player online(GameTestHelper helper, Level level, GameType mode) {
        Player player = mock(level, UUID.randomUUID(), mode);
        BlockPos abs = helper.absolutePos(INV);
        player.snapTo(abs.getX() + 0.5, abs.getY() + 1, abs.getZ() + 2.5, 0, 0);
        ItemStack transmitter = new ItemStack(RemoteIORegistry.WIRELESS_TRANSMITTER.get());
        WirelessTransmitterItem.setOwner(transmitter, player);
        player.getInventory().setItem(8, transmitter);
        RemoteInventoryBlockEntity.putTestPlayer(player);
        return player;
    }

    private static RemoteInventoryBlockEntity place(GameTestHelper helper, Player owner) {
        helper.setBlock(INV, RemoteIORegistry.REMOTE_INVENTORY.get());
        RemoteInventoryBlockEntity be = helper.getBlockEntity(INV, RemoteInventoryBlockEntity.class);
        be.setOwner(new BoundPlayer(owner.getUUID(), "inv-test"));
        be.installChip(new ItemStack(RemoteIORegistry.ITEM_TRANSFER_CHIP.get()));
        return be;
    }

    private static ResourceHandler<ItemResource> handler(GameTestHelper helper) {
        return helper.getLevel().getCapability(Capabilities.Item.BLOCK, helper.absolutePos(INV), Direction.UP);
    }

    private static int insert(ResourceHandler<ItemResource> h, ItemStack stack) {
        try (Transaction tx = Transaction.openRoot()) {
            int n = h.insert(ItemResource.of(stack), stack.getCount(), tx);
            tx.commit();
            return n;
        }
    }

    private static int insertAt(ResourceHandler<ItemResource> h, int index, ItemStack stack) {
        try (Transaction tx = Transaction.openRoot()) {
            int n = h.insert(index, ItemResource.of(stack), stack.getCount(), tx);
            tx.commit();
            return n;
        }
    }

    private static int extractAt(ResourceHandler<ItemResource> h, int index, int amount) {
        try (Transaction tx = Transaction.openRoot()) {
            ItemResource res = h.getResource(index);
            if (res.isEmpty()) {
                return 0;
            }
            int n = h.extract(index, res, amount, tx);
            tx.commit();
            return n;
        }
    }

    private static void reaches(GameTestHelper helper) {
        Player player = online(helper, helper.getLevel(), GameType.SURVIVAL);
        try {
            helper.setBlock(INV, RemoteIORegistry.REMOTE_INVENTORY.get());
            RemoteInventoryBlockEntity be = helper.getBlockEntity(INV, RemoteInventoryBlockEntity.class);
            be.setOwner(new BoundPlayer(player.getUUID(), "inv-test"));
            helper.assertTrue(handler(helper) == null, "items reachable without an Item Transfer Chip");
            be.installChip(new ItemStack(RemoteIORegistry.ITEM_TRANSFER_CHIP.get()));
            ResourceHandler<ItemResource> h = handler(helper);
            helper.assertTrue(h != null && h.size() == RemoteInventoryBlockEntity.SLOTS, "no 41-slot handler with the chip");

            helper.assertTrue(insert(h, new ItemStack(Items.DIAMOND, 10)) == 10, "diamonds did not go in");
            helper.assertTrue(player.getInventory().countItem(Items.DIAMOND) == 10, "player does not hold the diamonds");

            int diamondSlot = -1;
            for (int i = 0; i < 36; i++) {
                if (h.getResource(i).is(Items.DIAMOND)) {
                    diamondSlot = i;
                }
            }
            helper.assertTrue(diamondSlot >= 0 && extractAt(h, diamondSlot, 4) == 4, "could not take diamonds back");
            helper.assertTrue(player.getInventory().countItem(Items.DIAMOND) == 6, "player kept the taken diamonds");

            int helmetIn = 0;
            for (int i = 36; i < 40; i++) {
                helmetIn += insertAt(h, i, new ItemStack(Items.IRON_HELMET));
            }
            helper.assertTrue(helmetIn == 1, "iron helmet went into " + helmetIn + " armour slots");
            helper.assertTrue(player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).is(Items.IRON_HELMET),
                    "helmet not worn");
            helper.assertTrue(insertAt(h, 40, new ItemStack(Items.SHIELD)) == 1
                    && player.getItemInHand(InteractionHand.OFF_HAND).is(Items.SHIELD), "offhand not reached");

            helper.assertTrue(extractAt(h, 8, 1) == 0, "the bound transmitter was taken out");
            helper.assertTrue(WirelessTransmitterItem.isBoundTo(player.getInventory().getItem(8), player.getUUID()),
                    "transmitter left the player");
            helper.succeed();
        } finally {
            RemoteInventoryBlockEntity.removeTestPlayer(player.getUUID());
        }
    }

    private static void refuses(GameTestHelper helper) {
        List<String> failures = new ArrayList<>();
        // Offline: no player with that id.
        Player offline = mock(helper.getLevel(), UUID.randomUUID(), GameType.SURVIVAL);
        offline.getInventory().add(new ItemStack(Items.DIAMOND, 3));
        place(helper, offline);
        check(helper, failures, "offline");

        // Online but without the transmitter.
        Player bare = online(helper, helper.getLevel(), GameType.SURVIVAL);
        bare.getInventory().setItem(8, ItemStack.EMPTY);
        bare.getInventory().add(new ItemStack(Items.DIAMOND, 3));
        place(helper, bare);
        check(helper, failures, "no transmitter");
        RemoteInventoryBlockEntity.removeTestPlayer(bare.getUUID());

        // A transmitter bound to someone else does not count.
        Player other = online(helper, helper.getLevel(), GameType.SURVIVAL);
        ItemStack foreign = new ItemStack(RemoteIORegistry.WIRELESS_TRANSMITTER.get());
        WirelessTransmitterItem.setOwner(foreign, bare);
        other.getInventory().setItem(8, foreign);
        other.getInventory().add(new ItemStack(Items.DIAMOND, 3));
        place(helper, other);
        check(helper, failures, "foreign transmitter");
        RemoteInventoryBlockEntity.removeTestPlayer(other.getUUID());

        // Spectator.
        Player spectator = online(helper, helper.getLevel(), GameType.SPECTATOR);
        spectator.getInventory().add(new ItemStack(Items.DIAMOND, 3));
        place(helper, spectator);
        check(helper, failures, "spectator");
        RemoteInventoryBlockEntity.removeTestPlayer(spectator.getUUID());

        // Dead, and the death tick itself: a handler fetched while alive gives nothing once health hits zero.
        Player dying = online(helper, helper.getLevel(), GameType.SURVIVAL);
        dying.getInventory().setItem(0, new ItemStack(Items.DIAMOND, 3));
        place(helper, dying);
        ResourceHandler<ItemResource> cached = handler(helper);
        helper.assertTrue(cached != null && cached.getResource(0).is(Items.DIAMOND), "living player not reached");
        dying.setHealth(0.0F);
        if (extractAt(cached, 0, 3) != 0 || !cached.getResource(0).isEmpty()) {
            failures.add("dead player still gave items");
        }
        if (insert(cached, new ItemStack(Items.DIRT)) != 0) {
            failures.add("dead player still took items");
        }
        helper.assertTrue(dying.getInventory().countItem(Items.DIAMOND) == 3, "dead player's diamonds moved");
        RemoteInventoryBlockEntity.removeTestPlayer(dying.getUUID());

        // Logout after a handler was cached.
        Player leaving = online(helper, helper.getLevel(), GameType.SURVIVAL);
        leaving.getInventory().setItem(0, new ItemStack(Items.DIAMOND, 3));
        place(helper, leaving);
        ResourceHandler<ItemResource> before = handler(helper);
        RemoteInventoryBlockEntity.removeTestPlayer(leaving.getUUID());
        if (extractAt(before, 0, 3) != 0) {
            failures.add("logged out player still gave items");
        }

        helper.assertTrue(failures.isEmpty(), String.join("; ", failures));
        helper.succeed();
    }

    /** The handler shows nothing and moves nothing. */
    private static void check(GameTestHelper helper, List<String> failures, String label) {
        ResourceHandler<ItemResource> h = handler(helper);
        if (h == null) {
            failures.add(label + ": no handler at all");
            return;
        }
        for (int i = 0; i < h.size(); i++) {
            if (!h.getResource(i).isEmpty()) {
                failures.add(label + ": slot " + i + " visible");
                return;
            }
        }
        if (insert(h, new ItemStack(Items.DIRT)) != 0) {
            failures.add(label + ": accepted items");
        }
    }

    private static void rules(GameTestHelper helper) {
        RemoteIORules.Rules base = RemoteIORules.get();
        Player near = online(helper, helper.getLevel(), GameType.SURVIVAL);
        try {
            near.getInventory().setItem(0, new ItemStack(Items.DIAMOND, 2));
            place(helper, near);
            RemoteIORules.setTestOverride(with(base, 4, true));
            helper.assertTrue(handler(helper).getResource(0).is(Items.DIAMOND), "player 2 blocks away refused at range 4");
            BlockPos abs = helper.absolutePos(INV);
            near.snapTo(abs.getX() + 20.5, abs.getY(), abs.getZ() + 0.5, 0, 0);
            helper.assertTrue(handler(helper).getResource(0).isEmpty(), "player 20 blocks away reached at range 4");
            RemoteInventoryBlockEntity.removeTestPlayer(near.getUUID());

            ServerLevel nether = helper.getLevel().getServer().getLevel(Level.NETHER);
            helper.assertTrue(nether != null, "no nether level");
            Player away = mock(nether, UUID.randomUUID(), GameType.SURVIVAL);
            ItemStack transmitter = new ItemStack(RemoteIORegistry.WIRELESS_TRANSMITTER.get());
            WirelessTransmitterItem.setOwner(transmitter, away);
            away.getInventory().setItem(8, transmitter);
            away.getInventory().setItem(0, new ItemStack(Items.DIAMOND, 2));
            RemoteInventoryBlockEntity.putTestPlayer(away);
            place(helper, away);
            RemoteIORules.setTestOverride(with(base, 0, true));
            helper.assertTrue(handler(helper).getResource(0).is(Items.DIAMOND), "other dimension refused when allowed");
            RemoteIORules.setTestOverride(with(base, 0, false));
            helper.assertTrue(handler(helper).getResource(0).isEmpty(), "other dimension reached when not allowed");
            RemoteInventoryBlockEntity.removeTestPlayer(away.getUUID());
            helper.succeed();
        } finally {
            RemoteIORules.setTestOverride(null);
            RemoteInventoryBlockEntity.removeTestPlayer(near.getUUID());
        }
    }

    private static RemoteIORules.Rules with(RemoteIORules.Rules r, int range, boolean crossDim) {
        return new RemoteIORules.Rules(r.pocketMaxRange(), r.pocketCrossDimension(), r.reservoirIntervalTicks(),
                r.reservoirPushMb(), r.heaterIntervalTicks(), r.heaterBurnTicks(), r.maxPushRate(),
                r.remoteUseHeldItem(), range, crossDim);
    }

    private static void recipe(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack bound = new ItemStack(RemoteIORegistry.WIRELESS_TRANSMITTER.get());
        WirelessTransmitterItem.setOwner(bound, player);
        ItemStack iface = new ItemStack(RemoteIORegistry.REMOTE_INTERFACE_ITEM.get());
        RemoteInventoryRecipe r = RemoteInventoryRecipe.INSTANCE;

        CraftingInput good = CraftingInput.of(2, 1, List.of(iface.copy(), bound.copy()));
        helper.assertTrue(r.matches(good, helper.getLevel()), "interface and bound transmitter did not match");
        ItemStack out = r.assemble(good);
        BoundPlayer owner = out.get(RemoteIORegistry.BOUND_PLAYER.get());
        helper.assertTrue(out.is(RemoteIORegistry.REMOTE_INVENTORY_ITEM.get()) && owner != null
                && owner.id().equals(player.getUUID()), "result is not bound to the transmitter's player");
        helper.assertTrue(WirelessTransmitterItem.isBoundTo(r.getRemainingItems(good).get(1), player.getUUID()),
                "transmitter not kept in the grid");

        ItemStack unbound = new ItemStack(RemoteIORegistry.WIRELESS_TRANSMITTER.get());
        helper.assertFalse(r.matches(CraftingInput.of(2, 1, List.of(iface.copy(), unbound)), helper.getLevel()),
                "unbound transmitter matched");
        helper.assertFalse(r.matches(CraftingInput.of(3, 1, List.of(iface.copy(), iface.copy(), bound.copy())),
                helper.getLevel()), "two interfaces matched");

        ItemStack toBind = new ItemStack(RemoteIORegistry.WIRELESS_TRANSMITTER.get());
        player.setShiftKeyDown(true);
        player.setItemInHand(InteractionHand.MAIN_HAND, toBind);
        toBind.getItem().use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        helper.assertTrue(WirelessTransmitterItem.isBoundTo(player.getMainHandItem(), player.getUUID()),
                "sneak-use did not bind the transmitter");
        helper.succeed();
    }

    private static void dropKeepsOwner(GameTestHelper helper) {
        UUID id = UUID.randomUUID();
        helper.setBlock(INV, RemoteIORegistry.REMOTE_INVENTORY.get());
        RemoteInventoryBlockEntity be = helper.getBlockEntity(INV, RemoteInventoryBlockEntity.class);
        be.setOwner(new BoundPlayer(id, "inv-test"));
        DataComponentMap components = be.collectComponents();
        BoundPlayer kept = components.get(RemoteIORegistry.BOUND_PLAYER.get());
        helper.assertTrue(kept != null && kept.id().equals(id), "drop components lost the owner");

        ItemStack drop = new ItemStack(RemoteIORegistry.REMOTE_INVENTORY_ITEM.get());
        drop.applyComponents(components);
        BlockPos second = new BlockPos(4, 1, 2);
        helper.setBlock(second, RemoteIORegistry.REMOTE_INVENTORY.get());
        RemoteInventoryBlockEntity placed = helper.getBlockEntity(second, RemoteInventoryBlockEntity.class);
        placed.applyComponentsFromItemStack(drop);
        helper.assertTrue(placed.owner() != null && placed.owner().id().equals(id), "placed block lost the owner");

        be.installChip(new ItemStack(RemoteIORegistry.ITEM_TRANSFER_CHIP.get()));
        helper.destroyBlock(INV);
        helper.assertItemEntityPresent(RemoteIORegistry.ITEM_TRANSFER_CHIP.get());
        helper.succeed();
    }

    private RemoteInventoryGameTests() {
    }
}
