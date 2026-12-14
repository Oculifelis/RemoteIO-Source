package com.oculifelis.remoteio.data;

import com.fundamentum.data.DataTable;
import com.fundamentum.data.DataTables;
import com.google.gson.JsonObject;
import com.oculifelis.remoteio.RemoteIO;
import com.oculifelis.remoteio.block.RemoteInterfaceBlockEntity;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;

/** Global tuning table loaded from {@code data/<ns>/remoteio/rules/default.json}. */
public final class RemoteIORules {
    public record Rules(
            int pocketMaxRange,
            boolean pocketCrossDimension,
            int reservoirIntervalTicks,
            int reservoirPushMb,
            int heaterIntervalTicks,
            int heaterBurnTicks
    ) {
        public static final Rules DEFAULT = new Rules(0, true, 20, 1000, 20, 200);

        public static Rules parse(JsonObject json) {
            return new Rules(
                    Math.max(0, GsonHelper.getAsInt(json, "pocket_max_range", DEFAULT.pocketMaxRange)),
                    GsonHelper.getAsBoolean(json, "pocket_cross_dimension", DEFAULT.pocketCrossDimension),
                    Math.max(1, GsonHelper.getAsInt(json, "reservoir_interval_ticks", DEFAULT.reservoirIntervalTicks)),
                    Math.max(1, GsonHelper.getAsInt(json, "reservoir_push_mb", DEFAULT.reservoirPushMb)),
                    Math.max(1, GsonHelper.getAsInt(json, "heater_interval_ticks", DEFAULT.heaterIntervalTicks)),
                    Math.max(20, GsonHelper.getAsInt(json, "heater_burn_ticks", DEFAULT.heaterBurnTicks))
            );
        }
    }

    private static final ResourceLocation DEFAULT_ID = RemoteIO.id("default");

    public static final DataTable<Rules> TABLE = DataTables
            .register(RemoteIO.id("rules"), "remoteio/rules", Rules::parse)
            .synced()
            .onLoad(t -> RemoteInterfaceBlockEntity.invalidateAllLoaded());

    public static void init() {
    }

    public static Rules get() {
        Rules loaded = TABLE.entries().get(DEFAULT_ID);
        if (loaded != null) {
            return loaded;
        }
        for (Rules r : TABLE.entries().values()) {
            return r;
        }
        return Rules.DEFAULT;
    }

    private RemoteIORules() {
    }
}
