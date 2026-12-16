package com.oculifelis.remoteio.item;

import com.oculifelis.remoteio.RemoteIORegistry;
import com.oculifelis.remoteio.data.BoundPlayer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.block.Block;

import java.util.function.Consumer;

/** Remote Inventory block item; the tooltip names the player it is bound to. */
public class RemoteInventoryItem extends BlockItem {
    public RemoteInventoryItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, display, tooltip, flag);
        BoundPlayer owner = stack.get(RemoteIORegistry.BOUND_PLAYER.get());
        if (owner != null) {
            tooltip.accept(Component.translatable("tooltip.remoteio.owner", owner.name()).withStyle(ChatFormatting.AQUA));
        }
    }
}
