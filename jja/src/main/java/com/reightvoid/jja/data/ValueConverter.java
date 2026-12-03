package com.reightvoid.jja.data;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.Date;
import java.util.UUID;

/**
 * JSON / query-string value  <->  Java attribute value.
 * Zone-aware date-times are exchanged as local date-times in UTC.
 */
public final class ValueConverter {

    private ValueConverter() {
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Object convert(Object value, Class<?> type) {
        if (value == null) {
            return null;
        }
        Class<?> t = wrap(type);
        if (t.isInstance(value)) {
            return value;
        }
        String s = value.toString().trim();

        try {
            if (t == String.class) {
                return value.toString();
            }
            if (t == Boolean.class) {
                if (s.equalsIgnoreCase("true")) return true;
                if (s.equalsIgnoreCase("false")) return false;
                throw new IllegalArgumentException("Expected true or false");
            }
            if (t == Character.class) {
                if (s.length() != 1) throw new IllegalArgumentException("Expected one character");
                return s.charAt(0);
            }
            if (Number.class.isAssignableFrom(t)) {
                BigDecimal bd = new BigDecimal(s);
                if (t == BigDecimal.class) return bd;
                if (t == BigInteger.class) return bd.toBigIntegerExact();
                if (t == Integer.class) return bd.intValueExact();
                if (t == Long.class) return bd.longValueExact();
                if (t == Short.class) return bd.shortValueExact();
                if (t == Byte.class) return bd.byteValueExact();
                if (t == Double.class) return bd.doubleValue();
                if (t == Float.class) return bd.floatValue();
            }
            if (t.isEnum()) {
                return Enum.valueOf((Class<Enum>) t, s);
            }
            if (t == UUID.class) return UUID.fromString(s);
            if (t == LocalDate.class) return LocalDate.parse(s);
            if (t == LocalTime.class) return LocalTime.parse(s);
            if (t == LocalDateTime.class) return parseDateTime(s);
            if (t == Instant.class) return parseDateTime(s).toInstant(ZoneOffset.UTC);
            if (t == OffsetDateTime.class) return parseDateTime(s).atOffset(ZoneOffset.UTC);
            if (t == ZonedDateTime.class) return parseDateTime(s).atZone(ZoneOffset.UTC);
            if (t == java.sql.Timestamp.class) return java.sql.Timestamp.from(parseDateTime(s).toInstant(ZoneOffset.UTC));
            if (t == java.sql.Date.class) return java.sql.Date.valueOf(LocalDate.parse(s));
            if (t == java.sql.Time.class) return java.sql.Time.valueOf(LocalTime.parse(s));
            if (t == Date.class) return Date.from(parseDateTime(s).toInstant(ZoneOffset.UTC));
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (RuntimeException e) { // DateTimeParseException, ArithmeticException...
            throw new IllegalArgumentException("Invalid value '" + s + "'", e);
        }
        throw new IllegalArgumentException("Unsupported type " + type.getSimpleName());
    }

    /** Java value -> JSON-friendly value. */
    public static Object toJson(Object v) {
        if (v == null) return null;
        if (v instanceof Enum<?> e) return e.name();
        if (v instanceof Boolean || v instanceof Number || v instanceof String) return v;
        if (v instanceof Character || v instanceof UUID) return v.toString();
        if (v instanceof java.sql.Timestamp ts) return LocalDateTime.ofInstant(ts.toInstant(), ZoneOffset.UTC).toString();
        if (v instanceof java.sql.Date d) return d.toLocalDate().toString();
        if (v instanceof java.sql.Time t) return t.toLocalTime().toString();
        if (v instanceof Date d) return LocalDateTime.ofInstant(Instant.ofEpochMilli(d.getTime()), ZoneOffset.UTC).toString();
        if (v instanceof Instant i) return LocalDateTime.ofInstant(i, ZoneOffset.UTC).toString();
        if (v instanceof OffsetDateTime o) return o.withOffsetSameInstant(ZoneOffset.UTC).toLocalDateTime().toString();
        if (v instanceof ZonedDateTime z) return z.withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime().toString();
        if (v instanceof byte[] b) return "[binary " + b.length + " bytes]";
        return v.toString();
    }

    private static LocalDateTime parseDateTime(String s) {
        try {
            return LocalDateTime.parse(s);
        } catch (RuntimeException e) {
            return OffsetDateTime.parse(s).withOffsetSameInstant(ZoneOffset.UTC).toLocalDateTime();
        }
    }

    private static Class<?> wrap(Class<?> t) {
        if (!t.isPrimitive()) return t;
        if (t == int.class) return Integer.class;
        if (t == long.class) return Long.class;
        if (t == boolean.class) return Boolean.class;
        if (t == double.class) return Double.class;
        if (t == float.class) return Float.class;
        if (t == short.class) return Short.class;
        if (t == byte.class) return Byte.class;
        if (t == char.class) return Character.class;
        return t;
    }
}
