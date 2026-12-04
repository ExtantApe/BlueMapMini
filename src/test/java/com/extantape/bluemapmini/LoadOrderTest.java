package com.extantape.bluemapmini;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.File;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * Posse loads after BlueMapMini, so it can see the share event class, and its own file says so. If BlueMapMini
 * asked to load after Posse (a {@code BEFORE} entry here), Paper would find a loop and refuse the order (caught in a
 * server rehearsal, 2026-11-25). Since 2026-12-04 BlueMapMini declares the same order from its side, so the order is
 * fixed and each optional plugin is accounted for.
 */
class LoadOrderTest {
    private static ConfigurationSection dependency(String name) {
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(new File("src/main/resources/paper-plugin.yml"));
        ConfigurationSection section = yml.getConfigurationSection("dependencies.server." + name);
        assertNotNull(section, name + " is declared");
        return section;
    }

    @Test
    void posseIsOptionalAndLoadsAfterBlueMapMiniSoThereIsNoLoop() {
        ConfigurationSection posse = dependency("Posse");
        assertEquals("AFTER", posse.getString("load"), "BEFORE makes a load-order loop with Posse");
        assertEquals(false, posse.getBoolean("required", true));
        assertEquals(false, posse.getBoolean("join-classpath", true), "Posse is reached through its own class loader");
    }

    @Test
    void blueMapIsRequiredAndFloodgateIsOptional() {
        assertEquals(true, dependency("BlueMap").getBoolean("required", false));
        assertEquals("BEFORE", dependency("BlueMap").getString("load"));
        assertEquals(false, dependency("floodgate").getBoolean("required", true));
        assertEquals(true, dependency("floodgate").getBoolean("join-classpath", false), "Floodgate is reached by class name");
    }
}
