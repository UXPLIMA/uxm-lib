package com.uxplima.uxmlib.command.annotation;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import io.papermc.paper.command.brigadier.CommandSourceStack;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.uxplima.uxmlib.command.Cmd;
import com.uxplima.uxmlib.command.Sender;
import com.uxplima.uxmlib.command.annotation.annotations.Arg;
import com.uxplima.uxmlib.command.annotation.annotations.FromConfig;
import com.uxplima.uxmlib.command.annotation.annotations.Permission;
import com.uxplima.uxmlib.command.annotation.annotations.Subcommand;

/**
 * Renders a command's help: one clickable line per branch the sender may use, paginated. Each line suggests
 * its command on click (so the player can fill in the arguments) and shows its description on hover; a footer
 * offers clickable previous/next page buttons that re-run {@code /root help <page>}. Branches whose permission
 * the sender lacks are filtered out before paging, so help never advertises (or pages past) a command they
 * cannot run. The page-arithmetic is delegated to {@link HelpPages}; this only lays the slice out as
 * components.
 */
final class HelpRenderer {

    private HelpRenderer() {}

    /** How many help lines a page shows before the previous/next footer. */
    static final int PER_PAGE = 7;

    /**
     * A single help line: how the branch is invoked, its description, the permission gating it, and the config key
     * that names it whatever the operator calls the command ({@code lang.lang-set}); empty for a branch no config
     * file names.
     */
    record Entry(String usage, String description, String permission, String key) {

        Entry(String usage, String description, String permission) {
            this(usage, description, permission, "");
        }
    }

    /** A {@code help [page]} node that lists the visible branches of {@code root}, paginated, when run. */
    static LiteralArgumentBuilder<CommandSourceStack> helpLiteral(
            String root, List<BranchModel> branches, ParamResolvers resolvers) {
        List<Entry> entries = entriesOf(branches);
        return Cmd.literal("help")
                .executes(ctx -> show(ctx, root, entries, 1, resolvers))
                .then(Cmd.argument("page", IntegerArgumentType.integer(1))
                        .executes(ctx ->
                                show(ctx, root, entries, IntegerArgumentType.getInteger(ctx, "page"), resolvers)));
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
        List<Entry> open = entriesOf(below);
        List<Entry> entries = open.isEmpty() ? entriesOf(below, true) : open;
        return ctx -> {
            CommandSourceStack source = ctx.getSource();
            Locale locale = resolvers.locales().localeOf(Sender.audience(source));
            CommandMessages messages = resolvers.messages();
            List<Entry> visible = visibleTo(source, entries);
            Sender.of(source)
                    .send(visible.isEmpty() ? messages.noPermission(locale) : usage(root, visible, messages, locale));
            return 0; // nothing ran, so a command block or a chained command sees a failure
        };
    }

    /** The first help page, for a command word that does nothing of its own. */
    static com.mojang.brigadier.Command<CommandSourceStack> firstPage(
            String root, List<BranchModel> branches, ParamResolvers resolvers) {
        List<Entry> entries = entriesOf(branches);
        return ctx -> show(ctx, root, entries, 1, resolvers);
    }

    /** The usage reply as one component: the header, then one clickable line per entry. */
    static Component usage(String root, List<Entry> entries, CommandMessages messages, Locale locale) {
        Component message = messages.usageHeader(locale);
        for (Entry entry : entries) {
            message = message.append(line(root, entry, messages, locale));
        }
        return message;
    }

    /**
     * The help lines for {@code branches}, with any {@code @Secret} branch omitted. Reads each branch's
     * effective annotation views (with any {@link AnnotationReplacer} applied), so a replacer-supplied
     * permission or description shows in help just like a declared one. Package-private for tests.
     */
    static List<Entry> entriesOf(List<BranchModel> branches) {
        return entriesOf(branches, false);
    }

    private static List<Entry> entriesOf(List<BranchModel> branches, boolean secretsToo) {
        List<Entry> entries = new ArrayList<>();
        for (BranchModel branch : branches) {
            if (!secretsToo && Secrets.isSecret(branch)) {
                continue; // @Secret branches are kept off the generated help page
            }
            AnnotatedView methodView = branch.methodView();
            Subcommand sub = java.util.Objects.requireNonNull(methodView.get(Subcommand.class), "@Subcommand");
            Permission permission = methodView.get(Permission.class);
            entries.add(new Entry(
                    usageOf(branch, sub),
                    sub.description(),
                    permission == null ? "" : permission.value(),
                    keyOf(branch)));
        }
        return entries;
    }

    /** The command's key and the branch's key in {@code commands.conf}, or empty when either is not read from it. */
    private static String keyOf(BranchModel branch) {
        FromConfig command = branch.classView().get(FromConfig.class);
        FromConfig word = branch.methodView().get(FromConfig.class);
        return command == null || word == null ? "" : command.value() + "." + word.value();
    }

    /** The usage path of a branch: its literal path plus {@code <name>}/{@code [name]} per argument. */
    private static String usageOf(BranchModel branch, Subcommand sub) {
        StringBuilder usage = new StringBuilder(sub.value());
        for (ArgBinder.ParamArg pa : branch.args()) {
            Arg arg = pa.arg();
            if (usage.length() > 0) {
                usage.append(' ');
            }
            usage.append(arg.optional() ? "[" + arg.value() + "]" : "<" + arg.value() + ">");
        }
        return usage.toString();
    }

    /** Filter the entries the sender may use, render the requested page, and send it. */
    private static int show(
            CommandContext<CommandSourceStack> ctx,
            String root,
            List<Entry> entries,
            int page,
            ParamResolvers resolvers) {
        CommandSourceStack source = ctx.getSource();
        List<Entry> visible = visibleTo(source, entries);
        Locale locale = resolvers.locales().localeOf(Sender.audience(source));
        Sender.of(source).send(render(root, visible, page, PER_PAGE, resolvers.messages(), locale));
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
     * previous/next footer when there is more than one page. Pure (no Brigadier, no live sender), so the
     * layout (clickable lines, page footer) is unit-tested directly.
     */
    static Component render(String root, List<Entry> entries, int page, int perPage) {
        return render(root, entries, page, perPage, CommandMessages.english(), Locale.ENGLISH);
    }

    /** The same page, with the chrome (header and hovers) rendered through {@code messages} for {@code locale}. */
    static Component render(
            String root, List<Entry> entries, int page, int perPage, CommandMessages messages, Locale locale) {
        int clamped = HelpPages.clamp(page, entries.size(), perPage);
        int pages = HelpPages.pageCount(entries.size(), perPage);
        Component message = messages.helpHeader(locale, root, clamped, pages);
        for (Entry entry : HelpPages.slice(entries, clamped, perPage)) {
            message = message.append(line(root, entry, messages, locale));
        }
        Component footer = footer(root, clamped, pages, messages, locale);
        return footer == null ? message : message.append(footer);
    }

    /**
     * One clickable help line: suggests its command on click and shows the description on hover. Only the
     * newline and the two events are the renderer's own; the command, the separator and the description are
     * rendered by {@code messages}, so a consumer decides how its own help page reads and how it is painted.
     */
    private static Component line(String root, Entry entry, CommandMessages messages, Locale locale) {
        String command = "/" + root + (entry.usage().isEmpty() ? "" : " " + entry.usage());
        Component usage = messages.helpCommand(locale, command)
                .clickEvent(ClickEvent.suggestCommand(command))
                .hoverEvent(HoverEvent.showText(hoverText(root, entry, messages, locale)));
        Component line = Component.text("\n").append(usage);
        if (entry.description().isEmpty()) {
            return line;
        }
        Component described = messages.helpDescription(locale, pathOf(root, entry), entry.description());
        return line.append(messages.helpSeparator(locale)).append(described);
    }

    /**
     * What a catalogue names a help line's description by. A command read from {@code commands.conf} is named by its
     * keys there ({@code lang.lang-set}), so a renamed word keeps its description. Any other is named by its words
     * without the arguments: {@code lang.set} for {@code /lang set <language>}.
     */
    static String pathOf(String root, Entry entry) {
        if (!entry.key().isEmpty()) {
            return entry.key();
        }
        StringBuilder path = new StringBuilder(root);
        for (String word : entry.usage().split(" ", -1)) {
            if (word.isEmpty() || word.startsWith("<") || word.startsWith("[")) {
                continue;
            }
            path.append('.').append(word);
        }
        return path.toString();
    }

    private static Component hoverText(String root, Entry entry, CommandMessages messages, Locale locale) {
        // The description's words are the consumer's own and are shown as written; the stand-in for a missing
        // one, and the styling of both, belong to the message layer.
        return entry.description().isEmpty()
                ? messages.helpFillHint(locale)
                : messages.helpDescription(locale, pathOf(root, entry), entry.description());
    }

    /** A previous/next footer that re-runs {@code /root help <page>}; {@code null} for a single-page list. */
    private static @org.jspecify.annotations.Nullable Component footer(
            String root, int page, int pages, CommandMessages messages, Locale locale) {
        if (pages <= 1) {
            return null;
        }
        Component footer = Component.newline();
        if (page > 1) {
            footer = footer.append(pageButton(root, messages.helpPrevious(locale), page - 1, messages, locale));
        }
        if (page > 1 && page < pages) {
            footer = footer.append(Component.text("  "));
        }
        if (page < pages) {
            footer = footer.append(pageButton(root, messages.helpNext(locale), page + 1, messages, locale));
        }
        return footer;
    }

    private static Component pageButton(
            String root, Component label, int target, CommandMessages messages, Locale locale) {
        return label.clickEvent(ClickEvent.runCommand("/" + root + " help " + target))
                .hoverEvent(HoverEvent.showText(messages.helpPageHint(locale, target)));
    }
}
