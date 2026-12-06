package com.uxplima.uxmlib.text.message;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Locale;
import java.util.Map;

import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

import org.junit.jupiter.api.Test;

/** A line an operator wrote in a file is drawn in the house style, as a catalogue line is. */
class OperatorLinesTest {

    private static final Locale TURKISH = Locale.forLanguageTag("tr");
    private static final TextColor STEEL = TextColor.color(0x9AA5BE);
    private static final TextColor SLATE = TextColor.color(0x6B7886);

    /** The role {@code <muted>} as a theme paints it: one colour for Turkish readers, another for the rest. */
    private static final LineStyle MUTED =
            (line, locale) -> line.replace("<muted>", TURKISH.equals(locale) ? "<#6B7886>" : "<#9AA5BE>");

    private static final LocaleSource READS_TURKISH = new LocaleSource() {
        @Override
        public Locale defaultLocale() {
            return Locale.ENGLISH;
        }

        @Override
        public Locale localeOf(Audience viewer) {
            return TURKISH;
        }
    };

    private static MessageCatalog catalogue() {
        return new MessageCatalog(Map.of(Locale.ENGLISH, Map.of("sign.owner", "<green>Owner")), Locale.ENGLISH);
    }

    private static Messages messages(LocaleSource locales, LineStyle lines) {
        return new Messages(catalogue(), locales, Map.of(), TagResolver.empty(), lines);
    }

    private static String plain(Component drawn) {
        return PlainTextComponentSerializer.plainText().serialize(drawn);
    }

    @Test
    void anOperatorLineIsPaintedInTheViewersLanguage() {
        Component drawn = messages(READS_TURKISH, MUTED).renderLine(Audience.empty(), "<muted>Steve");

        assertThat(plain(drawn)).isEqualTo("Steve");
        assertThat(drawn.color()).isEqualTo(SLATE);
    }

    @Test
    void anOperatorLineForALanguageIsPaintedForThatLanguage() {
        Component drawn = messages(READS_TURKISH, MUTED).renderLine(Locale.ENGLISH, null, "<muted>Steve");

        assertThat(plain(drawn)).isEqualTo("Steve");
        assertThat(drawn.color()).isEqualTo(STEEL);
    }

    @Test
    void aCatalogueLineIsNotPaintedASecondTime() {
        LineStyle everything = (line, locale) -> "painted again";

        Component drawn = messages(LocaleSource.ofDefault(Locale.ENGLISH), everything)
                .renderLine(Audience.empty(), "@sign.owner");

        assertThat(plain(drawn)).isEqualTo("Owner");
    }

    @Test
    void aReloadKeepsTheLineStyle() {
        Messages messages = messages(LocaleSource.ofDefault(Locale.ENGLISH), MUTED);

        messages.reload(catalogue(), LocaleSource.ofDefault(Locale.ENGLISH), Map.of(), TagResolver.empty());

        assertThat(messages.renderLine(Audience.empty(), "<muted>Steve").color())
                .isEqualTo(STEEL);
    }

    @Test
    void withoutALineStyleAnOperatorLineIsDrawnAsWritten() {
        Messages messages = new Messages(catalogue(), LocaleSource.ofDefault(Locale.ENGLISH));

        assertThat(plain(messages.renderLine(Audience.empty(), "<muted>Steve"))).isEqualTo("<muted>Steve");
    }
}
