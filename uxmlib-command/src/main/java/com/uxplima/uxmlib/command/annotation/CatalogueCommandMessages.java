package com.uxplima.uxmlib.command.annotation;

import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

import com.uxplima.uxmlib.common.Durations;
import com.uxplima.uxmlib.text.Text;
import com.uxplima.uxmlib.text.message.LocaleSource;
import com.uxplima.uxmlib.text.message.MessageKey;
import com.uxplima.uxmlib.text.message.Messages;

/**
 * The command layer's lines, worded and painted by the consumer's own message catalog.
 *
 * <p>Every method answers with a {@link CommandLine} key, so these lines are translated with the rest of the
 * plugin and its palette owns them. A value that comes from outside (a command, a description, whatever the
 * sender typed) is inserted unparsed: it may hold angle brackets, and a usage line like
 * {@code /tags set <name>} must be shown and never obeyed.
 *
 * <p>The template is read straight off the catalog rather than through {@link Messages#render}, because the
 * command layer knows the sender's locale but has no {@code Audience} to ask. The catalog is already styled
 * when it is loaded, so this is a parse and nothing more.
 */
final class CatalogueCommandMessages implements CommandMessages {

    /** Where the catalog names an argument for a language: {@code command.argument.<name>}. */
    static final String ARGUMENT = "command.argument.";

    private final Messages messages;

    CatalogueCommandMessages(Messages messages) {
        this.messages = Objects.requireNonNull(messages, "messages");
    }

    /** The catalog's own readers: the language the player chose in any plugin of ours, or their client's. */
    @Override
    public Optional<LocaleSource> readers() {
        return Optional.of(messages.locales());
    }

    @Override
    public Component playerOnly(Locale locale) {
        return line(CommandLine.PLAYER_ONLY, locale);
    }

    @Override
    public Component noPermission(Locale locale) {
        return line(CommandLine.NO_PERMISSION, locale);
    }

    @Override
    public Component invalidValue(Locale locale, String argument, String input, String reason) {
        if (reason.isEmpty()) {
            return line(
                    CommandLine.INVALID_VALUE,
                    locale,
                    Text.placeholder("argument", named(argument, locale)),
                    Text.placeholder("input", input));
        }
        return line(
                CommandLine.INVALID_VALUE_WHY,
                locale,
                Text.placeholder("argument", named(argument, locale)),
                Text.placeholder("input", input),
                Text.placeholder("reason", reason));
    }

    @Override
    public Component notOneOf(Locale locale, String argument, String input, List<String> allowed) {
        return line(
                CommandLine.NOT_ONE_OF,
                locale,
                Text.placeholder("argument", named(argument, locale)),
                Text.placeholder("input", input),
                Text.placeholder("allowed", String.join(", ", allowed)));
    }

    @Override
    public Component invalidArgument(Locale locale, String detail) {
        return detail.isEmpty()
                ? line(CommandLine.BAD_ARGUMENT, locale)
                : line(CommandLine.INVALID_ARGUMENT, locale, Text.placeholder("detail", detail));
    }

    @Override
    public Component internalError(Locale locale) {
        return line(CommandLine.INTERNAL_ERROR, locale);
    }

    @Override
    public Component onCooldown(Locale locale, Duration remaining) {
        return line(CommandLine.ON_COOLDOWN, locale, Text.placeholder("time", Durations.format(remaining)));
    }

    @Override
    public Component unknownWords(Locale locale, String command, String words) {
        return line(
                CommandLine.UNKNOWN_WORDS,
                locale,
                Text.placeholder("command", command),
                Text.placeholder("words", words));
    }

    @Override
    public Component usageHeader(Locale locale) {
        return line(CommandLine.USAGE_HEADER, locale);
    }

    @Override
    public Component helpHeader(Locale locale, String command, int page, int pages) {
        return line(
                CommandLine.HELP_HEADER,
                locale,
                Text.placeholder("command", command),
                Text.placeholder("page", String.valueOf(page)),
                Text.placeholder("pages", String.valueOf(pages)));
    }

    @Override
    public Component helpCommand(Locale locale, String command) {
        return line(CommandLine.HELP_COMMAND, locale, Text.placeholder("command", command));
    }

    @Override
    public Component helpSeparator(Locale locale) {
        return line(CommandLine.HELP_SEPARATOR, locale);
    }

    @Override
    public Component helpDescription(Locale locale, String description) {
        return line(CommandLine.HELP_DESCRIPTION, locale, Text.placeholder("description", description));
    }

    /** Where the catalog writes a help line's description for a language: {@code command.description.<path>}. */
    static final String DESCRIPTION = "command.description.";

    /**
     * The description under {@code command.description.<path>} in the reader's language, when the catalogue has one;
     * the words the {@code @Subcommand} wrote otherwise. The catalogue's own line is the operator's, so its colours are
     * painted; the code's words are shown as written.
     */
    @Override
    public Component helpDescription(Locale locale, String path, String description) {
        return line(
                CommandLine.HELP_DESCRIPTION,
                locale,
                Text.component("description", described(locale, path, description)));
    }

    /** The whole line from {@link CommandLine#HELP_ENTRY}, or from its three parts in a catalogue without it. */
    @Override
    public Component helpEntry(Locale locale, HelpEntry entry) {
        if (!messages.catalog().declares(CommandLine.HELP_ENTRY.path())) {
            return CommandMessages.super.helpEntry(locale, entry);
        }
        StringBuilder arguments = new StringBuilder();
        for (HelpEntry.Argument argument : entry.arguments()) {
            arguments.append(' ').append(argument.written(named(argument.name(), locale)));
        }
        Component description = described(locale, entry.path(), entry.description());
        boolean bare =
                PlainTextComponentSerializer.plainText().serialize(description).isBlank();
        return line(
                bare ? CommandLine.HELP_ENTRY_BARE : CommandLine.HELP_ENTRY,
                locale,
                Text.placeholder("command", entry.command()),
                Text.placeholder("arguments", arguments.toString()),
                Text.component("description", description));
    }

    private Component described(Locale locale, String path, String description) {
        String key = DESCRIPTION + path;
        return messages.catalog().declares(key)
                ? line(new Described(key, description), locale)
                : Component.text(description);
    }

    @Override
    public Component helpFillHint(Locale locale) {
        return line(CommandLine.HELP_FILL_HINT, locale);
    }

    @Override
    public Component helpPageHint(Locale locale, int page) {
        return line(CommandLine.HELP_PAGE_HINT, locale, Text.placeholder("page", String.valueOf(page)));
    }

    @Override
    public Component helpPrevious(Locale locale) {
        return line(CommandLine.HELP_PREVIOUS, locale);
    }

    @Override
    public Component helpNext(Locale locale) {
        return line(CommandLine.HELP_NEXT, locale);
    }

    /**
     * An argument's name in the reader's language: the catalog's {@code command.argument.<name>} where it has
     * one, the name the code declared otherwise. Without it a Turkish reader was told about a "kind".
     */
    private String named(String argument, Locale locale) {
        if (argument.isBlank()) {
            return argument;
        }
        return messages.catalog().template(MessageKey.of(ARGUMENT + argument, argument), locale);
    }

    private Component line(MessageKey key, Locale locale, TagResolver... resolvers) {
        Objects.requireNonNull(locale, "locale");
        return Text.mini(messages.catalog().template(key, locale), resolvers);
    }

    /** A description's key, whose default is what the code wrote, which may be nothing. */
    private record Described(String path, String defaultTemplate) implements MessageKey {}
}
