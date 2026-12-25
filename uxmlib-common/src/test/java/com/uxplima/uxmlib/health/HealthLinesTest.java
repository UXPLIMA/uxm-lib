package com.uxplima.uxmlib.health;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Locale;
import java.util.Map;

import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

import com.uxplima.uxmlib.text.message.LocaleSource;
import com.uxplima.uxmlib.text.message.MessageCatalog;
import com.uxplima.uxmlib.text.message.MessageKey;
import com.uxplima.uxmlib.text.message.Messages;
import org.junit.jupiter.api.Test;

class HealthLinesTest {

    private static final MessageKey READ = MessageKey.of("doctor.pads.read", "<count> pad types");

    private final Messages messages = new Messages(
            new MessageCatalog(
                    Map.of(
                            Locale.ENGLISH,
                            Map.of(
                                    "doctor.pads.read",
                                    "<count> zıplatıcı türü",
                                    "doctor.check.placed-pads",
                                    "bloklar")),
                    Locale.ENGLISH),
            LocaleSource.ofDefault(Locale.ENGLISH));

    private final HealthLines lines = new HealthLines(messages, "doctor.check");

    @Test
    void aReportIsReadFromTheCatalogue() {
        HealthReport.Entry entry = report("placed pads", HealthResult.ok(READ, "count", 12));

        assertThat(plain(lines.name(Audience.empty(), entry))).isEqualTo("bloklar");
        assertThat(plain(lines.said(Audience.empty(), entry))).isEqualTo("12 zıplatıcı türü");
        assertThat(entry.result().message()).isEqualTo("12 pad types");
    }

    @Test
    void whatTheCatalogueLacksIsShownAsWritten() {
        HealthReport.Entry entry = report("storage", HealthResult.fail("refused <host>"));

        assertThat(plain(lines.name(Audience.empty(), entry))).isEqualTo("storage");
        assertThat(plain(lines.said(Audience.empty(), entry))).isEqualTo("refused <host>");
    }

    private static HealthReport.Entry report(String name, HealthResult result) {
        return new HealthReport(List.of(new HealthReport.Entry(name, result)))
                .entries()
                .getFirst();
    }

    private static String plain(Component text) {
        return PlainTextComponentSerializer.plainText().serialize(text);
    }
}
