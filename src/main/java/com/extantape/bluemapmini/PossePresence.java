package com.extantape.bluemapmini;

import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Whether Posse is installed, for the rules that follow Posse whenever it is (K998). A Posse jar that failed to load
 * counts as installed, so a broken Posse turns player dots and coordinate sharing off instead of opening them to
 * everyone. Only a plugins folder with no Posse jar in it at all counts as no Posse.
 */
public final class PossePresence {
    /** What can be said about Posse right now. */
    public enum Status {
        /** No Posse loaded and no Posse jar in the plugins folder. */
        ABSENT,
        /** A Posse jar is in the plugins folder, but Paper didn't load it. */
        NOT_LOADED,
        /** Posse is loaded but not enabled: it hasn't started yet, or it failed while starting. */
        NOT_ENABLED,
        /** Posse is loaded and enabled. */
        ENABLED
    }

    /** Names the stray jar when the plugins folder itself couldn't be read, which also counts as installed. */
    static final String UNREADABLE = "the plugins folder, which couldn't be read";

    private final Supplier<Boolean> enabled;
    private final Path pluginsFolder;
    private volatile String strayJar;

    /**
     * @param enabled       whether the loaded Posse is enabled, or null when no plugin called Posse is loaded
     * @param pluginsFolder the server's plugins folder, scanned once now and again on {@link #rescan()}
     */
    public PossePresence(Supplier<Boolean> enabled, Path pluginsFolder) {
        this.enabled = enabled;
        this.pluginsFolder = pluginsFolder;
        rescan();
    }

    /** Looks for a Posse jar in the plugins folder again. Jars only load at startup, so this is needed only on reload. */
    public void rescan() {
        try {
            strayJar = findJar(pluginsFolder);
        } catch (IOException | RuntimeException e) {
            strayJar = UNREADABLE;
        }
    }

    /** Where Posse stands. A lookup that fails counts as a loaded Posse that isn't enabled. */
    public Status status() {
        Boolean on;
        try {
            on = enabled.get();
        } catch (RuntimeException | LinkageError e) {
            return Status.NOT_ENABLED;
        }
        if (on != null) return on ? Status.ENABLED : Status.NOT_ENABLED;
        return strayJar != null ? Status.NOT_LOADED : Status.ABSENT;
    }

    /** Whether Posse is installed in any state, a jar that failed to load included. */
    public boolean installed() {
        return status() != Status.ABSENT;
    }

    /**
     * One console line saying why dots and sharing are off because of how Posse stands, or null when nothing is wrong
     * with it. Names a file at most, never a player.
     */
    public String problem() {
        return switch (status()) {
            case NOT_LOADED -> "Player dots and coordinate sharing are off: Posse is in the plugins folder (" + strayJar
                    + ") but didn't load. The startup log above says why. Fix or remove Posse to turn them back on.";
            case NOT_ENABLED -> "Player dots and coordinate sharing are off: Posse is installed but isn't running."
                    + " If it failed while starting, the startup log above says why.";
            case ABSENT, ENABLED -> null;
        };
    }

    /**
     * The first jar in the folder that is Posse, by file name, or null. A jar is Posse if its paper-plugin.yml or
     * plugin.yml is named Posse. A jar with no readable plugin file counts as Posse if its file name starts with
     * "posse", ignoring case, since a jar too broken to read is also a jar Paper couldn't load.
     */
    static String findJar(Path folder) throws IOException {
        if (folder == null || !Files.isDirectory(folder)) return null;
        List<Path> jars = new ArrayList<>();
        try (DirectoryStream<Path> files = Files.newDirectoryStream(folder)) {
            for (Path file : files) {
                String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
                if (name.endsWith(".jar") && Files.isRegularFile(file)) jars.add(file);
            }
        }
        jars.sort(null);
        for (Path jar : jars) {
            String file = jar.getFileName().toString();
            String plugin = pluginName(jar);
            if (plugin == null ? file.toLowerCase(Locale.ROOT).startsWith("posse") : plugin.equalsIgnoreCase("Posse")) {
                return file;
            }
        }
        return null;
    }

    /** The name in the jar's paper-plugin.yml, or else its plugin.yml, or null if neither can be read. */
    static String pluginName(Path jar) {
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            for (String entry : new String[] {"paper-plugin.yml", "plugin.yml"}) {
                ZipEntry found = zip.getEntry(entry);
                if (found == null) continue;
                try (InputStream in = zip.getInputStream(found)) {
                    Object root = new Yaml(new SafeConstructor(new LoaderOptions())).load(in);
                    if (root instanceof Map<?, ?> map && map.get("name") != null) return String.valueOf(map.get("name")).trim();
                } catch (RuntimeException e) {
                    // Unreadable plugin file: try the other one, then fall back to the file name.
                }
            }
        } catch (IOException | RuntimeException e) {
            // Not a readable jar.
        }
        return null;
    }
}
