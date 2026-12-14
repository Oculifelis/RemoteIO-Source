package com.oculifelis.remoteio.compat;

import com.oculifelis.remoteio.RemoteIO;
import com.oculifelis.remoteio.RemoteIOConfig;
import com.oculifelis.remoteio.RemoteIORegistry;
import com.oculifelis.remoteio.block.LavaHeaterBlock;
import com.oculifelis.remoteio.block.LavaHeaterBlockEntity;
import com.oculifelis.remoteio.block.RemoteInterfaceBlock;
import com.oculifelis.remoteio.block.RemoteInterfaceBlockEntity;
import com.oculifelis.remoteio.block.WaterReservoirBlock;
import com.oculifelis.remoteio.block.WaterReservoirBlockEntity;
import com.oculifelis.remoteio.data.BoundLocation;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaCommonRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;
import snownee.jade.api.config.IPluginConfig;

import java.util.ArrayList;
import java.util.List;

/** Jade overlay showing Remote Interface target, loaded state, installed chips, and machine status. */
@WailaPlugin
public class RemoteIOJadePlugin implements IWailaPlugin {
    private static final ResourceLocation INFO_UID = RemoteIO.id("info");
    private static final String LINES_KEY = "RIOLines";

    @Override
    public void register(IWailaCommonRegistration registration) {
        if (!RemoteIOConfig.JADE) {
            return;
        }
        registration.registerBlockDataProvider(Data.INSTANCE, RemoteInterfaceBlockEntity.class);
        registration.registerBlockDataProvider(Data.INSTANCE, WaterReservoirBlockEntity.class);
        registration.registerBlockDataProvider(Data.INSTANCE, LavaHeaterBlockEntity.class);
    }

    @Override
    public void registerClient(IWailaClientRegistration registration) {
        if (!RemoteIOConfig.JADE) {
            return;
        }
        registration.registerBlockComponent(Provider.INSTANCE, RemoteInterfaceBlock.class);
        registration.registerBlockComponent(Provider.INSTANCE, WaterReservoirBlock.class);
        registration.registerBlockComponent(Provider.INSTANCE, LavaHeaterBlock.class);
    }

    public enum Data implements IServerDataProvider<BlockAccessor> {
        INSTANCE;

        @Override
        public void appendServerData(CompoundTag data, BlockAccessor accessor) {
            List<Component> lines = new ArrayList<>();
            if (accessor.getBlockEntity() instanceof RemoteInterfaceBlockEntity iface) {
                Player player = accessor.getPlayer();
                boolean reveal = iface.camo() == null
                        || player.isShiftKeyDown()
                        || player.getMainHandItem().is(RemoteIORegistry.IO_TOOL.get())
                        || player.getOffhandItem().is(RemoteIORegistry.IO_TOOL.get());
                if (reveal) {
                    BoundLocation target = iface.target();
                    if (target == null) {
                        lines.add(Component.translatable("jade.remoteio.unbound"));
                    } else {
                        boolean sameDim = iface.getLevel() != null && iface.getLevel().dimension().equals(target.dimension());
                        if (sameDim) {
                            lines.add(Component.translatable("jade.remoteio.bound",
                                    target.pos().getX(), target.pos().getY(), target.pos().getZ()));
                        } else {
                            lines.add(Component.translatable("jade.remoteio.bound_dim",
                                    target.pos().getX(), target.pos().getY(), target.pos().getZ(),
                                    target.dimension().location().toString()));
                        }
                        lines.add(Component.translatable(iface.isTargetLoaded()
                                ? "jade.remoteio.target_loaded" : "jade.remoteio.target_unloaded"));
                    }
                    if (!iface.chips().isEmpty()) {
                        var chipLine = Component.translatable("jade.remoteio.chips_prefix");
                        boolean first = true;
                        for (ItemStack chip : iface.chips()) {
                            if (!first) {
                                chipLine = chipLine.append(", ");
                            }
                            first = false;
                            chipLine = chipLine.append(chip.getHoverName());
                        }
                        lines.add(chipLine);
                    }
                }
            } else if (accessor.getBlockEntity() instanceof WaterReservoirBlockEntity reservoir) {
                lines.add(Component.translatable(reservoir.isActive()
                        ? "jade.remoteio.machine_active" : "jade.remoteio.reservoir_inactive"));
            } else if (accessor.getBlockEntity() instanceof LavaHeaterBlockEntity heater) {
                lines.add(Component.translatable(heater.isActive()
                        ? "jade.remoteio.machine_active" : "jade.remoteio.heater_inactive"));
            }

            ListTag encoded = new ListTag();
            for (Component line : lines) {
                encoded.add(StringTag.valueOf(Component.Serializer.toJson(line)));
            }
            data.put(LINES_KEY, encoded);
        }

        @Override
        public ResourceLocation getUid() {
            return INFO_UID;
        }
    }

    public enum Provider implements IBlockComponentProvider {
        INSTANCE;

        @Override
        public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
            Tag raw = accessor.getServerData().get(LINES_KEY);
            if (raw instanceof ListTag list) {
                for (Tag tag : list) {
                    Component line = Component.Serializer.fromJson(tag.getAsString());
                    if (line != null) {
                        tooltip.add(line);
                    }
                }
            }
        }

        @Override
        public ResourceLocation getUid() {
            return INFO_UID;
        }
    }
}
