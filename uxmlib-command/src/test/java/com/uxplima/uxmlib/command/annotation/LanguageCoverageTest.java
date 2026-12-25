package com.uxplima.uxmlib.command.annotation;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import com.uxplima.uxmlib.text.message.MessageKey;
import org.junit.jupiter.api.Test;

class LanguageCoverageTest {

    @Test
    void everyLineAFileLacksIsNamedWithItsLanguage() {
        assertThat(LanguageCoverage.missing(
                        HelpPageTest.LangCommand.class, List.of(MessageKey.of("greeting", "Hello"))))
                .contains(
                        "tr: greeting",
                        "tr: command.argument.language",
                        "tr: command.description.lang.lang-reset",
                        "en: command.help-entry")
                .doesNotContain("en: greeting", "tr: command.description.lang.lang-set", "en: command.help-separator");
    }
}
