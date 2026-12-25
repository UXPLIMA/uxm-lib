package com.uxplima.uxmlib.command.annotation;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.bukkit.entity.Player;

import io.papermc.paper.command.brigadier.CommandSourceStack;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.tree.ArgumentCommandNode;
import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.LiteralCommandNode;
import com.uxplima.uxmlib.command.Cmd;
import com.uxplima.uxmlib.command.Gate;
import com.uxplima.uxmlib.command.Sender;
import com.uxplima.uxmlib.command.annotation.annotations.Command;
import com.uxplima.uxmlib.command.annotation.annotations.Permission;
import com.uxplima.uxmlib.scheduler.Scheduler;
import com.uxplima.uxmlib.text.message.LocaleSource;
import org.jspecify.annotations.Nullable;

/**
 * Walks a {@link CommandModel} and emits the Brigadier {@link LiteralCommandNode} the registrar registers.
 * This is the <em>only</em> class that touches Brigadier builders: the reflective scan produces the model,
 * and this translates model to nodes: building the literal spine innermost-out, nesting positional
 * arguments innermost-first (an optional one also ends the command so the shorter path dispatches), and
 * ending a flagged branch with one greedy {@link FlagArgumentType} node. Decoupling reflect &rarr; model
 * &rarr; render is what lets flags, server-less tests, and a future second surface target the model.
 */
final class BrigadierRenderer {

    private final ParamResolvers resolvers;
    private final Scheduler scheduler;

    BrigadierRenderer(ParamResolvers resolvers, Scheduler scheduler) {
        this.resolvers = resolvers;
        this.scheduler = scheduler;
    }

    /** Render {@code model} into its registrable Brigadier tree. */
    LiteralCommandNode<CommandSourceStack> render(CommandModel model) {
        Command command = model.command();
        LiteralArgumentBuilder<CommandSourceStack> root = Cmd.literal(command.name());
        Permission classPermission = model.classPermission();
        Gate rootGate = rootWord(model.branches());
        if (classPermission != null) {
            rootGate = rootGate.and(Gate.visibility(classPermission.value()));
        }
        root.requires(rootGate);
        Map<String, Gate> words = sharedWords(model.branches());
        for (BranchModel branch : model.branches()) {
            attachBranch(root, model.handler(), branch, command.name(), words);
        }
        HelpRenderer.Page help = new HelpRenderer.Page(command.helpWord(), command.helpPageSize());
        if (command.help()) {
            helpWords(command, model.branches())
                    .forEach((word, may) ->
                            root.then(HelpRenderer.helpLiteral(word, help, command.name(), model.branches(), resolvers)
                                    .requires(may)));
        }
        if (root.getCommand() == null) {
            // The command's own word always runs: with no bare branch of its own it shows what the command does.
            root.executes(
                    command.help()
                            ? HelpRenderer.firstPage(help, command.name(), model.branches(), resolvers)
                            : HelpRenderer.usage(command.name(), model.branches(), resolvers));
        }
        LiteralCommandNode<CommandSourceStack> node = root.build();
        List<Route> routes = routesOf(model.branches());
        answerIncomplete(node, List.of(), command.name(), routes);
        answerStray(node, List.of(), command.name(), routes, command.help() ? help : null);
        return node;
    }

    /**
     * Every word that opens the help page, with who is shown it. A word one of the command's own branches starts with
     * stays that branch's, except the help word itself, which was always there.
     */
    private Map<String, Gate> helpWords(Command command, List<BranchModel> branches) {
        Map<String, Gate> words = new LinkedHashMap<>();
        words.put(command.helpWord(), Gate.open());
        Set<String> taken = new HashSet<>();
        for (BranchModel branch : branches) {
            if (branch.literals().length > 0) {
                spellingsOf(branch, branch.literals()).forEach(spelling -> taken.add(spelling[0]));
            }
        }
        for (String alias : command.helpAliases()) {
            if (!taken.contains(alias)) {
                words.putIfAbsent(alias, Gate.open());
            }
        }
        Map<String, List<String>> localized = new LinkedHashMap<>();
        for (String raw : command.helpLocalizedAliases()) {
            LocaleTags.entry(raw)
                    .filter(entry -> !taken.contains(entry.word()))
                    .ifPresent(entry -> localized
                            .computeIfAbsent(entry.word(), ignored -> new ArrayList<>())
                            .add(entry.tag()));
        }
        localized.forEach((word, tags) -> words.putIfAbsent(word, readersOf(tags)));
        return words;
    }

    /** The argument that takes whatever was typed where the command expected nothing more, or no such word. */
    private static final String STRAY = "words";

    /**
     * Give every node that takes no argument an answer for words it was not written to take: an unknown
     * subcommand, or more after a command that is complete. Brigadier otherwise answers both with its own
     * "Incorrect argument for command", in English and in its colours, and the sender is left to guess
     * what the command does take.
     *
     * <p>The answer is the usage of every command below the node, so {@code /plots tga} lists the
     * commands of {@code /plots} and {@code /plots info now} shows how {@code /plots info} is written. A
     * node that already takes an argument is left alone: its own argument reads the word, and the error
     * it gives is about the value. A greedy node has nothing after it to answer.
     */
    private void answerStray(
            CommandNode<CommandSourceStack> node,
            List<String> path,
            String rootName,
            List<Route> routes,
            HelpRenderer.@Nullable Page help) {
        for (CommandNode<CommandSourceStack> child : List.copyOf(node.getChildren())) {
            List<String> at = new ArrayList<>(path);
            at.add(child.getName());
            answerStray(child, at, rootName, routes, null);
        }
        if (takesTheRest(node)
                || node.getChildren().stream().anyMatch(child -> child instanceof ArgumentCommandNode<?, ?>)) {
            return;
        }
        List<BranchModel> below = routes.stream()
                .filter(route -> route.names().size() >= path.size()
                        && route.names().subList(0, path.size()).equals(path))
                .map(Route::branch)
                .distinct()
                .toList();
        if (below.isEmpty()) {
            return;
        }
        com.mojang.brigadier.Command<CommandSourceStack> listing = help == null
                ? HelpRenderer.usage(rootName, below, resolvers)
                : HelpRenderer.firstPage(help, rootName, below, resolvers);
        // The words are named first: a help page on its own reads as the command's answer, and the sender is left
        // thinking it ran and did nothing. The command is what was typed before them, values and all.
        com.mojang.brigadier.Command<CommandSourceStack> answer = ctx -> {
            CommandSourceStack source = ctx.getSource();
            Locale locale = resolvers.locales().localeOf(Sender.audience(source));
            String words = StringArgumentType.getString(ctx, STRAY);
            String input = ctx.getInput();
            String command = input.substring(0, Math.max(0, input.length() - words.length()))
                    .strip();
            if (command.startsWith("/")) {
                command = command.substring(1);
            }
            Sender.of(source).send(resolvers.messages().unknownWords(locale, command, words));
            listing.run(ctx);
            return 0; // nothing ran, so a command block or a chained command sees a failure
        };
        node.addChild(Cmd.argument(STRAY, StringArgumentType.greedyString())
                .executes(answer)
                .build());
    }

    /** Whether {@code node} reads everything after it, so nothing can be left over. */
    private static boolean takesTheRest(CommandNode<CommandSourceStack> node) {
        if (!(node instanceof ArgumentCommandNode<CommandSourceStack, ?> argument)) {
            return false;
        }
        return argument.getType() instanceof FlagArgumentType
                || (argument.getType() instanceof StringArgumentType string
                        && string.getType() == StringArgumentType.StringType.GREEDY_PHRASE);
    }

    /** One way of writing a branch: the names of the nodes on its path, words then arguments. */
    private record Route(BranchModel branch, List<String> names) {}

    private static List<Route> routesOf(List<BranchModel> branches) {
        List<Route> routes = new ArrayList<>();
        for (BranchModel branch : branches) {
            String[] literals = branch.literals();
            List<String[]> spellings = new ArrayList<>();
            if (literals.length == 0) {
                spellings.add(literals);
            } else {
                spellings.addAll(spellingsOf(branch, literals));
                branch.localizedAliases().forEach((word, tags) -> {
                    String[] spelling = literals.clone();
                    spelling[spelling.length - 1] = word;
                    spellings.add(spelling);
                });
            }
            for (String[] spelling : spellings) {
                List<String> names = new ArrayList<>(Arrays.asList(spelling));
                branch.args().forEach(arg -> names.add(arg.name()));
                routes.add(new Route(branch, List.copyOf(names)));
            }
        }
        return routes;
    }

    /**
     * Give every node that cannot end the command an answer of its own: the commands it leads to. Brigadier
     * otherwise answers {@code /plots board} or a command one argument short with its own "Unknown or
     * incomplete command", in English and in its colours.
     *
     * <p>Brigadier keeps one node per name, and adding a node under a name that is taken merges it into the
     * one already there and gives it the added node's executor. So the answer goes in only where no branch
     * ends, after the whole tree is built: put in while building, it would replace the executor of a branch
     * that ends at the same word and had been added first.
     */
    private void answerIncomplete(
            CommandNode<CommandSourceStack> node, List<String> path, String rootName, List<Route> routes) {
        for (CommandNode<CommandSourceStack> child : List.copyOf(node.getChildren())) {
            List<String> at = new ArrayList<>(path);
            at.add(child.getName());
            if (child.getCommand() == null && !child.getChildren().isEmpty()) {
                List<BranchModel> below = routes.stream()
                        .filter(route -> route.names().size() >= at.size()
                                && route.names().subList(0, at.size()).equals(at))
                        .map(Route::branch)
                        .distinct()
                        .toList();
                node.addChild(answering(child, HelpRenderer.usage(rootName, below, resolvers)));
            }
            answerIncomplete(child, at, rootName, routes);
        }
    }

    /** A bare node of the same name and kind as {@code node} whose only content is {@code answer}. */
    private static CommandNode<CommandSourceStack> answering(
            CommandNode<CommandSourceStack> node, com.mojang.brigadier.Command<CommandSourceStack> answer) {
        if (node instanceof ArgumentCommandNode<CommandSourceStack, ?> argument) {
            return Cmd.argument(argument.getName(), argument.getType())
                    .executes(answer)
                    .build();
        }
        return Cmd.literal(node.getName()).executes(answer).build();
    }

    /**
     * Who may see each word of each path, keyed by the path up to and including it.
     *
     * <p>Brigadier keeps one node per word, and when two branches bring the same word it keeps the requirement
     * of the one that came first. {@code lang}, {@code lang set} and an operator's {@code lang set-player} all
     * bring {@code lang}, so whichever was read first used to decide who saw the word at all. A word is open
     * here to anyone who may use any branch that passes through it. The executor refuses a sender who lacks a
     * branch's own node, so a shared word opened wider lets nobody run what they may not.
     */
    private Map<String, Gate> sharedWords(List<BranchModel> branches) {
        Map<String, Gate> words = new HashMap<>();
        for (BranchModel branch : branches) {
            String[] literals = branch.literals();
            if (literals.length == 0) {
                continue;
            }
            Gate may = visibilityOf(branch.permission());
            for (String[] spelling : spellingsOf(branch, literals)) {
                for (int depth = 1; depth <= spelling.length; depth++) {
                    words.merge(key(spelling, depth), may, Gate::or);
                }
            }
            branch.localizedAliases().forEach((word, tags) -> {
                String[] spelling = literals.clone();
                spelling[spelling.length - 1] = word;
                words.merge(key(spelling, spelling.length), may.and(readersOf(tags)), Gate::or);
            });
        }
        return words;
    }

    /**
     * Who may see the command's own word: anyone who may use any branch of it. The bare command's node used
     * to sit on this word, so a root kept for operators hid every player's branch below it. The executor of the
     * bare command still refuses a sender who lacks its node.
     */
    private static Gate rootWord(List<BranchModel> branches) {
        @Nullable Gate may = null;
        for (BranchModel branch : branches) {
            Gate own = visibilityOf(branch.permission());
            may = may == null ? own : may.or(own);
        }
        return may == null ? Gate.open() : may;
    }

    private static List<String[]> spellingsOf(BranchModel branch, String[] literals) {
        List<String[]> spellings = new ArrayList<>();
        spellings.add(literals);
        for (String alias : branch.aliases()) {
            String[] spelling = literals.clone();
            spelling[spelling.length - 1] = alias;
            spellings.add(spelling);
        }
        return spellings;
    }

    private static String key(String[] spelling, int depth) {
        return String.join(" ", Arrays.copyOf(spelling, depth));
    }

    private static Gate visibilityOf(@Nullable Permission permission) {
        return permission == null ? Gate.open() : Gate.visibility(permission.value());
    }

    private void attachBranch(
            LiteralArgumentBuilder<CommandSourceStack> root,
            Object handler,
            BranchModel branch,
            String rootName,
            Map<String, Gate> words) {
        String path = branch.path();
        String commandPath = path.isEmpty() ? rootName : rootName + ' ' + path;
        com.mojang.brigadier.Command<CommandSourceStack> executor = CommandExecutors.executorFor(
                handler, branch, branch.args(), branch.flags(), resolvers, commandPath, scheduler);
        ArgChain chain = buildArgChain(branch, executor);

        String[] literals = branch.literals();
        if (literals.length == 0) {
            attachRoot(root, branch, chain, executor);
            return;
        }
        attachSpine(root, literals, chain, executor, words);
        for (String alias : branch.aliases()) {
            String[] spelling = literals.clone();
            spelling[spelling.length - 1] = alias;
            // A builder is spent once it is built, so every spelling gets its own chain of nodes. They all
            // carry the one executor, so an alias runs the method the declared path runs.
            attachSpine(root, spelling, buildArgChain(branch, executor), executor, words);
        }
        branch.localizedAliases().forEach((word, tags) -> {
            String[] spelling = literals.clone();
            spelling[spelling.length - 1] = word;
            attachSpine(root, spelling, buildArgChain(branch, executor), executor, words);
        });
    }

    /**
     * Who a word for some languages is meant for: a player who reads one of them, by the language the plugin
     * says they read, and anything that is not a player. Brigadier sends a client only the nodes it may use,
     * so this is what keeps the word out of every other reader's completions.
     */
    private Gate readersOf(List<String> tags) {
        LocaleSource locales = resolvers.locales();
        return Gate.shownTo(sender -> {
            if (!(sender instanceof Player player)) {
                return true;
            }
            Locale reads = locales.localeOf(player);
            return tags.stream().anyMatch(tag -> LocaleTags.matches(tag, reads));
        });
    }

    /**
     * Attach one spelling of a branch. Every word on its path takes the requirement {@link #sharedWords} worked
     * out for it, so a word two branches share opens to the readers of both, and the branch's own last word
     * keeps its own node and, for a word in one language, its readers.
     */
    private void attachSpine(
            LiteralArgumentBuilder<CommandSourceStack> root,
            String[] literals,
            ArgChain chain,
            com.mojang.brigadier.Command<CommandSourceStack> executor,
            Map<String, Gate> words) {
        ArgumentBuilder<CommandSourceStack, ?> tail = Cmd.literal(literals[literals.length - 1]);
        applyChain(tail, chain, executor);
        tail.requires(requirementAt(words, literals, literals.length));
        for (int depth = literals.length - 1; depth >= 1; depth--) {
            LiteralArgumentBuilder<CommandSourceStack> parent = Cmd.literal(literals[depth - 1]);
            parent.then(tail);
            parent.requires(requirementAt(words, literals, depth));
            tail = parent;
        }
        root.then(tail);
    }

    private static Gate requirementAt(Map<String, Gate> words, String[] spelling, int depth) {
        return words.getOrDefault(key(spelling, depth), Gate.open());
    }

    /**
     * The bare command's arguments and flags keep its node: the word above them opens to every branch, and a
     * sender who may not run the bare command must not be offered what it takes.
     */
    private static void attachRoot(
            LiteralArgumentBuilder<CommandSourceStack> root,
            BranchModel branch,
            ArgChain chain,
            com.mojang.brigadier.Command<CommandSourceStack> executor) {
        Gate may = visibilityOf(branch.permission());
        if (chain.firstArg != null) {
            chain.firstArg.requires(may.and(Gate.of(chain.firstArg.getRequirement())));
        }
        if (chain.prefixFlags != null) {
            chain.prefixFlags.requires(may.and(Gate.of(chain.prefixFlags.getRequirement())));
        }
        applyChain(root, chain, executor);
    }

    /** Attach a branch's argument chain under {@code builder}, making it executable as the chain allows. */
    private static void applyChain(
            ArgumentBuilder<CommandSourceStack, ?> builder,
            ArgChain chain,
            com.mojang.brigadier.Command<CommandSourceStack> executor) {
        if (chain.firstArg != null) {
            builder.then(chain.firstArg);
            if (chain.prefixExecutable) {
                builder.executes(executor); // the first argument (or the flags node) is optional, so this runs too
            }
            if (chain.prefixFlags != null) {
                builder.then(chain.prefixFlags); // every optional argument may be left out and a flag written instead
            }
        } else {
            builder.executes(executor);
        }
    }

    /**
     * The outermost argument builder of a branch (or {@code null} when it takes no arguments and no flags),
     * whether the node above it must also end the command (a leading optional argument, or a branch that is
     * all flags: flags are always optional), and the flags node the caller attaches beside {@code firstArg}
     * when every positional argument may be left out.
     */
    private record ArgChain(
            @Nullable RequiredArgumentBuilder<CommandSourceStack, ?> firstArg,
            boolean prefixExecutable,
            @Nullable RequiredArgumentBuilder<CommandSourceStack, ?> prefixFlags) {}

    private ArgChain buildArgChain(BranchModel branch, com.mojang.brigadier.Command<CommandSourceStack> executor) {
        List<ArgBinder.ParamArg> args = branch.args();
        boolean hasFlags = branch.hasFlags();
        if (args.isEmpty()) {
            // No positional args: the branch is either bare (executor on the literal) or all-flags (the flags
            // node carries the executor and the literal above must run too).
            return new ArgChain(hasFlags ? flagsNode(branch, executor) : null, hasFlags, null);
        }
        RequiredArgumentBuilder<CommandSourceStack, ?> tail = hasFlags ? flagsNode(branch, executor) : null;
        boolean tailEndsCommand = hasFlags;
        for (int i = args.size() - 1; i >= 0; i--) {
            ArgBinder.ParamArg pa = args.get(i);
            RequiredArgumentBuilder<CommandSourceStack, ?> builder =
                    Cmd.argument(pa.name(), pa.resolver().argumentType(pa.arg(), pa.parameter()));
            Suggestions.apply(builder, pa.view(), pa.resolver(), resolvers);
            boolean endsHere;
            if (tail == null) {
                endsHere = true;
            } else {
                builder.then(tail);
                endsHere = tailEndsCommand || args.get(i + 1).arg().optional();
            }
            if (endsHere) {
                builder.executes(executor); // the next node may end the command, so this one may too
                if (hasFlags && i < args.size() - 1) {
                    // The command may end here, so a flag may be written here: every optional argument
                    // below this one is left out and the flags are still parsed. The positional is
                    // attached first, so a word that is an argument is read as one.
                    builder.then(flagsNode(branch, executor));
                }
            }
            tail = builder;
            tailEndsCommand = false;
        }
        boolean prefixOptional = args.get(0).arg().optional();
        return new ArgChain(tail, prefixOptional, hasFlags && prefixOptional ? flagsNode(branch, executor) : null);
    }

    /** One greedy trailing node that parses this branch's flags and switches, and ends the command. */
    private static RequiredArgumentBuilder<CommandSourceStack, ?> flagsNode(
            BranchModel branch, com.mojang.brigadier.Command<CommandSourceStack> executor) {
        RequiredArgumentBuilder<CommandSourceStack, Flags> node =
                Cmd.argument("flags", new FlagArgumentType(branch.flags()));
        node.suggests(new FlagArgumentType(branch.flags())::listSuggestions);
        node.executes(executor); // flags are optional, so a flags node always ends the command
        return node;
    }
}
