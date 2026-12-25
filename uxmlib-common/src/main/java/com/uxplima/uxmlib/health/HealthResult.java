package com.uxplima.uxmlib.health;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

import com.uxplima.uxmlib.text.message.MessageKey;
import org.jspecify.annotations.Nullable;

/**
 * What one check found: a severity and one sentence an operator reads.
 *
 * <p>The sentence is the whole value of the surface, so it says what was found rather than what was asked:
 * "answered in 4 ms" and not "storage ok", "two crate files did not read" and not "content warn".
 *
 * <p>A sentence given as a {@link MessageKey} is read in the operator's language by {@link HealthLines}. {@code message}
 * is then the same sentence in the key's own English, for a log.
 *
 * @param status how bad it is
 * @param message the sentence, in English
 * @param line the catalogue line the sentence comes from, or {@code null} for one written in the code
 * @param values what fills the line's placeholders, by name
 */
public record HealthResult(
        HealthStatus status, String message, @Nullable MessageKey line, Map<String, String> values) {

    public HealthResult {
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(message, "message");
        values = Map.copyOf(Objects.requireNonNull(values, "values"));
    }

    /** A sentence written in the code, the same for every reader. */
    public HealthResult(HealthStatus status, String message) {
        this(status, message, null, Map.of());
    }

    /** It works. */
    public static HealthResult ok(String message) {
        return new HealthResult(HealthStatus.OK, message);
    }

    /** It works, in the operator's language. {@code values} is a placeholder's name, then its value, and so on. */
    public static HealthResult ok(MessageKey line, Object... values) {
        return of(HealthStatus.OK, line, values);
    }

    /** It works and something is not as the operator meant it. */
    public static HealthResult warn(String message) {
        return new HealthResult(HealthStatus.WARN, message);
    }

    /** It works and something is not as the operator meant it, in the operator's language. */
    public static HealthResult warn(MessageKey line, Object... values) {
        return of(HealthStatus.WARN, line, values);
    }

    /** It does not work. */
    public static HealthResult fail(String message) {
        return new HealthResult(HealthStatus.FAIL, message);
    }

    /** It does not work, in the operator's language. */
    public static HealthResult fail(MessageKey line, Object... values) {
        return of(HealthStatus.FAIL, line, values);
    }

    private static HealthResult of(HealthStatus status, MessageKey line, Object... values) {
        Objects.requireNonNull(line, "line");
        if (values.length % 2 != 0) {
            throw new IllegalArgumentException(line.path() + " was given a placeholder without a value");
        }
        Map<String, String> filled = new LinkedHashMap<>();
        String message = line.defaultTemplate();
        for (int i = 0; i < values.length; i += 2) {
            String name = String.valueOf(values[i]);
            String value = String.valueOf(values[i + 1]);
            filled.put(name, value);
            message = message.replace("<" + name + ">", value);
        }
        return new HealthResult(status, message, line, filled);
    }
}
