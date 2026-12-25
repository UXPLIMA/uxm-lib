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
import com.uxplima.uxmlib.text.message.LocaleSource;
import com.uxplima.uxmlib.text.message.MessageCatalog;
import com.uxplima.uxmlib.text.message.Messages;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A help page reads each command's description from the reader's language file. */
class HelpDescriptionTest {

    private static final Locale TURKISH = Locale.forLanguageTag("tr");

    @TempDir
    Path folder;

    private final List<String> said = new ArrayList<>();

    @FromConfig(value = "lang", description = "Languages")
    public static final class LangCommand {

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

    private void help(String commandsFile, Map<String, String> turkish) throws IOException, CommandSyntaxException {
        Path file = Files.writeString(folder.resolve("commands.conf"), commandsFile);
        ConfiguredCommands commands = ConfiguredCommands.load(file);
        Messages messages = new Messages(new MessageCatalog(Map.of(TURKISH, turkish), Locale.ENGLISH), readsTurkish());
        ParamResolvers resolvers = ParamResolvers.withDefaults()
                .messages(CommandMessages.fromCatalogue(messages))
                .replacer(FromConfig.class, commands.replacer());
        CommandDispatcher<CommandSourceStack> dispatcher = new CommandDispatcher<>();
        dispatcher.getRoot().addChild(AnnotatedCommands.buildNode(new LangCommand(), resolvers));
        String root = dispatcher.getRoot().getChildren().iterator().next().getName();
        dispatcher.execute(root + " help", source());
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
                HelpDescriptionTest.class.getClassLoader(),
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
                HelpDescriptionTest.class.getClassLoader(),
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
