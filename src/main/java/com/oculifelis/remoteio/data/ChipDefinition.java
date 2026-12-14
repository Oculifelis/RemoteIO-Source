package com.oculifelis.remoteio.data;

import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;

import java.util.Locale;

/** One data-driven chip rule loaded from {@code data/<ns>/remoteio/chips/*.json}. */
public record ChipDefinition(
        ResourceLocation item,
        Kind kind,
        String capability,
        int maxRange,
        boolean crossDimension
) {
    public enum Kind {
        TRANSFER,
        UPGRADE;

        public static Kind parse(String raw) {
            return "upgrade".equalsIgnoreCase(raw) ? UPGRADE : TRANSFER;
        }
    }

    public static final String CAP_ITEM = "item";
    public static final String CAP_FLUID = "fluid";
    public static final String CAP_ENERGY = "energy";
    public static final String CAP_REDSTONE = "redstone";
    public static final String CAP_REMOTE_ACCESS = "remote_access";
    public static final String CAP_REMOTE_CAMO = "remote_camo";
    public static final String CAP_SIMPLE_CAMO = "simple_camo";

    public static ChipDefinition parse(JsonObject json) {
        ResourceLocation item = ResourceLocation.parse(GsonHelper.getAsString(json, "item"));
        Kind kind = Kind.parse(GsonHelper.getAsString(json, "kind", "transfer"));
        String capability = GsonHelper.getAsString(json, "capability").toLowerCase(Locale.ROOT);
        int maxRange = Math.max(0, GsonHelper.getAsInt(json, "max_range", 0));
        boolean crossDimension = GsonHelper.getAsBoolean(json, "cross_dimension", true);
        return new ChipDefinition(item, kind, capability, maxRange, crossDimension);
    }
}
