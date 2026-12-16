package com.oculifelis.remoteio.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.UUIDUtil;

import java.util.UUID;

/** The player a Wireless Transmitter or Remote Inventory belongs to. The name is only shown in tooltips. */
public record BoundPlayer(UUID id, String name) {
    public static final Codec<BoundPlayer> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            UUIDUtil.CODEC.fieldOf("id").forGetter(BoundPlayer::id),
            Codec.STRING.optionalFieldOf("name", "").forGetter(BoundPlayer::name)
    ).apply(inst, BoundPlayer::new));

}
