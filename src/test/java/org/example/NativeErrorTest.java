package org.example;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.NoSuchElementException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NativeErrorTest {
    interface ErrorLibrary {
        @NativeName("example_missing_function")
        int missingFunction();

        int unsupportedParameter(boolean value);

        Integer unsupportedReturnType();
    }

    private final Path examplePath = Path.of(System.getProperty("example.library"));

    @Test
    void reportsMissingLibrary(@TempDir Path tempDir) {
        Path missingLibrary = tempDir.resolve(System.mapLibraryName("missing"));

        var error = assertThrows(IllegalArgumentException.class,
                () -> Native.load(missingLibrary, ErrorLibrary.class));

        assertTrue(error.getMessage().contains(missingLibrary.toString()));
        assertInstanceOf(IllegalArgumentException.class, error.getCause());
    }

    @Test
    void reportsInvalidLibraryFile(@TempDir Path tempDir) throws IOException {
        Path invalidLibrary = Files.writeString(
                tempDir.resolve(System.mapLibraryName("invalid")), "Not a native library");

        var error = assertThrows(IllegalArgumentException.class,
                () -> Native.load(invalidLibrary.toString(), ErrorLibrary.class));

        assertTrue(error.getMessage().contains(invalidLibrary.toString()));
        assertInstanceOf(IllegalArgumentException.class, error.getCause());
    }

    @Test
    void reportsMissingNativeFunction() {
        ErrorLibrary library = Native.load(examplePath, ErrorLibrary.class);

        var error = assertThrows(NoSuchElementException.class, library::missingFunction);

        assertTrue(error.getMessage().contains("example_missing_function"));
        assertTrue(error.getMessage().contains("missingFunction"));
        assertTrue(error.getMessage().contains(examplePath.toString()));
    }

    @Test
    void reportsUnsupportedParameterType() {
        ErrorLibrary library = Native.load(examplePath, ErrorLibrary.class);

        var error = assertThrows(IllegalArgumentException.class, () -> library.unsupportedParameter(true));

        assertTrue(error.getMessage().contains("Unsupported native type 'boolean'"));
        assertTrue(error.getMessage().contains("unsupportedParameter"));
    }

    @Test
    void reportsUnsupportedReturnType() {
        ErrorLibrary library = Native.load(examplePath, ErrorLibrary.class);

        var error = assertThrows(IllegalArgumentException.class, library::unsupportedReturnType);

        assertTrue(error.getMessage().contains("Unsupported native type 'java.lang.Integer'"));
        assertTrue(error.getMessage().contains("unsupportedReturnType"));
    }
}
