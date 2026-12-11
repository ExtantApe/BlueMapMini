package com.extantape.bluemapmini;

import com.extantape.bluemapmini.config.HudConfig;
import com.extantape.bluemapmini.hud.PlayerSettings;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.persistence.PersistentDataContainer;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The server's default mode, the clock and theme choices, and settings saved by older versions. */
class PlayerSettingsTest {
    private static HudConfig config(String defaultMode) {
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(new InputStreamReader(
                PlayerSettingsTest.class.getResourceAsStream("/config.yml"), StandardCharsets.UTF_8));
        if (defaultMode != null) yaml.set("hud.default-mode", defaultMode);
        return HudConfig.from(yaml);
    }

    /** A stand-in for a player's data container that only keeps what get and set need. */
    private static PersistentDataContainer container() {
        Map<Object, Object> values = new HashMap<>();
        return (PersistentDataContainer) Proxy.newProxyInstance(PlayerSettingsTest.class.getClassLoader(),
                new Class<?>[] {PersistentDataContainer.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "get" -> values.get(args[0]);
                    case "set" -> values.put(args[0], args[2]);
                    case "remove" -> values.remove(args[0]);
                    default -> throw new UnsupportedOperationException(method.getName());
                });
    }

    @Test
    void newPlayersGetTheConfiguredMode() {
        assertFalse(PlayerSettings.load(container(), config(null)).coordsOnly, "The shipped config defaults to the map");
        assertFalse(PlayerSettings.load(container(), config("map")).coordsOnly);
        assertTrue(PlayerSettings.load(container(), config("coords")).coordsOnly);
        assertTrue(PlayerSettings.load(container(), config("COORDS")).coordsOnly);
        assertFalse(PlayerSettings.load(container(), config("nonsense")).coordsOnly, "Anything else means the map");
    }

    @Test
    void aSavedChoiceBeatsTheDefault() {
        PersistentDataContainer data = container();
        PlayerSettings chosen = PlayerSettings.load(data, config("coords"));
        chosen.coordsOnly = false;
        chosen.zoom = 8;
        chosen.save(data);
        PlayerSettings loaded = PlayerSettings.load(data, config("coords"));
        assertFalse(loaded.coordsOnly, "The player picked the map");
        assertEquals(8, loaded.zoom);

        chosen.coordsOnly = true;
        chosen.save(data);
        assertTrue(PlayerSettings.load(data, config("map")).coordsOnly, "The player picked coordinates");
    }

    @Test
    void settingsSavedBeforeModesStillLoad() {
        PersistentDataContainer data = container();
        // The first format: format, enabled, zoom, fullscreen zoom, size, offset x, offset y, coords, players, markers.
        data.set(new org.bukkit.NamespacedKey("bluemapmini", "settings"),
                org.bukkit.persistence.PersistentDataType.INTEGER_ARRAY, new int[] {1, 0, 16, 32, 24, 40, 8, 0, 1, 0});
        PlayerSettings old = PlayerSettings.load(data, config("map"));
        assertFalse(old.enabled);
        assertEquals(16, old.zoom);
        assertEquals(32, old.fullscreenZoom);
        assertEquals(24, old.size);
        assertEquals(40, old.offsetX);
        assertEquals(8, old.offsetY);
        assertFalse(old.showCoords);
        assertTrue(old.showPlayers);
        assertFalse(old.showMarkers);
        assertFalse(old.coordsOnly);
        assertTrue(PlayerSettings.load(data, config("coords")).coordsOnly, "They never chose a mode, so they get the default");
    }

    @Test
    void theClockAndThemeAreSaved() {
        PersistentDataContainer data = container();
        PlayerSettings fresh = PlayerSettings.load(data, config(null));
        assertTrue(fresh.showClock, "The clock shows by default");
        assertEquals(null, fresh.theme, "No theme chosen means the server's");
        fresh.showClock = false;
        fresh.theme = "desert";
        fresh.save(data);
        PlayerSettings loaded = PlayerSettings.load(data, config(null));
        assertFalse(loaded.showClock);
        assertEquals("desert", loaded.theme);
        loaded.theme = null;
        loaded.save(data);
        assertEquals(null, PlayerSettings.load(data, config(null)).theme, "Going back to the default forgets the choice");
    }

    @Test
    void settingsSavedBeforeTheClockStillLoad() {
        PersistentDataContainer data = container();
        // The second format added the mode at the end.
        data.set(new org.bukkit.NamespacedKey("bluemapmini", "settings"),
                org.bukkit.persistence.PersistentDataType.INTEGER_ARRAY, new int[] {2, 1, 4, 16, 40, 0, 0, 1, 1, 1, 1});
        PlayerSettings old = PlayerSettings.load(data, config("map"));
        assertTrue(old.coordsOnly);
        assertEquals(4, old.zoom);
        assertTrue(old.showClock, "They never hid the clock");
    }

    private static final org.bukkit.NamespacedKey KEY = new org.bukkit.NamespacedKey("bluemapmini", "settings");

    @Test
    void newPlayersStartAtTheNewPlaces() {
        PlayerSettings fresh = PlayerSettings.load(container(), config(null));
        assertEquals(0, fresh.offsetX);
        assertEquals(4, fresh.offsetY, "The minimap starts 4 pixels down (K1032)");
        assertEquals(197, fresh.coordsOffsetX);
        assertEquals(4, fresh.coordsOffsetY);
        assertTrue(fresh.coordsPinnedRight, "New players get the pinned line, so long numbers grow left");
        fresh.coordsOnly = true;
        assertTrue(fresh.currentPinnedRight());
        fresh.coordsOnly = false;
        assertFalse(fresh.currentPinnedRight(), "The minimap is never pinned");
    }

    @Test
    void movingTheLineMakesItThePlayersOwnAndCornerRightPinsItAgain() {
        PersistentDataContainer data = container();
        PlayerSettings s = PlayerSettings.load(data, config(null));
        s.coordsOnly = true;
        s.moveCurrent(40, 6);
        assertFalse(s.coordsPinnedRight, "A place the player chose is centred on what they typed");
        s.save(data);
        PlayerSettings loaded = PlayerSettings.load(data, config(null));
        assertFalse(loaded.coordsPinnedRight);
        assertEquals(40, loaded.coordsOffsetX);
        assertEquals(6, loaded.coordsOffsetY);
        loaded.pinCoordsRight(config(null).hud());
        loaded.save(data);
        PlayerSettings again = PlayerSettings.load(data, config(null));
        assertTrue(again.coordsPinnedRight);
        assertEquals(197, again.coordsOffsetX);
        assertEquals(4, again.coordsOffsetY);
    }

    @Test
    void aPinnedLineFollowsTheServersRightEdge() {
        PersistentDataContainer data = container();
        PlayerSettings s = PlayerSettings.load(data, config(null));
        s.save(data);
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(new InputStreamReader(
                PlayerSettingsTest.class.getResourceAsStream("/config.yml"), StandardCharsets.UTF_8));
        yaml.set("hud.coords-right-edge", 190);
        PlayerSettings loaded = PlayerSettings.load(data, HudConfig.from(yaml));
        assertTrue(loaded.coordsPinnedRight);
        assertEquals(190, loaded.coordsOffsetX, "An admin's new right edge reaches players who never moved the line");
    }

    @Test
    void pinnedPlayersKeepTheirSavedPlaceWhenTheKeysAreMissing() {
        YamlConfiguration installed = new YamlConfiguration();
        YamlConfiguration defaults = YamlConfiguration.loadConfiguration(new InputStreamReader(
                PlayerSettingsTest.class.getResourceAsStream("/config.yml"), StandardCharsets.UTF_8));
        installed.setDefaults(defaults);
        HudConfig fallback = HudConfig.from(installed);
        PersistentDataContainer data = container();
        data.set(KEY, org.bukkit.persistence.PersistentDataType.INTEGER_ARRAY,
                new int[] {5, 1, 4, 16, 32, 0, 4, 1, 1, 1, 1, 1, 1, 205, 0, 1});
        PlayerSettings saved = PlayerSettings.load(data, fallback);
        assertTrue(saved.coordsPinnedRight);
        assertEquals(205, saved.coordsOffsetX);
        assertEquals(0, saved.coordsOffsetY);

        PersistentDataContainer freshData = container();
        PlayerSettings.load(freshData, fallback).save(freshData);
        PlayerSettings fresh = PlayerSettings.load(freshData, fallback);
        assertEquals(197, fresh.coordsOffsetX);
        assertEquals(4, fresh.coordsOffsetY);
    }

    @Test
    void aFormatFourPlaceIsKeptCentredAndItsDefaultTakesThePin() {
        PersistentDataContainer data = container();
        // Format 4 (test builds only) centred the line, starting at 160, 0.
        data.set(KEY, org.bukkit.persistence.PersistentDataType.INTEGER_ARRAY,
                new int[] {4, 1, 4, 16, 32, 0, 4, 1, 1, 1, 1, 1, 1, 160, 0});
        PlayerSettings untouched = PlayerSettings.load(data, config(null));
        assertTrue(untouched.coordsPinnedRight);
        assertEquals(197, untouched.coordsOffsetX);
        assertEquals(0, untouched.coordsOffsetY);
        HudConfig fallback = HudConfig.from(new YamlConfiguration());
        assertEquals(205, PlayerSettings.load(data, fallback).coordsOffsetX);

        data.set(KEY, org.bukkit.persistence.PersistentDataType.INTEGER_ARRAY,
                new int[] {4, 1, 4, 16, 32, 0, 4, 1, 1, 1, 1, 1, 1, 120, 8});
        PlayerSettings moved = PlayerSettings.load(data, config(null));
        assertFalse(moved.coordsPinnedRight, "Saved player positions stay as they are");
        assertEquals(120, moved.coordsOffsetX);
        assertEquals(8, moved.coordsOffsetY);
    }

    @Test
    void eachModeKeepsItsOwnPlace() {
        PersistentDataContainer data = container();
        PlayerSettings s = PlayerSettings.load(data, config(null));
        s.coordsOnly = true;
        s.moveCurrent(20, 6);
        assertEquals(0, s.offsetX, "Moving the line leaves the minimap alone");
        assertEquals(4, s.offsetY);
        s.coordsOnly = false;
        s.moveCurrent(-30, 8);
        s.save(data);
        PlayerSettings loaded = PlayerSettings.load(data, config(null));
        assertEquals(-30, loaded.currentOffsetX());
        assertEquals(8, loaded.currentOffsetY());
        loaded.coordsOnly = true;
        assertEquals(20, loaded.currentOffsetX());
        assertEquals(6, loaded.currentOffsetY());
    }

    @Test
    void anOldSavedPlaceIsKeptInBothModes() {
        PersistentDataContainer data = container();
        // The third format had one place for both modes, then the clock and shares.
        data.set(KEY, org.bukkit.persistence.PersistentDataType.INTEGER_ARRAY,
                new int[] {3, 1, 4, 16, 32, -60, 2, 1, 1, 1, 0, 1, 1});
        PlayerSettings moved = PlayerSettings.load(data, config(null));
        assertEquals(-60, moved.offsetX);
        assertEquals(2, moved.offsetY);
        assertEquals(-60, moved.coordsOffsetX, "A player who moved their HUD finds it in the same place in both modes");
        assertEquals(2, moved.coordsOffsetY);
        assertFalse(moved.coordsPinnedRight, "Saved player positions stay as they are, centred where they were");
    }

    @Test
    void anOldDefaultPlaceKeepsThePreviousCoordsDefaultsWhenTheKeysAreMissing() {
        PersistentDataContainer data = container();
        data.set(KEY, org.bukkit.persistence.PersistentDataType.INTEGER_ARRAY,
                new int[] {3, 1, 4, 16, 32, 0, 0, 1, 1, 1, 1, 1, 1});
        PlayerSettings old = PlayerSettings.load(data, HudConfig.from(new YamlConfiguration()));
        assertEquals(4, old.offsetY, "0, 0 was the old default, so it moves with the default");
        assertEquals(205, old.coordsOffsetX);
        assertEquals(0, old.coordsOffsetY);
        assertTrue(old.coordsPinnedRight);
        assertTrue(old.coordsOnly);
    }
}
