package com.discordify.favorites;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FavoritesStorageTest {
    @TempDir Path dir;

    private FavoritesStorage storage() {
        return new FavoritesStorage(dir.resolve("discordify/favorites.json"));
    }

    @Test
    void emptyStoreLoadsEmpty() throws IOException {
        FavoritesStorage s = storage();
        s.load();
        assertEquals(0, s.getAll().size());
    }

    @Test
    void addThenLoadRoundTrips() throws IOException {
        FavoritesStorage s = storage();
        s.add("https://cdn.discordapp.com/attachments/1/2/image.gif?ex=a&is=b&hm=c");
        s.add("https://tenor.com/view/foo-123");
        s.save();

        FavoritesStorage s2 = storage();
        s2.load();
        assertEquals(2, s2.getAll().size());
        assertEquals("https://cdn.discordapp.com/attachments/1/2/image.gif?ex=a&is=b&hm=c", s2.getAll().get(0));
        assertEquals("https://tenor.com/view/foo-123", s2.getAll().get(1));
    }

    @Test
    void duplicateNotAdded() throws IOException {
        FavoritesStorage s = storage();
        s.add("https://example.com/one.gif");
        s.add("https://example.com/one.gif");
        s.save();
        assertEquals(1, s.getAll().size());
    }

    @Test
    void blankUrlNotAdded() throws IOException {
        FavoritesStorage s = storage();
        s.add("");
        s.add("   ");
        s.add(null);
        s.save();
        assertEquals(0, s.getAll().size());
    }

    @Test
    void removeByIndex() throws IOException {
        FavoritesStorage s = storage();
        s.add("https://example.com/one.gif");
        s.add("https://example.com/two.gif");
        s.add("https://example.com/three.gif");
        s.remove(1);
        assertEquals(2, s.getAll().size());
        assertEquals("https://example.com/one.gif", s.getAll().get(0));
        assertEquals("https://example.com/three.gif", s.getAll().get(1));
    }

    @Test
    void removeOutOfBoundsNoop() throws IOException {
        FavoritesStorage s = storage();
        s.add("https://example.com/one.gif");
        s.remove(5);
        s.remove(-1);
        assertEquals(1, s.getAll().size());
    }

    @Test
    void escapeRoundTripsSpecialChars() throws IOException {
        FavoritesStorage s = storage();
        s.add("https://example.com/a\"b\\c.gif");
        s.save();
        FavoritesStorage s2 = storage();
        s2.load();
        assertEquals(1, s2.getAll().size());
        assertEquals("https://example.com/a\"b\\c.gif", s2.getAll().get(0));
    }

    @Test
    void missingFileLoadsEmpty() throws IOException {
        FavoritesStorage s = storage();
        s.load();
        assertEquals(0, s.getAll().size());
    }

    @Test
    void saveCreatesParentDirectories() throws IOException {
        FavoritesStorage s = new FavoritesStorage(dir.resolve("deep/nested/favorites.json"));
        s.add("https://example.com/one.gif");
        s.save();
        assertTrue(Files.isRegularFile(dir.resolve("deep/nested/favorites.json")));
    }
}
