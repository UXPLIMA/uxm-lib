package com.uxplima.uxmlib.gui.style;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

import com.uxplima.uxmlib.text.style.Theme;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.spongepowered.configurate.ConfigurateException;
import org.spongepowered.configurate.hocon.HoconConfigurationLoader;

/**
 * A tile's title, drawn for its slot, reads in its meaning's gradient when it means something and in the wheel's arc at
 * its slot otherwise, so neighbouring tiles differ and no menu file has to name a colour.
 */
class TilesTest {

    private static final String RED = "#ff2d55";
    private static final String GREEN = "#2bf5a0";
    private static final String YELLOW = "#ffe500";
    private static final String BLUE = "#00b4ff";
    private static final String PURPLE = "#a259ff";
    private static final String PINK = "#ff4fd8";
    private static final String DARK_RED = "#ff6a00";
    private static final String READING = "#8fd9ff";
    private static final String RANK = "#123456";

    private final Theme theme =
            theme("""
            roles {
              body = "#ffffff"
              icon = "#8a93a1"
              accent = "%s"
              value = "%s"
              bad = "%s"
              good = "%s"
              money = "%s"
            }
            wheel = [ "%s", "%s", "%s" ]
            gradients {
              header = [ "%s" ]
              bad = [ "%s", "%s" ]
            }
            glyphs { title = "◆" }
            """.formatted(BLUE, READING, RED, GREEN, YELLOW, BLUE, PURPLE, PINK, YELLOW, RED, DARK_RED));

    @Test
    void neighbouringPlainTitlesTakeDifferentArcsOfTheWheel() {
        List<TextColor> first = colours(Tiles.head(theme, Component.text("Today"), 0));
        List<TextColor> second = colours(Tiles.head(theme, Component.text("Last 7 days"), 1));

        assertThat(first.get(0)).isEqualTo(TextColor.fromHexString(BLUE));
        assertThat(second.get(0)).isEqualTo(TextColor.fromHexString(PURPLE));
    }

    @Test
    void aTitleInAReadingColourTakesTheWheelInsteadOfStayingFlat() {
        Component title = MiniMessage.miniMessage().deserialize("<color:" + READING + ">Last 30 days");

        List<TextColor> drawn = colours(Tiles.head(theme, title, 2));

        assertThat(drawn).doesNotContain(TextColor.fromHexString(READING));
        assertThat(drawn.get(0)).isEqualTo(TextColor.fromHexString(PINK));
    }

    @Test
    void aDangerTitleReadsInTheDangerGradientInEverySlot() {
        Component title = MiniMessage.miniMessage().deserialize("<color:" + RED + ">Delete hologram");

        for (int slot = 0; slot < 6; slot++) {
            List<TextColor> drawn = colours(Tiles.head(theme, title, slot));
            assertThat(drawn.get(0)).isEqualTo(TextColor.fromHexString(RED));
            assertThat(drawn.get(drawn.size() - 1)).isNotEqualTo(TextColor.fromHexString(RED));
        }
    }

    @Test
    void aMeaningWithNoGradientOfItsOwnFallsToTheWheel() {
        Component title = MiniMessage.miniMessage().deserialize("<color:" + GREEN + ">Balance");

        assertThat(colours(Tiles.head(theme, title, 1)).get(0)).isEqualTo(TextColor.fromHexString(PURPLE));
    }

    @Test
    void aTitleInAColourOfItsOwnKeepsIt() {
        Component title = MiniMessage.miniMessage().deserialize("<color:" + RANK + ">Admin");

        assertThat(colours(Tiles.head(theme, title, 0))).containsOnly(TextColor.fromHexString(RANK));
    }

    @Test
    void theTitleKeepsItsWords() {
        Component title = MiniMessage.miniMessage().deserialize("<color:" + RED + ">Delete <b>hologram</b>");

        assertThat(PlainTextComponentSerializer.plainText().serialize(Tiles.head(theme, title, 3)))
                .contains("Delete hologram");
    }

    /** The colour of every non-blank word in {@code line} after the glyph, in reading order. */
    private static List<TextColor> colours(Component line) {
        List<TextColor> out = new ArrayList<>();
        collect(line, null, out);
        // The glyph is drawn first in the icon colour and is not part of the title.
        return out.subList(1, out.size());
    }

    private static void collect(Component node, @Nullable TextColor inherited, List<TextColor> out) {
        @Nullable TextColor colour = node.color() != null ? node.color() : inherited;
        if (node instanceof TextComponent text && !text.content().isBlank() && colour != null) {
            out.add(colour);
        }
        for (Component child : node.children()) {
            collect(child, colour, out);
        }
    }

    private static Theme theme(String hocon) {
        try {
            return Theme.from(HoconConfigurationLoader.builder().buildAndLoadString(hocon));
        } catch (ConfigurateException broken) {
            throw new IllegalStateException(broken);
        }
    }
}
