package com.uxplima.uxmlib.health;

import java.util.Locale;
import java.util.Objects;

import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;

import com.uxplima.uxmlib.text.Text;
import com.uxplima.uxmlib.text.message.MessageKey;
import com.uxplima.uxmlib.text.message.Messages;

/**
 * A health report in the reader's language, from the plugin's own catalogue.
 *
 * <p>A check's name is read from {@code <names>.<name>}, its spaces as hyphens: {@code admin.doctor.check.placed-pads}
 * for the check {@code placed pads}. What it said is read from the line it answered with. Whatever the catalogue does
 * not hold is shown as the code wrote it.
 */
public final class HealthLines {

    private final Messages messages;
    private final String names;

    /** @param names the path the names of the checks sit under, as {@code admin.doctor.check} */
    public HealthLines(Messages messages, String names) {
        this.messages = Objects.requireNonNull(messages, "messages");
        this.names = Objects.requireNonNull(names, "names");
    }

    /** What the check answers about. */
    public Component name(Audience reader, HealthReport.Entry entry) {
        String path = names + "." + entry.name().toLowerCase(Locale.ROOT).replace(' ', '-');
        return messages.catalog().declares(path)
                ? messages.render(reader, MessageKey.of(path, entry.name()))
                : Component.text(entry.name());
    }

    /** What the check found. */
    public Component said(Audience reader, HealthReport.Entry entry) {
        HealthResult result = entry.result();
        MessageKey line = result.line();
        if (line == null) {
            return Component.text(result.message());
        }
        TagResolver[] values = result.values().entrySet().stream()
                .map(value -> Text.placeholder(value.getKey(), value.getValue()))
                .toArray(TagResolver[]::new);
        return messages.render(reader, line, values);
    }
}
