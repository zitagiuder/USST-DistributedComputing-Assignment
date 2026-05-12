package com.example.rpc.framework.util;

import java.util.HashMap;
import java.util.Map;

public final class ClassResolver {
    private static final Map<String, Class<?>> PRIMITIVES = new HashMap<>();

    static {
        PRIMITIVES.put("boolean", boolean.class);
        PRIMITIVES.put("byte", byte.class);
        PRIMITIVES.put("char", char.class);
        PRIMITIVES.put("short", short.class);
        PRIMITIVES.put("int", int.class);
        PRIMITIVES.put("long", long.class);
        PRIMITIVES.put("float", float.class);
        PRIMITIVES.put("double", double.class);
        PRIMITIVES.put("void", void.class);
    }

    private ClassResolver() {
    }

    public static Class<?> resolve(String className) {
        Class<?> primitive = PRIMITIVES.get(className);
        if (primitive != null) {
            return primitive;
        }
        try {
            return Class.forName(className);
        } catch (ClassNotFoundException exception) {
            throw new IllegalArgumentException("Unknown class name: " + className, exception);
        }
    }
}
