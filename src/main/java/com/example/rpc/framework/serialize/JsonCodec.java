package com.example.rpc.framework.serialize;

import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class JsonCodec {
    private JsonCodec() {
    }

    public static String toJson(Object value) {
        StringBuilder builder = new StringBuilder();
        writeValue(value, builder);
        return builder.toString();
    }

    public static <T> T fromJson(String json, Class<T> targetType) {
        Object raw = new Parser(json).parse();
        return convertValue(raw, targetType);
    }

    public static <T> T convertValue(Object raw, Class<T> targetType) {
        return targetType.cast(convert(raw, targetType));
    }

    public static Object convertValue(Object raw, Type targetType) {
        return convert(raw, targetType);
    }

    private static Object convert(Object raw, Type targetType) {
        if (targetType instanceof Class<?> targetClass) {
            return convertToClass(raw, targetClass);
        }
        if (targetType instanceof ParameterizedType parameterizedType) {
            Type rawType = parameterizedType.getRawType();
            if (!(rawType instanceof Class<?> rawClass)) {
                return raw;
            }
            if (Collection.class.isAssignableFrom(rawClass) && raw instanceof List<?> rawList) {
                Type elementType = parameterizedType.getActualTypeArguments()[0];
                List<Object> converted = new ArrayList<>(rawList.size());
                for (Object item : rawList) {
                    converted.add(convert(item, elementType));
                }
                if (LinkedHashSet.class.isAssignableFrom(rawClass)) {
                    return new LinkedHashSet<>(converted);
                }
                return converted;
            }
            if (Map.class.isAssignableFrom(rawClass) && raw instanceof Map<?, ?> rawMap) {
                Type valueType = parameterizedType.getActualTypeArguments()[1];
                Map<String, Object> converted = new LinkedHashMap<>();
                for (Map.Entry<?, ?> entry : rawMap.entrySet()) {
                    converted.put(String.valueOf(entry.getKey()), convert(entry.getValue(), valueType));
                }
                return converted;
            }
            return convertToClass(raw, rawClass);
        }
        return raw;
    }

    private static Object convertToClass(Object raw, Class<?> targetClass) {
        if (raw == null) {
            if (targetClass.isPrimitive()) {
                throw new IllegalArgumentException("Primitive type " + targetClass.getName() + " cannot accept null");
            }
            return null;
        }
        if (targetClass == Object.class) {
            return raw;
        }
        if (targetClass.isInstance(raw)) {
            return raw;
        }
        if (targetClass == String.class) {
            return String.valueOf(raw);
        }
        if (targetClass == int.class || targetClass == Integer.class) {
            return ((Number) coerceNumber(raw)).intValue();
        }
        if (targetClass == long.class || targetClass == Long.class) {
            return ((Number) coerceNumber(raw)).longValue();
        }
        if (targetClass == double.class || targetClass == Double.class) {
            return ((Number) coerceNumber(raw)).doubleValue();
        }
        if (targetClass == float.class || targetClass == Float.class) {
            return ((Number) coerceNumber(raw)).floatValue();
        }
        if (targetClass == short.class || targetClass == Short.class) {
            return ((Number) coerceNumber(raw)).shortValue();
        }
        if (targetClass == byte.class || targetClass == Byte.class) {
            return ((Number) coerceNumber(raw)).byteValue();
        }
        if (targetClass == boolean.class || targetClass == Boolean.class) {
            return raw instanceof Boolean bool ? bool : Boolean.parseBoolean(String.valueOf(raw));
        }
        if (targetClass == char.class || targetClass == Character.class) {
            String text = String.valueOf(raw);
            if (text.isEmpty()) {
                throw new IllegalArgumentException("Cannot convert empty value to char");
            }
            return text.charAt(0);
        }
        if (targetClass.isEnum()) {
            @SuppressWarnings({"rawtypes", "unchecked"})
            Enum<?> enumValue = Enum.valueOf((Class<? extends Enum>) targetClass.asSubclass(Enum.class), String.valueOf(raw));
            return enumValue;
        }
        if (targetClass.isArray() && raw instanceof List<?> rawList) {
            Class<?> componentType = targetClass.getComponentType();
            Object array = Array.newInstance(componentType, rawList.size());
            for (int index = 0; index < rawList.size(); index++) {
                Array.set(array, index, convert(rawList.get(index), componentType));
            }
            return array;
        }
        if (Collection.class.isAssignableFrom(targetClass) && raw instanceof List<?> rawList) {
            return new ArrayList<>(rawList);
        }
        if (Map.class.isAssignableFrom(targetClass) && raw instanceof Map<?, ?> rawMap) {
            Map<String, Object> converted = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : rawMap.entrySet()) {
                converted.put(String.valueOf(entry.getKey()), entry.getValue());
            }
            return converted;
        }
        if (targetClass.isRecord() && raw instanceof Map<?, ?> rawMap) {
            return instantiateRecord(targetClass, rawMap);
        }
        throw new IllegalArgumentException("Unsupported JSON conversion from " + raw.getClass().getName()
                + " to " + targetClass.getName());
    }

    private static Number coerceNumber(Object raw) {
        if (raw instanceof Number number) {
            return number;
        }
        return Double.parseDouble(String.valueOf(raw));
    }

    private static Object instantiateRecord(Class<?> targetClass, Map<?, ?> values) {
        try {
            RecordComponent[] components = targetClass.getRecordComponents();
            Class<?>[] parameterTypes = new Class<?>[components.length];
            Object[] arguments = new Object[components.length];
            for (int index = 0; index < components.length; index++) {
                RecordComponent component = components[index];
                parameterTypes[index] = component.getType();
                Object rawValue = values.get(component.getName());
                arguments[index] = convert(rawValue, component.getGenericType());
            }
            Constructor<?> constructor = targetClass.getDeclaredConstructor(parameterTypes);
            constructor.setAccessible(true);
            return constructor.newInstance(arguments);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Failed to instantiate record " + targetClass.getName(), exception);
        }
    }

    private static void writeValue(Object value, StringBuilder builder) {
        if (value == null) {
            builder.append("null");
            return;
        }
        if (value instanceof String || value instanceof Character || value instanceof Enum<?>) {
            writeString(String.valueOf(value), builder);
            return;
        }
        if (value instanceof Number || value instanceof Boolean) {
            builder.append(value);
            return;
        }
        if (value instanceof Map<?, ?> map) {
            builder.append('{');
            boolean first = true;
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (!first) {
                    builder.append(',');
                }
                writeString(String.valueOf(entry.getKey()), builder);
                builder.append(':');
                writeValue(entry.getValue(), builder);
                first = false;
            }
            builder.append('}');
            return;
        }
        if (value instanceof Collection<?> collection) {
            builder.append('[');
            boolean first = true;
            for (Object item : collection) {
                if (!first) {
                    builder.append(',');
                }
                writeValue(item, builder);
                first = false;
            }
            builder.append(']');
            return;
        }
        if (value.getClass().isArray()) {
            builder.append('[');
            int length = Array.getLength(value);
            for (int index = 0; index < length; index++) {
                if (index > 0) {
                    builder.append(',');
                }
                writeValue(Array.get(value, index), builder);
            }
            builder.append(']');
            return;
        }
        if (value.getClass().isRecord()) {
            builder.append('{');
            RecordComponent[] components = value.getClass().getRecordComponents();
            for (int index = 0; index < components.length; index++) {
                if (index > 0) {
                    builder.append(',');
                }
                RecordComponent component = components[index];
                writeString(component.getName(), builder);
                builder.append(':');
                try {
                    writeValue(component.getAccessor().invoke(value), builder);
                } catch (ReflectiveOperationException exception) {
                    throw new IllegalStateException("Failed to serialize record component " + component.getName(), exception);
                }
            }
            builder.append('}');
            return;
        }
        throw new IllegalArgumentException("Unsupported JSON type: " + value.getClass().getName());
    }

    private static void writeString(String value, StringBuilder builder) {
        builder.append('"');
        for (int index = 0; index < value.length(); index++) {
            char current = value.charAt(index);
            switch (current) {
                case '"' -> builder.append("\\\"");
                case '\\' -> builder.append("\\\\");
                case '\b' -> builder.append("\\b");
                case '\f' -> builder.append("\\f");
                case '\n' -> builder.append("\\n");
                case '\r' -> builder.append("\\r");
                case '\t' -> builder.append("\\t");
                default -> {
                    if (current < 32) {
                        builder.append(String.format("\\u%04x", (int) current));
                    } else {
                        builder.append(current);
                    }
                }
            }
        }
        builder.append('"');
    }

    private static final class Parser {
        private final String text;
        private int index;

        private Parser(String text) {
            this.text = Objects.requireNonNull(text, "text");
        }

        private Object parse() {
            skipWhitespace();
            Object value = parseValue();
            skipWhitespace();
            if (index != text.length()) {
                throw new IllegalArgumentException("Unexpected trailing JSON at index " + index);
            }
            return value;
        }

        private Object parseValue() {
            skipWhitespace();
            if (index >= text.length()) {
                throw new IllegalArgumentException("Unexpected end of JSON");
            }
            char current = text.charAt(index);
            return switch (current) {
                case '{' -> parseObject();
                case '[' -> parseArray();
                case '"' -> parseString();
                case 't' -> parseLiteral("true", Boolean.TRUE);
                case 'f' -> parseLiteral("false", Boolean.FALSE);
                case 'n' -> parseLiteral("null", null);
                default -> parseNumber();
            };
        }

        private Map<String, Object> parseObject() {
            index++;
            Map<String, Object> result = new LinkedHashMap<>();
            skipWhitespace();
            if (peek('}')) {
                index++;
                return result;
            }
            while (true) {
                String key = parseString();
                skipWhitespace();
                expect(':');
                Object value = parseValue();
                result.put(key, value);
                skipWhitespace();
                if (peek('}')) {
                    index++;
                    return result;
                }
                expect(',');
            }
        }

        private List<Object> parseArray() {
            index++;
            List<Object> result = new ArrayList<>();
            skipWhitespace();
            if (peek(']')) {
                index++;
                return result;
            }
            while (true) {
                result.add(parseValue());
                skipWhitespace();
                if (peek(']')) {
                    index++;
                    return result;
                }
                expect(',');
            }
        }

        private String parseString() {
            expect('"');
            StringBuilder builder = new StringBuilder();
            while (index < text.length()) {
                char current = text.charAt(index++);
                if (current == '"') {
                    return builder.toString();
                }
                if (current == '\\') {
                    if (index >= text.length()) {
                        throw new IllegalArgumentException("Invalid escape at end of JSON string");
                    }
                    char escaped = text.charAt(index++);
                    switch (escaped) {
                        case '"', '\\', '/' -> builder.append(escaped);
                        case 'b' -> builder.append('\b');
                        case 'f' -> builder.append('\f');
                        case 'n' -> builder.append('\n');
                        case 'r' -> builder.append('\r');
                        case 't' -> builder.append('\t');
                        case 'u' -> {
                            String hex = text.substring(index, index + 4);
                            builder.append((char) Integer.parseInt(hex, 16));
                            index += 4;
                        }
                        default -> throw new IllegalArgumentException("Unsupported escape sequence \\" + escaped);
                    }
                    continue;
                }
                builder.append(current);
            }
            throw new IllegalArgumentException("Unterminated JSON string");
        }

        private Object parseNumber() {
            int start = index;
            if (peek('-')) {
                index++;
            }
            while (index < text.length() && Character.isDigit(text.charAt(index))) {
                index++;
            }
            boolean floatingPoint = false;
            if (peek('.')) {
                floatingPoint = true;
                index++;
                while (index < text.length() && Character.isDigit(text.charAt(index))) {
                    index++;
                }
            }
            if (peek('e') || peek('E')) {
                floatingPoint = true;
                index++;
                if (peek('+') || peek('-')) {
                    index++;
                }
                while (index < text.length() && Character.isDigit(text.charAt(index))) {
                    index++;
                }
            }
            String numberText = text.substring(start, index);
            return floatingPoint ? Double.parseDouble(numberText) : Long.parseLong(numberText);
        }

        private Object parseLiteral(String literal, Object value) {
            if (!text.startsWith(literal, index)) {
                throw new IllegalArgumentException("Expected literal " + literal + " at index " + index);
            }
            index += literal.length();
            return value;
        }

        private boolean peek(char expected) {
            return index < text.length() && text.charAt(index) == expected;
        }

        private void expect(char expected) {
            skipWhitespace();
            if (index >= text.length() || text.charAt(index) != expected) {
                throw new IllegalArgumentException("Expected '" + expected + "' at index " + index);
            }
            index++;
        }

        private void skipWhitespace() {
            while (index < text.length() && Character.isWhitespace(text.charAt(index))) {
                index++;
            }
        }
    }
}
