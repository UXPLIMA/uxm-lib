package com.uxplima.uxmlib.menu.render;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import net.kyori.adventure.text.Component;

import com.uxplima.uxmlib.gui.GuiText;
import com.uxplima.uxmlib.gui.style.Lore;
import com.uxplima.uxmlib.gui.style.Tiles;
import com.uxplima.uxmlib.item.ItemBuilder;
import com.uxplima.uxmlib.menu.EditorSpec;
import com.uxplima.uxmlib.menu.EntityEditorLayout;
import com.uxplima.uxmlib.menu.SlotFit;
import com.uxplima.uxmlib.menu.property.ConfirmOpener;
import com.uxplima.uxmlib.menu.property.EditableProperty;
import com.uxplima.uxmlib.menu.runtime.EditorState;
import com.uxplima.uxmlib.text.style.Theme;
import com.uxplima.uxmlib.text.style.TitleAlignment;
import org.jspecify.annotations.NullMarked;

/**
 * Lays an {@link EditorSpec} into an open inventory for one viewer, the editor counterpart of {@link MenuRenderer}. It
 * paints the layout's filler everywhere, then one button per {@link EditableProperty} at the layout's ordered property
 * slots, then the back button, then the optional delete button: recording each clickable slot onto the holder's {@link
 * EditorState} so the one listener can route a later click back to the property or button drawn there. The property
 * list is re-read fresh from the subject on every call (a page-less re-render of an editor is just a repaint), so a
 * value changed by a click shows on the next draw.
 *
 * <p>A per-property button is the property's own icon, its {@code label()} catalog name, and the value-lore catalog
 * line wrapping {@code valueLore(viewer)}, which is what makes two editors built from different specs identical window.
 */
@NullMarked
public final class EditorRenderer {

    private final GuiText guiText;

    /** Asked for on every draw, never held: a theme is a file an operator edits while the server runs. */
    private final Supplier<Theme> theme;

    public EditorRenderer(GuiText guiText, Supplier<Theme> theme) {
        this.guiText = Objects.requireNonNull(guiText, "guiText");
        this.theme = Objects.requireNonNull(theme, "theme");
    }

    /** Where the theme puts a window title, read on every open as the rest of the theme is. */
    public TitleAlignment titleAlignment() {
        return theme.get().titleAlignment();
    }

    /**
     * Fill {@code inv} with the editor {@code spec} resolves to for {@code viewer} editing {@code state}'s subject,
     * recording every clickable slot onto {@code state}. The caller clears the editor's slot routing first, so this
     * never needs to; it just records the slots it paints.
     */
    public void populate(Inventory inv, EditorSpec spec, EditorState state, Player viewer) {
        Objects.requireNonNull(inv, "inv");
        Objects.requireNonNull(spec, "spec");
        Objects.requireNonNull(state, "state");
        Objects.requireNonNull(viewer, "viewer");
        EntityEditorLayout layout = spec.layout();
        fill(inv, layout);
        paintProperties(inv, spec, state, viewer);
        paintBack(inv, spec, state, viewer);
        paintDelete(inv, spec, state, viewer);
    }

    /** Paint one button per property at the layout's ordered slots, recording each as a property slot. */
    private void paintProperties(Inventory inv, EditorSpec spec, EditorState state, Player viewer) {
        List<EditableProperty> props = spec.propertiesFor(state.subject());
        List<Integer> slots = spec.layout().propertySlots();
        int drawn = SlotFit.fit(props.size(), slots.size(), "editor properties", spec.layout());
        for (int i = 0; i < drawn; i++) {
            EditableProperty property = props.get(i);
            int slot = slots.get(i);
            inv.setItem(slot, propertyButton(viewer, spec, property, slot));
            state.recordProperty(slot, property);
        }
    }

    /**
     * One property's button: the property icon, the shared value-lore, and the property's own label as the title
     * on the first lore line, which is where a tile keeps its title. As the display name it would sit outside the
     * tooltip's body and leave the lore opening on the generic word every property shares ("setting") rather than
     * on the setting the player is looking at.
     */
    private ItemStack propertyButton(Player viewer, EditorSpec spec, EditableProperty property, int slot) {
        // The value goes in twice: as value, which existing lines name, and as current, a name no theme role holds,
        // so a plugin can ship a styled catalogue line such as "<subtext>Now: <value><current>" without the role
        // painting over its placeholder.
        String shown = property.valueLore(viewer);
        Component value = property.drawnValue(viewer)
                .orElseGet(() -> guiText.text(viewer, spec.valueLore(), Map.of("value", shown, "current", shown)));
        Component title = guiText.text(viewer, property.label());
        // Without the client's own lines: an armour or tool icon drew its armour points or attack damage under
        // whatever the property wrote.
        return ItemBuilder.of(property.icon())
                .vanillaTooltip(false)
                .name(Tiles.blankName())
                .lore(Tiles.titled(theme.get(), title, body(viewer, spec, property, title, value), slot))
                .build();
    }

    /**
     * The blocks under a property's title, as one component with the line breaks in it.
     *
     * <p>One component rather than a list of one. {@link Tiles#titled} asks whether the last <em>line</em> it was
     * given is blank, and a multi-line component is not, so a list of one would close every property tile on two
     * blank lines and sit it a line taller than every other tile. The
     * component overload measures the last line of the text, which is the question that was meant.
     *
     * <p>A spec that names the keys gets the full editor tile: the breadcrumb under the title, the
     * {@code ✎} header with the words that say what the setting is, the {@code ≡} header with the current value
     * as a fact under it, and the {@code →} click line. One that names none gets the single unpadded line every
     * editor drew before, which is what keeps an existing consumer's screens exactly as they were.
     *
     * <p>The label is used as the fact's own label, because it is already the word for this setting and a tile
     * that repeats it under its own title reads as a stutter. {@code Lore} adds the padding and the indents.
     *
     * <p>The {@code →} line is the property's own where it names one and the spec's otherwise, because a
     * toggle steps, a list opens a window and neither of them writes a new value.
     */
    private Component body(
            Player viewer, EditorSpec spec, EditableProperty property, Component title, Component value) {
        if (spec.detailsHeader().isEmpty()) {
            return value;
        }
        Lore lore = Lore.of(theme.get());
        if (!spec.crumb().isEmpty()) {
            lore = lore.crumb(guiText.text(viewer, spec.crumb()));
        }
        if (!spec.descriptionHeader().isEmpty() && !spec.description().isEmpty()) {
            lore = lore.description(
                    guiText.text(viewer, spec.descriptionHeader()), guiText.text(viewer, spec.description()));
        }
        lore = lore.details(guiText.text(viewer, spec.detailsHeader())).row(title, value);
        String action = property.action().isEmpty() ? spec.action() : property.action();
        if (!action.isEmpty()) {
            lore = lore.action(guiText.text(viewer, action));
        }
        return lore.build();
    }

    /**
     * Paint the back button and record it as a plain-button slot whose click runs the spec's back callback. An editor
     * without one leaves the slot to the frame it was filled with.
     */
    private void paintBack(Inventory inv, EditorSpec spec, EditorState state, Player viewer) {
        if (!spec.hasBack()) {
            return;
        }
        EntityEditorLayout layout = spec.layout();
        ItemStack back = ItemBuilder.of(layout.backIcon())
                .vanillaTooltip(false)
                .name(guiText.text(viewer, spec.backName()))
                .build();
        inv.setItem(layout.backSlot(), back);
        state.recordButton(layout.backSlot(), () -> spec.onBack().accept(viewer));
    }

    /**
     * Paint the optional delete button when the spec carries one, recording its click as a plain button.
     *
     * <p>The click goes through the confirm window the spec has always named. It used to run the handler straight,
     * with the confirm title carried and never drawn, so a spec that asked to be gated was not: one misclick on a
     * six-slot editor took the subject away with nothing in between. The gate needs the engine's confirm opener,
     * which the editor now carries, so an editor opened through the engine is gated and one opened without an
     * opener still runs the handler directly rather than losing its delete button.
     */
    private void paintDelete(Inventory inv, EditorSpec spec, EditorState state, Player viewer) {
        if (!spec.hasDelete()) {
            return;
        }
        EntityEditorLayout layout = spec.layout();
        int slot = layout.deleteSlot().getAsInt();
        Component name = guiText.text(viewer, spec.deleteName().orElseThrow());
        ItemBuilder button = ItemBuilder.of(layout.deleteIcon()).vanillaTooltip(false);
        if (spec.deleteLore().isEmpty()) {
            button = button.name(name);
        } else {
            // A tile like the properties beside it: the title on the first lore line, in the meaning its catalogue
            // line gives it, and the words under it that say what goes.
            button = button.name(Tiles.blankName())
                    .lore(Tiles.titled(theme.get(), name, guiText.text(viewer, spec.deleteLore()), slot));
        }
        ItemStack delete = button.build();
        inv.setItem(slot, delete);
        state.recordButton(slot, () -> askThenDelete(spec, state, viewer));
    }

    /**
     * Ask through the engine's confirm window, then delete.
     *
     * <p>Straight through in two cases, and neither is an unguarded delete. A spec with no confirm title is a
     * caller that gates inside its own handler, which is what {@code EntityEditorView} does; a state with no
     * opener is a listener wired without one, and there is no window to ask in.
     */
    private void askThenDelete(EditorSpec spec, EditorState state, Player viewer) {
        Runnable delete = () -> spec.onDelete().orElseThrow().accept(viewer, state.subject());
        String confirmTitle = spec.deleteConfirmTitle().orElse(null);
        ConfirmOpener opener = state.clicks().map(EditorState.Clicks::confirm).orElse(null);
        if (opener == null || confirmTitle == null) {
            delete.run();
            return;
        }
        opener.openConfirm(
                viewer,
                guiText.text(viewer, confirmTitle),
                delete,
                () -> spec.onBack().accept(viewer));
    }

    /** Fill every slot with the layout's filler so no vanilla slot shows through behind the buttons. */
    private void fill(Inventory inv, EntityEditorLayout layout) {
        ItemStack filler = ItemBuilder.of(layout.filler()).hideTooltip(true).build();
        for (int slot = 0; slot < layout.rows() * 9; slot++) {
            inv.setItem(slot, filler);
        }
    }
}
