package com.uxplima.uxmlib.command.annotation;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.bukkit.command.CommandSender;

import io.papermc.paper.command.brigadier.CommandSourceStack;

import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.uxplima.uxmlib.command.annotation.annotations.Arg;
import com.uxplima.uxmlib.command.annotation.annotations.FromConfig;
import com.uxplima.uxmlib.command.annotation.annotations.Subcommand;
import com.uxplima.uxmlib.text.message.LocaleSource;
import com.uxplima.uxmlib.text.message.MessageCatalog;
import com.uxplima.uxmlib.text.message.Messages;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A help page reads each command's description from the reader's language file. */
class HelpPageTest {

    private static final Locale TURKISH = Locale.forLanguageTag("tr");

    @TempDir
    Path folder;

    private final List<String> said = new ArrayList<>();

    @FromConfig(value = "lang", description = "Languages")
    public static final class LangCommand {

        @Subcommand("")
        public void root(CommandSender sender) {}

        @FromConfig(value = "lang-set", fallbackName = "set", description = "Pick a language")
        public void set(CommandSender sender, @Arg("language") String language) {}

        @FromConfig(value = "lang-reset", fallbackName = "reset", description = "Forget the <choice>")
        public void reset(CommandSender sender) {}
    }

    @Test
    void aDescriptionIsReadInTheReadersLanguage() throws Exception {
        help("", Map.of("command.description.lang.lang-set", "Bir dil seç"));

        assertThat(said)
                .singleElement()
                .satisfies(page -> assertThat(page)
                        .contains("/lang set <language>")
                        .contains("Bir dil seç")
                        .doesNotContain("Pick a language"));
    }

    @Test
    void aRenamedCommandKeepsItsDescription() throws Exception {
        help(
                "commands { lang { name = \"dil\", subcommands { lang-set { name = \"seç\" } } } }",
                Map.of("command.description.lang.lang-set", "Bir dil seç"));

        assertThat(said)
                .singleElement()
                .satisfies(
                        page -> assertThat(page).contains("/dil seç <language>").contains("Bir dil seç"));
    }

    @Test
    void theOperatorsColoursArePaintedAndTheCodesWordsAreShownAsWritten() throws Exception {
        help("", Map.of("command.description.lang.lang-set", "<red>Bir dil seç"));

        assertThat(said)
                .singleElement()
                .satisfies(page -> assertThat(page)
                        .contains("Bir dil seç", "Forget the <choice>")
                        .doesNotContain("<red>"));
    }

    @Test
    void aWholeLineIsOneTemplateWithTheArgumentsInTheReadersLanguage() throws Exception {
        help(
                "",
                Map.of(
                        "command.help-entry", "/<command><arguments> = <description>",
                        "command.argument.language", "dil",
                        "command.description.lang.lang-set", "Bir dil seç"));

        assertThat(said)
                .singleElement()
                .satisfies(page -> assertThat(page)
                        .contains("/lang set <dil> = Bir dil seç")
                        .contains("/lang reset = Forget the <choice>"));
    }

    @Test
    void theBareCommandIsFirstAndTheRestFollowByName() throws Exception {
        help("", Map.of("command.help-entry", "/<command>"));

        assertThat(said)
                .singleElement()
                .satisfies(page -> assertThat(page).containsSubsequence("/lang\n", "/lang reset\n", "/lang set"));
    }

    @Test
    void theBareCommandIsDescribedToo() throws Exception {
        help("", Map.of("command.help-entry", "/<command><arguments> = <description>"));
        assertThat(said).singleElement().satisfies(page -> assertThat(page).contains("/lang = Languages"));

        said.clear();
        help(
                "",
                Map.of(
                        "command.help-entry", "/<command><arguments> = <description>",
                        "command.description.lang.root", "Diller"));
        assertThat(said).singleElement().satisfies(page -> assertThat(page).contains("/lang = Diller"));
    }

    @Test
    void aDescriptionTheOperatorEmptiedLeavesTheCommandAlone() throws Exception {
        help(
                "",
                Map.of(
                        "command.help-entry", "/<command><arguments> = <description>",
                        "command.help-entry-bare", "/<command><arguments>",
                        "command.description.lang.lang-reset", ""));

        assertThat(said)
                .singleElement()
                .satisfies(page -> assertThat(page).contains("/lang reset").doesNotContain("/lang reset =", "Forget"));
    }

    @Test
    void theOperatorNamesTheHelpWordAndSizesThePage() throws Exception {
        run(
                "help { name = \"yardım\", aliases = [\"help\", \"set\"], page-size = 2 }",
                Map.of(),
                "lang yardım",
                "lang help 2",
                "lang set tr");

        assertThat(said).hasSize(2);
        assertThat(said.get(0)).contains("(1/2)");
        assertThat(said.get(1)).contains("(2/2)");
    }

    @Test
    void aHelpWordOfOneLanguageOpensThePage() throws Exception {
        run("help { localized-aliases { tr = [\"yardım\"] } }", Map.of(), "lang yardım", "lang help");

        assertThat(said).hasSize(2).allSatisfy(page -> assertThat(page).contains("(1/1)"));
    }

    private void help(String commandsFile, Map<String, String> turkish) throws IOException, CommandSyntaxException {
        run(commandsFile, turkish, commandsFile.contains("\"dil\"") ? "dil help" : "lang help");
    }

    private void run(String commandsFile, Map<String, String> turkish, String... typed)
            throws IOException, CommandSyntaxException {
        Path file = Files.writeString(folder.resolve("commands.conf"), commandsFile);
        ConfiguredCommands commands = ConfiguredCommands.load(file);
        Messages messages = new Messages(new MessageCatalog(Map.of(TURKISH, turkish), Locale.ENGLISH), readsTurkish());
        ParamResolvers resolvers = ParamResolvers.withDefaults()
                .messages(CommandMessages.fromCatalogue(messages))
                .replacer(FromConfig.class, commands.replacer());
        CommandDispatcher<CommandSourceStack> dispatcher = new CommandDispatcher<>();
        dispatcher.getRoot().addChild(AnnotatedCommands.buildNode(new LangCommand(), resolvers));
        for (String line : typed) {
            dispatcher.execute(line, source());
        }
    }

    private static LocaleSource readsTurkish() {
        return new LocaleSource() {
            @Override
            public Locale defaultLocale() {
                return Locale.ENGLISH;
            }

            @Override
            public Locale localeOf(Audience viewer) {
                return TURKISH;
            }
        };
    }

    private CommandSourceStack source() {
        CommandSender sender = (CommandSender) Proxy.newProxyInstance(
                HelpPageTest.class.getClassLoader(),
                new Class<?>[] {CommandSender.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "hasPermission" -> true;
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
                HelpPageTest.class.getClassLoader(),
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
