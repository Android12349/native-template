package org.example;

import java.nio.file.Path;

public class Main {
    interface ExampleLibrary {
        double calculate(int a, double b, float c);

        @NativeName("ascii_length")
        long asciiLength(String text);

        long identity64(long value);

        @NativeName("store_value")
        void storeValue(int value);

        @NativeName("read_value")
        int readValue();
    }

    interface MathLibrary {
        @NativeName("hypot")
        double hypotenuse(double a, double b);
    }

    public static void main(String[] args) {
        Path path = Path.of(System.getProperty("example.library"));
        System.out.println("Тестовая библиотека: " + path);

        ExampleLibrary library = Native.load(path, ExampleLibrary.class);
        double result = library.calculate(2, 3.5, 4.0f);
        System.out.println("calculate(2, 3.5, 4.0f) = " + result);

        System.out.println("asciiLength(\"Hello\") = " + library.asciiLength("Hello"));
        System.out.println("identity64(5_000_000_000L) = " + library.identity64(5_000_000_000L));

        library.storeValue(42);
        System.out.println("readValue() after storeValue(42) = " + library.readValue());

        if (args.length > 0) {
            MathLibrary math = Native.load(args[0], MathLibrary.class);
            System.out.println("hypotenuse(3.0, 4.0) = " + math.hypotenuse(3.0, 4.0));
        }
    }
}
