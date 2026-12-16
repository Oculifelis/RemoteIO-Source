package com.oculifelis.remoteio.item;

import com.oculifelis.remoteio.data.BoundPlayer;
import com.oculifelis.remoteio.data.StackData;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** Remote Inventory block item; the tooltip names the player it is bound to. */
public class RemoteInventoryItem extends BlockItem {
    public RemoteInventoryItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        BoundPlayer owner = StackData.player(stack);
        if (owner != null) {
            tooltip.add(Component.translatable("tooltip.remoteio.owner", owner.name()).withStyle(ChatFormatting.AQUA));
        }
    }
}
