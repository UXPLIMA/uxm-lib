package com.uxplima.uxmlib.command.annotation;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.CodeSource;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

import com.uxplima.uxmlib.command.annotation.annotations.Arg;
import com.uxplima.uxmlib.command.annotation.annotations.FromConfig;
import com.uxplima.uxmlib.command.annotation.annotations.Subcommand;
import com.uxplima.uxmlib.config.ClasspathFiles;
import com.uxplima.uxmlib.text.language.Languages;
import com.uxplima.uxmlib.text.message.MessageKey;

/**
 * What a plugin's shipped language files leave out, for the plugin's own test to hold at nothing.
 *
 * <p>A command whose description is only in the code is English in every language and out of the operator's reach, and
 * nothing says so until a player reads it. One test per plugin keeps it from shipping:
 *
 * <pre>{@code
 * assertThat(LanguageCoverage.missing(AdminCommand.class, List.of(Keys.values()))).isEmpty();
 * }</pre>
 */
public final class LanguageCoverage {

    private static final String MESSAGES = "messages";

    /** The lines {@link CommandLine#HELP_ENTRY} takes the place of. */
    private static final Set<CommandLine> PARTS =
            EnumSet.of(CommandLine.HELP_COMMAND, CommandLine.HELP_SEPARATOR, CommandLine.HELP_DESCRIPTION);

    /** How a class file writes that the class, or a method of it, carries {@link FromConfig}. */
    private static final String NAMED_IN_CONFIG = FromConfig.class.descriptorString();

    private LanguageCoverage() {}

    /**
     * Every line some shipped file lacks, as {@code tr: command.description.lang.lang-set}: each key, the lines
     * the command layer says, and the description and argument names of every command beside {@code command} in the same build output.
     *
     * @param command one of the plugin's command classes
     * @param keys every line the plugin says, usually its key enum
     */
    public static List<String> missing(Class<?> command, Iterable<? extends MessageKey> keys) {
        Objects.requireNonNull(command, "command");
        Objects.requireNonNull(keys, "keys");
        TreeSet<String> wanted = new TreeSet<>();
        keys.forEach(key -> wanted.add(key.path()));
        for (CommandLine line : CommandLine.values()) {
            if (!PARTS.contains(line)) {
                wanted.add(line.path());
            }
        }
        for (Class<?> handler : handlersBeside(command)) {
            wanted.addAll(linesOf(handler));
        }
        Map<Locale, Map<String, String>> files = shipped(command.getClassLoader());
        List<String> missing = new ArrayList<>();
        files.forEach((locale, lines) -> wanted.stream()
                .filter(path -> !lines.containsKey(path))
                .forEach(path -> missing.add(locale.toLanguageTag() + ": " + path)));
        return missing;
    }

    /** The files as they ship. They may sit in another module's jar, so each is copied out and read as a folder. */
    private static Map<Locale, Map<String, String>> shipped(ClassLoader loader) {
        try {
            Path folder = Files.createTempDirectory("messages");
            try {
                for (String name : ClasspathFiles.list(loader, MESSAGES)) {
                    try (InputStream file =
                            Objects.requireNonNull(loader.getResourceAsStream(MESSAGES + "/" + name), name)) {
                        Files.copy(file, folder.resolve(name));
                    }
                }
                Languages languages = Languages.load(folder, Locale.ENGLISH);
                if (languages.locales().isEmpty()) {
                    throw new IllegalStateException("no language file is on the class path under " + MESSAGES);
                }
                return languages.entries();
            } finally {
                try (Stream<Path> files = Files.list(folder)) {
                    for (Path file : files.toList()) {
                        Files.delete(file);
                    }
                }
                Files.delete(folder);
            }
        } catch (IOException unreadable) {
            throw new UncheckedIOException(unreadable);
        }
    }

    private static List<String> linesOf(Class<?> handler) {
        FromConfig command = Objects.requireNonNull(handler.getAnnotation(FromConfig.class), "@FromConfig");
        String described = CatalogueCommandMessages.DESCRIPTION + command.value() + ".";
        List<String> lines = new ArrayList<>();
        for (Method method : handler.getDeclaredMethods()) {
            FromConfig word = method.getAnnotation(FromConfig.class);
            if (word == null && !method.isAnnotationPresent(Subcommand.class)) {
                continue;
            }
            lines.add(described + (word == null ? HelpRenderer.BARE : word.value()));
            for (Parameter parameter : method.getParameters()) {
                Arg arg = parameter.getAnnotation(Arg.class);
                if (arg != null) {
                    lines.add(CatalogueCommandMessages.ARGUMENT + arg.value());
                }
            }
        }
        return lines;
    }

    private static List<Class<?>> handlersBeside(Class<?> command) {
        CodeSource source = command.getProtectionDomain().getCodeSource();
        if (source == null) {
            throw new IllegalArgumentException(command + " was not loaded from a build output");
        }
        try {
            Path root = Path.of(source.getLocation().toURI());
            try (Stream<Path> files = Files.walk(root)) {
                List<Class<?>> handlers = new ArrayList<>();
                for (Path file :
                        files.filter(path -> path.toString().endsWith(".class")).toList()) {
                    // Loading every class would ask for what only the server has.
                    if (!Files.readString(file, StandardCharsets.ISO_8859_1).contains(NAMED_IN_CONFIG)) {
                        continue;
                    }
                    String name =
                            root.relativize(file).toString().replace('\\', '.').replace('/', '.');
                    Class<?> type = Class.forName(
                            name.substring(0, name.length() - ".class".length()), false, command.getClassLoader());
                    if (type.isAnnotationPresent(FromConfig.class)) {
                        handlers.add(type);
                    }
                }
                return handlers;
            }
        } catch (IOException unreadable) {
            throw new UncheckedIOException(unreadable);
        } catch (URISyntaxException | ClassNotFoundException broken) {
            throw new IllegalStateException("the classes beside " + command + " cannot be read", broken);
        }
    }
}
