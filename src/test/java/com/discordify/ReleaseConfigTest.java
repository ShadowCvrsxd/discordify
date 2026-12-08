package com.discordify;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

class ReleaseConfigTest {
    private static final String EXPECTED_VERSION = "0.1.0-alpha.3";

    @Test
    void workflowPublishesVersionedJarToGithubReleases() throws IOException {
        String yaml = Files.readString(Path.of(".github", "workflows", "build.yml"), StandardCharsets.UTF_8);
        String build = Files.readString(Path.of("build.gradle"), StandardCharsets.UTF_8);
        Matcher version = Pattern.compile("version\\s*=\\s*\"([^\"]+)\"").matcher(build);
        assertTrue(version.find(), "missing version in build.gradle");
        String v = version.group(1);

        assertTrue(yaml.contains("./gradlew build"), "build must run before release");
        assertTrue(yaml.contains("actions/upload-artifact@v4"), "artifact upload must be kept");
        assertTrue(yaml.contains("softprops/action-gh-release@v2"));
        assertTrue(yaml.contains("secrets.GITHUB_TOKEN"));
        assertTrue(yaml.contains("generate_release_notes: true"));
        assertTrue(yaml.contains("files: build/libs/discordify-${{ steps.extract_version.outputs.VERSION }}.jar"));
        assertTrue(yaml.contains("tag_name: ${{ github.ref_name }}"));
        assertTrue(yaml.contains("Extract version from tag"), "release must be tag-only");
        assertTrue(yaml.contains("steps.extract_version.outputs.VERSION"), "must extract version from tag");
        assertTrue(yaml.contains("contents: write"), "release needs write permission");
    }

    @Test
    void fabricModVersionMatchesGradleVersion() throws IOException {
        String build = Files.readString(Path.of("build.gradle"), StandardCharsets.UTF_8);
        String modJson = Files.readString(Path.of("src", "main", "resources", "fabric.mod.json"), StandardCharsets.UTF_8);

        Matcher gradleVersion = Pattern.compile("version\\s*=\\s*\"([^\"]+)\"").matcher(build);
        assertTrue(gradleVersion.find(), "missing version in build.gradle");
        Matcher modVersion = Pattern.compile("\"version\"\\s*:\\s*\"([^\"]+)\"").matcher(modJson);
        assertTrue(modVersion.find(), "missing version in fabric.mod.json");

        assertEquals(EXPECTED_VERSION, gradleVersion.group(1), "build.gradle must carry " + EXPECTED_VERSION);
        assertEquals(EXPECTED_VERSION, modVersion.group(1), "fabric.mod.json must match build.gradle");
    }

    @Test
    void readmeDocumentsCurrentVersion() throws IOException {
        String readme = Files.readString(Path.of("README.md"), StandardCharsets.UTF_8);

        // README wraps the version in backticks; tolerate both with and without them.
        assertTrue(Pattern.compile("Current alpha: `?" + Pattern.quote(EXPECTED_VERSION) + "`?").matcher(readme).find(),
                "README must document " + EXPECTED_VERSION + " as the current alpha");
        assertTrue(readme.contains("discordify-" + EXPECTED_VERSION + ".jar"),
                "README must point at the " + EXPECTED_VERSION + " jar");
    }
}
