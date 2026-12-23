package org.example;

import java.nio.file.Path;

public class Main {
    interface ExampleLibrary {
        double calculate(int a, double b, float c);
    }

    public static void main(String[] args) {
        Path path = Path.of(System.getProperty("example.library"));
        System.out.println("Тестовая библиотека: " + path);

        ExampleLibrary library = Native.load(path, ExampleLibrary.class);
        double result = library.calculate(2, 3.5, 4.0f);
        System.out.println("calculate(2, 3.5, 4.0f) = " + result);
    }
}
