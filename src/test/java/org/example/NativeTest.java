package org.example;

import java.nio.file.Path;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class NativeTest {
    @Test
    void callsCalculateThroughJavaInterface() {
        Path path = Path.of(System.getProperty("example.library"));
        Main.ExampleLibrary library = Native.load(path, Main.ExampleLibrary.class);

        assertEquals(16.0, library.calculate(2, 3.5, 4.0f));
    }
}
