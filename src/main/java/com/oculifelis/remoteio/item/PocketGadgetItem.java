package com.oculifelis.remoteio.item;

import com.oculifelis.remoteio.RemoteIORegistry;
import com.oculifelis.remoteio.RemoteIOTags;
import com.oculifelis.remoteio.RemoteInteraction;
import com.oculifelis.remoteio.data.BoundLocation;
import com.oculifelis.remoteio.data.RemoteIORules;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** Handheld remote accessor: shift-right-click a block to bind, right-click anywhere to interact remotely. */
public class PocketGadgetItem extends Item {
    public PocketGadgetItem(Properties properties) {
        super(properties);
    }

    @Nullable
    public static BoundLocation getLocation(ItemStack stack) {
        return stack.get(RemoteIORegistry.BOUND_LOCATION.get());
    }

    public static void setLocation(ItemStack stack, BoundLocation loc) {
        stack.set(RemoteIORegistry.BOUND_LOCATION.get(), loc);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        Player player = context.getPlayer();
        if (player == null) {
            return InteractionResult.PASS;
        }
        ItemStack stack = context.getItemInHand();
        BlockPos pos = context.getClickedPos();
        BlockState state = level.getBlockState(pos);

        if (player.isShiftKeyDown()) {
            if (state.is(RemoteIOTags.REMOTE_INTERFACES)) {
                if (!level.isClientSide()) {
                    player.displayClientMessage(Component.translatable("chat.remoteio.target.loop"), true);
                }
                return InteractionResult.FAIL;
            }
            if (state.is(RemoteIOTags.PROXY_DENIED) || state.is(RemoteIOTags.POCKET_ACCESS_DENIED)) {
                if (!level.isClientSide()) {
                    player.displayClientMessage(Component.translatable("chat.remoteio.target.denied"), true);
                }
                return InteractionResult.FAIL;
            }
            if (!level.isClientSide()) {
                setLocation(stack, new BoundLocation(GlobalPos.of(level.dimension(), pos.immutable()), context.getClickedFace()));
                player.displayClientMessage(Component.translatable("chat.remoteio.target.save",
                        pos.getX(), pos.getY(), pos.getZ()), true);
            }
            return InteractionResult.SUCCESS;
        }

        return activateBound(level, player, stack, context.getHand());
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        return new InteractionResultHolder<>(activateBound(level, player, stack, hand), stack);
    }

    private static InteractionResult activateBound(Level level, Player player, ItemStack stack, InteractionHand hand) {
        BoundLocation loc = getLocation(stack);
        if (loc == null) {
            if (!level.isClientSide()) {
                player.displayClientMessage(Component.translatable("chat.remoteio.chip.unbound"), true);
            }
            return InteractionResult.PASS;
        }
        if (level instanceof ServerLevel serverLevel) {
            RemoteIORules.Rules rules = RemoteIORules.get();
            return RemoteInteraction.activate(
                    serverLevel,
                    player.blockPosition(),
                    player,
                    loc,
                    loc.face(),
                    rules.pocketMaxRange(),
                    rules.pocketCrossDimension(),
                    true,
                    null,
                    hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND
            );
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return getLocation(stack) != null || super.isFoil(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        BoundLocation loc = getLocation(stack);
        if (loc == null) {
            tooltip.add(Component.translatable("tooltip.remoteio.pocket_unbound").withStyle(ChatFormatting.GRAY));
        } else {
            tooltip.add(Component.translatable("tooltip.remoteio.dimension",
                    loc.dimension().location().toString()).withStyle(ChatFormatting.AQUA));
            tooltip.add(Component.translatable("tooltip.remoteio.coords",
                    loc.pos().getX(), loc.pos().getY(), loc.pos().getZ(), loc.face().getName())
                    .withStyle(ChatFormatting.GRAY));
        }
    }
}
