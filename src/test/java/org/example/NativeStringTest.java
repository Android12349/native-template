package org.example;

import java.nio.file.Path;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class NativeStringTest {
    interface StringLibrary {
        @NativeName("ascii_length")
        long length(String text);
    }

    private final StringLibrary library = Native.load(
            Path.of(System.getProperty("example.library")), StringLibrary.class);

    @Test
    void passesAsciiString() {
        assertEquals(5L, library.length("Hello"));
    }

    @Test
    void passesEmptyString() {
        assertEquals(0L, library.length(""));
    }

    @Test
    void rejectsEmbeddedNul() {
        assertThrows(IllegalArgumentException.class, () -> library.length("A\0B"));
    }

    @Test
    void rejectsNonAsciiString() {
        assertThrows(IllegalArgumentException.class, () -> library.length("Привет"));
    }

    @Test
    void rejectsNullString() {
        assertThrows(IllegalArgumentException.class, () -> library.length(null));
    }
}
