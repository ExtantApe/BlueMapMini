package com.extantape.bluemapmini.config;

import com.extantape.bluemapmini.PossePresence;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static com.extantape.bluemapmini.config.DotRule.Audience.POSSE;
import static com.extantape.bluemapmini.config.DotRule.Audience.WORLD;
import static com.extantape.bluemapmini.PossePresence.Status.*;
import static org.junit.jupiter.api.Assertions.*;

/** players.audience. Only a plain world, or no setting in a readable file, leaves dots unfiltered. */
class DotRuleTest {
    private static DotRule of(String value) {
        return DotRule.parse("players:\n  radius: 512\n  audience: " + value + "\n");
    }

    @Test
    void worldAndPosseMeanWhatTheySay() {
        for (String value : new String[] {"world", "World", "\" WORLD \""}) {
            assertEquals(new DotRule(WORLD, null), of(value), value);
        }
        for (String value : new String[] {"posse", "POSSE", "\" posse \""}) {
            assertEquals(new DotRule(POSSE, null), of(value), value);
        }
    }

    @Test
    void anyOtherValueIsPosseAndSaysSo() {
        for (String value : new String[] {"posses", "off", "false", "true", "server", "world-group", "posse-world-group",
                "everyone", "\"\"", "7", "[world]", "[]", "{}"}) {
            DotRule rule = of(value);
            assertEquals(POSSE, rule.audience(), value);
            assertNotNull(rule.problem(), value);
        }
    }

    @Test
    void aKeyWithNoValueIsPosse() {
        for (String value : new String[] {"", "~", "null"}) {
            assertEquals(POSSE, of(value).audience(), "audience: " + value);
        }
        assertEquals(POSSE, DotRule.parse("players.audience:\n").audience());
    }

    @Test
    void aPlayersSectionThatIsNotASectionIsPosse() {
        assertEquals(POSSE, DotRule.parse("players: posse\n").audience());
        assertEquals(POSSE, DotRule.parse("players:\nmarkers:\n  enabled: true\n").audience());
    }

    @Test
    void aBrokenOrEmptyFileIsPosse() {
        for (String text : new String[] {"players:\n  audience: posse\n   radius: [\n", "players:\n\taudience: posse\n",
                "", "   \n", "# nothing but a comment\n", "just some words\n", "- a\n- list\n"}) {
            DotRule rule = DotRule.parse(text);
            assertEquals(POSSE, rule.audience(), text);
            assertNotNull(rule.problem(), text);
        }
    }

    @Test
    void aReadableFileWithoutTheSettingKeepsTheOldBehavior() {
        assertEquals(new DotRule(WORLD, null), DotRule.parse("players:\n  radius: 200\n"));
        assertEquals(new DotRule(WORLD, null), DotRule.parse("share:\n  audience: posse\n"));
    }

    /** The rule must be posse, with a warning that names the line to fix. */
    private static void assertStrays(String text, String named) {
        DotRule rule = DotRule.parse(text);
        assertEquals(POSSE, rule.audience(), text);
        assertNotNull(rule.problem(), text);
        assertTrue(rule.problem().contains(named), rule.problem());
    }

    @Test
    void aTopLevelAudienceIsPosse() {
        assertStrays("audience: posse\nplayers:\n  radius: 200\n", "audience");
        assertStrays("audience: world\n", "audience");
        assertStrays("audience:\n", "audience");
    }

    @Test
    void aTopLevelAudienceIsPosseEvenBesideAGoodSetting() {
        assertStrays("players:\n  audience: world\naudience: posse\n", "audience");
    }

    @Test
    void aMisspelledKeyThatLooksLikeAudienceIsPosse() {
        for (String key : new String[] {"audiance", "Audience", "AUDIENCE", "audence", "aduience", "audeince", "audienc",
                "audiences", "audi-ence", "audie_nce", "\"audience \"", "dot-audience", "audiance-mode"}) {
            assertStrays("players:\n  radius: 200\n  " + key + ": posse\n", "players." + key.replace("\"", "").trim());
        }
    }

    @Test
    void aLookalikeIsPosseWhateverItSaysAndBesideAGoodSetting() {
        assertStrays("players:\n  audiance: world\n", "players.audiance");
        assertStrays("players:\n  audience: world\n  Audience: posse\n", "players.Audience");
        assertStrays("players.audiance: posse\n", "players.audiance");
    }

    @Test
    void anAudienceInTheWrongSectionIsPosse() {
        assertStrays("player:\n  audience: posse\n", "player.audience");
        assertStrays("Players:\n  audience: posse\n", "Players.audience");
        assertStrays("markers:\n  enabled: true\n  audience: posse\n", "markers.audience");
        assertStrays("players:\n  radius: 200\nmap:\n  players:\n    audience: posse\n", "map.players.audience");
        assertStrays("players:\n  extra:\n    audience: posse\n", "players.extra.audience");
        assertStrays("player:\n  - audience: posse\n", "audience");
    }

    @Test
    void aRepeatedKeyIsPosse() {
        assertStrays("players:\n  audience: posse\n  radius: 200\n  audience: world\n", "twice");
        assertStrays("players:\n  audience: posse\nmarkers:\n  enabled: true\nplayers:\n  radius: 200\n", "twice");
    }

    @Test
    void ordinaryWordsElsewhereAreNotTakenForAudience() {
        assertEquals(new DotRule(WORLD, null), DotRule.parse("players:\n  radius: 200\n"
                + "worlds:\n  claude: Home\n  auden_isle: Isle\nsounds:\n  audio: true\n"));
    }

    @Test
    void anUnknownKeyUnderPlayersWarnsAndKeepsTheSetting() {
        DotRule world = DotRule.parse("players:\n  hide-vanised: false\n  visibility: posse\n");
        assertEquals(WORLD, world.audience());
        assertNotNull(world.problem());
        assertTrue(world.problem().contains("players.hide-vanised"), world.problem());
        assertTrue(world.problem().contains("players.visibility"), world.problem());

        DotRule posse = DotRule.parse("players:\n  audience: posse\n  radios: 5\n");
        assertEquals(POSSE, posse.audience());
        assertTrue(posse.problem().contains("players.radios"), posse.problem());

        DotRule bad = DotRule.parse("players:\n  audience: nobody\n  radios: 5\n");
        assertEquals(POSSE, bad.audience());
        assertTrue(bad.problem().contains("players.audience isn't world or posse"), bad.problem());
        assertTrue(bad.problem().contains("players.radios"), bad.problem());
    }

    @Test
    void everyRealPlayersSettingIsKnown() {
        assertEquals(new DotRule(WORLD, null), DotRule.parse("players:\n  audience: world\n  radius: 200\n"
                + "  hide-vanished: true\n  hide-spectators: true\n  hide-invisible: true\n  hide-bluemap-hidden: true\n"
                + "  edge-arrows: false\n"));
    }

    @Test
    void aMissingOrUnreadableFileIsPosse(@TempDir Path dir) throws IOException {
        assertEquals(POSSE, DotRule.read(dir.resolve("config.yml")).audience());
        assertEquals(POSSE, DotRule.read(dir).audience(), "a folder where the file should be");
        Path notText = Files.write(dir.resolve("bytes.yml"), new byte[] {(byte) 0xC3, (byte) 0x28});
        assertEquals(POSSE, DotRule.read(notText).audience(), "bytes that aren't UTF-8");
    }

    @Test
    void theShippedConfigSaysWorld() throws IOException {
        try (InputStream in = getClass().getResourceAsStream("/config.yml")) {
            String text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            assertTrue(text.contains("\n  audience: world\n"), "the key is in the file, so an owner can find it");
            assertEquals(new DotRule(WORLD, null), DotRule.parse(text));
            assertEquals(POSSE, DotRule.parse(text.replace("\n  audience: world\n", "\n  audience: posse\n")).audience());
        }
    }

    // ---- K998: with Posse installed, dots follow Posse whatever the file says ----

    @Test
    void theEffectiveModeTable() {
        // file says, Posse installed, effective
        Object[][] table = {
                {WORLD, false, WORLD},
                {POSSE, false, POSSE},
                {WORLD, true, POSSE},
                {POSSE, true, POSSE},
        };
        for (Object[] row : table) {
            assertEquals(row[2], DotRule.effective((DotRule.Audience) row[0], (boolean) row[1]),
                    row[0] + " with Posse installed " + row[1]);
        }
    }

    @Test
    void aMissingOrBadSettingWithPosseInstalledIsPosse() {
        for (String text : new String[] {"", "players:\n  radius: 64\n", "players:\n  audience: everyone\n",
                "players:\n  audience: world\n"}) {
            assertEquals(POSSE, DotRule.effective(DotRule.parse(text).audience(), true), text);
        }
    }

    @Test
    void theStartupLineNamesTheModeAndWhy() {
        assertEquals("Player dots: everyone nearby in the same world (Posse isn't installed, and players.audience is"
                + " world or not set).", DotRule.startupLine(WORLD, ABSENT, null));
        assertEquals("Player dots: only players who share a Posse circle (Posse is installed, so dots follow Posse"
                + " whatever players.audience says).", DotRule.startupLine(WORLD, ENABLED, true));
        assertEquals("Player dots: only players who share a Posse circle (Posse is installed and players.audience"
                + " follows Posse). Posse has no circles set up, or is paused, so nobody gets a dot. Players with posse.bypass"
                + " still see whoever Posse allows.",
                DotRule.startupLine(POSSE, ENABLED, false));
        assertTrue(DotRule.startupLine(POSSE, ABSENT, null).contains("Posse isn't installed, so nobody gets a dot"));
    }

    @Test
    void theStartupLineSaysWhatIsWrongWithPosse() {
        // K998 review: a Posse jar that didn't load still means posse mode, and the line says why nobody gets a dot.
        String failed = DotRule.startupLine(WORLD, NOT_LOADED, null);
        assertTrue(failed.startsWith("Player dots: only players who share a Posse circle"), failed);
        assertTrue(failed.endsWith(" Posse didn't load, so nobody gets a dot until it does."), failed);
        assertTrue(DotRule.startupLine(POSSE, NOT_ENABLED, null)
                .endsWith(" Posse isn't running yet, so nobody gets a dot until it starts."));
        assertTrue(DotRule.startupLine(POSSE, ENABLED, null)
                .endsWith(" Posse isn't answering, or is older than 0.12.0, so nobody gets a dot."));
    }

    @Test
    void theStartupLineNamesNoPlayer() {
        for (DotRule.Audience file : DotRule.Audience.values()) {
            for (PossePresence.Status posse : PossePresence.Status.values()) {
                for (Boolean setUp : new Boolean[] {true, false, null}) {
                    String line = DotRule.startupLine(file, posse, setUp);
                    assertFalse(line.isBlank());
                    assertFalse(line.contains("\n"), "one line");
                    // Built only from fixed wording: nothing in it can be a player's name or a UUID.
                    assertFalse(line.matches(".*[0-9a-f]{8}-[0-9a-f]{4}.*"), line);
                }
            }
        }
    }
}
