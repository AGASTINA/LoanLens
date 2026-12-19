package com.newgen.los.web;

import java.lang.reflect.RecordComponent;
import java.time.temporal.TemporalAccessor;
import java.util.Iterator;
import java.util.Map;

final class JsonCodec {
    private JsonCodec() {
    }

    static String encode(Object value) {
        if (value == null) {
            return "null";
        }
        if (value instanceof String || value instanceof Character
                || value instanceof Enum<?> || value instanceof TemporalAccessor) {
            return quote(value.toString());
        }
        if (value instanceof Number || value instanceof Boolean) {
            return value.toString();
        }
        if (value instanceof Map<?, ?> map) {
            StringBuilder output = new StringBuilder("{");
            Iterator<? extends Map.Entry<?, ?>> entries = map.entrySet().iterator();
            while (entries.hasNext()) {
                Map.Entry<?, ?> entry = entries.next();
                output.append(quote(String.valueOf(entry.getKey())))
                        .append(':').append(encode(entry.getValue()));
                if (entries.hasNext()) {
                    output.append(',');
                }
            }
            return output.append('}').toString();
        }
        if (value instanceof Iterable<?> values) {
            StringBuilder output = new StringBuilder("[");
            Iterator<?> items = values.iterator();
            while (items.hasNext()) {
                output.append(encode(items.next()));
                if (items.hasNext()) {
                    output.append(',');
                }
            }
            return output.append(']').toString();
        }
        if (value.getClass().isRecord()) {
            StringBuilder output = new StringBuilder("{");
            RecordComponent[] components = value.getClass().getRecordComponents();
            for (int i = 0; i < components.length; i++) {
                try {
                    output.append(quote(components[i].getName())).append(':')
                            .append(encode(components[i].getAccessor().invoke(value)));
                } catch (ReflectiveOperationException exception) {
                    throw new IllegalStateException("Could not encode API response", exception);
                }
                if (i + 1 < components.length) {
                    output.append(',');
                }
            }
            return output.append('}').toString();
        }
        throw new IllegalArgumentException("Unsupported JSON response type: " + value.getClass().getName());
    }

    private static String quote(String value) {
        StringBuilder output = new StringBuilder(value.length() + 2).append('"');
        for (int i = 0; i < value.length(); i++) {
            char character = value.charAt(i);
            switch (character) {
                case '"' -> output.append("\\\"");
                case '\\' -> output.append("\\\\");
                case '\b' -> output.append("\\b");
                case '\f' -> output.append("\\f");
                case '\n' -> output.append("\\n");
                case '\r' -> output.append("\\r");
                case '\t' -> output.append("\\t");
                default -> {
                    if (character < 0x20) {
                        output.append(String.format("\\u%04x", (int) character));
                    } else {
                        output.append(character);
                    }
                }
            }
        }
        return output.append('"').toString();
    }
}
