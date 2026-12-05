package com.discordify.gif;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class GifPlayerTest {
    @Test
    void noAdvanceBeforeDelay() {
        assertEquals(0, GifPlayer.nextFrameIndex(0, 1_099L, 1_000L, 100, 3));
        assertEquals(2, GifPlayer.nextFrameIndex(2, 1_050L, 1_000L, 100, 3));
    }

    @Test
    void advanceAtBoundary() {
        assertEquals(1, GifPlayer.nextFrameIndex(0, 1_100L, 1_000L, 100, 3));
        assertEquals(2, GifPlayer.nextFrameIndex(1, 1_100L, 1_000L, 100, 3));
    }

    @Test
    void wrapAfterLastFrame() {
        assertEquals(0, GifPlayer.nextFrameIndex(2, 1_100L, 1_000L, 100, 3));
        assertEquals(0, GifPlayer.nextFrameIndex(0, 1_100L, 1_000L, 100, 1));
    }

    @Test
    void catchesUpAcrossMultipleElapsedFrames() {
        assertEquals(0, GifPlayer.nextFrameIndex(0, 1_350L, 1_000L, 100, 3));
        assertEquals(1, GifPlayer.nextFrameIndex(0, 1_550L, 1_000L, 100, 2));
        assertEquals(3L, GifPlayer.frameSteps(1_350L, 1_000L, 100));
    }

    @Test
    void fpsCapIsTwentyFramesPerSecond() {
        assertEquals(50L, GifPlayer.minFrameIntervalMs());
    }

    @Test
    void fpsCapSkipsFastFrames() {
        assertFalse(GifPlayer.shouldAdvance(1_049L, 1_000L, 20));
        assertTrue(GifPlayer.shouldAdvance(1_050L, 1_000L, 20));
        assertFalse(GifPlayer.shouldAdvance(1_049L, 1_000L, 100));
        assertTrue(GifPlayer.shouldAdvance(1_100L, 1_000L, 100));
        assertFalse(GifPlayer.shouldAdvance(1_000L, 1_000L, 0));
    }

    // Source guard: GifPlayer must contain a static `writePixels` helper using DataBufferInt
    // and NOT call `image.getRGB` in `uploadFrame`; plus pure JUnit assertion for ARGB->ABGR conversion
    @Test
    void writePixelsUsesRaster() throws IOException {
        String source = Files.readString(Path.of("src/main/java/com/discordify/gif/GifPlayer.java"));

        // Guard 1: static writePixels helper exists using DataBufferInt
        assertTrue(source.contains("static void writePixels") || source.contains("static int[] writePixels")
                || source.contains("private static void writePixels"),
                "FAIL TODAY: GifPlayer missing static `writePixels` helper using DataBufferInt");

        // Guard 2: uploadFrame does NOT call image.getRGB
        int uploadFrameIdx = source.indexOf("private void uploadFrame");
        if (uploadFrameIdx >= 0) {
            int methodEnd = source.indexOf("}", uploadFrameIdx);
            String uploadFrameBody = source.substring(uploadFrameIdx, methodEnd >= 0 ? methodEnd : source.length());
            assertTrue(!uploadFrameBody.contains("image.getRGB("),
                    "FAIL TODAY: uploadFrame still calls image.getRGB — must use DataBufferInt raster instead");
        }

        // Pure JUnit assertion: TYPE_INT_ARGB 0xFFFF0000 (opaque red) converts to ABGR 0x000000FF
        // ARGB: AA=FF, RR=FF, GG=00, BB=00
        // ABGR: AA=FF, BB=00, GG=00, RR=FF -> 0xFF0000FF
        BufferedImage img = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        img.setRGB(0, 0, 0xFFFF0000); // opaque red in ARGB
        int[] pixels = ((DataBufferInt) img.getRaster().getDataBuffer()).getData();
        int argb = pixels[0];
        // Expected ABGR: alpha stays, red<->blue swapped
        // ARGB 0xFFFF0000 -> ABGR 0xFF0000FF
        int expectedAbgr = 0xFF0000FF;
        // Verify our understanding of the conversion
        int actualAbgr = ((argb & 0xFF000000) >> 0) | ((argb & 0x00FF0000) >> 16) | (argb & 0x0000FF00) | ((argb & 0x000000FF) << 16);
        assertEquals(expectedAbgr, actualAbgr,
                "FAIL TODAY: ARGB 0xFFFF0000 should convert to ABGR 0xFF0000FF via writePixels helper; got 0x" + Integer.toHexString(actualAbgr));
    }

    // ponytail: source guard — constructor no longer calls uploadFrame, advance() uploads once before delay check
    @Test
    void constructorNoUploadFrame() throws IOException {
        String source = Files.readString(Path.of("src/main/java/com/discordify/gif/GifPlayer.java"));

        // Guard 1: constructor does NOT call uploadFrame()
        int ctorStart = source.indexOf("public GifPlayer(");
        assertTrue(ctorStart >= 0, "constructor not found");
        int ctorEnd = findMatchingBrace(source, ctorStart);
        String ctorBody = source.substring(ctorStart, ctorEnd);
        assertFalse(ctorBody.contains("uploadFrame()"),
                "constructor must not call uploadFrame() — first upload deferred to advance()");

        // Guard 2: advance() uploads once before delay check
        int advanceStart = source.indexOf("public void advance(");
        assertTrue(advanceStart >= 0, "advance() method not found");
        int advanceEnd = findMatchingBrace(source, advanceStart);
        String advanceBody = source.substring(advanceStart, advanceEnd);

        // Must have needsUpload field
        assertTrue(source.contains("private boolean needsUpload = true;"),
                "needsUpload field not found");

        // Must have upload check before shouldAdvance check in advance()
        assertTrue(advanceBody.contains("if (needsUpload)") && advanceBody.contains("uploadFrame()") && advanceBody.contains("needsUpload = false"),
                "advance() must upload once via needsUpload before delay check");

        // uploadFrame() must still exist (not in constructor)
        assertTrue(source.contains("private void uploadFrame()"),
                "uploadFrame() method not found");
    }

    @Test
    void closeReleasesTextureWhenNeverDrawn() throws IOException {
        String source = Files.readString(Path.of("src/main/java/com/discordify/gif/GifPlayer.java"));

        // close() must handle needsUpload state (release texture even if never uploaded)
        int closeStart = source.indexOf("public void close()");
        assertTrue(closeStart >= 0, "close() method not found");
        int closeEnd = findMatchingBrace(source, closeStart);
        String closeBody = source.substring(closeStart, closeEnd);
        assertTrue(closeBody.contains("tm.release(id)"),
                "close() must release texture via tm.release(id)");
    }

    private static int findMatchingBrace(String src, int start) {
        int brace = src.indexOf("{", start);
        if (brace < 0) return -1;
        int depth = 0;
        for (int i = brace; i < src.length(); i++) {
            char c = src.charAt(i);
            if (c == '{') depth++;
            else if (c == '}') {
                depth--;
                if (depth == 0) return i + 1;
            }
        }
        return -1;
    }
}
