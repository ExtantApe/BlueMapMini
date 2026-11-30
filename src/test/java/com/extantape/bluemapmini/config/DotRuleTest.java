package com.extantape.bluemapmini.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static com.extantape.bluemapmini.config.DotRule.Audience.POSSE;
import static com.extantape.bluemapmini.config.DotRule.Audience.WORLD;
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
}
