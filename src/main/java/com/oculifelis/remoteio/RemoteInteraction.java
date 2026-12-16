package com.oculifelis.remoteio;

import com.oculifelis.remoteio.data.BoundLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;
import com.oculifelis.remoteio.data.RemoteIORules;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** Shared remote block interaction helper used by the Remote Accessor and Remote Access Upgrade. */
public final class RemoteInteraction {
    public enum Status {
        OK,
        UNLOADED,
        MISSING,
        DENIED,
        OUT_OF_RANGE,
        LOOP
    }

    public static Status validate(
            ServerLevel originLevel,
            BlockPos originPos,
            BoundLocation target,
            int maxRange,
            boolean crossDimension,
            boolean checkPocketDeny
    ) {
        ResourceKey<Level> originDim = originLevel.dimension();
        if (!target.withinRange(originDim, originPos, maxRange, crossDimension)) {
            return Status.OUT_OF_RANGE;
        }
        ServerLevel targetLevel = originLevel.getServer().getLevel(target.dimension());
        if (targetLevel == null || !targetLevel.isLoaded(target.pos())) {
            return Status.UNLOADED;
        }
        BlockState state = targetLevel.getBlockState(target.pos());
        if (state.isAir()) {
            return Status.MISSING;
        }
        if (state.is(RemoteIOTags.REMOTE_INTERFACES)) {
            return Status.LOOP;
        }
        if (state.is(RemoteIOTags.PROXY_DENIED) || (checkPocketDeny && state.is(RemoteIOTags.POCKET_ACCESS_DENIED))) {
            return Status.DENIED;
        }
        return Status.OK;
    }

    public static InteractionResult activate(
            ServerLevel originLevel,
            BlockPos originPos,
            Player player,
            BoundLocation target,
            int maxRange,
            boolean crossDimension,
            boolean checkPocketDeny
    ) {
        return activate(originLevel, originPos, player, target, target.face(),
                maxRange, crossDimension, checkPocketDeny, null);
    }

    public static InteractionResult activate(
            ServerLevel originLevel,
            BlockPos originPos,
            Player player,
            BoundLocation target,
            Direction face,
            int maxRange,
            boolean crossDimension,
            boolean checkPocketDeny
    ) {
        return activate(originLevel, originPos, player, target, face,
                maxRange, crossDimension, checkPocketDeny,
                checkPocketDeny ? null : GlobalPos.of(originLevel.dimension(), originPos.immutable()));
    }

    public static InteractionResult activate(
            ServerLevel originLevel,
            BlockPos originPos,
            Player player,
            BoundLocation target,
            Direction face,
            int maxRange,
            boolean crossDimension,
            boolean checkPocketDeny,
            @Nullable GlobalPos interfacePos
    ) {
        return activate(originLevel, originPos, player, target, face, maxRange, crossDimension, checkPocketDeny,
                interfacePos, null);
    }

    /**
     * Whether a held item may be passed to a far block. Only the block's own item handler runs, never the item's
     * use, so nothing is placed at the player; the deny tag and spawn eggs fall back to an empty hand.
     */
    public static boolean canUseHeld(ItemStack held) {
        return !held.isEmpty()
                && RemoteIORules.get().remoteUseHeldItem()
                && !held.is(RemoteIOTags.REMOTE_USE_DENIED)
                && !(held.getItem() instanceof SpawnEggItem);
    }

    /**
     * Uses the target block. With {@code heldHand} set and the item in that hand allowed by {@link #canUseHeld},
     * the target's item handler runs first, then the empty-hand use when it asks for one.
     */
    public static InteractionResult activate(
            ServerLevel originLevel,
            BlockPos originPos,
            Player player,
            BoundLocation target,
            Direction face,
            int maxRange,
            boolean crossDimension,
            boolean checkPocketDeny,
            @Nullable GlobalPos interfacePos,
            @Nullable InteractionHand heldHand
    ) {
        Status status = validate(originLevel, originPos, target, maxRange, crossDimension, checkPocketDeny);
        if (status != Status.OK) {
            notifyStatus(player, status);
            return InteractionResult.FAIL;
        }
        ServerLevel targetLevel = originLevel.getServer().getLevel(target.dimension());
        if (targetLevel == null) {
            return InteractionResult.FAIL;
        }
        String dim = target.dimension().location().toString();
        boolean cancelled = interfacePos != null
                ? RemoteIOEvents.post(new RemoteIOEvents.RemoteAccess(player, originLevel, interfacePos.pos(), dim, target.pos()))
                : RemoteIOEvents.post(new RemoteIOEvents.AccessorUsed(player, originLevel, dim, target.pos()));
        if (cancelled) {
            return InteractionResult.FAIL;
        }
        BlockState state = targetLevel.getBlockState(target.pos());
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(target.pos()), face, target.pos(), false);
        AbstractContainerMenu before = player.containerMenu;
        RemoteAccessSessions.beginPending(player, target);
        InteractionResult result;
        try {
            ItemStack held = heldHand != null ? player.getItemInHand(heldHand) : ItemStack.EMPTY;
            if (heldHand != null && canUseHeld(held)) {
                result = state.use(targetLevel, player, heldHand, hit);
            } else {
                result = useEmptyHanded(state, targetLevel, player, heldHand != null ? heldHand : InteractionHand.MAIN_HAND, hit);
            }
        } finally {
            RemoteAccessSessions.endPending();
        }
        if (player.containerMenu != before && player.containerMenu != player.inventoryMenu) {
            RemoteAccessSessions.register(player, target, interfacePos, player.containerMenu);
        }
        return result;
    }

    /** Uses the block as if the hand were empty, then puts the held stack back. */
    private static InteractionResult useEmptyHanded(BlockState state, ServerLevel level, Player player,
                                                    InteractionHand hand, BlockHitResult hit) {
        ItemStack held = player.getItemInHand(hand);
        if (held.isEmpty()) {
            return state.use(level, player, hand, hit);
        }
        player.setItemInHand(hand, ItemStack.EMPTY);
        try {
            return state.use(level, player, hand, hit);
        } finally {
            ItemStack now = player.getItemInHand(hand);
            player.setItemInHand(hand, held);
            if (!now.isEmpty() && !player.getInventory().add(now)) {
                player.drop(now, false);
            }
        }
    }

    public static void notifyStatus(Player player, Status status) {
        String key = switch (status) {
            case UNLOADED -> "chat.remoteio.target.unloaded";
            case MISSING -> "chat.remoteio.target.missing";
            case DENIED -> "chat.remoteio.target.denied";
            case OUT_OF_RANGE -> "chat.remoteio.target.out_of_range";
            case LOOP -> "chat.remoteio.target.loop";
            case OK -> null;
        };
        if (key != null) {
            player.displayClientMessage(Component.translatable(key), true);
        }
    }

    private RemoteInteraction() {
    }
}
