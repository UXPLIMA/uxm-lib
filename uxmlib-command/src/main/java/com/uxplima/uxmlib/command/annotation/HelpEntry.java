package com.uxplima.uxmlib.command.annotation;

import java.util.List;
import java.util.Objects;

/**
 * One line of a help page before it is painted: the command as it is typed, what it takes, and what it does.
 *
 * @param path what a catalogue names the description by, as {@code lang.lang-set}
 * @param command the command without its slash and without its arguments, as {@code lang set}
 * @param arguments what the command takes, in order
 * @param description the words the code wrote, empty when it wrote none
 */
public record HelpEntry(String path, String command, List<Argument> arguments, String description) {

    public HelpEntry {
        Objects.requireNonNull(path, "path");
        Objects.requireNonNull(command, "command");
        arguments = List.copyOf(Objects.requireNonNull(arguments, "arguments"));
        Objects.requireNonNull(description, "description");
    }

    /** One argument by the name the code gave it, and whether it may be left out. */
    public record Argument(String name, boolean optional) {

        public Argument {
            Objects.requireNonNull(name, "name");
        }

        /** The argument as a help line writes it: {@code <name>}, or {@code [name]} when it may be left out. */
        public String written(String shownName) {
            return optional ? "[" + shownName + "]" : "<" + shownName + ">";
        }
    }
}
