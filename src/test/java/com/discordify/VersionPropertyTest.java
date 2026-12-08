package com.discordify;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;

class VersionPropertyTest {

    private static final String[] REQUIRED_KEYS = {
        "minecraft_version",
        "loom_plugin",
        "loom_version",
        "use_mappings",
        "java_release",
        "loader_version",
        "fabric_api_version",
        "minecraft_dependency",
        "jar_suffix"
    };

    @ParameterizedTest
    @ValueSource(strings = {"1.21.11", "26.3"})
    void testVersionProperties(String version) throws IOException {
        Path propertiesFile = Paths.get("versions", version + ".properties");
        assertTrue(Files.exists(propertiesFile), "Properties file not found: " + propertiesFile);

        Properties props = new Properties();
        try (var input = Files.newInputStream(propertiesFile)) {
            props.load(input);
        }

        for (String key : REQUIRED_KEYS) {
            String value = props.getProperty(key);
            assertNotNull(value, "Missing key: " + key + " in " + propertiesFile);
            assertFalse(value.isBlank(), "Blank value for key: " + key + " in " + propertiesFile);
        }

        assertEquals(REQUIRED_KEYS.length, props.size(), "Extra or missing keys in " + propertiesFile);
    }
}