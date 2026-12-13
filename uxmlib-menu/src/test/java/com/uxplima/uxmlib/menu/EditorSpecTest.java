package com.uxplima.uxmlib.menu;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import net.kyori.adventure.text.Component;

import org.junit.jupiter.api.Test;

class EditorSpecTest {

    private static EditorSpec.Builder base() {
        return EditorSpec.builder()
                .layout(EntityEditorLayout.codeDefault(List.of(11, 15), 22))
                .title((viewer, subject) -> Component.text("settings"))
                .valueLore("value")
                .properties(subject -> List.of());
    }

    @Test
    void anEditorHasABackButtonByDefault() {
        EditorSpec spec = base().backName("back").onBack(viewer -> {}).build();

        assertThat(spec.hasBack()).isTrue();
        assertThat(spec.backName()).isEqualTo("back");
    }

    @Test
    void anEditorWithNothingBehindItDrawsNoBackButton() {
        EditorSpec spec = base().withoutBack().build();

        assertThat(spec.hasBack()).isFalse();
        assertThat(spec.backName()).isEmpty();
    }

    @Test
    void anEditorWithoutABackButtonNamesNoBackLabel() {
        assertThatThrownBy(() -> base().withoutBack().backName("back").build())
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void anEditorWithoutABackButtonGatesItsDeleteItself() {
        assertThatThrownBy(() -> base().withoutBack()
                        .onDelete("delete", "delete this?", (viewer, subject) -> {})
                        .build())
                .isInstanceOf(IllegalStateException.class);

        assertThat(base().withoutBack()
                        .onDelete("delete", (viewer, subject) -> {})
                        .build()
                        .deleteName())
                .contains("delete");
    }

    @Test
    void aDeleteButtonCarriesTheWordsUnderItsTitle() {
        EditorSpec spec = base().backName("back")
                .onBack(viewer -> {})
                .onDelete("delete", "delete this?", (viewer, subject) -> {})
                .deleteLore("delete-lore")
                .build();

        assertThat(spec.deleteLore()).isEqualTo("delete-lore");
    }

    @Test
    void aDeleteButtonWithoutWordsIsDrawnAsItsName() {
        EditorSpec spec = base().backName("back")
                .onBack(viewer -> {})
                .onDelete("delete", "delete this?", (viewer, subject) -> {})
                .build();

        assertThat(spec.deleteLore()).isEmpty();
    }

    @Test
    void anEditorWithoutADeleteButtonHasNoDeleteWords() {
        assertThatThrownBy(() -> base().backName("back")
                        .onBack(viewer -> {})
                        .deleteLore("delete-lore")
                        .build())
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void anEditorWithABackButtonStillNeedsItsLabel() {
        assertThatThrownBy(() -> base().onBack(viewer -> {}).build()).isInstanceOf(NullPointerException.class);
    }
}
