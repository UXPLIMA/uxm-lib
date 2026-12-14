package com.uxplima.uxmlib.text.style;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Locale;

import org.junit.jupiter.api.Test;
import org.spongepowered.configurate.CommentedConfigurationNode;
import org.spongepowered.configurate.serialize.SerializationException;

class StylerTokensTest {

    private static Styler englishInSmallCapitals() throws SerializationException {
        CommentedConfigurationNode node = CommentedConfigurationNode.root();
        node.node("small-caps", "en").set(true);
        node.node("small-caps", "ru").set(false);
        return new Styler(Theme.from(node));
    }

    @Test
    void aLineAnOperatorWroteKeepsItsCapsMarkerWhereTheLanguageIsWrittenInSmallCapitals()
            throws SerializationException {
        String styled = englishInSmallCapitals().tokens("Log in <caps>before the bar runs out</caps>", Locale.ENGLISH);

        assertThat(styled).contains("Log in").contains("<caps>before the bar runs out</caps>");
    }

    @Test
    void aLanguageThatKeepsItsLettersLosesTheMarker() throws SerializationException {
        String styled = englishInSmallCapitals().tokens("<caps>Войди</caps>", Locale.forLanguageTag("ru"));

        assertThat(styled).isEqualTo("Войди");
    }
}
