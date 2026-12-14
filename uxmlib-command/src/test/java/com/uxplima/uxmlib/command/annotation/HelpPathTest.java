package com.uxplima.uxmlib.command.annotation;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class HelpPathTest {

    @Test
    void aHelpLineIsNamedByItsWordsWithoutItsArguments() {
        assertThat(HelpRenderer.pathOf("lang", new HelpRenderer.Entry("set <language>", "", "")))
                .isEqualTo("lang.set");
        assertThat(HelpRenderer.pathOf("plots", new HelpRenderer.Entry("board plant <kind> [count]", "", "")))
                .isEqualTo("plots.board.plant");
        assertThat(HelpRenderer.pathOf("lang", new HelpRenderer.Entry("", "", "")))
                .isEqualTo("lang");
    }
}
