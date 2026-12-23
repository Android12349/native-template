package org.example;

import java.nio.file.Path;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class NativeTest {
    interface ExampleLibrary {
        double calculate(int a, double b, float c);

        long identity64(long value);

        float half(float value);

        void store_value(int value);

        int read_value();
    }

    private final ExampleLibrary library = Native.load(
            Path.of(System.getProperty("example.library")), ExampleLibrary.class);

    @Test
    void callsCalculateThroughJavaInterface() {
        assertEquals(16.0, library.calculate(2, 3.5, 4.0f));
    }

    @Test
    void passesAndReturns64BitInteger() {
        assertEquals(5_000_000_000L, library.identity64(5_000_000_000L));
    }

    @Test
    void passesAndReturnsFloat() {
        assertEquals(-1.25f, library.half(-2.5f));
    }

    @Test
    void storesValueWithVoidCallAndReadsItWithoutArguments() {
        library.store_value(42);
        assertEquals(42, library.read_value());

        library.store_value(-7);
        assertEquals(-7, library.read_value());
    }
}
