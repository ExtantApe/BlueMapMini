package com.extantape.bluemapmini.render;

import com.extantape.bluemapmini.config.HudConfig;
import com.extantape.bluemapmini.theme.ThemeSet;

/** The fonts a given config needs. The pack is generated from the same object that draws the map. */
public final class HudFonts {
    /** Pixels between the bottom of the map and the top of the coordinate line's plate. */
    private static final int READOUT_GAP = 2;
    /** Pixels kept free below the largest grid for the coordinate line and its plate. */
    private static final int TEXT_PIXELS = READOUT_GAP + FontLayout.PLATE_HEIGHT + 1;
    /** The largest minimap, in standard cells (hud.size large). Sharp maps have twice as many per side. */
    private static final int MAX_MINIMAP_CELLS = 40;
    /** The client's font atlas can't hold a glyph taller than this. */
    private static final int MAX_CELL_PIXELS = 240;
    /** Pixels above the action bar's text line that aren't map rows. */
    private static final int ACTION_BAR_MARGIN = 24;

    public final FontLayout minimap;
    public final FontLayout fullscreen;
    public final int maxOffsetRows;
    /**
     * Drawn minimap cells per standard cell, along each side: 2 when the map is sharp (hud.sharp with an even
     * hud.cell-pixels), so each drawn cell is half as wide, and 1 otherwise (K1026).
     */
    public final int minimapScale;
    /** Why a sharp map was asked for and couldn't be built, for the console, or null. */
    public final String sharpProblem;
    /** Every theme the pack holds. The fonts depend on it, because each theme adds clock glyphs. */
    public final ThemeSet themes;

    /** Fonts with just the built-in themes. */
    public HudFonts(HudConfig config) {
        this(config, ThemeSet.of(ThemeSet.builtIn(), config.hud().theme(), warning -> {}));
    }

    public HudFonts(HudConfig config, ThemeSet themes) {
        this.themes = themes;
        int plates = themes.plateOpacities().size(), clocks = themes.clockGlyphs();
        int cell = config.hud().cellPixels();
        boolean actionBar = config.hud().channel() == HudConfig.Channel.ACTION_BAR;
        FontLayout sharp = null;
        String problem = null;
        if (config.hud().sharp()) {
            if (cell % 2 != 0) {
                problem = cell == 1 ? null : "hud.sharp needs an even hud.cell-pixels, and it's " + cell + ", so the minimap uses whole cells.";
            } else {
                try {
                    sharp = minimapLayout(config, cell / 2, 2, actionBar, plates, clocks);
                } catch (IllegalStateException e) {
                    problem = "The sharp minimap doesn't fit in the font with these themes and hud.max-offset-y, so it uses whole cells. " + e.getMessage();
                }
            }
        }
        sharpProblem = problem;
        minimapScale = sharp != null ? 2 : 1;
        minimap = sharp != null ? sharp : minimapLayout(config, cell, 1, actionBar, plates, clocks);
        maxOffsetRows = maxOffsetRows(config, minimap.step(), minimapScale, actionBar);

        int fullCell = config.fullscreen().cellPixels();
        int fullReserved = reservedRows(fullCell);
        // The fullscreen map never moves, so its coordinate line is always on the same row.
        int fullHeight = config.fullscreen().height();
        int fullReadoutRow = fullHeight + (READOUT_GAP + FontLayout.PLATE_MARGIN + fullCell - 1) / fullCell;
        fullscreen = new FontLayout("full", 1, fullCell, fullHeight + fullReserved, fullReserved,
                FontLayout.Direction.DOWN_FROM_TOP, plates, clocks, fullReadoutRow);
    }

    private static FontLayout minimapLayout(HudConfig config, int step, int scale, boolean actionBar, int plates, int clocks) {
        int reserved = reservedRows(step);
        int offsetRows = maxOffsetRows(config, step, scale, actionBar);
        return new FontLayout("hud", 0, step, MAX_MINIMAP_CELLS * scale + offsetRows + reserved, reserved,
                actionBar ? FontLayout.Direction.UP_FROM_BOTTOM : FontLayout.Direction.DOWN_FROM_TOP, plates, clocks);
    }

    private static int maxOffsetRows(HudConfig config, int step, int scale, boolean actionBar) {
        int offsetRows = config.hud().maxOffsetY() / step;
        if (actionBar) {
            // These rows sit above the text line, so they need tall glyphs, and those have a size limit.
            int room = (MAX_CELL_PIXELS - ACTION_BAR_MARGIN) / step - MAX_MINIMAP_CELLS * scale - reservedRows(step);
            offsetRows = Math.max(0, Math.min(offsetRows, room));
        }
        return offsetRows;
    }

    private static int reservedRows(int cell) {
        return Math.max(2, TEXT_PIXELS / cell + 1);
    }

    /** How many rows below the map the coordinate line starts, leaving room for its plate. */
    public static int readoutRowOffset(FontLayout layout) {
        int above = READOUT_GAP + FontLayout.PLATE_MARGIN;
        return (above + layout.step() - 1) / layout.step();
    }
}
