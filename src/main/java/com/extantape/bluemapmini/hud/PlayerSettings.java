package com.extantape.bluemapmini.hud;

import com.extantape.bluemapmini.config.HudConfig;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

/** One player's HUD choices, saved in their PersistentDataContainer. */
public final class PlayerSettings {
    private static final NamespacedKey KEY = new NamespacedKey("bluemapmini", "settings");
    /** The theme is a name, so it survives themes being added or removed. */
    private static final NamespacedKey THEME_KEY = new NamespacedKey("bluemapmini", "theme");
    private static final int FORMAT = 5;
    /** Right edge used when older settings first migrate to a pinned position. */
    private static final int LEGACY_COORDS_RIGHT_EDGE = 205;
    /** Saved before the coordinate line could be pinned by its right end. */
    private static final int FORMAT_CENTRED_COORDS = 4;
    /** Format 4's starting place for the coordinate line, which only test builds used. */
    private static final int FORMAT_CENTRED_COORDS_DEFAULT_X = 160;
    /** Saved before coordinates-only mode had its own position. */
    private static final int FORMAT_ONE_OFFSET = 3;
    /** Saved before the clock and shares existed. */
    private static final int FORMAT_WITHOUT_CLOCK = 2;
    /** Saved before coordinates-only mode existed. */
    private static final int FORMAT_WITHOUT_MODE = 1;

    public boolean enabled;
    public int zoom;
    public int fullscreenZoom;
    public int size;
    /** Where the minimap sits, from the top centre of the screen in GUI pixels. */
    public int offsetX;
    public int offsetY;
    /**
     * Where the coordinate line sits in coordinates-only mode. Each mode keeps its own place. When pinned right,
     * coordsOffsetX is where the line's right end sits and follows an explicitly configured coords-right-edge.
     * For a line the player moved, coordsOffsetX is where its centre sits.
     */
    public int coordsOffsetX;
    public int coordsOffsetY;
    public boolean coordsPinnedRight;
    public boolean showCoords;
    public boolean showPlayers = true;
    public boolean showMarkers = true;
    /** Shows only the coordinate line, in place of the minimap. */
    public boolean coordsOnly;
    public boolean showClock = true;
    /** Whether coordinates other players share reach this player. */
    public boolean receiveShares = true;
    /** The player's own theme, or null for the server's default. */
    public String theme;

    public static PlayerSettings load(PersistentDataContainer data, HudConfig config) {
        PlayerSettings settings = new PlayerSettings();
        settings.enabled = config.hud().enabledByDefault();
        settings.zoom = config.hud().zoom();
        settings.fullscreenZoom = config.fullscreen().zoom();
        settings.size = config.hud().size();
        settings.offsetX = config.hud().offsetX();
        settings.offsetY = config.hud().offsetY();
        settings.coordsOffsetX = config.hud().coordsRightEdge();
        settings.coordsOffsetY = config.hud().coordsOffsetY();
        settings.coordsPinnedRight = true;
        settings.showCoords = config.hud().coords();
        settings.coordsOnly = config.hud().coordsOnlyByDefault();

        int[] saved = data.get(KEY, PersistentDataType.INTEGER_ARRAY);
        boolean known = saved != null && (saved.length == 10 && saved[0] == FORMAT_WITHOUT_MODE
                || saved.length == 11 && saved[0] == FORMAT_WITHOUT_CLOCK
                || saved.length == 13 && saved[0] == FORMAT_ONE_OFFSET
                || saved.length == 15 && saved[0] == FORMAT_CENTRED_COORDS
                || saved.length == 16 && saved[0] == FORMAT);
        if (known) {
            settings.enabled = saved[1] != 0;
            settings.zoom = HudConfig.nearestZoom(saved[2]);
            settings.fullscreenZoom = HudConfig.nearestZoom(saved[3]);
            settings.size = saved[4];
            if (saved[0] == FORMAT) {
                settings.offsetX = saved[5];
                settings.offsetY = saved[6];
                settings.coordsOffsetY = saved[14];
                // A pinned line follows an explicitly configured server edge. Without one, keep its saved edge.
                settings.coordsPinnedRight = saved[15] != 0;
                if (!settings.coordsPinnedRight || !config.hud().coordsRightEdgeConfigured()) {
                    settings.coordsOffsetX = saved[13];
                }
            } else if (saved[0] == FORMAT_CENTRED_COORDS) {
                settings.offsetX = saved[5];
                settings.offsetY = saved[6];
                settings.coordsOffsetY = saved[14];
                // Format 4 centred the line. Its starting place, 160, 0, gets the pinned default; a place the
                // player chose stays exactly where it was.
                if (saved[13] != FORMAT_CENTRED_COORDS_DEFAULT_X || saved[14] != 0) {
                    settings.coordsOffsetX = saved[13];
                    settings.coordsPinnedRight = false;
                } else if (!config.hud().coordsRightEdgeConfigured()) {
                    settings.coordsOffsetX = LEGACY_COORDS_RIGHT_EDGE;
                }
            } else if (saved[5] != 0 || saved[6] != 0) {
                // Older versions kept one position for both modes. A player who moved it keeps it in both, so
                // nothing jumps. 0, 0 was the old default, so it gets the new defaults.
                settings.offsetX = settings.coordsOffsetX = saved[5];
                settings.offsetY = settings.coordsOffsetY = saved[6];
                settings.coordsPinnedRight = false;
            } else {
                if (!config.hud().coordsRightEdgeConfigured()) settings.coordsOffsetX = LEGACY_COORDS_RIGHT_EDGE;
                settings.coordsOffsetY = config.hud().legacyCoordsOffsetY();
            }
            settings.showCoords = saved[7] != 0;
            settings.showPlayers = saved[8] != 0;
            settings.showMarkers = saved[9] != 0;
            // Players saved before modes existed never chose one, so they get the server's default.
            if (saved.length >= 11) settings.coordsOnly = saved[10] != 0;
            // Likewise the clock: on, unless they hid it.
            if (saved.length >= 13) {
                settings.showClock = saved[11] != 0;
                settings.receiveShares = saved[12] != 0;
            }
        }
        settings.theme = data.get(THEME_KEY, PersistentDataType.STRING);
        return settings;
    }

    /** The position of whatever is showing: the minimap, or the coordinate line in coordinates-only mode. */
    public int currentOffsetX() { return coordsOnly ? coordsOffsetX : offsetX; }
    public int currentOffsetY() { return coordsOnly ? coordsOffsetY : offsetY; }

    /** Whether the coordinate line is showing and sits by its right end. */
    public boolean currentPinnedRight() { return coordsOnly && coordsPinnedRight; }

    /**
     * Moves whatever is showing, centred on x. The other mode keeps its own place. A coordinate line the player moves
     * is theirs, so it stops following the server's pinned place.
     */
    public void moveCurrent(int x, int y) {
        if (coordsOnly) {
            coordsOffsetX = x;
            coordsOffsetY = y;
            coordsPinnedRight = false;
        } else {
            offsetX = x;
            offsetY = y;
        }
    }

    /** Restores the configured coordinates-only position, with longer numbers growing left. */
    public void pinCoordsRight(HudConfig.Hud hud) {
        coordsOffsetX = hud.coordsRightEdge();
        coordsOffsetY = hud.coordsOffsetY();
        coordsPinnedRight = true;
    }

    public void save(PersistentDataContainer data) {
        data.set(KEY, PersistentDataType.INTEGER_ARRAY, new int[] {
                FORMAT, enabled ? 1 : 0, zoom, fullscreenZoom, size, offsetX, offsetY,
                showCoords ? 1 : 0, showPlayers ? 1 : 0, showMarkers ? 1 : 0, coordsOnly ? 1 : 0, showClock ? 1 : 0,
                receiveShares ? 1 : 0, coordsOffsetX, coordsOffsetY, coordsPinnedRight ? 1 : 0
        });
        if (theme == null) data.remove(THEME_KEY);
        else data.set(THEME_KEY, PersistentDataType.STRING, theme);
    }
}
