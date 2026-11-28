package com.extantape.bluemapmini.hud;

import static org.junit.jupiter.api.Assertions.*;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

/** Map mode in a world with no BlueMap map falls back to the coordinate line, and finds a map added later. */
class MapModeFallbackTest {
    @Test void mapModeWithAMapDrawsTheMinimap() {
        assertFalse(HudManager.drawsCoordsLine(false, true, true, false));
    }

    @Test void mapModeWithNoMapDrawsTheCoordinateLine() {
        assertTrue(HudManager.drawsCoordsLine(false, true, false, false), "before 0.5.2 this drew nothing at all");
    }

    @Test void mapModeWithNoMapRespectsHiddenCoordinates() {
        assertFalse(HudManager.drawsCoordsLine(false, false, false, false), "/hud hide coords keeps them hidden there too");
    }

    @Test void coordinatesModeIsUnchanged() {
        assertTrue(HudManager.drawsCoordsLine(true, true, true, false));
        assertTrue(HudManager.drawsCoordsLine(true, true, false, false));
    }

    @Test void theTestPatternAlwaysDrawsTheMap() {
        assertFalse(HudManager.drawsCoordsLine(true, true, true, true));
        assertFalse(HudManager.drawsCoordsLine(false, true, true, true));
    }

    @Test void aWorldWithoutAMapIsAskedAgainSoAMapAddedLaterShowsUp() {
        AtomicLong now = new AtomicLong(0);
        AtomicInteger asked = new AtomicInteger();
        String[] map = {""};
        WorldMapCache cache = new WorldMapCache(now::get);
        assertEquals("", cache.get("nether", w -> { asked.incrementAndGet(); return map[0]; }));
        map[0] = "nether_map";
        now.set(WorldMapCache.RETRY_MS - 1);
        assertEquals("", cache.get("nether", w -> { asked.incrementAndGet(); return map[0]; }), "not asked again every tick");
        assertEquals(1, asked.get());
        now.set(WorldMapCache.RETRY_MS);
        assertEquals("nether_map", cache.get("nether", w -> { asked.incrementAndGet(); return map[0]; }), "found without a restart");
        assertEquals(2, asked.get());
    }

    @Test void aWorldWithAMapIsRememberedUntilCleared() {
        AtomicInteger asked = new AtomicInteger();
        WorldMapCache cache = new WorldMapCache(() -> 0);
        assertEquals("world", cache.get("world", w -> { asked.incrementAndGet(); return "world"; }));
        assertEquals("world", cache.get("world", w -> { asked.incrementAndGet(); return "other"; }));
        assertEquals(1, asked.get());
        cache.clear();
        assertEquals("other", cache.get("world", w -> "other"));
    }

    @Test void aNullAnswerCountsAsNoMap() {
        assertEquals("", new WorldMapCache(() -> 0).get("void", w -> null));
    }
}
