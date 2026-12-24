package com.discordify.gif;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.discordify.chat.ResourceKind;
import com.discordify.chat.ResourceMatch;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import org.junit.jupiter.api.Test;

class ResourceDownloaderTest {
    private static final String DISCORD_CDN =
            "https://cdn.discordapp.com/attachments/1228641110612643844/1490366458872729710/"
            + "263187a6b0342d81fc96557d1cc053b3.gif?ex=6b00616d&is=6aff0fed&"
            + "hm=2bd4da18ed7a1e73cd26bc29deb4d693361832d6b6dd92c770b09240f5cc5f7a&";
    private static final byte[] GIF8 = "GIF89a".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] PNG = new byte[]{(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10};
    private static final byte[] JPEG = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0};
    private static final byte[] WEBP = "RIFF0000WEBPVP8 ".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] HTML = "<!doctype html><html><body>not an image</body></html>"
            .getBytes(StandardCharsets.UTF_8);

    @Test
    void discordSignedParamsSurviveCacheKey() throws IOException {
        String query = "ex=6b00616d&is=6aff0fed&"
                + "hm=2bd4da18ed7a1e73cd26bc29deb4d693361832d6b6dd92c770b09240f5cc5f7a&";
        assertEquals(DISCORD_CDN, ResourceDownloader.normalizeUrl(DISCORD_CDN + "#frag"));
        assertTrue(ResourceDownloader.parseUrl(DISCORD_CDN).target().endsWith("?" + query));
        assertEquals(ResourceDownloader.cacheKey(DISCORD_CDN), ResourceDownloader.cacheKey(DISCORD_CDN + "#frag"));
        assertNotEquals(ResourceDownloader.cacheKey(DISCORD_CDN),
                ResourceDownloader.cacheKey(DISCORD_CDN.substring(0, DISCORD_CDN.indexOf('?'))));
    }

    @Test
    void extensionlessGifUrlKeepsItsQueryForFetch() throws IOException {
        String url = "https://cdn.discordapp.com/attachments/1228641110612643844/1490366458872729710/"
                + "263187a6b0342d81fc96557d1cc053b3?ex=1&is=2&hm=3";
        assertEquals(url, ResourceDownloader.normalizeUrl(url));
        assertTrue(ResourceDownloader.parseUrl(url).target().endsWith("?ex=1&is=2&hm=3"));
        assertTrue(ResourceDownloader.cachePath(Path.of("game"), url).toString().endsWith(".gif"));
    }

    @Test
    void fragmentIsStrippedButQueryIsKept() {
        String base = "https://media.giphy.com/media/abc123/giphy.gif";
        String signed = base + "?foo=1&bar=2&";
        assertEquals(signed, ResourceDownloader.normalizeUrl(signed + "#section"));
        assertEquals(ResourceDownloader.cacheKey(signed), ResourceDownloader.cacheKey(signed + "#section"));
        assertNotEquals(ResourceDownloader.cacheKey(base), ResourceDownloader.cacheKey(signed));
        assertTrue(ResourceDownloader.cachePath(Path.of("game"), base).toString().endsWith(".gif"));
        assertTrue(ResourceDownloader.cachePath(Path.of("game"), base, "png").toString().endsWith(".png"));
    }

    @Test
    void rejectsHtmlBytesDespiteGifExtension() {
        IOException error = assertThrows(IOException.class,
                () -> ResourceDownloader.readBounded(new ByteArrayInputStream(HTML)));
        assertTrue(error.getMessage().contains("GIF8"));
    }

    @Test
    void acceptsGif8MagicBytes() throws IOException {
        byte[] body = concat(GIF8, "payload".getBytes(StandardCharsets.US_ASCII));
        assertArrayEquals(body, ResourceDownloader.readBounded(new ByteArrayInputStream(body)));
    }

    @Test
    void rejectsOversizeBeyond8MiB() {
        byte[] oversize = new byte[8 * 1024 * 1024 + 1];
        System.arraycopy(GIF8, 0, oversize, 0, GIF8.length);
        IOException error = assertThrows(IOException.class,
                () -> ResourceDownloader.readBounded(new ByteArrayInputStream(oversize)));
        assertTrue(error.getMessage().contains("8 MiB"));
    }

    @Test
    void accepts50MiBForStaticImages() throws IOException {
        byte[] big = new byte[9 * 1024 * 1024];
        System.arraycopy(PNG, 0, big, 0, PNG.length);
        assertArrayEquals(big, ResourceDownloader.readBounded(new ByteArrayInputStream(big), 50 * 1024 * 1024));
    }

    @Test
    void decodesChunkedTransferBody() throws IOException {
        String wire = "6\r\nGIF89a\r\n0\r\n\r\n";
        assertArrayEquals(GIF8, ResourceDownloader.readChunked(
                new ByteArrayInputStream(wire.getBytes(StandardCharsets.US_ASCII)), 100, Long.MAX_VALUE));
    }

    @Test
    void sniffsMediaKindFromMagicBytes() {
        assertEquals(ResourceKind.GIF, ResourceDownloader.sniffKind(GIF8));
        assertEquals(ResourceKind.GIF, ResourceDownloader.sniffKind("GIF87a".getBytes(StandardCharsets.US_ASCII)));
        assertEquals(ResourceKind.IMAGE, ResourceDownloader.sniffKind(PNG));
        assertEquals(ResourceKind.IMAGE, ResourceDownloader.sniffKind(JPEG));
        assertEquals(ResourceKind.IMAGE, ResourceDownloader.sniffKind(WEBP));
        assertNull(ResourceDownloader.sniffKind(HTML));
    }

    @Test
    void validatesMagicBytesPerKind() throws IOException {
        assertEquals("gif", ResourceDownloader.extensionFor(GIF8));
        assertEquals("png", ResourceDownloader.extensionFor(PNG));
        assertEquals("jpg", ResourceDownloader.extensionFor(JPEG));
        assertEquals("webp", ResourceDownloader.extensionFor(WEBP));
        ResourceDownloader.validateMagic(PNG, ResourceKind.IMAGE);
        ResourceDownloader.validateMagic(WEBP, ResourceKind.IMAGE);
        ResourceDownloader.validateMagic(GIF8, ResourceKind.GIF);
        assertThrows(IOException.class, () -> ResourceDownloader.validateMagic(HTML, ResourceKind.GIF));
        assertThrows(IOException.class, () -> ResourceDownloader.validateMagic(HTML, ResourceKind.IMAGE));
    }

    @Test
    void acceptsOctetStreamForGifMagic() throws IOException {
        ResourceDownloader.validateResponse(200, "application/octet-stream", ResourceKind.GIF);
        ResourceDownloader.validateResponse(200, "image/webp", ResourceKind.GIF);
        assertThrows(IOException.class, () -> ResourceDownloader.validateResponse(200, "text/html"));
        assertThrows(IOException.class,
                () -> ResourceDownloader.validateResponse(200, "text/html", ResourceKind.GIF));
        assertThrows(IOException.class, () -> ResourceDownloader.validateResponse(404, "image/gif"));
        assertThrows(IOException.class,
                () -> ResourceDownloader.validateResponse(200, "text/html", ResourceKind.IMAGE));
        assertThrows(IOException.class,
                () -> ResourceDownloader.validateResponse(200, "video/mp4", ResourceKind.IMAGE));
        ResourceDownloader.validateResponse(200, "image/png", ResourceKind.IMAGE);
        ResourceDownloader.validateResponse(200, "text/html", ResourceKind.PAGE);
    }

    @Test
    void parseUrlRejectsUnsafeShapesWithoutDns() throws IOException {
        assertThrows(IOException.class, () -> ResourceDownloader.parseUrl("http://127.0.0.1/"));
        assertThrows(IOException.class, () -> ResourceDownloader.parseUrl("https://user:pw@example.com/a.gif"));
        assertThrows(IOException.class, () -> ResourceDownloader.parseUrl("https://example.com:8080/a.gif"));
        assertThrows(IOException.class, () -> ResourceDownloader.parseUrl("https://0x7f000001/a.gif"));
        assertThrows(IOException.class, () -> ResourceDownloader.parseUrl("https://2130706433/a.gif"));
        assertThrows(IOException.class, () -> ResourceDownloader.parseUrl("https://127.1/a.gif"));
        assertThrows(IOException.class, () -> ResourceDownloader.parseUrl("https://[::]/"));
        assertThrows(IOException.class, () -> ResourceDownloader.parseUrl("not a url"));
        assertEquals("cdn.discordapp.com", ResourceDownloader.parseUrl(DISCORD_CDN).host());
    }

    @Test
    void validateUrlRejectsLiteralHostsBeforeDns() {
        assertThrows(IOException.class, () -> ResourceDownloader.validateUrl("http://127.0.0.1/"));
        assertThrows(IOException.class, () -> ResourceDownloader.validateUrl("https://127.0.0.1/a.gif"));
        assertThrows(IOException.class, () -> ResourceDownloader.validateUrl("https://[::]/"));
    }

    @Test
    void validatesEveryRedirectHop() {
        String trusted = "https://example.com/a.png";
        assertEquals("https://evil.example/a.png",
                ResourceDownloader.resolveRedirect(trusted, "https://evil.example/a.png"));
        assertThrows(IOException.class, () -> ResourceDownloader.validateUrl(
                ResourceDownloader.resolveRedirect(trusted, "http://example.com/a.png")));
        assertThrows(IOException.class, () -> ResourceDownloader.validateUrl(
                ResourceDownloader.resolveRedirect(trusted, "https://169.254.169.254/latest")));
        assertThrows(IOException.class, () -> ResourceDownloader.validateUrl(
                ResourceDownloader.resolveRedirect(trusted, "https://127.0.0.1/a.png")));
        assertThrows(IOException.class, () -> ResourceDownloader.validateUrl(
                ResourceDownloader.resolveRedirect(trusted, "https://0x7f000001/a.gif")));
        assertThrows(IOException.class, () -> ResourceDownloader.validateUrl(
                ResourceDownloader.resolveRedirect(trusted, "https://[::]/")));
    }

    @Test
    void validateAddressesRejectsIfAnyResolvedAddressIsPrivate() throws IOException {
        InetAddress good = InetAddress.getByName("8.8.8.8");
        ResourceDownloader.validateAddresses(new InetAddress[]{good, InetAddress.getByName("1.1.1.1")});
        assertThrows(IOException.class, () -> ResourceDownloader.validateAddresses(
                new InetAddress[]{good, InetAddress.getByName("127.0.0.1")}));
        assertThrows(IOException.class, () -> ResourceDownloader.validateAddresses(new InetAddress[0]));
    }

    @Test
    void blocksEveryPrivateAndSpecialRange() throws UnknownHostException {
        assertFalse(ResourceDownloader.isPublic(InetAddress.getByName("127.0.0.1")));
        assertFalse(ResourceDownloader.isPublic(InetAddress.getByName("169.254.169.254")));
        assertFalse(ResourceDownloader.isPublic(InetAddress.getByName("10.0.0.1")));
        assertFalse(ResourceDownloader.isPublic(InetAddress.getByName("100.64.0.1")));
        assertFalse(ResourceDownloader.isPublic(InetAddress.getByName("0.0.0.1")));
        assertFalse(ResourceDownloader.isPublic(InetAddress.getByName("224.0.0.1")));
        assertFalse(ResourceDownloader.isPublic(InetAddress.getByName("::1")));
        assertFalse(ResourceDownloader.isPublic(InetAddress.getByName("fd00:ec2::254")));
        assertFalse(ResourceDownloader.isPublic(InetAddress.getByName("64:ff9b::1")));
        assertFalse(ResourceDownloader.isPublic(InetAddress.getByName("2002::1")));
        assertFalse(ResourceDownloader.isPublic(mapped()));
        assertTrue(ResourceDownloader.isPublic(InetAddress.getByName("8.8.8.8")));
        assertTrue(ResourceDownloader.isPublic(InetAddress.getByName("2606:4700:4700::1111")));
    }

    @Test
    void safeUrlKeepsQueryStripsFragment() {
        String raw = "https://media.giphy.com/media/abc/giphy.gif?token=secret#frag";
        assertEquals("https://media.giphy.com/media/abc/giphy.gif?token=secret", ResourceDownloader.safeUrl(raw));
    }

    @Test
    void extractsKlipyMediaUrlFromApiJson() {
        String json = "{\"result\":true,\"data\":{\"data\":[{\"slug\":\"x\",\"file\":{"
                + "\"hd\":{\"gif\":{\"url\":\"https://static.klipy.com/ii/1/x.gif\"}},"
                + "\"sd\":{\"gif\":{\"url\":\"https://static.klipy.com/ii/1/x-sd.gif\"}}}}]}}";
        assertEquals("https://static.klipy.com/ii/1/x.gif", ResourceDownloader.klipyMediaUrl(json));
    }

    @Test
    void fallsBackFromGifToWebpToSd() {
        String webp = "{\"result\":true,\"data\":{\"data\":[{\"file\":{"
                + "\"hd\":{\"webp\":{\"url\":\"https://static.klipy.com/ii/2/x.webp\"}},"
                + "\"sd\":{\"gif\":{\"url\":\"https://static.klipy.com/ii/2/x-sd.gif\"}}}}]}}";
        assertEquals("https://static.klipy.com/ii/2/x.webp", ResourceDownloader.klipyMediaUrl(webp));
        String sd = "{\"result\":true,\"data\":{\"data\":[{\"file\":{\"hd\":{},"
                + "\"sd\":{\"gif\":{\"url\":\"https://static.klipy.com/ii/3/x.gif\"}}}}]}}";
        assertEquals("https://static.klipy.com/ii/3/x.gif", ResourceDownloader.klipyMediaUrl(sd));
    }

    @Test
    void klipyMediaUrlFailsOpenOnBadPayloads() {
        assertNull(ResourceDownloader.klipyMediaUrl("{\"result\":false,\"data\":{\"data\":[]}}"));
        assertNull(ResourceDownloader.klipyMediaUrl("{\"result\":true,\"data\":{\"data\":[]}}"));
        assertNull(ResourceDownloader.klipyMediaUrl("not json"));
        assertNull(ResourceDownloader.klipyMediaUrl(null));
        assertNull(ResourceDownloader.klipyMediaUrl("{\"result\":true,\"data\":{\"data\":[{\"file\":{\"hd\":"
                + "{\"gif\":{\"url\":\"http://static.klipy.com/x.gif\"}}}}]}}"));
    }

    @Test
    void redactsKlipyApiUrlInLogs() {
        assertEquals("https://api.klipy.com/<redacted>", ResourceDownloader.safeUrl(
                "https://api.klipy.com/api/v1/some-test-key/gifs/items?slugs=x"));
    }

    @Test
    void tenorMediaUrlParsesOgImage() {
        String html = "<html><head><meta property=\"og:image\" content=\"https://media1.tenor.com/m/abc/otag.gif\"></head></html>";
        assertEquals("https://media1.tenor.com/m/abc/otag.gif", ResourceDownloader.tenorMediaUrl(html));
    }

    @Test
    void tenorMediaUrlParsesTwitterImage() {
        String html = "<html><head><meta name=\"twitter:image\" content=\"https://media2.tenor.com/m/def/otag.gif\"></head></html>";
        assertEquals("https://media2.tenor.com/m/def/otag.gif", ResourceDownloader.tenorMediaUrl(html));
    }

    @Test
    void tenorMediaUrlReturnsNullWhenNoImageMeta() {
        assertNull(ResourceDownloader.tenorMediaUrl("<html><body>no image</body></html>"));
        assertNull(ResourceDownloader.tenorMediaUrl("not html"));
        assertNull(ResourceDownloader.tenorMediaUrl(null));
    }

    @Test
    void isTenorShareUrlDetectsTenorHosts() {
        assertTrue(ResourceDownloader.isTenorShareUrl("https://tenor.com/view/funny-cat-gif-1234567890"));
        assertTrue(ResourceDownloader.isTenorShareUrl("https://www.tenor.com/view/x-gif-1234567890"));
        assertFalse(ResourceDownloader.isTenorShareUrl("https://media1.tenor.com/m/abc/otag.gif"));
        assertFalse(ResourceDownloader.isTenorShareUrl("https://cdn.discordapp.com/a.gif"));
        assertFalse(ResourceDownloader.isTenorShareUrl("https://example.com/"));
        assertFalse(ResourceDownloader.isTenorShareUrl(null));
        assertFalse(ResourceDownloader.isTenorShareUrl(""));
    }

    @Test
    void shouldResolveAllowsTenorSharePage() {
        String tenor = "https://tenor.com/view/funny-cat-gif-1234567890";
        ResourceMatch tenorPage = new ResourceMatch(ResourceKind.PAGE, tenor, tenor, 0, 0);
        assertTrue(ResourceDownloader.shouldResolve(tenorPage));
    }

    private static final Path SOURCE =
            Path.of("src", "main", "java", "com", "discordify", "gif", "ResourceDownloader.java");

    // ponytail: source guard — failure paths need live HTTP, so assert WARN + redaction textually.
    static boolean klipyFailureLogsAreWarnAndRedacted(String src) {
        String[] literals = {
            "Discordify: failed to embed resource {}: {}",
            "Discordify: klipy items API status {} for {}",
            "Discordify: no klipy media URL for {}",
            "Discordify: failed to resolve klipy share {}: {}",
            "Discordify: tenor share status {} for {}",
            "Discordify: no tenor media URL for {}",
            "Discordify: failed to resolve tenor share {}: {}"
        };
        for (String line : src.split("\\R")) {
            if (line.contains("KLIPY_KEY") && line.contains("LOGGER.")) return false;
            for (String literal : literals) {
                if (line.contains(literal)
                        && (!line.contains("LOGGER.warn(") || !line.contains("safeUrl("))) return false;
            }
        }
        for (String literal : literals) {
            if (!src.contains(literal)) return false;
        }
        return true;
    }

    @Test
    void klipyFailureLogsAreWarnAndRedacted() throws IOException {
        String src = Files.readString(SOURCE);
        assertTrue(klipyFailureLogsAreWarnAndRedacted(src));
        assertFalse(klipyFailureLogsAreWarnAndRedacted(src.replace(
                "LOGGER.warn(\"Discordify: no klipy media URL for {}\"",
                "LOGGER.debug(\"Discordify: no klipy media URL for {}\"")));
    }

    // ponytail: source guard — exchange() must send a versionless User-Agent
    @Test
    void exchangeSetsVersionlessUserAgent() throws IOException {
        String src = Files.readString(SOURCE);
        int exchangeStart = src.indexOf("private SafeResponse exchange(");
        assertTrue(exchangeStart >= 0, "exchange() method not found");
        int methodEnd = src.indexOf("}", exchangeStart);
        String exchangeBody = src.substring(exchangeStart, methodEnd);
        assertTrue(exchangeBody.contains(".header(\"User-Agent\", \"Discordify (+https://github.com/ShadowCvrsxd/discordify)\")"),
                "exchange() Request.Builder must include versionless User-Agent header");
    }

    @Test
    void shouldResolve_rejectsGenericPageAllowsKlipyAndMedia() {
        String generic = "https://modrinth.com/plugin/placeholderapi";
        ResourceMatch genericPage = new ResourceMatch(ResourceKind.PAGE, generic, generic, 0, 0);
        String klipy = "https://klipy.com/gifs/hello-hi-662";
        ResourceMatch klipyPage = new ResourceMatch(ResourceKind.PAGE, klipy, klipy, 0, 0);
        String gif = "https://media.giphy.com/media/abc/giphy.gif";
        ResourceMatch gifMedia = new ResourceMatch(ResourceKind.GIF, gif, gif, 0, 0);
        String image = "https://example.com/a.png";
        ResourceMatch imageMedia = new ResourceMatch(ResourceKind.IMAGE, image, image, 0, 0);

        assertFalse(ResourceDownloader.shouldResolve(genericPage));
        assertTrue(ResourceDownloader.shouldResolve(klipyPage));
        assertTrue(ResourceDownloader.shouldResolve(gifMedia));
        assertTrue(ResourceDownloader.shouldResolve(imageMedia));
    }

    @Test
    void shouldResolve_rejectsPageWithBlankMediaUrl() {
        assertFalse(ResourceDownloader.shouldResolve(
                new ResourceMatch(ResourceKind.PAGE, null, null, 0, 0)));
        assertFalse(ResourceDownloader.shouldResolve(
                new ResourceMatch(ResourceKind.PAGE, "", "", 0, 0)));
    }

    @Test
    void readLineStripsCrSoBlankHeaderLineEndsHeaderBlock() throws IOException {
        ByteArrayInputStream in = new ByteArrayInputStream(
                "Content-Type: image/gif\r\n\r\nGIF89a".getBytes(StandardCharsets.ISO_8859_1));
        assertEquals("Content-Type: image/gif", ResourceDownloader.readLine(in));
        assertEquals("", ResourceDownloader.readLine(in));
        assertEquals("GIF89a", ResourceDownloader.readLine(in));
    }

    @Test
    void streamSniffPicksCapFromMagicNotExtension() {
        assertEquals(8 * 1024 * 1024, ResourceDownloader.capFor(GIF8, 16 * 1024 * 1024));
        assertEquals(8 * 1024 * 1024, ResourceDownloader.capFor("GIF87a".getBytes(StandardCharsets.US_ASCII),
                16 * 1024 * 1024));
        assertEquals(16 * 1024 * 1024, ResourceDownloader.capFor(PNG, 16 * 1024 * 1024));
        assertEquals(16 * 1024 * 1024, ResourceDownloader.capFor(JPEG, 16 * 1024 * 1024));
        assertEquals(1024 * 1024, ResourceDownloader.capFor(HTML, 16 * 1024 * 1024));
        assertEquals(1024 * 1024, ResourceDownloader.capFor(
                "{\"thumbnailUrl\":\"x\"}".getBytes(StandardCharsets.UTF_8), 16 * 1024 * 1024));
        assertEquals(-1, ResourceDownloader.capFor("PK\u0003\u0004blob".getBytes(StandardCharsets.US_ASCII),
                16 * 1024 * 1024));
        assertEquals(-1, ResourceDownloader.capFor("plain text error".getBytes(StandardCharsets.US_ASCII),
                16 * 1024 * 1024));
    }

    @Test
    void streamingBodySniffsPrefixAndKeepsWholePayload() throws IOException {
        byte[] html = concat(HTML, new byte[512 * 1024]);
        assertArrayEquals(html, ResourceDownloader.readStreamedBody(new ByteArrayInputStream(html), false,
                html.length, 16 * 1024 * 1024, Long.MAX_VALUE));
        byte[] gif = concat(GIF8, "payload".getBytes(StandardCharsets.US_ASCII));
        assertArrayEquals(gif, ResourceDownloader.readStreamedBody(new ByteArrayInputStream(gif), false,
                gif.length, 16 * 1024 * 1024, Long.MAX_VALUE));
    }

    @Test
    void unknownBinaryIsAbortedBeforeReadingTheRest() throws IOException {
        byte[] junk = concat(new byte[]{'P', 'K', 3, 4}, new byte[2 * 1024 * 1024]);
        assertNull(ResourceDownloader.readStreamedBody(new ByteArrayInputStream(junk), false,
                junk.length, 16 * 1024 * 1024, Long.MAX_VALUE));
    }

    @Test
    void streamingBodyHonoursGifCapAndContentLength() {
        byte[] oversize = concat(GIF8, new byte[8 * 1024 * 1024]);
        IOException cap = assertThrows(IOException.class, () -> ResourceDownloader.readStreamedBody(
                new ByteArrayInputStream(oversize), false, oversize.length, 16 * 1024 * 1024, Long.MAX_VALUE));
        assertTrue(cap.getMessage().contains("8 MiB"));

        IOException length = assertThrows(IOException.class, () -> ResourceDownloader.readStreamedBody(
                new ByteArrayInputStream(GIF8), false, 9L * 1024 * 1024, 16 * 1024 * 1024, Long.MAX_VALUE));
        assertTrue(length.getMessage().contains("8 MiB"));
    }

    @Test
    void streamingChunkedBodySniffsMagic() throws IOException {
        byte[] gif = "GIF89a-payload".getBytes(StandardCharsets.US_ASCII);
        String wire = Integer.toHexString(gif.length) + "\r\n" + new String(gif, StandardCharsets.US_ASCII)
                + "\r\n0\r\n\r\n";
        assertArrayEquals(gif, ResourceDownloader.readStreamedBody(
                new ByteArrayInputStream(wire.getBytes(StandardCharsets.US_ASCII)), true,
                -1, 16 * 1024 * 1024, Long.MAX_VALUE));
    }

    @Test
    void cacheEntryIsFreshOnlyWithinTtl() {
        long now = 1_000_000L;
        assertTrue(ResourceDownloader.isCacheFresh(now - 1000, now, 60_000));
        assertFalse(ResourceDownloader.isCacheFresh(now - 61_000, now, 60_000));
        assertFalse(ResourceDownloader.isCacheFresh(now + 1, now, 60_000));
    }

    @Test
    void staleCacheFileIsIgnored() throws IOException {
        Path dir = Files.createTempDirectory("discordify-ttl");
        String url = "https://example.com/a.gif";
        Path file = ResourceDownloader.cachePath(dir, url, "gif");
        Files.createDirectories(file.getParent());
        Files.write(file, GIF8);
        try {
            Files.setLastModifiedTime(file, FileTime.fromMillis(System.currentTimeMillis() - 10_000L));
            assertArrayEquals(GIF8, ResourceDownloader.readCache(dir, url));
            Files.setLastModifiedTime(file,
                    FileTime.fromMillis(System.currentTimeMillis() - 2L * 24 * 60 * 60 * 1000));
            assertNull(ResourceDownloader.readCache(dir, url));
        } finally {
            Files.deleteIfExists(file);
            Files.deleteIfExists(file.getParent());
            Files.deleteIfExists(file.getParent().getParent());
            Files.deleteIfExists(dir);
        }
    }

    private static InetAddress mapped() throws UnknownHostException {
        byte[] bytes = new byte[16];
        bytes[10] = (byte) 0xFF;
        bytes[11] = (byte) 0xFF;
        bytes[12] = 127;
        bytes[15] = 1;
        return InetAddress.getByAddress(bytes);
    }

    private static byte[] concat(byte[] first, byte[] second) {
        byte[] out = new byte[first.length + second.length];
        System.arraycopy(first, 0, out, 0, first.length);
        System.arraycopy(second, 0, out, first.length, second.length);
        return out;
    }

    // ponytail: source guard — lazy OkHttpClient init off client thread
    @Test
    void lazyHttpClientInit() throws IOException {
        String src = Files.readString(SOURCE);

        // Constructor must NOT contain eager OkHttpClient.Builder()...build()
        int fieldStart = src.indexOf("private OkHttpClient httpClient");
        assertTrue(fieldStart >= 0, "httpClient field not found");
        int fieldEnd = src.indexOf(";", fieldStart);
        String fieldDecl = src.substring(fieldStart, fieldEnd);
        assertFalse(fieldDecl.contains("new OkHttpClient.Builder"),
                "httpClient field must not contain eager initialization (should be lazy)");

        // exchange() must use lazy getter httpClient()
        int exchangeStart = src.indexOf("private SafeResponse exchange(");
        assertTrue(exchangeStart >= 0, "exchange() method not found");
        int exchangeEnd = findMatchingBrace(src, exchangeStart);
        String exchangeBody = src.substring(exchangeStart, exchangeEnd);
        assertTrue(exchangeBody.contains("httpClient().newCall("),
                "exchange() must call httpClient().newCall() via lazy getter");

        // Lazy getter must exist with all 7 SSRF builder options
        assertTrue(src.contains("private synchronized OkHttpClient httpClient()"),
                "lazy synchronized httpClient() getter not found");
        assertTrue(src.contains("private OkHttpClient buildClient()") || src.contains("private OkHttpClient buildClient ()"),
                "buildClient() method not found");

        // All 7 builder options must be present in buildClient()
        int buildStart = src.indexOf("private OkHttpClient buildClient");
        assertTrue(buildStart >= 0, "buildClient() method not found");
        int buildEnd = findMatchingBrace(src, buildStart);
        String buildBody = src.substring(buildStart, buildEnd);
        String[] requiredOptions = {
                "dns", "followRedirects", "followSslRedirects",
                "retryOnConnectionFailure", "connectTimeout", "readTimeout", "callTimeout"
        };
        for (String opt : requiredOptions) {
            assertTrue(buildBody.contains("." + opt + "(") || buildBody.contains("." + opt + " ("),
                    "buildClient() missing SSRF builder option: " + opt);
        }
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
