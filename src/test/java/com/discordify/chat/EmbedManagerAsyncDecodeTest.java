package com.discordify.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class EmbedManagerAsyncDecodeTest {
    private static final Path SOURCE =
            Path.of("src", "main", "java", "com", "discordify", "chat", "EmbedManager.java");

    @Test
    void renderPathNeverDecodesSynchronously() throws IOException {
        String src = Files.readString(SOURCE, StandardCharsets.UTF_8);
        assertFalse(src.contains("GifDecoder.decode("), "synchronous GIF decode on the render path");
        assertFalse(src.contains("GifDecoder.decodeStatic("), "synchronous static decode on the render path");
        assertTrue(src.contains("decodeAsync("), "decode must be dispatched off-thread");
        assertTrue(src.indexOf("new GifPlayer(") > src.indexOf("Minecraft.getInstance().execute"),
                "GifPlayer must be built inside the render-thread execute");
        assertTrue(src.contains("byte[] bytes"), "downloaded bytes must be kept for lazy decode");
        int start = src.indexOf("public void onMessage");
        int end = src.indexOf("static int capLinks");
        assertFalse(src.substring(start, end).contains("decodeAsync("),
                "onMessage must not decode every downloaded resource");
        int prepare = src.indexOf("public void prepare(");
        assertTrue(src.substring(prepare, src.indexOf("public void draw(")).contains("ensureDecoding("),
                "decode must be triggered from prepare() only");
    }

    // ponytail: source guard — the async branch needs a live CompletableFuture, so assert the order textually.
    static boolean queueHideAfterResolvedBytes(String src) {
        int resolved = src.indexOf("resolved != null && resolved.bytes() != null");
        int hide = src.indexOf("queueHide(");
        return resolved >= 0 && hide >= 0 && resolved < hide;
    }

    @Test
    void queueHideOnlyAfterResolvedBytes() throws IOException {
        String src = Files.readString(SOURCE, StandardCharsets.UTF_8);
        assertTrue(queueHideAfterResolvedBytes(src));
        assertFalse(queueHideAfterResolvedBytes(
                src.replace("resolved != null && resolved.bytes() != null", "")));
    }

    // ponytail: source guards — onMessage/ensureDecoding need Minecraft bootstrap, so pin the
    // hide wiring textually; a vacuous "no hide on failure" must not pass before Task 4 lands.
    static int queueHideCount(String src, int from, int to) {
        int count = 0;
        for (int at = src.indexOf("queueHide(", from); at >= 0 && at < to;
             at = src.indexOf("queueHide(", at + 1)) {
            count++;
        }
        return count;
    }

    static int prepareDrawSiteHideIndex(String src) {
        int prepare = src.indexOf("public void prepare");
        int draw = src.indexOf("public void draw", prepare);
        int drawAdd = src.indexOf("pendingDraws.add(", prepare);
        if (prepare < 0 || draw < 0 || drawAdd < 0 || drawAdd >= draw) return -1;
        // Find the queueHide call that is AFTER pendingDraws.add and BEFORE draw()
        int hide = src.indexOf("queueHide(", drawAdd);
        if (hide < 0 || hide >= draw) return -1;
        int callEnd = src.indexOf(");", hide);
        if (callEnd < 0 || callEnd >= draw) return -1;
        // Must pass originalUrl (not a field access like embed.originalUrl inside ensureDecoding)
        String call = src.substring(hide, callEnd);
        return call.contains("originalUrl") ? hide : -1;
    }

    static boolean idempotentHideFlagWired(String src) {
        // Look for a per-embed boolean flag that guards the hide in prepare()
        // Pattern: embed.hideQueued or embed.hideSent or similar, checked before queueHide
        int prepare = src.indexOf("public void prepare");
        int draw = src.indexOf("public void draw", prepare);
        int drawAdd = src.indexOf("pendingDraws.add(", prepare);
        if (prepare < 0 || draw < 0 || drawAdd < 0 || drawAdd >= draw) return false;
        // Check there's a guard like "if (!embed.hideQueued)" before the queueHide in prepare
        int hide = src.indexOf("queueHide(", drawAdd);
        if (hide < 0 || hide >= draw) return false;
        int guard = src.lastIndexOf("hideQueued", hide);
        if (guard < 0 || guard < drawAdd) return false;
        // Should also set the flag after queueHide
        int setFlag = src.indexOf("hideQueued = true", hide);
        return setFlag >= 0 && setFlag < draw;
    }

    @Test
    void queueHideForGifOnlyAfterDecodeSuccess() throws IOException {
        String src = Files.readString(SOURCE, StandardCharsets.UTF_8);
        int onMessage = src.indexOf("public void onMessage");
        int onMessageEnd = src.indexOf("public void queueHide", onMessage);
        int decode = src.indexOf("private void ensureDecoding");
        int decodeEnd = src.indexOf("public void prepare", decode);

        // bytes resolving is not enough for non-PAGE media: onMessage may only hide the klipy PAGE
        int resolved = src.indexOf("resolved != null && resolved.bytes() != null", onMessage);
        int pageGuard = src.indexOf("match.kind() == ResourceKind.PAGE", resolved);
        int earlyHide = src.indexOf("queueHide(", resolved);
        assertTrue(pageGuard >= 0 && earlyHide > pageGuard && earlyHide < onMessageEnd,
                "onMessage must only queue the klipy PAGE hide");

        // ZERO queueHide calls inside ensureDecoding
        assertEquals(0, queueHideCount(src, decode, decodeEnd),
                "ensureDecoding must not call queueHide; hide moves to prepare() after Draw");

        // Exactly ONE queueHide call in prepare() AFTER pendingDraws.add, with originalUrl
        assertTrue(prepareDrawSiteHideIndex(src) >= 0,
                "Exactly one hide must be queued in prepare() after Draw creation, passing originalUrl");

        // Idempotent per-embed hide flag guards the hide in prepare()
        assertTrue(idempotentHideFlagWired(src),
                "prepare() must guard hide with an idempotent per-embed flag (e.g., embed.hideQueued)");

        // Guard must NOT exclude PAGE: Tenor PAGE queues hide at Draw site too, not in onMessage
        int prepare = src.indexOf("public void prepare(");
        int prepareEnd = src.indexOf("public void draw(", prepare);
        int hideCall = src.indexOf("queueHide(", prepare);
        assertTrue(hideCall >= 0 && hideCall < prepareEnd,
                "prepare() must queue hide at Draw site");
        assertFalse(src.substring(prepare, hideCall).contains("originalKind != ResourceKind.PAGE"),
                "prepare hide guard must not exclude PAGE kind");
    }

    @Test
    void nonKlipyPageQueuesHideAtDrawNotBeforeDecode() throws IOException {
        String src = Files.readString(SOURCE, StandardCharsets.UTF_8);
        int onMessage = src.indexOf("public void onMessage");
        int onMessageEnd = src.indexOf("public void queueHide", onMessage);
        int resolved = src.indexOf("resolved != null && resolved.bytes() != null", onMessage);
        int klipyGuard = src.indexOf("ResourceDetector.klipySlug", resolved);
        int earlyHide = src.indexOf("queueHide(", resolved);

        // klipy PAGE hides early in onMessage, but only under klipySlug guard
        assertTrue(klipyGuard >= 0 && earlyHide > klipyGuard && earlyHide < onMessageEnd,
                "klipy PAGE early hide must be guarded by klipySlug");
        // prepare() always has exactly one Draw-site hide
        int prepare = src.indexOf("public void prepare(");
        int prepareEnd = src.indexOf("public void draw(", prepare);
        int hideCall = src.indexOf("queueHide(", prepare);
        assertTrue(hideCall >= 0 && hideCall < prepareEnd,
                "prepare() must queue hide at Draw site for every embed");
    }

    @Test
    void klipyPageSetsHideQueuedWhenEarlyHideQueued() throws IOException {
        String src = Files.readString(SOURCE, StandardCharsets.UTF_8);
        int onMessage = src.indexOf("public void onMessage");
        int onMessageEnd = src.indexOf("public void queueHide", onMessage);
        int earlyHide = src.indexOf("queueHide(", onMessage);
        int afterHide = src.indexOf("embed.hideQueued = true;", earlyHide);
        assertTrue(afterHide > earlyHide && afterHide < onMessageEnd,
                "onMessage must set embed.hideQueued = true right after the klipy PAGE early queueHide");
    }

    @Test
    void gifFailureLeavesUrlVisible() throws IOException {
        String src = Files.readString(SOURCE, StandardCharsets.UTF_8);
        int decode = src.indexOf("private void ensureDecoding");
        int decodeEnd = src.indexOf("public void prepare", decode);
        int failure = src.indexOf("if (error != null", decode);
        int player = src.indexOf("new GifPlayer(", decode);
        int exceptionally = src.indexOf(".exceptionally(", src.indexOf("public void onMessage"));
        int exceptionallyEnd = src.indexOf("public void queueHide", exceptionally);
        int prepare = src.indexOf("public void prepare(");
        int prepareEnd = src.indexOf("public void draw(", prepare);

        // download failure and decode failure emit no hide at all
        assertEquals(0, queueHideCount(src, exceptionally, exceptionallyEnd));
        assertTrue(failure >= 0 && player > failure);
        assertEquals(0, queueHideCount(src, failure, player));

        // ZERO queueHide calls inside ensureDecoding (failure or success)
        assertEquals(0, queueHideCount(src, decode, decodeEnd),
                "ensureDecoding must not call queueHide; hide only at Draw site in prepare()");

        // exactly ONE queueHide in prepare() at Draw creation, guarded by idempotent flag
        assertTrue(prepareDrawSiteHideIndex(src) >= 0,
                "prepare must call queueHide exactly once at Draw site, passing originalUrl");

        // verify the hide passes originalUrl and is guarded by idempotent flag
        assertTrue(idempotentHideFlagWired(src),
                "idempotent per-embed hide flag required in prepare()");
    }
}
