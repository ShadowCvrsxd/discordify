package com.discordify.favorites;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Persistent URL-only store for GIF favorites.
 * <p>
 * File: {@code gameDir/discordify/favorites.json} — JSON array of strings.
 * URL-only by design: signed Discord CDN links expire ~24h, so we never
 * persist local bytes. Pure Java (no Minecraft dependencies) so it is
 * unit-testable without MCP mappings.
 *
 * <p>Thread safety: file IO happens on the calling thread; UI code should
 * defer to a background thread. In-memory reads are synchronized.
 */
public final class FavoritesStorage {
    private final Path file;
    private final List<String> urls = new ArrayList<>();
    private boolean dirty = false;

    public FavoritesStorage(Path file) {
        this.file = file;
    }

    public List<String> getAll() {
        synchronized (urls) {
            return List.copyOf(urls);
        }
    }

    public void add(String url) {
        synchronized (urls) {
            if (url == null || url.isBlank() || urls.contains(url)) return;
            urls.add(url);
            dirty = true;
        }
        try {
            save();
        } catch (IOException e) {
            // best-effort persist; keep in-memory state consistent
        }
    }

    public void remove(int index) {
        synchronized (urls) {
            if (index < 0 || index >= urls.size()) return;
            urls.remove(index);
            dirty = true;
        }
        try {
            save();
        } catch (IOException e) {
            // best-effort persist; keep in-memory state consistent
        }
    }

    public void load() throws IOException {
        List<String> loaded = readUrls();
        synchronized (urls) {
            urls.clear();
            urls.addAll(loaded);
            dirty = false;
        }
    }

    public void save() throws IOException {
        List<String> snapshot;
        synchronized (urls) {
            if (!dirty) return;
            snapshot = List.copyOf(urls);
            dirty = false;
        }
        writeUrls(snapshot);
    }

    /* ---------- persistence ---------- */

    private List<String> readUrls() throws IOException {
        if (!Files.isRegularFile(file)) return List.of();
        StringBuilder sb = new StringBuilder();
        try (BufferedReader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            String line;
            while ((line = r.readLine()) != null) sb.append(line);
        }
        String json = sb.toString().trim();
        if (json.isEmpty()) return List.of();
        List<String> out = new ArrayList<>();
        parseArray(json, out);
        return out;
    }

    private void writeUrls(List<String> urls) throws IOException {
        Path parent = file.getParent();
        if (parent != null) Files.createDirectories(parent);
        try (BufferedWriter w = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
            w.write('[');
            boolean first = true;
            for (String u : urls) {
                if (!first) w.write(',');
                w.write(escapeJson(u));
                first = false;
            }
            w.write(']');
        }
    }

    /* ---------- minimal JSON ---------- */

    private static void parseArray(String json, List<String> out) {
        if (!json.startsWith("[") || !json.endsWith("]")) return;
        String inner = json.substring(1, json.length() - 1).trim();
        if (inner.isEmpty()) return;
        int i = 0;
        while (i < inner.length()) {
            char c = inner.charAt(i);
            if (Character.isWhitespace(c) || c == ',') {
                i++;
                continue;
            }
            if (c == '"') {
                int end = indexOfUnescapedQuote(inner, i + 1);
                if (end < 0) return;
                out.add(unescapeJson(inner.substring(i + 1, end)));
                i = end + 1;
            } else {
                return; // unexpected char
            }
        }
    }

    private static int indexOfUnescapedQuote(String s, int from) {
        for (int i = from; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '"') return i;
            if (c == '\\') i++; // skip escaped char
        }
        return -1;
    }

    private static String unescapeJson(String s) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                char n = s.charAt(++i);
                switch (n) {
                    case '"' -> out.append('"');
                    case '\\' -> out.append('\\');
                    case '/' -> out.append('/');
                    case 'b' -> out.append('\b');
                    case 'f' -> out.append('\f');
                    case 'n' -> out.append('\n');
                    case 'r' -> out.append('\r');
                    case 't' -> out.append('\t');
                    default -> out.append(n);
                }
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }

    private static String escapeJson(String s) {
        StringBuilder out = new StringBuilder();
        out.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\b' -> out.append("\\b");
                case '\f' -> out.append("\\f");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> out.append(c);
            }
        }
        out.append('"');
        return out.toString();
    }
}
