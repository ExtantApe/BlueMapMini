package com.extantape.bluemapmini.hud;

import com.extantape.bluemapmini.config.HudConfig;
import com.extantape.bluemapmini.render.FontLayout;
import com.extantape.bluemapmini.render.HudFonts;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Where the HUD starts on screen with the shipped config (K1032), checked against real screen sizes. The server
 * can't see a player's screen, so these work out what each GUI scale leaves: a 1920x1080 window is 960, 640 or 480
 * GUI pixels wide at GUI scale 2, 3 or 4 (4 is the largest it allows), and a 1280x720 window is 426 wide at 3,
 * its largest.
 */
class HudPlacementTest {
    /** The boss bar's text line starts this far below the top of the screen, in GUI pixels (client code, 26.3). */
    private static final int BOSS_BAR_TEXT_Y = 3;
    /** Half the width of the narrowest screen checked: 1280x720 at GUI scale 3. */
    private static final int NARROWEST_HALF = 1280 / 3 / 2;
    /** Half of 1920x1080 at GUI scale 4, the largest scale that window allows. */
    private static final int LARGE_SCALE_HALF = 1920 / 4 / 2;
    /** A long but ordinary coordinate line, with the clock and time. */
    private static final String LONG_LINE = "-12345 120 -12345 NW";
    private static final String LONG_TIME = "23:55";

    private static HudConfig shipped() {
        return HudConfig.from(YamlConfiguration.loadConfiguration(new InputStreamReader(
                HudPlacementTest.class.getResourceAsStream("/config.yml"), StandardCharsets.UTF_8)));
    }

    @Test
    void theShippedConfigMatchesTheDefaultsInCode() {
        HudConfig.Hud hud = shipped().hud();
        assertEquals(HudConfig.OFFSET_X_DEFAULT, hud.offsetX());
        assertEquals(HudConfig.OFFSET_Y_DEFAULT, hud.offsetY());
        assertEquals(160, hud.coordsOffsetX(), "The owner's choice for coordinates-only mode");
        assertEquals(0, hud.coordsOffsetY());
        assertEquals(HudConfig.COORDS_OFFSET_X_DEFAULT, hud.coordsOffsetX());
        assertEquals(HudConfig.COORDS_OFFSET_Y_DEFAULT, hud.coordsOffsetY());
    }

    @Test
    void theMinimapStartsClearOfTheTopEdge() {
        HudConfig config = shipped();
        FontLayout layout = new HudFonts(config).minimap;
        int rows = config.hud().offsetY() / layout.step();
        int top = BOSS_BAR_TEXT_Y + layout.rowTop(rows);
        assertEquals(15, top, "11 pixels from the boss bar's own spacing, plus the 4 pixel default");
        assertEquals(config.hud().offsetY(), rows * layout.step(), "The default is a whole number of cells, so it lands where it says");
    }

    @Test
    void theDefaultsFitInsideMaxOffsetY() {
        HudConfig.Hud hud = shipped().hud();
        assertTrue(hud.offsetY() <= hud.maxOffsetY());
        assertTrue(hud.coordsOffsetY() <= hud.maxOffsetY());

        YamlConfiguration small = YamlConfiguration.loadConfiguration(new InputStreamReader(
                HudPlacementTest.class.getResourceAsStream("/config.yml"), StandardCharsets.UTF_8));
        small.set("hud.max-offset-y", 2);
        small.set("hud.offset-y", 40);
        small.set("hud.coords-offset-y", 40);
        HudConfig.Hud capped = HudConfig.from(small).hud();
        assertEquals(2, capped.offsetY(), "A starting offset past max-offset-y is capped, as /hud offset is");
        assertEquals(2, capped.coordsOffsetY());
    }

    @Test
    void theCoordinateLineFitsOnScreenAtLargeGuiScale() {
        HudConfig.Hud hud = shipped().hud();
        int half = FrameBuilder.readoutPlateHalfWidth(LONG_LINE, LONG_TIME);
        int right = hud.coordsOffsetX() + half;
        assertTrue(right <= LARGE_SCALE_HALF, "1920x1080 at GUI scale 4: right edge " + right + " of " + LARGE_SCALE_HALF);
        assertTrue(hud.coordsOffsetX() - half > 0, "It stays right of centre, clear of the boss bars and chat");
        // The narrowest common window at its largest scale. Short lines fit; record what a long one does.
        int shortRight = hud.coordsOffsetX() + FrameBuilder.readoutPlateHalfWidth("100 64 -200 N", "12:00");
        assertTrue(shortRight <= NARROWEST_HALF, "1280x720 at GUI scale 3, short line: " + shortRight + " of " + NARROWEST_HALF);
    }

    @Test
    void theMinimapFitsAtTheCornerAtLargeGuiScale() {
        HudConfig.Hud hud = shipped().hud();
        int largeHalf = 40 * hud.cellPixels() / 2;
        assertTrue(hud.offsetX() + largeHalf <= NARROWEST_HALF, "A large map at the default spot fits the narrowest screen");
        assertTrue(hud.cornerX() + largeHalf <= NARROWEST_HALF, "So does /hud corner right");
    }
}
