package org.example;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemoryLayout;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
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
                    return handle.invokeWithArguments(args);
                });
        return libraryInterface.cast(proxy);
    }

    private static MethodHandle bind(SymbolLookup library, Linker linker, String libraryDescription, Method method) {
        MemoryLayout[] parameters = Arrays.stream(method.getParameterTypes())
                .map(type -> layout(type, method))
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
