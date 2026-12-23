package org.example;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemoryLayout;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodType;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

public final class Native {
    private Native() {
    }

    public static <T> T load(Path path, Class<T> libraryInterface) {
        return load(path.toString(), libraryInterface, arena -> SymbolLookup.libraryLookup(path, arena));
    }

    public static <T> T load(String libraryName, Class<T> libraryInterface) {
        return load(libraryName, libraryInterface, arena -> SymbolLookup.libraryLookup(libraryName, arena));
    }

    private static <T> T load(String libraryDescription, Class<T> libraryInterface,
                              Function<Arena, SymbolLookup> lookup) {
        if (!libraryInterface.isInterface()) {
            throw new IllegalArgumentException("Expected an interface: " + libraryInterface.getName());
        }

        SymbolLookup library;
        try {
            library = lookup.apply(Arena.ofAuto());
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Cannot load native library '" + libraryDescription + "'", ex);
        }
        Linker linker = Linker.nativeLinker();
        Map<Method, MethodHandle> handles = new ConcurrentHashMap<>();

        Object proxy = Proxy.newProxyInstance(
                libraryInterface.getClassLoader(),
                new Class<?>[]{libraryInterface},
                (instance, method, args) -> {
                    if (method.getDeclaringClass() == Object.class) {
                        return switch (method.getName()) {
                            case "equals" -> instance == args[0];
                            case "hashCode" -> System.identityHashCode(instance);
                            case "toString" -> libraryInterface.getName() + " loaded from " + libraryDescription;
                            default -> throw new AssertionError(method);
                        };
                    }
                    if (method.isDefault()) {
                        return InvocationHandler.invokeDefault(instance, method, args);
                    }

                    MethodHandle handle = handles.computeIfAbsent(
                            method, key -> bind(library, linker, libraryDescription, key));
                    return invoke(handle, args);
                });
        return libraryInterface.cast(proxy);
    }

    private static MethodHandle bind(SymbolLookup library, Linker linker, String libraryDescription, Method method) {
        MemoryLayout[] parameters = Arrays.stream(method.getParameterTypes())
                .map(type -> type == String.class ? ValueLayout.ADDRESS : layout(type, method))
                .toArray(MemoryLayout[]::new);
        Class<?> returnType = method.getReturnType();
        FunctionDescriptor signature = returnType == void.class
                ? FunctionDescriptor.ofVoid(parameters)
                : FunctionDescriptor.of(layout(returnType, method), parameters);
        NativeName nativeName = method.getAnnotation(NativeName.class);
        String symbolName = nativeName == null ? method.getName() : nativeName.value();
        MemorySegment address = library.find(symbolName).orElseThrow(() -> new NoSuchElementException(
                "Native function '" + symbolName + "' not found in library '" + libraryDescription
                        + "' for Java method " + method.toGenericString()));
        return linker.downcallHandle(address, signature);
    }

    private static Object invoke(MethodHandle handle, Object[] args) throws Throwable {
        MethodType type = handle.type();
        if (!type.parameterList().contains(MemorySegment.class)) {
            return handle.invokeWithArguments(args);
        }

        try (Arena arena = Arena.ofConfined()) {
            Object[] nativeArgs = args.clone();
            for (int i = 0; i < nativeArgs.length; i++) {
                if (type.parameterType(i) == MemorySegment.class) {
                    nativeArgs[i] = allocateAscii(arena, (String) args[i]);
                }
            }
            return handle.invokeWithArguments(nativeArgs);
        }
    }

    private static MemorySegment allocateAscii(Arena arena, String text) {
        if (text == null || text.chars().anyMatch(character -> character == 0 || character > 0x7f)) {
            throw new IllegalArgumentException("Expected a non-null ASCII string without NUL characters");
        }
        return arena.allocateFrom(text, StandardCharsets.US_ASCII);
    }

    private static ValueLayout layout(Class<?> type, Method method) {
        if (type == int.class) {
            return ValueLayout.JAVA_INT;
        }
        if (type == long.class) {
            return ValueLayout.JAVA_LONG;
        }
        if (type == double.class) {
            return ValueLayout.JAVA_DOUBLE;
        }
        if (type == float.class) {
            return ValueLayout.JAVA_FLOAT;
        }
        throw new IllegalArgumentException(
                "Unsupported native type '" + type.getTypeName() + "' in Java method " + method.toGenericString());
    }
}
