package com.extantape.bluemapmini.config;

import com.extantape.bluemapmini.PossePresence;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * players.audience: who may be a dot on the map. It's read from the server's own config.yml, apart from the rest of
 * the settings, because Bukkit answers a broken file with the built-in defaults, and the default here is the open one.
 * <p>
 * A readable file without the setting means {@code world}, as before the setting existed. A plain {@code world} or
 * {@code posse} means what it says. A key that looks like the setting, misspelled or in the wrong place, means
 * {@code posse} whatever else the file says, and so does every other case of doubt. Any other unknown key under
 * players is only warned about.
 * <p>
 * What the file says is only half of it. When Posse is installed, dots follow Posse whatever the file says (K998), so
 * {@code world} applies only on a server without Posse. See {@link #effective}.
 *
 * @param audience who may be a dot, as the file says
 * @param problem  what to warn the log about, or null
 */
public record DotRule(Audience audience, String problem) {
    public enum Audience {
        /** Anyone nearby in the viewer's world, subject to the other players settings. Only without Posse installed. */
        WORLD,
        /**
         * Only players Posse's circles-only check allows, and nobody at all while Posse has no circles, except for a
         * viewer with posse.bypass. Nobody while Posse is missing, too old, paused or failing.
         */
        POSSE
    }

    /**
     * Who may be a dot on this server: {@code posse} whenever Posse is installed, in any state, whatever the file says
     * (owner, 2026-12-02: "Make sure no one can see anything they don't have access to"). Without Posse, the file
     * decides.
     */
    public static Audience effective(Audience fromFile, boolean posseInstalled) {
        return posseInstalled ? Audience.POSSE : fromFile;
    }

    /** Why {@link #effective} gave its answer, for the startup line. Names no player. */
    public static String why(Audience fromFile, boolean posseInstalled) {
        if (posseInstalled) {
            return fromFile == Audience.WORLD
                    ? "Posse is installed, so dots follow Posse whatever players.audience says"
                    : "Posse is installed and players.audience follows Posse";
        }
        return fromFile == Audience.WORLD
                ? "Posse isn't installed, and players.audience is world or not set"
                : "players.audience follows Posse, and Posse isn't installed, so nobody gets a dot";
    }

    /**
     * The startup line for player dots: the mode in effect and why. {@code circlesSetUp} is null when Posse can't be
     * asked. Names no player.
     */
    public static String startupLine(Audience fromFile, PossePresence.Status posse, Boolean circlesSetUp) {
        boolean posseInstalled = posse != PossePresence.Status.ABSENT;
        Audience effective = effective(fromFile, posseInstalled);
        String why = why(fromFile, posseInstalled);
        if (effective == Audience.WORLD) return "Player dots: everyone nearby in the same world (" + why + ").";
        String circles = !posseInstalled ? ""
                : circlesSetUp == null ? switch (posse) {
                    case NOT_LOADED -> " Posse didn't load, so nobody gets a dot until it does.";
                    case NOT_ENABLED -> " Posse isn't running yet, so nobody gets a dot until it starts.";
                    default -> " Posse isn't answering, or is older than 0.12.0, so nobody gets a dot.";
                }
                : circlesSetUp ? ""
                : " Posse has no circles set up, or is paused, so nobody gets a dot. Players with posse.bypass still see whoever"
                        + " Posse allows.";
        return "Player dots: only players who share a Posse circle (" + why + ")." + circles;
    }

    private static final String PATH = "players.audience";
    /** The other setting with "audience" in it, which is about shared locations and is read elsewhere. */
    private static final String SHARE_PATH = "share.audience";
    private static final String PLAYERS = "players.";
    private static final String WORD = "audience";
    /** Every setting read under players. {@link HudConfig} reads all of these but audience. */
    private static final Set<String> PLAYER_KEYS = Set.of("audience", "radius", "hide-vanished", "hide-spectators",
            "hide-invisible", "hide-bluemap-hidden", "edge-arrows");

    private static DotRule world() {
        return new DotRule(Audience.WORLD, null);
    }

    private static DotRule doubt(String why) {
        return new DotRule(Audience.POSSE, why + ", so player dots follow Posse. Set players.audience to world or posse.");
    }

    /** Reads the rule from config.yml. A file that's missing or can't be read means posse. */
    public static DotRule read(Path configFile) {
        try {
            return parse(Files.readString(configFile, StandardCharsets.UTF_8));
        } catch (IOException e) {
            return doubt("config.yml couldn't be read");
        }
    }

    /** The rule in this config.yml text. */
    public static DotRule parse(String text) {
        YamlConfiguration yaml = new YamlConfiguration();
        Object raw;
        try {
            // Bukkit drops a key with no value, so the raw document is needed to tell that apart from no key.
            // A repeated key would quietly keep only the last one, which could swap posse for world.
            LoaderOptions options = new LoaderOptions();
            options.setAllowDuplicateKeys(false);
            raw = new Yaml(new SafeConstructor(options)).load(text);
            yaml.loadFromString(text);
        } catch (InvalidConfigurationException | RuntimeException e) {
            String detail = String.valueOf(e.getMessage());
            return doubt(detail.contains("duplicate key")
                    ? "config.yml has the same setting twice"
                    : "config.yml isn't valid YAML");
        }
        if (!(raw instanceof Map<?, ?> root)) return doubt("config.yml is empty or isn't a list of settings");

        List<String> strays = new ArrayList<>();
        List<String> unknown = new ArrayList<>();
        scan(root, "", Collections.newSetFromMap(new IdentityHashMap<>()), strays, unknown);
        DotRule rule = setting(yaml, root);

        List<String> notes = new ArrayList<>();
        if (rule.problem() != null) notes.add(rule.problem());
        if (!strays.isEmpty()) {
            notes.add("config.yml has " + String.join(", ", strays) + ", which looks like players.audience misspelled or"
                    + " in the wrong place, so player dots follow Posse. Remove it and set players.audience to world or posse.");
        }
        if (!unknown.isEmpty()) {
            notes.add("config.yml has settings under players that BlueMapMini doesn't know: " + String.join(", ", unknown)
                    + ". They do nothing. Check the spelling.");
        }
        Audience audience = strays.isEmpty() ? rule.audience() : Audience.POSSE;
        return new DotRule(audience, notes.isEmpty() ? null : String.join(" ", notes));
    }

    /** What players.audience itself says, before looking for stray or unknown keys. */
    private static DotRule setting(YamlConfiguration yaml, Map<?, ?> root) {
        if (yaml.contains(PATH)) {
            HudConfig.ShareAudience value = HudConfig.ShareAudience.of(String.valueOf(yaml.get(PATH)));
            if (value == HudConfig.ShareAudience.WORLD) return world();
            if (value == HudConfig.ShareAudience.POSSE) return new DotRule(Audience.POSSE, null);
            return doubt("players.audience isn't world or posse");
        }
        if (root.containsKey(PATH)) return doubt("players.audience has no value");
        if (!root.containsKey("players")) return world();
        if (!(root.get("players") instanceof Map<?, ?> players)) return doubt("The players section of config.yml has no settings in it");
        return players.containsKey("audience") ? doubt("players.audience has no value") : world();
    }

    /**
     * Walks every key in the file. {@code strays} collects keys that look like they were meant to be players.audience,
     * and {@code unknown} collects other keys under players that the plugin doesn't read.
     *
     * @param open the sections being walked, so a file that refers back to itself can't loop
     */
    private static void scan(Object node, String parent, Set<Object> open, List<String> strays, List<String> unknown) {
        if (!(node instanceof Map<?, ?>) && !(node instanceof List<?>)) return;
        if (!open.add(node)) return;
        if (node instanceof List<?> list) {
            for (Object item : list) scan(item, parent, open, strays, unknown);
        } else {
            for (Map.Entry<?, ?> entry : ((Map<?, ?>) node).entrySet()) {
                String key = String.valueOf(entry.getKey());
                String path = parent.isEmpty() ? key : parent + "." + key;
                if (!path.equals(PATH) && !path.equals(SHARE_PATH)) {
                    boolean underPlayers = path.startsWith(PLAYERS);
                    if (looksLikeAudience(key, underPlayers)) {
                        strays.add(path);
                    } else if (underPlayers && !path.substring(PLAYERS.length()).contains(".")
                            && !PLAYER_KEYS.contains(path.substring(PLAYERS.length()))) {
                        unknown.add(path);
                    }
                }
                scan(entry.getValue(), path, open, strays, unknown);
            }
        }
        open.remove(node);
    }

    /**
     * Whether a key reads as "audience": any capitals, with up to two letters wrong, missing, extra or swapped, on its
     * own or as one word of a longer name. Under players, a word that starts "aud" counts too.
     */
    private static boolean looksLikeAudience(String key, boolean underPlayers) {
        String lower = key.toLowerCase(Locale.ROOT);
        String joined = lower.replaceAll("[^a-z]", "");
        if (joined.contains("audien") || distance(joined, WORD) <= 2) return true;
        for (String word : lower.split("[^a-z]+")) {
            if (distance(word, WORD) <= 2 || underPlayers && word.startsWith("aud")) return true;
        }
        return false;
    }

    /** Edits needed to turn one word into the other, counting two swapped neighbors as one. */
    private static int distance(String a, String b) {
        int[][] d = new int[a.length() + 1][b.length() + 1];
        for (int i = 0; i <= a.length(); i++) d[i][0] = i;
        for (int j = 0; j <= b.length(); j++) d[0][j] = j;
        for (int i = 1; i <= a.length(); i++) {
            for (int j = 1; j <= b.length(); j++) {
                int change = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                d[i][j] = Math.min(d[i - 1][j - 1] + change, Math.min(d[i - 1][j], d[i][j - 1]) + 1);
                if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1)) {
                    d[i][j] = Math.min(d[i][j], d[i - 2][j - 2] + 1);
                }
            }
        }
        return d[a.length()][b.length()];
    }
}
