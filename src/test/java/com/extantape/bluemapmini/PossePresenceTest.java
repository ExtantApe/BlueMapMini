package com.extantape.bluemapmini;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static com.extantape.bluemapmini.PossePresence.Status.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * K998 review: a Posse jar that failed to load counts as installed, so player dots and shares fail closed. Only a
 * plugins folder with no Posse jar at all counts as no Posse.
 */
class PossePresenceTest {
    @TempDir
    Path plugins;

    private void jar(String file, String entry, String yaml) throws IOException {
        try (OutputStream out = Files.newOutputStream(plugins.resolve(file)); ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry(entry));
            zip.write(yaml.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
    }

    private PossePresence notLoaded() {
        return new PossePresence(() -> null, plugins);
    }

    @Test
    void noPosseJarAtAllIsNoPosse() throws IOException {
        jar("BlueMapMini-0.6.0.jar", "paper-plugin.yml", "name: BlueMapMini\n");
        Files.writeString(plugins.resolve("posse-notes.txt"), "not a jar");
        PossePresence posse = notLoaded();
        assertEquals(ABSENT, posse.status());
        assertFalse(posse.installed());
        assertNull(posse.problem());
    }

    @Test
    void aPosseJarThatDidNotLoadCountsAsInstalled() throws IOException {
        jar("Posse-0.12.0.jar", "paper-plugin.yml", "name: Posse\nversion: 0.12.0\n");
        PossePresence posse = notLoaded();
        assertEquals(NOT_LOADED, posse.status());
        assertTrue(posse.installed());
    }

    @Test
    void theConsoleLineNamesTheCauseAndNoPlayer() throws IOException {
        jar("Posse-0.12.0.jar", "paper-plugin.yml", "name: Posse\n");
        String line = notLoaded().problem();
        assertEquals("Player dots and coordinate sharing are off: Posse is in the plugins folder (Posse-0.12.0.jar) but"
                + " didn't load. The startup log above says why. Fix or remove Posse to turn them back on.", line);
        assertFalse(line.contains("\n"));
    }

    @Test
    void aJarIsKnownByItsPluginNameWhateverItsFileIsCalled() throws IOException {
        jar("friends.jar", "plugin.yml", "name: posse\n");
        assertEquals("friends.jar", PossePresence.findJar(plugins));
    }

    @Test
    void aBrokenJarNamedPosseCounts() throws IOException {
        Files.writeString(plugins.resolve("POSSE.jar"), "truncated download");
        assertEquals("POSSE.jar", PossePresence.findJar(plugins));
        assertEquals(NOT_LOADED, notLoaded().status());
    }

    @Test
    void aJarWithABrokenPluginFileNamedPosseCounts() throws IOException {
        jar("Posse-0.12.0.jar", "paper-plugin.yml", "name: [unclosed\n");
        assertEquals("Posse-0.12.0.jar", PossePresence.findJar(plugins));
    }

    @Test
    void aReadableJarForAnotherPluginDoesNotCount() throws IOException {
        jar("PosseExtras.jar", "paper-plugin.yml", "name: PosseExtras\n");
        assertNull(PossePresence.findJar(plugins));
    }

    @Test
    void aMissingFolderIsNoPosse() throws IOException {
        assertNull(PossePresence.findJar(plugins.resolve("nope")));
    }

    @Test
    void anUnreadablePluginsFolderCountsAsInstalled() throws IOException {
        Path locked = Files.createDirectory(plugins.resolve("locked"));
        try {
            org.junit.jupiter.api.Assumptions.assumeTrue(locked.toFile().setReadable(false) && !Files.isReadable(locked),
                    "folder permissions aren't enforced here");
            PossePresence posse = new PossePresence(() -> null, locked);
            assertEquals(NOT_LOADED, posse.status());
            assertTrue(posse.problem().contains(PossePresence.UNREADABLE));
        } finally {
            locked.toFile().setReadable(true);
        }
    }

    @Test
    void aLoadedPosseIsInstalledWhetherOrNotItRuns() {
        AtomicReference<Boolean> enabled = new AtomicReference<>(true);
        PossePresence posse = new PossePresence(enabled::get, plugins);
        assertEquals(ENABLED, posse.status());
        assertNull(posse.problem());
        enabled.set(false);
        assertEquals(NOT_ENABLED, posse.status());
        assertTrue(posse.installed());
        assertTrue(posse.problem().startsWith("Player dots and coordinate sharing are off: Posse is installed but isn't running."));
    }

    @Test
    void aLookupThatFailsCountsAsInstalled() {
        PossePresence posse = new PossePresence(() -> { throw new IllegalStateException("lookup broke"); }, plugins);
        assertTrue(posse.installed());
    }

    @Test
    void rescanSeesAJarAddedLater() throws IOException {
        PossePresence posse = notLoaded();
        assertFalse(posse.installed());
        jar("Posse.jar", "paper-plugin.yml", "name: Posse\n");
        posse.rescan();
        assertTrue(posse.installed());
    }
}
