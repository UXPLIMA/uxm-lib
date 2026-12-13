package com.uxplima.uxmlib.gui.style;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Locale;
import java.util.Map;

import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.TextColor;

import com.uxplima.uxmlib.text.message.LocaleSource;
import com.uxplima.uxmlib.text.message.MessageCatalog;
import com.uxplima.uxmlib.text.message.Messages;
import com.uxplima.uxmlib.text.style.Styler;
import com.uxplima.uxmlib.text.style.Theme;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.spongepowered.configurate.ConfigurateException;
import org.spongepowered.configurate.hocon.HoconConfigurationLoader;

/** A tile line whose colour is a wheel position reads in that position's arc, which is what a slot writes in. */
class MenuTilesTest {

    private static final String RED = "#ff2d55";
    private static final String YELLOW = "#ffe500";
    private static final String BLUE = "#00b4ff";

    private final MenuTiles tiles = new MenuTiles(
            new Messages(
                    new MessageCatalog(Map.of(Locale.ENGLISH, Map.of("menu.warps.title", "Warps")), Locale.ENGLISH),
                    LocaleSource.ofDefault(Locale.ENGLISH)),
            new Styler(theme()));

    @Test
    void aPositionPaintsTheTitleWithTheArcThere() {
        assertThat(firstTitleColour(tiles.lore(Audience.empty(), "tile:0 @menu.warps")))
                .isEqualTo(TextColor.fromHexString(RED));
        assertThat(firstTitleColour(tiles.lore(Audience.empty(), "tile:1 @menu.warps")))
                .isEqualTo(TextColor.fromHexString(YELLOW));
    }

    /** The colour of the first title letter: the first coloured word after the glyph. */
    private static @Nullable TextColor firstTitleColour(Component tile) {
        int[] seen = {0};
        return find(tile, null, seen);
    }

    private static @Nullable TextColor find(Component node, @Nullable TextColor inherited, int[] seen) {
        @Nullable TextColor colour = node.color() != null ? node.color() : inherited;
        if (node instanceof TextComponent text && !text.content().isBlank() && colour != null) {
            if (seen[0]++ == 1) {
                return colour;
            }
        }
        for (Component child : node.children()) {
            @Nullable TextColor found = find(child, colour, seen);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private static Theme theme() {
        try {
            return Theme.from(HoconConfigurationLoader.builder().buildAndLoadString("""
                            roles { body = "#ffffff", icon = "#8a93a1" }
                            wheel = [ "%s", "%s", "%s" ]
                            glyphs { title = "◆" }
                            """.formatted(RED, YELLOW, BLUE)));
        } catch (ConfigurateException broken) {
            throw new IllegalStateException(broken);
        }
    }
}
