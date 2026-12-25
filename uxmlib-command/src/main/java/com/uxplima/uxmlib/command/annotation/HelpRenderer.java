package com.uxplima.uxmlib.command.annotation;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import io.papermc.paper.command.brigadier.CommandSourceStack;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.uxplima.uxmlib.command.Cmd;
import com.uxplima.uxmlib.command.Sender;
import com.uxplima.uxmlib.command.annotation.annotations.Command;
import com.uxplima.uxmlib.command.annotation.annotations.FromConfig;
import com.uxplima.uxmlib.command.annotation.annotations.Permission;
import com.uxplima.uxmlib.command.annotation.annotations.Subcommand;

/**
 * Renders a command's help: one clickable line per branch the sender may use, paginated. Each line suggests
 * its command on click (so the player can fill in the arguments) and shows its description on hover; a footer
 * offers clickable previous/next page buttons that open the page they name. Branches whose permission
 * the sender lacks are filtered out before paging, so help never advertises (or pages past) a command they
 * cannot run. The page-arithmetic is delegated to {@link HelpPages}; this only lays the slice out as
 * components.
 */
final class HelpRenderer {

    private HelpRenderer() {}

    /** How the help page is opened, and how many commands it lists. */
    record Page(String word, int size) {}

    /** One command, and the permission that shows it. */
    record Entry(HelpEntry line, String permission) {}

    /** The node {@code word} opens the help page with, {@code [page]} after it. */
    static LiteralArgumentBuilder<CommandSourceStack> helpLiteral(
            String word, Page help, String root, List<BranchModel> branches, ParamResolvers resolvers) {
        List<Entry> entries = entriesOf(root, branches);
        return Cmd.literal(word)
                .executes(ctx -> show(ctx, root, entries, 1, help, resolvers))
                .then(Cmd.argument("page", IntegerArgumentType.integer(1))
                        .executes(ctx -> show(
                                ctx, root, entries, IntegerArgumentType.getInteger(ctx, "page"), help, resolvers)));
    }

    /**
     * What a word that cannot end the command answers when it is run on its own: one line for each command it
     * leads to that the sender may use, so a player who typed {@code /plots board} or forgot an argument is
     * shown how to go on and never Brigadier's "Unknown or incomplete command".
     *
     * <p>A {@code @Secret} branch is listed only when nothing else lies below the word: the sender has typed
     * its words already, so naming the arguments it takes advertises nothing.
     */
    static com.mojang.brigadier.Command<CommandSourceStack> usage(
            String root, List<BranchModel> below, ParamResolvers resolvers) {
        List<Entry> open = entriesOf(root, below);
        List<Entry> entries = open.isEmpty() ? entriesOf(root, below, true) : open;
        return ctx -> {
            CommandSourceStack source = ctx.getSource();
            Locale locale = resolvers.locales().localeOf(Sender.audience(source));
            CommandMessages messages = resolvers.messages();
            List<Entry> visible = visibleTo(source, entries);
            Sender.of(source)
                    .send(visible.isEmpty() ? messages.noPermission(locale) : usage(visible, messages, locale));
            return 0; // nothing ran, so a command block or a chained command sees a failure
        };
    }

    /** The first help page, for a command word that does nothing of its own. */
    static com.mojang.brigadier.Command<CommandSourceStack> firstPage(
            Page help, String root, List<BranchModel> branches, ParamResolvers resolvers) {
        List<Entry> entries = entriesOf(root, branches);
        return ctx -> show(ctx, root, entries, 1, help, resolvers);
    }

    /** The usage reply as one component: the header, then one clickable line per entry. */
    static Component usage(List<Entry> entries, CommandMessages messages, Locale locale) {
        Component message = messages.usageHeader(locale);
        for (Entry entry : entries) {
            message = message.append(line(entry.line(), messages, locale));
        }
        return message;
    }

    /**
     * The help lines for {@code branches}, with any {@code @Secret} branch omitted. Reads each branch's
     * effective annotation views (with any {@link AnnotationReplacer} applied), so a replacer-supplied
     * permission or description shows in help just like a declared one. Package-private for tests.
     */
    static List<Entry> entriesOf(String root, List<BranchModel> branches) {
        return entriesOf(root, branches, false);
    }

    private static List<Entry> entriesOf(String root, List<BranchModel> branches, boolean secretsToo) {
        List<Entry> entries = new ArrayList<>();
        for (BranchModel branch : branches) {
            if (!secretsToo && Secrets.isSecret(branch)) {
                continue; // @Secret branches are kept off the generated help page
            }
            Permission permission = branch.methodView().get(Permission.class);
            entries.add(new Entry(lineOf(root, branch), permission == null ? "" : permission.value()));
        }
        // The methods come in no order a reader could follow. By name, the bare command is first and the words that
        // begin alike stand together.
        entries.sort(Comparator.comparing(entry -> entry.line().command()));
        return entries;
    }

    private static HelpEntry lineOf(String root, BranchModel branch) {
        String command = branch.path().isEmpty() ? root : root + " " + branch.path();
        List<HelpEntry.Argument> arguments = branch.args().stream()
                .map(arg -> new HelpEntry.Argument(arg.arg().value(), arg.arg().optional()))
                .toList();
        return new HelpEntry(pathOf(command, branch), command, arguments, descriptionOf(branch));
    }

    /** The branch's own description; the command's, for the bare command that has none of its own. */
    private static String descriptionOf(BranchModel branch) {
        Subcommand sub = Objects.requireNonNull(branch.methodView().get(Subcommand.class), "@Subcommand");
        if (!sub.description().isEmpty() || !branch.path().isEmpty()) {
            return sub.description();
        }
        Command command = branch.classView().get(Command.class);
        return command == null ? "" : command.description();
    }

    /** The key a catalogue describes the bare command under, beside the keys of its branches. */
    static final String BARE = "root";

    /**
     * What a catalogue names a help line's description by. A command read from {@code commands.conf} is named by its
     * keys there ({@code lang.lang-set}, and {@code lang.root} for {@code /lang} alone), so a renamed word keeps its
     * description. Any other is named by its words: {@code lang.set} for {@code /lang set <language>}.
     */
    private static String pathOf(String words, BranchModel branch) {
        FromConfig command = branch.classView().get(FromConfig.class);
        FromConfig word = branch.methodView().get(FromConfig.class);
        if (command != null && word != null) {
            return command.value() + "." + word.value();
        }
        if (branch.path().isEmpty()) {
            return (command == null ? words : command.value()) + "." + BARE;
        }
        return words.replace(' ', '.');
    }

    /** Filter the entries the sender may use, render the requested page, and send it. */
    private static int show(
            CommandContext<CommandSourceStack> ctx,
            String root,
            List<Entry> entries,
            int page,
            Page help,
            ParamResolvers resolvers) {
        CommandSourceStack source = ctx.getSource();
        List<Entry> visible = visibleTo(source, entries);
        Locale locale = resolvers.locales().localeOf(Sender.audience(source));
        Sender.of(source).send(render(root, visible, page, help, resolvers.messages(), locale));
        return Cmd.OK;
    }

    private static List<Entry> visibleTo(CommandSourceStack source, List<Entry> entries) {
        List<Entry> visible = new ArrayList<>();
        for (Entry entry : entries) {
            if (entry.permission().isEmpty() || source.getSender().hasPermission(entry.permission())) {
                visible.add(entry);
            }
        }
        return visible;
    }

    /**
     * The full help page as one component: a header, every clickable line on the (clamped) {@code page}, and a
     * previous/next footer when there is more than one page.
     */
    static Component render(
            String root, List<Entry> entries, int page, Page help, CommandMessages messages, Locale locale) {
        int perPage = help.size();
        int clamped = HelpPages.clamp(page, entries.size(), perPage);
        int pages = HelpPages.pageCount(entries.size(), perPage);
        Component message = messages.helpHeader(locale, root, clamped, pages);
        for (Entry entry : HelpPages.slice(entries, clamped, perPage)) {
            message = message.append(line(entry.line(), messages, locale));
        }
        Component footer = footer(root + " " + help.word(), clamped, pages, messages, locale);
        return footer == null ? message : message.append(footer);
    }

    /**
     * One clickable help line. A click writes the command into the chat box, with a space after it when it takes
     * something. Only the newline, the click and the hover are the renderer's own; {@code messages} words and paints
     * the line.
     */
    private static Component line(HelpEntry entry, CommandMessages messages, Locale locale) {
        String typed = "/" + entry.command() + (entry.arguments().isEmpty() ? "" : " ");
        return Component.newline()
                .append(messages.helpEntry(locale, entry)
                        .clickEvent(ClickEvent.suggestCommand(typed))
                        .hoverEvent(HoverEvent.showText(messages.helpFillHint(locale))));
    }

    /** A previous/next footer that runs {@code /<opens> <page>}; {@code null} for a single-page list. */
    private static @org.jspecify.annotations.Nullable Component footer(
            String opens, int page, int pages, CommandMessages messages, Locale locale) {
        if (pages <= 1) {
            return null;
        }
        Component footer = Component.newline();
        if (page > 1) {
            footer = footer.append(pageButton(opens, messages.helpPrevious(locale), page - 1, messages, locale));
        }
        if (page > 1 && page < pages) {
            footer = footer.append(Component.text("  "));
        }
        if (page < pages) {
            footer = footer.append(pageButton(opens, messages.helpNext(locale), page + 1, messages, locale));
        }
        return footer;
    }

    private static Component pageButton(
            String opens, Component label, int target, CommandMessages messages, Locale locale) {
        return label.clickEvent(ClickEvent.runCommand("/" + opens + " " + target))
                .hoverEvent(HoverEvent.showText(messages.helpPageHint(locale, target)));
    }
}
