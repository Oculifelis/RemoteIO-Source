package com.oculifelis.remoteio.item;

import com.oculifelis.remoteio.RemoteIORegistry;
import com.oculifelis.remoteio.RemoteIOTags;
import com.oculifelis.remoteio.data.ChipDefinition;
import com.oculifelis.remoteio.data.ChipRules;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.function.Consumer;

/** Transfer or Upgrade chip whose rules come from {@code data/<ns>/remoteio/chips/*.json}. */
public class ChipItem extends Item {
    public ChipItem(Properties properties) {
        super(properties);
    }

    /** Sneak-right-click a block with a Simple Camouflage chip to store that block as its look. */
    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        ItemStack stack = context.getItemInHand();
        ChipDefinition def = ChipRules.of(stack);
        if (player == null || !player.isShiftKeyDown() || def == null || !RemoteIORegistry.CAMO_STATE.isBound()
                || !ChipDefinition.CAP_SIMPLE_CAMO.equals(def.capability())) {
            return InteractionResult.PASS;
        }
        Level level = context.getLevel();
        BlockState state = level.getBlockState(context.getClickedPos());
        if (state.isAir() || state.is(RemoteIOTags.REMOTE_INTERFACES) || state.is(RemoteIOTags.CAMOUFLAGE_DENIED)) {
            if (!level.isClientSide()) {
                player.sendOverlayMessage(Component.translatable("chat.remoteio.camo.denied"));
            }
            return InteractionResult.FAIL;
        }
        if (!level.isClientSide()) {
            if (stack.getCount() == 1) {
                stack.set(RemoteIORegistry.CAMO_STATE.get(), state);
            } else {
                ItemStack single = stack.split(1);
                single.set(RemoteIORegistry.CAMO_STATE.get(), state);
                if (!player.getInventory().add(single)) {
                    player.drop(single, false, net.minecraft.util.Prediction.SERVER_ONLY);
                }
            }
            player.sendOverlayMessage(Component.translatable("chat.remoteio.camo.set", state.getBlock().getName()));
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        ChipDefinition def = ChipRules.of(stack);
        if (def == null) {
            return;
        }
        String kindKey = def.kind() == ChipDefinition.Kind.UPGRADE
                ? "tooltip.remoteio.chip.upgrade"
                : "tooltip.remoteio.chip.transfer";
        tooltip.accept(Component.translatable(kindKey, def.capability()).withStyle(ChatFormatting.AQUA));
        if (def.maxRange() > 0) {
            tooltip.accept(Component.translatable("tooltip.remoteio.chip.range", def.maxRange())
                    .withStyle(ChatFormatting.GRAY));
        } else {
            tooltip.accept(Component.translatable("tooltip.remoteio.chip.range_unlimited")
                    .withStyle(ChatFormatting.GRAY));
        }
        if (!def.crossDimension()) {
            tooltip.accept(Component.translatable("tooltip.remoteio.chip.same_dim")
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
        BlockState camo = RemoteIORegistry.CAMO_STATE.isBound() ? stack.get(RemoteIORegistry.CAMO_STATE.get()) : null;
        if (camo != null) {
            tooltip.accept(Component.translatable("tooltip.remoteio.camo", camo.getBlock().getName())
                    .withStyle(ChatFormatting.GRAY));
        }
    }
}
