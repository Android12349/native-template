package org.example;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemoryLayout;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class Native {
    private Native() {
    }

    public static <T> T load(Path path, Class<T> libraryInterface) {
        if (!libraryInterface.isInterface()) {
            throw new IllegalArgumentException("Expected an interface: " + libraryInterface.getName());
        }

        SymbolLookup library = SymbolLookup.libraryLookup(path, Arena.ofAuto());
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
                            case "toString" -> libraryInterface.getName() + " loaded from " + path;
                            default -> throw new AssertionError(method);
                        };
                    }
                    if (method.isDefault()) {
                        return InvocationHandler.invokeDefault(instance, method, args);
                    }

                    MethodHandle handle = handles.computeIfAbsent(method, key -> bind(library, linker, key));
                    return handle.invokeWithArguments(args);
                });
        return libraryInterface.cast(proxy);
    }

    private static MethodHandle bind(SymbolLookup library, Linker linker, Method method) {
        MemoryLayout[] parameters = Arrays.stream(method.getParameterTypes())
                .map(Native::layout)
                .toArray(MemoryLayout[]::new);
        Class<?> returnType = method.getReturnType();
        FunctionDescriptor signature = returnType == void.class
                ? FunctionDescriptor.ofVoid(parameters)
                : FunctionDescriptor.of(layout(returnType), parameters);
        return linker.downcallHandle(library.findOrThrow(method.getName()), signature);
    }

    private static ValueLayout layout(Class<?> type) {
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
        throw new IllegalArgumentException("Unsupported native type: " + type.getTypeName());
    }
}
