package com.uxplima.uxmlib.command.annotation;

import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;

import com.uxplima.uxmlib.common.Durations;
import com.uxplima.uxmlib.text.message.LocaleSource;

/**
 * Every sentence the command layer says to a sender on its own behalf: the refusals, the argument
 * rejections, the internal-error line, the help chrome. Implement it to answer in the sender's language;
 * ignore it and the library keeps saying what it always said.
 *
 * <p>Each method receives the {@code locale} of the sender being answered rather than a server-wide setting,
 * because a server has players who do not share one language. Each also receives the <em>values</em>: the
 * bad input, the allowed ones, the time left, never a finished English sentence, since no other language
 * reliably puts those words in the same order and a caller handed a rendered string would have to take it
 * apart to translate it.
 *
 * <p>Register one on the registry the rest of the command layer already comes from:
 *
 * <pre>{@code
 * ParamResolvers resolvers = ParamResolvers.withDefaults()
 *         .messages(new MyCatalogueBackedMessages(catalog))
 *         .locales(LocaleSource.ofDefault(Locale.forLanguageTag("tr")));
 * }</pre>
 *
 * <p>Every method has a default, so an implementation overrides only the lines it cares about. The defaults
 * are the English the library shipped before this seam existed, which is what makes adopting it optional.
 *
 * <p>The help page routes its whole line through here, colours and separator included, not only its chrome.
 * A generated help page is text a player reads that no plugin repository contains, so a style pass that
 * reads a plugin's own resources cannot see it and cannot fix it; the seam is the only place it can be
 * fixed from.
 */
public interface CommandMessages {

    /** The built-in English messages, used when a registry has none of its own. */
    static CommandMessages english() {
        return new CommandMessages() {};
    }

    /**
     * Messages read from {@code messages}, the consumer's own catalog, under the {@link CommandLine} keys.
     *
     * <p>This is what a plugin with a message catalog wants: every line below comes out in the sender's
     * language and in the plugin's palette, and an operator can re-word any of it in their language file
     * without a build. Implement the interface by hand only for a line these keys do not cover.
     *
     * <p>The sender's language is the catalog's own answer, so a player who chose a language in any plugin of
     * ours is answered, sent their command words and given their {@code Locale} parameter in it, and not in
     * their client's. A registry given {@link ParamResolvers#locales(LocaleSource)} keeps that source instead.
     *
     * <pre>{@code
     * ParamResolvers resolvers = ParamResolvers.withDefaults()
     *         .messages(CommandMessages.fromCatalogue(messages));
     * }</pre>
     */
    static CommandMessages fromCatalogue(com.uxplima.uxmlib.text.message.Messages messages) {
        return new CatalogueCommandMessages(messages);
    }

    /**
     * Who reads these lines in which language, when the messages know it better than a client does. A registry
     * with no {@link ParamResolvers#locales(LocaleSource) locales} of its own asks here first.
     */
    default Optional<LocaleSource> readers() {
        return Optional.empty();
    }

    /**
     * A sender ran a verb they are meant to have and do not.
     *
     * <p>Reached only for a node whose registered default is {@code true}, which is how a descriptor says a
     * verb belongs to every player. A node an operator holds hides its branch instead, and nothing is sent.
     */
    default Component noPermission(Locale locale) {
        Objects.requireNonNull(locale, "locale");
        return red("You do not have permission to do that.");
    }

    /** A player-only command was run from the console or a command block. */
    default Component playerOnly(Locale locale) {
        Objects.requireNonNull(locale, "locale");
        return red("Only a player can run this command.");
    }

    /**
     * An argument was rejected by its resolver or a validator.
     *
     * @param argument the argument's declared name
     * @param input the raw text the sender gave for it
     * @param reason the resolver's own explanation; may be empty when it gave none
     */
    default Component invalidValue(Locale locale, String argument, String input, String reason) {
        Objects.requireNonNull(locale, "locale");
        Component message = red("Invalid value '" + input + "' for <" + argument + ">");
        return reason.isEmpty() ? message : message.append(red(": " + reason));
    }

    /**
     * An argument was rejected because it is not one of a known set: an enum constant, say.
     *
     * @param allowed the accepted values, spelled the way tab-completion offers them
     */
    default Component notOneOf(Locale locale, String argument, String input, List<String> allowed) {
        return invalidValue(locale, argument, input, "expected one of " + String.join(", ", allowed));
    }

    /** An argument was rejected with no per-argument context: a flag value, say. */
    default Component invalidArgument(Locale locale, String detail) {
        Objects.requireNonNull(locale, "locale");
        return red(detail.isEmpty() ? "Invalid argument." : detail);
    }

    /** The handler threw. The real cause is logged server-side; this is what the sender sees. */
    default Component internalError(Locale locale) {
        Objects.requireNonNull(locale, "locale");
        return red("An internal error occurred while running this command.");
    }

    /** The sender ran a {@code @Cooldown} branch again before its window expired. */
    default Component onCooldown(Locale locale, Duration remaining) {
        Objects.requireNonNull(locale, "locale");
        Objects.requireNonNull(remaining, "remaining");
        return red("You must wait " + Durations.format(remaining) + " before using this again.");
    }

    /**
     * Words no command takes were typed after {@code command}. The line is sent before the commands there are,
     * so the sender reads that what they typed did nothing rather than taking the list for its answer.
     *
     * @param command the command the words were typed after, without the slash, e.g. {@code plots board}
     * @param words everything that was typed after it
     */
    default Component unknownWords(Locale locale, String command, String words) {
        Objects.requireNonNull(locale, "locale");
        return red("There is no /" + command + " " + words + ".");
    }

    /**
     * The first line of what a word that cannot end the command answers when run on its own, above one line
     * for each command it leads to, laid out like a help page.
     */
    default Component usageHeader(Locale locale) {
        Objects.requireNonNull(locale, "locale");
        return Component.text("Usage:", NamedTextColor.YELLOW);
    }

    /** The header line of a help page, e.g. {@code /home help (1/3)}. */
    default Component helpHeader(Locale locale, String command, int page, int pages) {
        Objects.requireNonNull(locale, "locale");
        return Component.text("/" + command + " help (" + page + "/" + pages + ")", NamedTextColor.YELLOW);
    }

    /**
     * The clickable command on a help line, e.g. {@code /town create <name>}. The click and the hover are the
     * renderer's; the wording and the colour are yours.
     */
    default Component helpCommand(Locale locale, String command) {
        Objects.requireNonNull(locale, "locale");
        return Component.text(command, NamedTextColor.WHITE);
    }

    /**
     * What sits between a help line's command and its description. Its own method because punctuation is not
     * neutral: a server whose style guide bans a character cannot strip it from text that lives in this jar,
     * so the library has to let it be replaced rather than pick one for everybody.
     */
    default Component helpSeparator(Locale locale) {
        Objects.requireNonNull(locale, "locale");
        return Component.text(" - ", NamedTextColor.GRAY);
    }

    /**
     * A branch's {@code @Subcommand} description, as the help line and its hover show it. The words are the
     * consumer's own and are passed through unchanged; what this decides is how they are painted.
     */
    default Component helpDescription(Locale locale, String description) {
        Objects.requireNonNull(locale, "locale");
        return Component.text(description, NamedTextColor.GRAY);
    }

    /**
     * A branch's description, for the help line {@code path} names: by its keys in {@code commands.conf}
     * ({@code lang.lang-set}), or by its words ({@code lang.set}) when it is not read from there. A consumer whose
     * catalogue holds the description in the reader's language answers with it; the default paints the words the
     * {@code @Subcommand} wrote.
     */
    default Component helpDescription(Locale locale, String path, String description) {
        Objects.requireNonNull(path, "path");
        return helpDescription(locale, description);
    }

    /**
     * One help line. The click that writes the command into the chat box and the hover are the renderer's; the wording
     * and the colours are yours. The default puts {@link #helpCommand}, {@link #helpSeparator} and
     * {@link #helpDescription(Locale, String, String)} side by side.
     */
    default Component helpEntry(Locale locale, HelpEntry entry) {
        Objects.requireNonNull(locale, "locale");
        Objects.requireNonNull(entry, "entry");
        StringBuilder command = new StringBuilder("/").append(entry.command());
        for (HelpEntry.Argument argument : entry.arguments()) {
            command.append(' ').append(argument.written(argument.name()));
        }
        Component line = helpCommand(locale, command.toString());
        return entry.description().isEmpty()
                ? line
                : Component.empty()
                        .append(line)
                        .append(helpSeparator(locale))
                        .append(helpDescription(locale, entry.path(), entry.description()));
    }

    /** The hover on a help line. */
    default Component helpFillHint(Locale locale) {
        Objects.requireNonNull(locale, "locale");
        return Component.text("Click to fill in this command");
    }

    /** The hover on a help page-navigation arrow. */
    default Component helpPageHint(Locale locale, int page) {
        Objects.requireNonNull(locale, "locale");
        return Component.text("Page " + page);
    }

    /** The button under a help page that goes back one page. */
    default Component helpPrevious(Locale locale) {
        Objects.requireNonNull(locale, "locale");
        return Component.text("« prev", NamedTextColor.AQUA);
    }

    /** The button under a help page that goes on one page. */
    default Component helpNext(Locale locale) {
        Objects.requireNonNull(locale, "locale");
        return Component.text("next »", NamedTextColor.AQUA);
    }

    private static Component red(String text) {
        return Component.text(text, NamedTextColor.RED);
    }
}
