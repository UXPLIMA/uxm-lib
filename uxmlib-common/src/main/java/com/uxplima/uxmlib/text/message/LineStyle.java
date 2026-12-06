package com.uxplima.uxmlib.text.message;

import java.util.Locale;

/**
 * How a line an operator wrote in a configuration file is painted before it is drawn: the house style's roles
 * turned into what a client is sent, for the reader's language.
 *
 * <p>A catalogue is painted once, when it loads. A line from a hologram file, a menu file or an effect list is
 * not in the catalogue, so a {@link Messages} that draws one paints it with this first. A styler's
 * {@code tokens} method is the usual implementation.
 */
@FunctionalInterface
public interface LineStyle {

    /** Draws every line as written, for a house style that lives in the base tag resolver instead. */
    LineStyle NONE = (line, locale) -> line;

    /** {@code line} with the house style's roles painted for {@code locale}. */
    String paint(String line, Locale locale);
}
