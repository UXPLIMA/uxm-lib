package com.uxplima.uxmlib.menu;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;

import org.bukkit.entity.Player;

import net.kyori.adventure.text.Component;

import com.uxplima.uxmlib.menu.property.EditableProperty;
import org.jspecify.annotations.Nullable;

/**
 * The editor analog of a {@link com.uxplima.uxmlib.menu.spec.MenuSpec}: the recipe the engine draws a typed property editor from. It carries
 * the {@link EntityEditorLayout} (rows, the ordered property slots, the back and delete slots and their materials),
 * a per-viewer title, the catalog line each property's current value renders into, the back label, an optional
 * delete label with its confirm title, the function that derives the live property list from the subject, and the
 * back and delete callbacks.
 *
 * <p>An editor with nothing to go back to, one a player opens straight from a command, is built {@link
 * Builder#withoutBack()}: it draws no back button and leaves the back slot to the frame, because a button that only
 * closes the window is one the player already has in their escape key.
 *
 * <p>This is the engine's editor surface, opened through {@link Menus#openEditor}, and it is type-erased on the
 * subject ({@code Object}): the engine routes clicks and re-renders without ever naming the edited type. A caller
 * that wants its own type back closes over it in the property provider and the callbacks, which is what
 * {@link com.uxplima.uxmlib.menu.EntityEditorView} does.
 *
 * <p>Every label, value line and title is either a catalog key or a {@link Component} the caller already resolved,
 * so an editor opened through this spec carries no user-facing literal of the engine's own.
 */
public final class EditorSpec {

    private final EntityEditorLayout layout;
    private final BiFunction<Player, @Nullable Object, Component> title;
    private final String valueLore;

    /**
     * The blocks a property tile carries besides its title and its value: the {@code ✎} header and the words
     * under it, the {@code ≡} header over the value, and the {@code →} click line. Each is a catalogue key the
     * consumer supplies and each is optional.
     *
     * <p>Without these an editor draws a title and one bare line, two lines where a full editor tile has six,
     * with the value hard against the left edge. Every editor of every plugin is drawn by
     * {@code EditorRenderer}, so the blocks are named here. A spec that names none of these draws what it drew
     * before, so nothing already shipped changes shape until its author asks.
     */
    private final String crumb;

    private final String descriptionHeader;

    private final String description;

    private final String detailsHeader;

    private final String action;

    private final boolean hasBack;
    private final String backName;
    private final @Nullable Delete delete;
    private final String deleteLore;
    private final Function<@Nullable Object, List<EditableProperty>> properties;
    private final Consumer<Player> onBack;

    /**
     * The parts of the optional delete button. They are one field rather than three because they are wired
     * together or not at all: a button with a confirm title but no handler is not a state this spec can hold.
     *
     * <p>{@code confirmTitle} is nullable, and null is not "no gate": it is a caller who gates the delete itself,
     * inside the handler. {@link EntityEditorView} does, because its gate reopens the editor on a no and because
     * it goes through {@link Menus#confirm}, which draws a native form for a Bedrock viewer. A caller who hands a
     * title asks the engine to gate instead, and then the handler deletes.
     */
    private record Delete(String name, @Nullable String confirmTitle, BiConsumer<Player, @Nullable Object> handler) {}

    private EditorSpec(Builder builder) {
        this.layout = Objects.requireNonNull(builder.layout, "layout");
        this.title = Objects.requireNonNull(builder.title, "title");
        this.valueLore = Objects.requireNonNull(builder.valueLore, "valueLore");
        this.crumb = builder.crumb == null ? "" : builder.crumb;
        this.descriptionHeader = builder.descriptionHeader == null ? "" : builder.descriptionHeader;
        this.description = builder.description == null ? "" : builder.description;
        this.detailsHeader = builder.detailsHeader == null ? "" : builder.detailsHeader;
        this.action = builder.action == null ? "" : builder.action;
        this.delete = builder.delete;
        this.deleteLore = builder.deleteLore == null ? "" : builder.deleteLore;
        if (delete == null && !deleteLore.isEmpty()) {
            throw new IllegalStateException("an editor without a delete button has no delete words");
        }
        this.properties = Objects.requireNonNull(builder.properties, "properties");
        if (builder.withoutBack) {
            if (builder.backName != null || builder.onBack != null) {
                throw new IllegalStateException("an editor without a back button names no back label or callback");
            }
            if (delete != null && delete.confirmTitle() != null) {
                // The engine's confirm sends a "no" back where the back button goes; with none, it has nowhere to go.
                throw new IllegalStateException("an editor without a back button gates its delete in its own handler");
            }
            this.hasBack = false;
            this.backName = "";
            this.onBack = viewer -> {};
        } else {
            this.hasBack = true;
            this.backName = Objects.requireNonNull(builder.backName, "backName");
            this.onBack = Objects.requireNonNull(builder.onBack, "onBack");
        }
    }

    /** Start building an editor spec; required fields are validated at {@link Builder#build}. */
    public static Builder builder() {
        return new Builder();
    }

    public EntityEditorLayout layout() {
        return layout;
    }

    public String valueLore() {
        return valueLore;
    }

    /**
     * The catalogue key of the breadcrumb under the title, or empty when this spec draws none.
     *
     * <p>A full tile has a breadcrumb under its title, and the blank line that separates the blocks comes after it,
     * so a tile without one reads with its {@code ✎} header hard against its title.
     */
    public String crumb() {
        return crumb;
    }

    /** The catalogue key of the {@code ✎} header, or empty when this spec draws no description block. */
    public String descriptionHeader() {
        return descriptionHeader;
    }

    /** The catalogue key of the words under the {@code ✎} header, or empty. */
    public String description() {
        return description;
    }

    /** The catalogue key of the {@code ≡} header over the value, or empty. */
    public String detailsHeader() {
        return detailsHeader;
    }

    /** The catalogue key of the {@code →} click line, or empty. */
    public String action() {
        return action;
    }

    /** Whether this editor draws a back button; one built {@link Builder#withoutBack()} does not. */
    public boolean hasBack() {
        return hasBack;
    }

    /** The catalogue key of the back button's name; empty when the editor {@linkplain #hasBack() has none}. */
    public String backName() {
        return backName;
    }

    public Optional<String> deleteName() {
        return delete == null ? Optional.empty() : Optional.of(delete.name());
    }

    /**
     * The catalogue key of the words under the delete button's title, or empty when the button is drawn as its name
     * alone. With words, the button is a tile like every other in the window: its title, read in the meaning its
     * catalogue line gives it, and the words under it that say what goes and what stays.
     */
    public String deleteLore() {
        return deleteLore;
    }

    /** The catalogue key of the confirm window the engine gates the delete with, or empty when the caller gates. */
    public Optional<String> deleteConfirmTitle() {
        return delete == null ? Optional.empty() : Optional.ofNullable(delete.confirmTitle());
    }

    /** What the back button does; does nothing when the editor {@linkplain #hasBack() has none}. */
    public Consumer<Player> onBack() {
        return onBack;
    }

    public Optional<BiConsumer<Player, @Nullable Object>> onDelete() {
        return delete == null ? Optional.empty() : Optional.of(delete.handler());
    }

    /** Resolve the editor title for {@code viewer} editing {@code subject}, the same per-open title the view shows. */
    public Component title(Player viewer, @Nullable Object subject) {
        Objects.requireNonNull(viewer, "viewer");
        return title.apply(viewer, subject);
    }

    /** The live property list for {@code subject}, re-read on every draw, so an edit shows without a reopen. */
    public List<EditableProperty> propertiesFor(@Nullable Object subject) {
        return properties.apply(subject);
    }

    /**
     * Whether the delete button is drawn: the caller wired one, and the layout gave it a slot to sit in. The two
     * are independent, because a layout is chosen without knowing whether the editor it serves can delete.
     */
    public boolean hasDelete() {
        return delete != null && layout.deleteSlot().isPresent();
    }

    /** Fluent builder; required fields are checked at {@link #build}. */
    public static final class Builder {
        private @Nullable EntityEditorLayout layout;
        private @Nullable BiFunction<Player, @Nullable Object, Component> title;
        private @Nullable String valueLore;
        private @Nullable String crumb;
        private @Nullable String descriptionHeader;
        private @Nullable String description;
        private @Nullable String detailsHeader;
        private @Nullable String action;
        private @Nullable String backName;
        private @Nullable Delete delete;
        private @Nullable String deleteLore;
        private @Nullable Function<@Nullable Object, List<EditableProperty>> properties;
        private @Nullable Consumer<Player> onBack;
        private boolean withoutBack;

        private Builder() {}

        public Builder layout(EntityEditorLayout layout) {
            this.layout = Objects.requireNonNull(layout, "layout");
            return this;
        }

        /** The editor title, resolved per viewer and subject (a caller wraps the subject name in {@code <value>}). */
        public Builder title(BiFunction<Player, @Nullable Object, Component> title) {
            this.title = Objects.requireNonNull(title, "title");
            return this;
        }

        /** The catalog line each property's current value renders into (carries a {@code {value}} placeholder). */
        public Builder valueLore(String valueLore) {
            this.valueLore = Objects.requireNonNull(valueLore, "valueLore");
            return this;
        }

        /**
         * The five catalogue keys that turn a property button into a tile: the breadcrumb under the title, the
         * {@code ✎} header, the words under it, the {@code ≡} header over the value, and the {@code →} click line.
         */
        public Builder blocks(
                String crumb, String descriptionHeader, String description, String detailsHeader, String action) {
            this.crumb = Objects.requireNonNull(crumb, "crumb");
            this.descriptionHeader = Objects.requireNonNull(descriptionHeader, "descriptionHeader");
            this.description = Objects.requireNonNull(description, "description");
            this.detailsHeader = Objects.requireNonNull(detailsHeader, "detailsHeader");
            this.action = Objects.requireNonNull(action, "action");
            return this;
        }

        public Builder backName(String backName) {
            this.backName = Objects.requireNonNull(backName, "backName");
            return this;
        }

        public Builder properties(Function<@Nullable Object, List<EditableProperty>> properties) {
            this.properties = Objects.requireNonNull(properties, "properties");
            return this;
        }

        public Builder onBack(Consumer<Player> onBack) {
            this.onBack = Objects.requireNonNull(onBack, "onBack");
            return this;
        }

        /** Wire the optional delete button: its name, the confirm title, and the delete handler. */
        public Builder onDelete(
                String deleteName, String deleteConfirmTitle, BiConsumer<Player, @Nullable Object> onDelete) {
            this.delete = new Delete(
                    Objects.requireNonNull(deleteName, "deleteName"),
                    Objects.requireNonNull(deleteConfirmTitle, "deleteConfirmTitle"),
                    Objects.requireNonNull(onDelete, "onDelete"));
            return this;
        }

        /**
         * The same, for a caller that gates the delete inside its own handler.
         *
         * <p>The engine then draws the button and calls the handler, and asks nothing: the one window the player
         * sees is the caller's. Handing a title here as well would put two identical confirm windows in front of
         * every editor, so the two forms are separate rather than one form with a nullable argument.
         */
        public Builder onDelete(String deleteName, BiConsumer<Player, @Nullable Object> onDelete) {
            this.delete = new Delete(
                    Objects.requireNonNull(deleteName, "deleteName"),
                    null,
                    Objects.requireNonNull(onDelete, "onDelete"));
            return this;
        }

        /**
         * The catalogue key of the words under the delete button's title, drawn as a tile body: what the button
         * takes away and the click line. The line is written whole in the catalogue, as a tile's lore is.
         */
        public Builder deleteLore(String deleteLore) {
            this.deleteLore = Objects.requireNonNull(deleteLore, "deleteLore");
            return this;
        }

        /**
         * Draw no back button: for an editor with nothing behind it, such as one a command opens. The back slot is
         * left to the frame, and neither {@link #backName} nor {@link #onBack} is named. A delete it carries is gated
         * in the caller's own handler, because the engine's confirm returns a "no" to where the back button goes.
         */
        public Builder withoutBack() {
            this.withoutBack = true;
            return this;
        }

        /** Build the spec; the constructor validates that every required field was set. */
        public EditorSpec build() {
            return new EditorSpec(this);
        }
    }
}
