package com.uxplima.uxmlib.text.style;

import static org.assertj.core.api.Assertions.assertThat;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;

import org.junit.jupiter.api.Test;

/** A title is painted where it carries no colour of its own, and keeps the colours it does carry. */
class StyleTokensTest {

    private final Theme theme = Theme.defaults();

    @Test
    void aBareTitleIsPainted() {
        Component painted = StyleTokens.paint(theme, Component.text("Level"), "header");

        assertThat(painted.color()).isNotNull();
    }

    @Test
    void theBareWordsOfAPartlyColouredTitleArePaintedAndTheColouredPartIsKept() {
        Component title = Component.text("Level ").append(Component.text("3", NamedTextColor.YELLOW));

        Component painted = StyleTokens.paint(theme, title, "header");

        assertThat(painted.color()).isNotNull().isNotEqualTo(NamedTextColor.YELLOW);
        assertThat(painted.children().get(0).color()).isEqualTo(NamedTextColor.YELLOW);
    }

    @Test
    void aTitleThatChoseItsOwnColourKeepsIt() {
        Component title = Component.text("Gold", NamedTextColor.GOLD);

        assertThat(StyleTokens.paint(theme, title, "header").color()).isEqualTo(NamedTextColor.GOLD);
    }
}
