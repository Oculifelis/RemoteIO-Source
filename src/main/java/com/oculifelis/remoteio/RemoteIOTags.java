package com.oculifelis.remoteio;

import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;

public final class RemoteIOTags {
    public static final TagKey<Block> REMOTE_INTERFACES = blockTag("remote_interfaces");
    public static final TagKey<Block> PROXY_DENIED = blockTag("proxy_denied");
    public static final TagKey<Block> CAMOUFLAGE_DENIED = blockTag("camouflage_denied");
    public static final TagKey<Block> POCKET_ACCESS_DENIED = blockTag("pocket_access_denied");

    public static final TagKey<net.minecraft.world.item.Item> REMOTE_USE_DENIED =
            TagKey.create(Registries.ITEM, RemoteIO.id("remote_use_denied"));

    private static TagKey<Block> blockTag(String path) {
        return TagKey.create(Registries.BLOCK, RemoteIO.id(path));
    }

    private RemoteIOTags() {
    }
}
