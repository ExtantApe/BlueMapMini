package com.extantape.bluemapmini.config;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

/**
 * players.audience: who may be a dot on the map. It's read from the server's own config.yml, apart from the rest of
 * the settings, because Bukkit answers a broken file with the built-in defaults, and the default here is the open one.
 * <p>
 * A readable file without the setting means {@code world}, as before the setting existed. A plain {@code world} or
 * {@code posse} means what it says. Every other case means {@code posse}.
 *
 * @param audience who may be a dot
 * @param problem  what to tell the log when the rule is {@code posse} because something was wrong, or null
 */
public record DotRule(Audience audience, String problem) {
    public enum Audience {
        /** Anyone nearby in the viewer's world, subject to the other players settings. */
        WORLD,
        /** Only players Posse's circles-only check allows. Nobody while Posse is missing, too old, paused or failing. */
        POSSE
    }

    private static final String PATH = "players.audience";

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
            yaml.loadFromString(text);
            // Bukkit drops a key with no value, so the raw document is needed to tell that apart from no key.
            raw = new Yaml(new SafeConstructor(new LoaderOptions())).load(text);
        } catch (InvalidConfigurationException | RuntimeException e) {
            return doubt("config.yml isn't valid YAML");
        }
        if (!(raw instanceof Map<?, ?> root)) return doubt("config.yml is empty or isn't a list of settings");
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
}
