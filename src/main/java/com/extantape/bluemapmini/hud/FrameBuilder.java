package com.extantape.bluemapmini.hud;

import com.extantape.bluemapmini.config.HudConfig;
import com.extantape.bluemapmini.markers.MarkerService;
import com.extantape.bluemapmini.render.FontLayout;
import com.extantape.bluemapmini.render.HudFonts;
import com.extantape.bluemapmini.render.HudIcon;
import com.extantape.bluemapmini.render.MapComposer;
import com.extantape.bluemapmini.render.MapFrame;
import com.extantape.bluemapmini.render.ReadoutFont;
import com.extantape.bluemapmini.render.TinyFont;
import com.extantape.bluemapmini.theme.Theme;
import com.extantape.bluemapmini.theme.ThemeSet;
import net.kyori.adventure.text.Component;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** Turns a snapshot into a state key and, when that key changes, a frame. Safe off the main thread. */
public final class FrameBuilder {
    /** Pixels between a plate's edge and its text. */
    static final int PLATE_PADDING = 3;
    /** Pixels between the facing and the clock, and between the clock and the time. */
    private static final int CLOCK_GAP = 3;
    private static final int TIME_GAP = 1;
    private static final String[] COMPASS = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};

    private final HudConfig config;
    private final HudFonts fonts;
    private final int[] iconAdvances;
    private final MapComposer composer;
    private final MarkerService markers;
    private final ThemeSet themes;

    public record Built(Component component, long estimatedBytes) {}

    public FrameBuilder(HudConfig config, HudFonts fonts, int[] iconAdvances, MapComposer composer, MarkerService markers) {
        this.config = config;
        this.fonts = fonts;
        this.iconAdvances = iconAdvances;
        this.composer = composer;
        this.markers = markers;
        this.themes = fonts.themes;
    }

    public ThemeSet themes() { return themes; }

    /** Drawn minimap cells per standard cell along a side: 2 when sharp, else 1. */
    public int minimapScale() { return fonts.minimapScale; }

    /**
     * How a map is drawn (K1026). {@code width} and {@code height} are drawn cells, {@code bpc} is blocks per sampled
     * cell, and {@code magnify} is how many drawn cells each sampled cell takes along a side, for close-ups sharper
     * than the tiles.
     */
    public record Grid(int width, int height, int bpc, int magnify) {
        /** The drawn cell holding a block, along one axis, relative to the world origin. */
        int cellOf(int block) { return Math.floorDiv(block, bpc) * magnify; }
    }

    /**
     * The grid a snapshot draws. A player's zoom is blocks per standard cell. A sharp minimap draws twice as many cells
     * per side, each half as wide, so a zoom shows the same stretch of world with each cell covering half as many
     * blocks. At zoom 1 a sharp cell would be half a block, finer than BlueMap's tiles, so each block takes two.
     */
    public Grid grid(Snapshot s) {
        if (s.fullscreen()) return new Grid(config.fullscreen().width(), config.fullscreen().height(), s.zoom(), 1);
        int scale = fonts.minimapScale;
        int side = s.size() * scale;
        int zoom = Math.max(1, s.zoom());
        return zoom >= scale ? new Grid(side, side, zoom / scale, 1) : new Grid(side, side, 1, scale / zoom);
    }

    /** Cells in the grid buffer a snapshot needs. */
    public int cells(Snapshot s) {
        if (s.coordsOnly()) return 0;
        Grid g = grid(s);
        return g.width() * g.height();
    }

    /** Blocks across a minimap of {@code size} standard cells at a zoom: what the player sees, whatever the cell size. */
    public static int blocksAcross(int size, int zoom) {
        return size * zoom;
    }
    private int themeIndex(Snapshot s) { return Math.floorMod(s.theme(), themes.size()); }

    /** A number that stays the same exactly when a new frame would look the same. */
    public long stateKey(Snapshot s) {
        if (s.coordsOnly()) {
            long key = 1;
            key = key * 31 + s.blockX();
            key = key * 31 + s.blockY();
            key = key * 31 + s.blockZ();
            key = key * 31 + compassIndex(s.yaw());
            key = key * 31 + s.offsetX();
            key = key * 31 + s.offsetY();
            key = key * 31 + themeIndex(s);
            key = key * 31 + s.clockMinutes();
            key = key * 31 + (s.pinRight() ? 1 : 0);
            return key;
        }
        Grid g = grid(s);
        int bpc = g.bpc();
        int width = g.width(), height = g.height();
        int cellX = Math.floorDiv(s.blockX(), bpc), cellZ = Math.floorDiv(s.blockZ(), bpc);
        boolean readout = s.showCoords() || s.fullscreen();
        long key = s.mapId().hashCode();
        key = key * 31 + (s.fullscreen() ? 1 : 0);
        key = key * 31 + (s.pattern() ? 1 : 0);
        key = key * 31 + bpc;
        key = key * 31 + g.magnify();
        key = key * 31 + width;
        key = key * 31 + cellX;
        key = key * 31 + cellZ;
        key = key * 31 + HudIcon.headingForYaw(s.yaw());
        key = key * 31 + s.offsetX();
        key = key * 31 + s.offsetY();
        key = key * 31 + (readout ? (s.blockX() * 31L + s.blockY()) * 31L + s.blockZ() : 0);
        key = key * 31 + (s.showMarkers() ? 1 : 0);
        key = key * 31 + themeIndex(s);
        key = key * 31 + (readout ? s.clockMinutes() : -1);
        for (int i = 0; i < s.otherPlayers().length; i++) {
            key = key * 31 + Math.floorDiv(s.otherPlayers()[i], bpc);
        }
        if (s.death() != null) key = key * 31 + Arrays.hashCode(s.death());
        if (s.showMarkers()) key = key * 31 + markers.pois(s.mapId()).hashCode();
        if (!s.pattern()) {
            int m = g.magnify();
            int sampledWidth = (width + m - 1) / m + 1, sampledHeight = (height + m - 1) / m + 1;
            key = key * 31 + composer.chunkFingerprint(s.mapId(), bpc, cellX - sampledWidth / 2, cellZ - sampledHeight / 2, sampledWidth, sampledHeight);
        }
        return key;
    }

    /** Builds a frame, reusing the session's grid buffer. */
    public Built build(Snapshot s, int[] grid) {
        if (s.coordsOnly()) return buildCoordsOnly(s);
        boolean full = s.fullscreen();
        FontLayout layout = full ? fonts.fullscreen : fonts.minimap;
        Theme.Colors colors = themes.get(themeIndex(s)).colors();
        Grid g = grid(s);
        int width = g.width(), height = g.height();
        int firstX = g.cellOf(s.blockX()) - width / 2, firstZ = g.cellOf(s.blockZ()) - height / 2;

        if (s.pattern()) fillPattern(grid, width, height);
        else composer.fill(grid, s.mapId(), g.bpc(), firstX, firstZ, width, height, full ? config.fullscreen().brightness() : 1.0, g.magnify());

        int offsetRows = full ? 0 : Math.min(fonts.maxOffsetRows, s.offsetY() / layout.step());
        MapFrame frame = new MapFrame(layout, iconAdvances, width, height, full ? 0 : s.offsetX(), offsetRows);
        frame.drawGrid(grid);

        // North marker in the top-left corner of the map.
        frame.drawIcon(HudIcon.NORTH, 4 / layout.step() + 1, 4 / layout.step() + 1, colors.north());

        int count = 0;
        if (s.showMarkers() && !s.pattern()) {
            List<MarkerService.Poi> pois = markers.pois(s.mapId());
            for (MarkerService.Poi poi : pois) {
                count += placeMarker(frame, layout, poi.x(), poi.z(), HudIcon.POI, colors.poi(), config.markers().edgeArrows(),
                        full ? poi.label() : null, colors.text(), firstX, firstZ, g);
            }
            int[] death = s.death();
            if (death != null) {
                count += placeMarker(frame, layout, death[0], death[1], HudIcon.DEATH, colors.death(), config.markers().edgeArrows(),
                        null, colors.text(), firstX, firstZ, g);
            }
        }

        int[] others = s.otherPlayers();
        for (int i = 0; i + 1 < others.length; i += 2) {
            placeMarker(frame, layout, others[i], others[i + 1], HudIcon.PLAYER, colors.player(), config.players().edgeArrows(),
                    null, colors.text(), firstX, firstZ, g);
        }

        frame.drawIcon(HudIcon.headingForYaw(s.yaw()), width / 2, height / 2, colors.self());

        int textRow = height + HudFonts.readoutRowOffset(layout);
        if (full || s.showCoords()) drawReadout(frame, s, width * layout.step(), textRow, false);
        if (full) drawLegend(frame, s, width * layout.step(), others.length / 2, count, textRow);
        return new Built(frame.finish(), frame.estimatedBytes());
    }

    /**
     * The coordinate line alone, where it would sit under a map with no rows. Moves with the player's offset. When
     * pinned, the plate's right end sits on the offset and longer numbers grow to the left.
     */
    private Built buildCoordsOnly(Snapshot s) {
        FontLayout layout = fonts.minimap;
        int offsetRows = Math.min(fonts.maxOffsetRows, s.offsetY() / layout.step());
        MapFrame frame = new MapFrame(layout, iconAdvances, 0, 0, s.offsetX(), offsetRows);
        drawReadout(frame, s, 0, HudFonts.readoutRowOffset(layout), s.pinRight());
        return new Built(frame.finish(), frame.estimatedBytes());
    }

    /** Draws a marker if it's on the map, or an arrow on the edge pointing at it. Returns 1 if it drew. */
    private int placeMarker(MapFrame frame, FontLayout layout, int blockX, int blockZ, int icon, int color, boolean edgeArrow,
                            String label, int labelColor, int firstX, int firstZ, Grid g) {
        int width = g.width(), height = g.height();
        int x = g.cellOf(blockX) - firstX;
        int z = g.cellOf(blockZ) - firstZ;
        if (x >= 0 && z >= 0 && x < width && z < height) {
            frame.drawIcon(icon, x, z, color);
            if (label != null && !label.isEmpty()) {
                String text = label.toUpperCase(Locale.ROOT);
                frame.drawText(text, (x + 3) * layout.step(), z, labelColor);
            }
            return 1;
        }
        if (!edgeArrow) return 0;
        double dx = x - width / 2.0, dz = z - height / 2.0;
        // Arrows sit about 4 pixels in from the edge, whatever the cell size.
        double inset = Math.max(2, 4 / layout.step());
        double scale = Math.min((width / 2.0 - inset) / Math.max(Math.abs(dx), 1e-6), (height / 2.0 - inset) / Math.max(Math.abs(dz), 1e-6));
        frame.drawIcon(HudIcon.headingForVector(dx, dz), (int) (width / 2.0 + dx * scale), (int) (height / 2.0 + dz * scale), color);
        return 1;
    }

    /**
     * Draws "X Y Z facing", then the clock and the time if shown, on a plate: centred under the map, or with the
     * plate ending at 0 when pinned right.
     */
    private void drawReadout(MapFrame frame, Snapshot s, int mapWidth, int textRow, boolean pinRight) {
        int index = themeIndex(s);
        Theme theme = themes.get(index);
        Theme.Colors colors = theme.colors();
        String position = s.blockX() + " " + s.blockY() + " " + s.blockZ() + " ";
        String facing = compass(s.yaw());
        boolean clock = s.clockMinutes() >= 0;
        String time = clock ? time(s.clockMinutes()) : "";
        int width = readoutWidth(position + facing, clock ? time : null);
        int x = pinRight ? readoutPinnedStart(width) : (mapWidth - width) / 2;
        frame.drawPlate(x - PLATE_PADDING, width - 1 + PLATE_PADDING * 2, textRow, themes.plateVariant(index), colors.plate());
        int end = frame.drawReadout(position, x, textRow, colors.text());
        end = frame.drawReadout(facing, end, textRow, colors.facing());
        if (clock) {
            end = frame.drawClock(themes.clockOffset(index) + theme.clockFrame(s.clockMinutes()), end + CLOCK_GAP, textRow);
            frame.drawTime(time, end + TIME_GAP, textRow, colors.time());
        }
    }

    /** The coordinate line's width in GUI pixels, without its plate. A null time means no clock. */
    public static int readoutWidth(String positionAndFacing, String time) {
        int width = ReadoutFont.width(positionAndFacing);
        if (time != null) width += CLOCK_GAP + MapFrame.CLOCK_ADVANCE + TIME_GAP + ReadoutFont.timeWidth(time);
        return width;
    }

    /**
     * Where a pinned line's text starts, relative to the offset. The plate is {@code width - 1 + 2 * PLATE_PADDING}
     * pixels wide and starts {@code PLATE_PADDING} left of the text, so its last pixel sits just left of the offset.
     */
    public static int readoutPinnedStart(int width) {
        return -(width - 1 + PLATE_PADDING);
    }

    /** How far left of the offset a pinned line's plate starts, in GUI pixels. Its right end is on the offset. */
    public static int readoutPinnedPlateLeft(String positionAndFacing, String time) {
        return readoutPinnedStart(readoutWidth(positionAndFacing, time)) - PLATE_PADDING;
    }

    /** How far the coordinate line's plate reaches either side of its centre, in GUI pixels. */
    public static int readoutPlateHalfWidth(String positionAndFacing, String time) {
        return (readoutWidth(positionAndFacing, time) + 1) / 2 + PLATE_PADDING;
    }

    /** 24-hour time, such as "07:05". */
    public static String time(int minutes) {
        int m = Math.floorMod(minutes, Theme.MINUTES_PER_DAY);
        return String.format("%02d:%02d", m / 60, m % 60);
    }

    /** Draws the zoom at the left of the map, and the counts at the right, on plates of their own. */
    private void drawLegend(MapFrame frame, Snapshot s, int mapWidth, int players, int markerCount, int textRow) {
        int index = themeIndex(s);
        Theme.Colors colors = themes.get(index).colors();
        int variant = themes.plateVariant(index);
        String zoom = "1:" + s.zoom();
        String counts = "PLAYERS " + players + "  MARKERS " + markerCount;
        frame.drawPlate(0, TinyFont.width(zoom) - 1 + PLATE_PADDING * 2, textRow, variant, colors.plate());
        frame.drawText(zoom, PLATE_PADDING, textRow, colors.legend());
        int countsWidth = TinyFont.width(counts) - 1 + PLATE_PADDING * 2;
        frame.drawPlate(mapWidth - countsWidth, countsWidth, textRow, variant, colors.plate());
        frame.drawText(counts, mapWidth - countsWidth + PLATE_PADDING, textRow, colors.legend());
    }

    private static String compass(float yaw) {
        return COMPASS[compassIndex(yaw)];
    }

    private static int compassIndex(float yaw) {
        return Math.floorMod((int) Math.round((yaw + 180.0) / 45.0), COMPASS.length);
    }

    /** A test pattern for checking crisp colours, alignment and the invisible bar. */
    private static void fillPattern(int[] grid, int width, int height) {
        for (int z = 0; z < height; z++) {
            for (int x = 0; x < width; x++) {
                boolean border = x == 0 || z == 0 || x == width - 1 || z == height - 1;
                int red = x * 255 / Math.max(1, width - 1);
                int green = z * 255 / Math.max(1, height - 1);
                int blue = (x + z) % 2 == 0 ? 255 : 0;
                grid[z * width + x] = border ? 0xFFFFFF : red << 16 | green << 8 | blue;
            }
        }
    }
}
