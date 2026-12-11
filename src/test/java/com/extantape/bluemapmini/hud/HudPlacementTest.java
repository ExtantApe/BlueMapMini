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
    /** Near the world border, the longest line there is. */
    private static final String EIGHT_DIGIT_LINE = "-29999984 320 -29999984 NW";
    /** Half of 1920x1080 at GUI scale 2: a small scale on a large screen. */
    private static final int SMALL_SCALE_HALF = 1920 / 2 / 2;

    private static HudConfig shipped() {
        return HudConfig.from(YamlConfiguration.loadConfiguration(new InputStreamReader(
                HudPlacementTest.class.getResourceAsStream("/config.yml"), StandardCharsets.UTF_8)));
    }

    @Test
    void theShippedConfigMatchesTheDefaultsInCode() {
        HudConfig.Hud hud = shipped().hud();
        assertEquals(HudConfig.OFFSET_X_DEFAULT, hud.offsetX());
        assertEquals(HudConfig.OFFSET_Y_DEFAULT, hud.offsetY());
        assertEquals(197, hud.coordsRightEdge());
        assertEquals(4, hud.coordsOffsetY());
        HudConfig.Hud fallback = HudConfig.from(new YamlConfiguration()).hud();
        assertEquals(197, fallback.coordsRightEdge());
        assertEquals(4, fallback.coordsOffsetY());
        assertEquals(HudConfig.COORDS_RIGHT_EDGE_DEFAULT, hud.coordsRightEdge());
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
    void theCoordinatePlateStartsClearOfTheTopEdge() {
        HudConfig config = shipped();
        FontLayout layout = new HudFonts(config).minimap;
        int row = config.hud().coordsOffsetY() / layout.step() + HudFonts.readoutRowOffset(layout);
        int top = BOSS_BAR_TEXT_Y + layout.rowTop(row) - FontLayout.PLATE_MARGIN;
        assertEquals(17, top);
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

        small.set("hud.offset-y", -1);
        small.set("hud.coords-offset-y", -1);
        HudConfig.Hud floored = HudConfig.from(small).hud();
        assertEquals(0, floored.offsetY());
        assertEquals(0, floored.coordsOffsetY());
    }

    /**
     * The pinned coordinate line on every screen checked, from a short line near spawn to the world border's
     * 8-digit coordinates: its right end is the same 197 pixels out whatever the numbers, it never reaches the
     * screen's right edge, and it never crosses to the left of centre.
     */
    @Test
    void thePinnedCoordinateLineFitsEveryScreenWithAnyCoordinates() {
        HudConfig.Hud hud = shipped().hud();
        String[][] lines = {
                {"100 64 -200 N", "12:00"},
                {"-1234 64 -5678 NW", "12:00"},
                {LONG_LINE, LONG_TIME},
                {EIGHT_DIGIT_LINE, LONG_TIME},
                {EIGHT_DIGIT_LINE, null},
        };
        int[][] screens = {
                {1280, 720, 3, NARROWEST_HALF},
                {1920, 1080, 4, LARGE_SCALE_HALF},
                {1920, 1080, 2, SMALL_SCALE_HALF},
        };
        for (int[] screen : screens) {
            String where = screen[0] + "x" + screen[1] + " at GUI scale " + screen[2];
            for (String[] line : lines) {
                int left = hud.coordsRightEdge() + FrameBuilder.readoutPinnedPlateLeft(line[0], line[1]);
                int right = hud.coordsRightEdge();
                assertTrue(right <= screen[3], where + ": right end " + right + " of " + screen[3]);
                assertTrue(left > 0, where + ", " + line[0] + ": left end " + left + " stays right of centre");
            }
        }
        assertEquals(16, NARROWEST_HALF - hud.coordsRightEdge(), "Eight more pixels than the previous margin");
    }

    /** The plate's last pixel is just left of the right edge, for short and long lines alike. */
    @Test
    void longerCoordinatesGrowToTheLeft() {
        int shortLeft = FrameBuilder.readoutPinnedPlateLeft("100 64 -200 N", "12:00");
        int longLeft = FrameBuilder.readoutPinnedPlateLeft(EIGHT_DIGIT_LINE, LONG_TIME);
        assertTrue(longLeft < shortLeft, "The 8-digit line starts further left: " + longLeft + " vs " + shortLeft);
        for (String[] line : new String[][] {{"100 64 -200 N", "12:00"}, {EIGHT_DIGIT_LINE, LONG_TIME}}) {
            int width = FrameBuilder.readoutWidth(line[0], line[1]);
            int plateWidth = width - 1 + FrameBuilder.PLATE_PADDING * 2;
            assertEquals(0, FrameBuilder.readoutPinnedPlateLeft(line[0], line[1]) + plateWidth, "The plate ends on the offset");
        }
    }

    @Test
    void aPlayersCentredPlaceIsUnchanged() {
        // Players who moved the line keep it centred on their offset, as before the pin.
        int half = FrameBuilder.readoutPlateHalfWidth(LONG_LINE, LONG_TIME);
        assertTrue(160 + half <= LARGE_SCALE_HALF, "A line centred at 160 still fits 1080p at scale 4");
    }

    @Test
    void theMinimapFitsAtTheCornerAtLargeGuiScale() {
        HudConfig.Hud hud = shipped().hud();
        int largeHalf = 40 * hud.cellPixels() / 2;
        assertTrue(hud.offsetX() + largeHalf <= NARROWEST_HALF, "A large map at the default spot fits the narrowest screen");
        assertTrue(hud.cornerX() + largeHalf <= NARROWEST_HALF, "So does /hud corner right");
    }
}
