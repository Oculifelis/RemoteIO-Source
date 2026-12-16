package com.oculifelis.remoteio.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

import java.util.UUID;

/** The player a Wireless Transmitter or Remote Inventory belongs to. The name is only shown in tooltips. */
public record BoundPlayer(UUID id, String name) {
    public static final Codec<BoundPlayer> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            UUIDUtil.CODEC.fieldOf("id").forGetter(BoundPlayer::id),
            Codec.STRING.optionalFieldOf("name", "").forGetter(BoundPlayer::name)
    ).apply(inst, BoundPlayer::new));

    public static final StreamCodec<ByteBuf, BoundPlayer> STREAM_CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, BoundPlayer::id,
            ByteBufCodecs.STRING_UTF8, BoundPlayer::name,
            BoundPlayer::new
    );
}
