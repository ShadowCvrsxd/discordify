package com.discordify;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class ResourceContractTest {
    private static String activeMcVersion() {
        return System.getProperty("discordify.mc", "1.21.11");
    }
    private static boolean isV26() {
        return "26.3".equals(activeMcVersion());
    }

    private static final List<String> FORBIDDEN = List.of(
            "HudRenderCallback", "GuiGraphicsExtractor", "ResourceLocation");
    private static final List<String> FORBIDDEN_UNFURL = List.of(
            "PageUnfurl", "isHtml", "og:image", "thumbnailUrl", "Jsoup");

    @Test
    void fabricModDeclaresClientModWithMixinConfig() throws IOException {
        String json = TestSupport.resource("/fabric.mod.json");
        assertEquals("discordify", TestSupport.string(json, "id"));
        assertEquals("client", TestSupport.string(json, "environment"));
        assertTrue(TestSupport.strings(json, "client").contains("com.discordify.DiscordifyMod"),
                "missing client entrypoint");
        assertEquals("discordify.mixins.json", TestSupport.string(json, "config"),
                "missing mixin config entry");
    }

    @Test
    void mixinConfigDeclaresRequiredJava21ChatMixins() throws IOException {
        String json = TestSupport.resource("/discordify.mixins.json");
        assertTrue(TestSupport.bool(json, "required"));
        String expectedCompat = isV26() ? "JAVA_25" : "JAVA_21";
        assertEquals(expectedCompat, TestSupport.string(json, "compatibilityLevel"),
                "compatibilityLevel should be " + expectedCompat + " for " + activeMcVersion());
        List<String> client = TestSupport.strings(json, "client");
        assertTrue(client.contains("ChatComponentMixin"), "missing ChatComponentMixin");
        assertTrue(client.contains("ChatLineMixin"), "missing ChatLineMixin");
    }

    @Test
    void sourceDoesNotReferenceForbiddenRenderingHooks() throws IOException {
        Path root = Path.of("src", "main", "java");
        assertTrue(Files.isDirectory(root), "missing source root: " + root.toAbsolutePath());
        List<String> violations = new ArrayList<>();
        List<String> forbidden = new ArrayList<>(FORBIDDEN);
        if (isV26()) {
            // On 26.3, GuiGraphicsExtractor and ResourceLocation are allowed
            forbidden.remove("GuiGraphicsExtractor");
            forbidden.remove("ResourceLocation");
        }
        // HudRenderCallback is always forbidden
        try (Stream<Path> paths = Files.walk(root)) {
            for (Path file : paths.filter(p -> p.toString().endsWith(".java")).toList()) {
                String text = Files.readString(file, StandardCharsets.UTF_8);
                for (String token : forbidden) {
                    if (text.contains(token)) violations.add(file + " contains " + token);
                }
            }
        }
        assertTrue(violations.isEmpty(), String.join("\n", violations));
    }

    @Test
    void noHtmlUnfurlPathInMainSources() throws IOException {
        Path root = Path.of("src", "main", "java");
        assertTrue(Files.isDirectory(root), "missing source root: " + root.toAbsolutePath());
        List<String> violations = new ArrayList<>();
        try (Stream<Path> paths = Files.walk(root)) {
            for (Path file : paths.filter(p -> p.toString().endsWith(".java")).toList()) {
                String text = Files.readString(file, StandardCharsets.UTF_8);
                for (String token : FORBIDDEN_UNFURL) {
                    if (text.contains(token)) violations.add(file + " contains " + token);
                }
            }
        }
        assertTrue(violations.isEmpty(), String.join("\n", violations));
    }
}
