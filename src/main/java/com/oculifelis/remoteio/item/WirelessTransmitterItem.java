package com.oculifelis.remoteio.item;

import com.oculifelis.remoteio.RemoteIOConfig;
import com.oculifelis.remoteio.RemoteIORegistry;
import com.oculifelis.remoteio.data.BoundPlayer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;
import java.util.function.Consumer;

/** Crafting part. With the Remote Inventory on, sneak-use binds it to the player, and a Remote Inventory needs it carried. */
public class WirelessTransmitterItem extends Item {
    public WirelessTransmitterItem(Properties properties) {
        super(properties);
    }

    @Nullable
    public static BoundPlayer getOwner(ItemStack stack) {
        if (!RemoteIOConfig.REMOTE_INVENTORY || !RemoteIORegistry.BOUND_PLAYER.isBound()) {
            return null;
        }
        return stack.get(RemoteIORegistry.BOUND_PLAYER.get());
    }

    public static void setOwner(ItemStack stack, Player player) {
        stack.set(RemoteIORegistry.BOUND_PLAYER.get(),
                new BoundPlayer(player.getUUID(), player.getGameProfile().name()));
    }

    /** True when the stack is a Wireless Transmitter bound to the given player. */
    public static boolean isBoundTo(ItemStack stack, UUID id) {
        if (!stack.is(RemoteIORegistry.WIRELESS_TRANSMITTER.get())) {
            return false;
        }
        BoundPlayer owner = getOwner(stack);
        return owner != null && owner.id().equals(id);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (!RemoteIOConfig.REMOTE_INVENTORY || !player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide()) {
            setOwner(stack, player);
            player.sendOverlayMessage(Component.translatable("chat.remoteio.transmitter.bound"));
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        if (!RemoteIOConfig.REMOTE_INVENTORY) {
            return;
        }
        BoundPlayer owner = getOwner(stack);
        if (owner == null) {
            tooltip.accept(Component.translatable("tooltip.remoteio.transmitter.unbound").withStyle(ChatFormatting.GRAY));
        } else {
            tooltip.accept(Component.translatable("tooltip.remoteio.owner", owner.name()).withStyle(ChatFormatting.AQUA));
        }
    }
}
