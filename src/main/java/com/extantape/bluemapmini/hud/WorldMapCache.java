package com.extantape.bluemapmini.hud;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import java.util.function.LongSupplier;

/**
 * Which BlueMap map each world's HUD draws. A world with a map is remembered until the cache is cleared. A world
 * without one is asked again after {@link #RETRY_MS}, so a map BlueMap adds later (a new world, a render finished,
 * a BlueMap reload) shows up without a restart. Used from the main thread only.
 */
final class WorldMapCache {
    static final long RETRY_MS = 10_000;

    private final Map<String, String> found = new HashMap<>();
    private final Map<String, Long> missedAt = new HashMap<>();
    private final LongSupplier clock;

    WorldMapCache(LongSupplier clock) {
        this.clock = clock;
    }

    /** The world's map ID, or "" when it has none (yet). {@code lookup} returns "" or null for no map. */
    String get(String world, Function<String, String> lookup) {
        String hit = found.get(world);
        if (hit != null) return hit;
        long now = clock.getAsLong();
        Long missed = missedAt.get(world);
        if (missed != null && now - missed < RETRY_MS) return "";
        String id = lookup.apply(world);
        if (id == null || id.isEmpty()) {
            missedAt.put(world, now);
            return "";
        }
        found.put(world, id);
        missedAt.remove(world);
        return id;
    }

    void clear() {
        found.clear();
        missedAt.clear();
    }
}
