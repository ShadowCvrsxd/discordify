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
        assertTrue(s2.getAll().contains("https://cdn.discordapp.com/attachments/1/2/image.gif?ex=a&is=b&hm=c"));
        assertTrue(s2.getAll().contains("https://tenor.com/view/foo-123"));
    }

    @Test
    void duplicateNotAdded() throws IOException {
        FavoritesStorage s = storage();
        s.add("https://example.com/1.gif");
        s.add("https://example.com/1.gif");
        s.save();
        assertEquals(1, s.getAll().size());
    }

    @Test
    void blankAndNullIgnored() throws IOException {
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
        s.add("https://example.com/1.gif");
        s.add("https://example.com/2.gif");
        s.save();

        s.remove(0);
        assertEquals(1, s.getAll().size());
        assertTrue(s.getAll().contains("https://example.com/2.gif"));
    }

    @Test
    void removeOutOfBoundsNoop() throws IOException {
        FavoritesStorage s = storage();
        s.add("https://example.com/1.gif");
        s.remove(5);
        s.remove(-1);
        assertEquals(1, s.getAll().size());
    }

    @Test
    void missingFileLoadsEmpty() throws IOException {
        FavoritesStorage s = storage();
        s.load();
        assertEquals(0, s.getAll().size());
    }

    @Test
    void specialCharsRoundTrip() throws IOException {
        FavoritesStorage s = storage();
        s.add("https://example.com/a?b=c&d=e\"f");
        s.save();

        FavoritesStorage s2 = storage();
        s2.load();
        assertEquals(1, s2.getAll().size());
        assertEquals("https://example.com/a?b=c&d=e\"f", s2.getAll().get(0));
    }
}
