package com.uxplima.uxmlib.command.annotation;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.bukkit.command.CommandSender;

import io.papermc.paper.command.brigadier.CommandSourceStack;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.uxplima.uxmlib.command.annotation.annotations.Arg;
import com.uxplima.uxmlib.command.annotation.annotations.Command;
import com.uxplima.uxmlib.command.annotation.annotations.Permission;
import com.uxplima.uxmlib.command.annotation.annotations.Subcommand;
import org.junit.jupiter.api.Test;

/** A command typed short of where it can end is answered with the commands it leads to, never Brigadier's error. */
class IncompleteCommandTest {

    private final List<String> ran = new ArrayList<>();
    private final List<String> said = new ArrayList<>();

    @Command(name = "plots", help = false)
    public class PlotsCommand {

        @Subcommand("")
        public void root(CommandSender sender) {
            ran.add("root");
        }

        @Subcommand(value = "board plant", description = "Plant a board")
        public void plant(CommandSender sender, @Arg("kind") String kind) {
            ran.add("plant " + kind);
        }

        @Subcommand(value = "board remove", description = "Remove a board")
        public void remove(CommandSender sender, @Arg("name") String name) {
            ran.add("remove " + name);
        }

        @Subcommand(value = "board wipe")
        @Permission("plots.wipe")
        public void wipe(CommandSender sender, @Arg("name") String name) {
            ran.add("wipe " + name);
        }

        @Subcommand("give")
        public void give(CommandSender sender, @Arg("player") String player, @Arg("amount") String amount) {
            ran.add("give " + player + " " + amount);
        }

        @Subcommand(value = "info", description = "Read a plot")
        public void info(CommandSender sender) {
            ran.add("info");
        }

        @Subcommand("say")
        public void say(CommandSender sender, @Arg(value = "text", greedy = true) String text) {
            ran.add("say " + text);
        }
    }

    /** A word one branch ends at and another passes through, declared in both orders. */
    @Command(name = "lang", help = false)
    public class LangFirst {

        @Subcommand("set")
        public void open(CommandSender sender) {
            ran.add("set");
        }

        @Subcommand("set player")
        public void player(CommandSender sender, @Arg("name") String name) {
            ran.add("set player " + name);
        }
    }

    @Command(name = "lang", help = false)
    public class LangLast {

        @Subcommand("set player")
        public void player(CommandSender sender, @Arg("name") String name) {
            ran.add("set player " + name);
        }

        @Subcommand("set")
        public void open(CommandSender sender) {
            ran.add("set");
        }
    }

    @Command(name = "shop", help = false)
    public class NoRoot {

        @Subcommand("buy")
        public void buy(CommandSender sender, @Arg("item") String item) {
            ran.add("buy " + item);
        }
    }

    @Test
    void aCommandOneArgumentShortShowsHowToFinishIt() throws CommandSyntaxException {
        CommandDispatcher<CommandSourceStack> dispatcher = dispatcher(new PlotsCommand());

        int result = dispatcher.execute("plots board plant", source());

        assertThat(result).isZero();
        assertThat(ran).isEmpty();
        assertThat(said)
                .singleElement()
                .satisfies(line -> assertThat(line)
                        .startsWith("Usage:")
                        .contains("/plots board plant <kind> - Plant a board")
                        .doesNotContain("remove"));
    }

    @Test
    void aWordInTheMiddleListsEveryCommandBelowItTheSenderMayUse() throws CommandSyntaxException {
        CommandDispatcher<CommandSourceStack> dispatcher = dispatcher(new PlotsCommand());

        dispatcher.execute("plots board", source());

        assertThat(said)
                .singleElement()
                .satisfies(line -> assertThat(line)
                        .contains("/plots board plant <kind>")
                        .contains("/plots board remove <name>")
                        .doesNotContain("wipe")
                        .doesNotContain("give"));
    }

    @Test
    void aSenderWhoMayUseMoreIsShownMore() throws CommandSyntaxException {
        CommandDispatcher<CommandSourceStack> dispatcher = dispatcher(new PlotsCommand());

        dispatcher.execute("plots board", source("plots.wipe"));

        assertThat(said).singleElement().satisfies(line -> assertThat(line).contains("/plots board wipe <name>"));
    }

    @Test
    void anArgumentThatCannotEndTheCommandShowsTheRest() throws CommandSyntaxException {
        CommandDispatcher<CommandSourceStack> dispatcher = dispatcher(new PlotsCommand());

        dispatcher.execute("plots give Steve", source());
        dispatcher.execute("plots give Steve 5", source());

        assertThat(said).singleElement().satisfies(line -> assertThat(line).contains("/plots give <player> <amount>"));
        assertThat(ran).containsExactly("give Steve 5");
    }

    @Test
    void aWordABranchEndsAtStillRunsThatBranchWhicheverIsDeclaredFirst() throws CommandSyntaxException {
        for (Object handler : List.of(new LangFirst(), new LangLast())) {
            ran.clear();
            CommandDispatcher<CommandSourceStack> dispatcher = dispatcher(handler);

            dispatcher.execute("lang set", source());
            dispatcher.execute("lang set player Steve", source());

            assertThat(ran).containsExactly("set", "set player Steve");
        }
        assertThat(said).isEmpty();
    }

    @Test
    void aCommandWithNoBareBranchStillRunsOnItsOwn() throws CommandSyntaxException {
        CommandDispatcher<CommandSourceStack> dispatcher = dispatcher(new NoRoot());

        dispatcher.execute("shop", source());

        assertThat(said).singleElement().satisfies(line -> assertThat(line).contains("/shop buy <item>"));
    }

    @Test
    void aCompleteCommandRunsAsBefore() throws CommandSyntaxException {
        CommandDispatcher<CommandSourceStack> dispatcher = dispatcher(new PlotsCommand());

        dispatcher.execute("plots", source());
        dispatcher.execute("plots board plant rating", source());

        assertThat(ran).containsExactly("root", "plant rating");
        assertThat(said).isEmpty();
    }

    @Test
    void aWordNoCommandTakesShowsTheCommandsThereAre() throws CommandSyntaxException {
        CommandDispatcher<CommandSourceStack> dispatcher = dispatcher(new PlotsCommand());

        dispatcher.execute("plots tga", source());

        assertThat(ran).isEmpty();
        assertThat(said).hasSize(2);
        assertThat(said.get(0)).isEqualTo("There is no /plots tga.");
        assertThat(said.get(1))
                .startsWith("Usage:")
                .contains("/plots board plant <kind>")
                .contains("/plots info");
    }

    @Test
    void aWordNoCommandBelowAWordTakesShowsTheCommandsBelowIt() throws CommandSyntaxException {
        CommandDispatcher<CommandSourceStack> dispatcher = dispatcher(new PlotsCommand());

        dispatcher.execute("plots board grow rating", source());

        assertThat(ran).isEmpty();
        assertThat(said).hasSize(2);
        assertThat(said.get(0)).isEqualTo("There is no /plots board grow rating.");
        assertThat(said.get(1)).contains("/plots board plant <kind>").doesNotContain("/plots info");
    }

    @Test
    void moreWordsThanACommandTakesShowHowItIsWrittenAndRunNothing() throws CommandSyntaxException {
        CommandDispatcher<CommandSourceStack> dispatcher = dispatcher(new PlotsCommand());

        dispatcher.execute("plots info now please", source());
        dispatcher.execute("plots board plant rating twice", source());

        assertThat(ran).isEmpty();
        assertThat(said).hasSize(4);
        assertThat(said.get(0)).isEqualTo("There is no /plots info now please.");
        assertThat(said.get(1)).contains("/plots info - Read a plot").doesNotContain("board");
        assertThat(said.get(2)).isEqualTo("There is no /plots board plant rating twice.");
        assertThat(said.get(3)).contains("/plots board plant <kind>").doesNotContain("info");
    }

    @Test
    void anArgumentThatTakesTheRestStillTakesIt() throws CommandSyntaxException {
        CommandDispatcher<CommandSourceStack> dispatcher = dispatcher(new PlotsCommand());

        dispatcher.execute("plots say hello there world", source());

        assertThat(ran).containsExactly("say hello there world");
        assertThat(said).isEmpty();
    }

    private static CommandDispatcher<CommandSourceStack> dispatcher(Object handler) {
        CommandDispatcher<CommandSourceStack> dispatcher = new CommandDispatcher<>();
        dispatcher.getRoot().addChild(AnnotatedCommands.buildNode(handler));
        return dispatcher;
    }

    private CommandSourceStack source(String... nodes) {
        Set<String> held = Set.of(nodes);
        CommandSender sender = (CommandSender) Proxy.newProxyInstance(
                IncompleteCommandTest.class.getClassLoader(),
                new Class<?>[] {CommandSender.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "hasPermission" -> args[0] instanceof String node && held.contains(node);
                    case "getName" -> "tester";
                    case "sendMessage" -> {
                        if (args.length == 1 && args[0] instanceof Component message) {
                            said.add(PlainTextComponentSerializer.plainText().serialize(message));
                        }
                        yield null;
                    }
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    case "toString" -> "tester";
                    default -> throw new UnsupportedOperationException(method.getName());
                });
        return (CommandSourceStack) Proxy.newProxyInstance(
                IncompleteCommandTest.class.getClassLoader(),
                new Class<?>[] {CommandSourceStack.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getSender" -> sender;
                    case "getExecutor" -> null;
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    case "toString" -> "source";
                    default -> throw new UnsupportedOperationException(method.getName());
                });
    }
}
