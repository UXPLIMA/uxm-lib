package com.uxplima.uxmlib.text.style;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;

import com.uxplima.uxmlib.text.Text;
import org.jspecify.annotations.Nullable;

/**
 * Expands the style tokens of a message template into the MiniMessage a client is sent.
 *
 * <p>A catalog line names a role and never a colour: {@code <accent>}, {@code <value>}, {@code <body>}. Each
 * one becomes the colour {@link Theme} holds for that role. Three tokens insert text of their own rather than
 * wrapping it:
 *
 * <ul>
 *   <li>{@code <tag:'HOME'>}: the category prefix a chat line opens with: the word in bold, coloured by what
 *       the category is about, then the separator glyph in the dim colour;
 *   <li>{@code <etag:'ERROR'>}: the same prefix in the failure colour, whichever feature raised the line;
 *   <li>{@code <h:'REWARDS'>}: the bold header a lore block opens with, in the accent colour or in the
 *       theme's {@code header} gradient when it names one. It may name a gradient of its own instead:
 *       {@code <h:'REWARDS':mint>}.
 * </ul>
 *
 * <p>The label of a prefix lives in the template rather than here, because it is a word a player reads and a
 * translator has to be able to move it.
 *
 * <p>Anything that is not a token is copied through, so an operator keeps every MiniMessage tag: a click, a
 * hover, a font, and the placeholders the plugin fills in.
 */
public final class StyleTokens {

    /**
     * A labelled token: {@code <tag:'HOME'>}, {@code <tag:HOME>} or {@code <tag:"HOME">}, and a header with
     * a colour of its own: {@code <h:'HOME':good>} or {@code <h:'HOME':4>}.
     */
    private static final Pattern LABELLED = Pattern.compile(
            "(?<!\\\\)<(tag|etag|h|g):(?:'([^']*)'|\"([^\"]*)\"|([^:>]*))(?::([a-z0-9_-]+))?>",
            Pattern.CASE_INSENSITIVE);

    /** The gradient a {@code <h:>} header is painted with, when the theme names one. */
    private static final String HEADER = "header";

    /** The argument that asks for every colour of the wheel, in order, rather than one arc of it. */
    private static final String WHEEL = "wheel";

    /**
     * A colour token, opening or closing: {@code <accent>}, {@code </accent>}.
     *
     * <p>Digits and dashes are allowed because the roles of a theme are the server's own names, not a list
     * this class holds. A word that is not a role of the theme is left alone, so somebody else's tag survives.
     * A tag escaped with a backslash is text somebody typed, so neither pattern reads one.
     */
    private static final Pattern COLOUR = Pattern.compile("(?<!\\\\)</?([a-z0-9_-]+)>");

    private StyleTokens() {}

    /**
     * {@code template} with every token replaced by MiniMessage.
     *
     * @param smallCaps whether the label of a prefix is written in small capitals, which follows the language
     *     the line is being rendered for
     * @throws IllegalArgumentException when a prefix token carries no label, which would render as a bare
     *     separator with nothing in front of it
     */
    public static String expand(String template, Theme theme, boolean smallCaps) {
        return expand(template, theme, smallCaps, name -> false);
    }

    /**
     * The same, told which names carry a value the caller is going to supply.
     *
     * <p>This is the answer to a collision between a role and a value. {@code <level>} is a colour role in
     * {@code theme.conf} and it is also the natural name for a level number. Without it the colour pass runs
     * first, paints the token and consumes it, the value resolver then meets nothing to fill, and the sentence
     * still reads like a sentence: {@code Level  of 100}. Nothing throws, nothing logs, and no test that reads a
     * file can see it, because a token eaten by a role is a valid tag in a valid line.
     *
     * <p>A name this predicate answers for is left in the template for the value, on one condition: the template
     * must never close it. {@code <value>50</value>} is a colour and nothing else, because a value that is
     * inserted has nothing to close; a bare {@code <level>} with no {@code </level>} anywhere in the line is the
     * shape a value is written in. So a template that paints with a role keeps painting with it even when a
     * caller happens to supply the same name, and only the ambiguous shape yields.
     *
     * <p>A name that is neither a role of the theme nor supplied is left alone here as it always was, and
     * MiniMessage writes it out as the characters an operator typed. It is then visible on the screen, which is
     * the point: a token nobody answers has to look wrong.
     *
     * @param supplied answers true for a name the caller will resolve as a value at render time
     */
    public static String expand(String template, Theme theme, boolean smallCaps, Predicate<String> supplied) {
        Objects.requireNonNull(template, "template");
        Objects.requireNonNull(theme, "theme");
        Objects.requireNonNull(supplied, "supplied");
        return colours(labels(template, theme, smallCaps), theme, supplied);
    }

    /**
     * The role tokens of {@code template} that a value could have been meant by: named by the theme, opened in
     * the template, and closed nowhere in it.
     *
     * <p>It is what makes the collision reportable rather than silent where it cannot be avoided. A catalogue is
     * styled once when the plugin loads, and no value exists yet at that moment, so the pass cannot know that a
     * caller is about to supply {@code level}. Recording which names were open to that reading lets whoever holds
     * both halves at render time say so, and name the line.
     *
     * <p>A paired token is not in this set. {@code <value>50</value>} is a colour under any reading, and a caller
     * that also supplies a value called {@code value} has collided with nothing.
     */
    public static Set<String> valueShapedRoles(String template, Theme theme) {
        Objects.requireNonNull(template, "template");
        Objects.requireNonNull(theme, "theme");
        Set<String> closed = closedIn(template);
        Set<String> open = new LinkedHashSet<>();
        Matcher matcher = COLOUR.matcher(template);
        while (matcher.find()) {
            String role = matcher.group(1);
            if (matcher.group().charAt(1) != '/' && theme.hasColour(role) && !closed.contains(role)) {
                open.add(role);
            }
        }
        return open;
    }

    /** Every name {@code template} writes a closing tag for, whether or not the theme knows it. */
    private static Set<String> closedIn(String template) {
        Set<String> closed = new LinkedHashSet<>();
        Matcher matcher = COLOUR.matcher(template);
        while (matcher.find()) {
            if (matcher.group().charAt(1) == '/') {
                closed.add(matcher.group(1));
            }
        }
        return closed;
    }

    private static String labels(String template, Theme theme, boolean smallCaps) {
        Matcher matcher = LABELLED.matcher(template);
        StringBuilder out = new StringBuilder();
        while (matcher.find()) {
            String token = matcher.group(1).toLowerCase(Locale.ROOT);
            String label = firstOf(matcher.group(2), matcher.group(3), matcher.group(4));
            if (label.isBlank()) {
                throw new IllegalArgumentException("a <" + token + "> token needs a label: " + template);
            }
            matcher.appendReplacement(
                    out, Matcher.quoteReplacement(expanded(token, label, matcher.group(5), theme, smallCaps)));
        }
        matcher.appendTail(out);
        return out.toString();
    }

    private static String expanded(
            String token, String label, @Nullable String gradient, Theme theme, boolean smallCaps) {
        String text = smallCaps ? capsOutsideTags(label) : theme.wholeLabels() ? capsWhole(label) : label;
        return switch (token) {
            case "tag" -> prefix(text, theme.hex(theme.categoryRole(label)), theme);
            case "etag" -> prefix(text, theme.hex("bad"), theme);
            case "g" -> painted(label, stopsOf(theme, gradient), theme);
            default -> header(text, stopsOf(theme, gradient), theme);
        };
    }

    /**
     * The label in small capitals through the same letters pass as the prose, so every {@code <…>} tag in it is
     * copied as written and a placeholder keeps its spelling. A label may hold a placeholder,
     * {@code <h:'<contest>'>} or {@code <h:'{owner}'>}, or a colour a name carries; put into small capitals whole,
     * the tag became {@code <ᴄᴏɴᴛᴇꜱᴛ>}, which is no longer a tag, and the player read the word in angle brackets.
     */
    private static String capsOutsideTags(String label) {
        return Typography.apply(label, true);
    }

    /**
     * The label in small capitals when every letter of it has one, otherwise as written. In a language that keeps its
     * letters, {@code Warps} reads {@code ᴡᴀʀᴘꜱ} and {@code Größe} stays {@code Größe}: a label half converted reads
     * worse than one left alone. An ASCII letter that small capitals draw plainly ({@code x}) is not a letter left
     * out; one beyond ASCII that kept its form is, and that keeps the label as written.
     */
    private static String capsWhole(String label) {
        String converted = capsOutsideTags(label);
        int[] before = label.codePoints().toArray();
        int[] after = converted.codePoints().toArray();
        if (before.length != after.length) {
            return converted;
        }
        boolean changed = false;
        boolean kept = false;
        for (int index = 0; index < before.length; index++) {
            if (!Character.isLetter(before[index])) {
                continue;
            }
            if (before[index] == after[index]) {
                kept |= before[index] > 0x7F;
            } else {
                changed = true;
            }
        }
        return changed && kept ? label : converted;
    }

    /**
     * A component painted the way a {@code <h:'…'>} token is: across the theme's {@code header} gradient
     * when it names two stops or more, in the single stop when it names one, and in the accent colour when
     * it names none.
     */
    public static Component header(Theme theme, Component text) {
        return paint(theme, text, HEADER);
    }

    /**
     * {@code text} painted across the theme's gradient named {@code gradient}.
     *
     * <p>This is the seam a menu paints a tile title with, and the reason it takes a name rather than a
     * colour: which gradient a title takes is a decision about one interface, so it belongs to the file that
     * knows what the title is about, and a library that chose for the caller would paint a wardrobe and a
     * lobby list in the same order for reasons neither of them could see.
     *
     * <p>The name may be a gradient of the theme, a role, or a wheel position written in digits. A name the
     * theme does not know falls back to {@code header}, so a spelling mistake shows as the ordinary colour
     * rather than as no colour at all.
     *
     * <p>A component that already carries a colour anywhere inside it is handed back untouched. A header is
     * often not a literal (a lobby name, a rank, a player's chosen tag), and a value that arrived with a
     * colour of its own means it, so painting over it would lose the one thing that made it that value. The
     * check walks the whole component, because a colour a caller set on a child is just as deliberate as one
     * set on the root.
     */
    public static Component paint(Theme theme, Component text, String gradient) {
        Objects.requireNonNull(theme, "theme");
        Objects.requireNonNull(text, "text");
        Objects.requireNonNull(gradient, "gradient");
        return painted(theme, text, stopsOf(theme, gradient));
    }

    /**
     * {@code text} painted with the arc at {@code position} on the theme's wheel.
     *
     * <p>This is what a screen of tiles uses. The caller passes the position of the tile and names no colour
     * at all, so twelve tiles read as twelve headings and the file that lays them out stays free of colour. A
     * theme whose wheel is shorter than two colours falls back to the header, which is what a server that
     * never asked for the effect should see.
     */
    public static Component paint(Theme theme, Component text, int position) {
        Objects.requireNonNull(theme, "theme");
        Objects.requireNonNull(text, "text");
        List<TextColor> arc = theme.arc(position);
        return painted(theme, text, arc.isEmpty() ? theme.gradient(HEADER) : arc);
    }

    /**
     * {@code text} across {@code stops}: the gradient, the one stop flat, or the accent when there is none.
     *
     * <p>A text that already colours some of itself keeps those colours, and the words around them take the first
     * stop. A title such as {@code Level <value>3} used to come back untouched because its number was coloured, and
     * the word "Level" then read in the client's own purple lore colour.
     */
    private static Component painted(Theme theme, Component text, List<TextColor> stops) {
        if (coloured(text)) {
            return text.colorIfAbsent(stops.isEmpty() ? theme.colour("accent") : stops.get(0));
        }
        if (stops.size() < 2) {
            return text.color(stops.size() == 1 ? stops.get(0) : theme.colour("accent"));
        }
        StringBuilder tag = new StringBuilder("<gradient");
        for (TextColor stop : stops) {
            tag.append(':').append(hex(stop));
        }
        // The text goes in as the component it is, never written back into MiniMessage: a title is what a
        // site or a player typed, and a section sign in it made the parser throw and the window not open.
        return Text.paint(text, tag.append('>').toString());
    }

    /** Whether any part of {@code component} names a colour, root or child. */
    private static boolean coloured(Component component) {
        if (component.color() != null) {
            return true;
        }
        for (Component child : component.children()) {
            if (coloured(child)) {
                return true;
            }
        }
        return false;
    }

    /**
     * The stops a line paints with: a wheel position, then the gradient it named, then the role it named,
     * then the theme's header.
     *
     * <p>A number is a position on the theme's wheel, which is how a file that lays several headings out
     * gives each of them a colour without naming one: the hotbar writes {@code <h:'PvP':2>} in the slot it
     * writes the item, and a server that re-colours the wheel re-colours the bar with it.
     *
     * <p>A role is accepted because a title that wants one fixed colour should not need a gradient of one
     * stop declared for it. A name that is none of the three falls back to the header, so a spelling mistake
     * shows as the ordinary heading rather than as no colour at all.
     */
    private static List<TextColor> stopsOf(Theme theme, @Nullable String gradient) {
        if (gradient == null || HEADER.equalsIgnoreCase(gradient)) {
            return theme.gradient(HEADER);
        }
        if (WHEEL.equalsIgnoreCase(gradient)) {
            List<TextColor> wheel = theme.wheel();
            return wheel.size() < 2 ? theme.gradient(HEADER) : wheel;
        }
        Integer position = positionOf(gradient);
        if (position != null) {
            List<TextColor> arc = theme.arc(position);
            return arc.isEmpty() ? theme.gradient(HEADER) : arc;
        }
        List<TextColor> named = theme.gradient(gradient);
        if (!named.isEmpty()) {
            return named;
        }
        return theme.hasColour(gradient) ? List.of(theme.colour(gradient)) : theme.gradient(HEADER);
    }

    /**
     * {@code argument} as a wheel position, or {@code null} when it is a name.
     *
     * <p>Long runs of digits are read as a name rather than a number, because a wheel is a handful of
     * colours and a position of ten digits is a mistake, not a request.
     */
    private static @Nullable Integer positionOf(String argument) {
        if (argument.isEmpty() || argument.length() > 9) {
            return null;
        }
        for (int index = 0; index < argument.length(); index++) {
            if (!Character.isDigit(argument.charAt(index))) {
                return null;
            }
        }
        return Integer.valueOf(argument);
    }

    /**
     * A name painted across {@code stops}, with no bold and in the letters the file wrote.
     *
     * <p>A brand name is not a heading: it is the name of the server, in the writing the owner chose, so
     * this leaves the letters alone where {@code <h:>} makes them bold and writes them in small capitals.
     */
    private static String painted(String text, List<TextColor> stops, Theme theme) {
        if (stops.size() < 2) {
            return "<color:" + (stops.size() == 1 ? hex(stops.get(0)) : theme.hex("accent")) + ">" + text + "</color>";
        }
        StringBuilder tag = new StringBuilder("<gradient");
        for (TextColor stop : stops) {
            tag.append(':').append(hex(stop));
        }
        return tag.append('>').append(text).append("</gradient>").toString();
    }

    /**
     * A header: the gradient when it names two stops or more, and the flat accent otherwise. A one-stop
     * gradient is a flat colour, so an operator can switch the effect off by shortening the list rather than
     * by learning a second key.
     */
    private static String header(String text, List<TextColor> stops, Theme theme) {
        if (stops.size() < 2) {
            return bold(text, stops.size() == 1 ? hex(stops.get(0)) : theme.hex("accent"));
        }
        StringBuilder tag = new StringBuilder("<gradient");
        for (TextColor stop : stops) {
            tag.append(':').append(hex(stop));
        }
        return tag.append("><b>").append(text).append("</b></gradient>").toString();
    }

    private static String hex(TextColor colour) {
        return colour.asHexString().toLowerCase(Locale.ROOT);
    }

    /** The word, one ordinary space, then the separator. The gap before the body comes from the catalog. */
    private static String prefix(String label, String hex, Theme theme) {
        return bold(label, hex) + " <color:" + theme.hex("dim") + ">" + theme.separator() + "</color>";
    }

    private static String bold(String text, String hex) {
        return "<b><color:" + hex + ">" + text + "</color></b>";
    }

    private static String colours(String template, Theme theme, Predicate<String> supplied) {
        Set<String> spared = spared(template, theme, supplied);
        Matcher matcher = COLOUR.matcher(template);
        StringBuilder out = new StringBuilder();
        while (matcher.find()) {
            String role = matcher.group(1);
            if (!theme.hasColour(role)) {
                continue; // not a role of this theme, so it is somebody else's tag and is left alone
            }
            if (spared.contains(role)) {
                continue; // a value was supplied under this name, and the value wins
            }
            boolean closing = matcher.group().charAt(1) == '/';
            String replacement = closing ? "</color>" : "<color:" + theme.hex(role) + ">";
            matcher.appendReplacement(out, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(out);
        return out.toString();
    }

    /**
     * The roles this pass leaves for a value: the value-shaped ones the caller says it will supply.
     *
     * <p>Nothing is walked when the caller supplies nothing, which is every call the library made before this
     * existed and most of the calls it makes now.
     */
    private static Set<String> spared(String template, Theme theme, Predicate<String> supplied) {
        Set<String> shaped = valueShapedRoles(template, theme);
        if (shaped.isEmpty()) {
            return Set.of();
        }
        Set<String> spared = new LinkedHashSet<>();
        for (String role : shaped) {
            if (supplied.test(role)) {
                spared.add(role);
            }
        }
        return spared;
    }

    /** The first alternative the regex actually matched; the others are null by construction. */
    private static String firstOf(@Nullable String... values) {
        for (@Nullable String value : values) {
            if (value != null) {
                return value;
            }
        }
        return "";
    }
}
