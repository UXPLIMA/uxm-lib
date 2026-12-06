package com.uxplima.uxmlib.text.message;

import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.identity.Identity;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;

import com.uxplima.uxmlib.text.Text;
import org.jspecify.annotations.Nullable;

/**
 * The i18n facade: resolves a viewer's locale, looks up the locale-specific template for a {@link MessageKey}
 * (three-tier fallback via {@link MessageCatalog}), renders it through MiniMessage with the supplied
 * placeholders, and delivers it over the channel configured for that key.
 *
 * <p>The channel comes from an admin-supplied {@code channels} map (a key mapped to a {@link Message} whose
 * variant selects chat/title/action-bar/boss-bar/silent); a key with no entry defaults to plain chat. The
 * template text always comes from the catalog, so a translator edits text and an operator edits the channel
 * independently. Constructor-injected, no static state.
 *
 * <p>A <b>base {@link TagResolver}</b> is merged into every render. It is where a house style lives: define
 * {@code <accent>} or {@code <value>} once and every template in every lang file may use them, with no pass
 * over the catalog rewriting anything. The templates a debug dump shows are then the ones an operator wrote,
 * not their expansion. A resolver passed to {@link #send} or {@link #render} wins over the base one of the
 * same name, so a call site can always override a house tag for its own line.
 *
 * <p><b>Reloading.</b> The templates, the channels and the base resolver are held together and swapped as one
 * by {@link #reload}, so {@code /reload} re-reads the words as well as the settings without rebuilding the
 * object graph that already holds this instance. A send in flight keeps the set it started with: a title
 * whose two halves came from different reloads would be exactly the mixed-language defect this class works to
 * avoid. The {@link LocaleSource} is not part of that set: it is a strategy rather than content, and a
 * consumer whose default locale is configurable implements one that reads its own config.
 */
public final class Messages {

    /**
     * The suffix a title's subtitle is addressed by in a lang file: the message's own path plus this, so
     * {@code join.welcome} takes its subtitle from {@code join.welcome.subtitle}.
     */
    public static final String SUBTITLE_SUFFIX = ".subtitle";

    private static final System.Logger LOG = System.getLogger(Messages.class.getName());

    /** The tag that names the player a line is drawn for. */
    private static final String VIEWER_TAG = "player";

    /**
     * The collisions already reported, as {@code path/role}. A defect is worth saying once: a line that draws on
     * every tile of a menu would otherwise write the same paragraph into the log sixty times a second.
     */
    private final Set<String> reportedCollisions = ConcurrentHashMap.newKeySet();

    private volatile Content content;

    /** A chat-only facade: every key is delivered as chat with the catalog's template. */
    public Messages(MessageCatalog catalog, LocaleSource locales) {
        this(catalog, locales, Map.of());
    }

    /**
     * @param channels per-key delivery channels, addressed by {@link MessageKey#path()}; a key absent here is
     *     delivered as chat. Copied defensively.
     */
    public Messages(MessageCatalog catalog, LocaleSource locales, Map<String, Message> channels) {
        this(catalog, locales, channels, TagResolver.empty());
    }

    /**
     * @param base tags every render resolves on top of the ones it is passed: a house style's colour roles,
     *     say. A call site's own resolver of the same name wins over it.
     */
    public Messages(MessageCatalog catalog, LocaleSource locales, Map<String, Message> channels, TagResolver base) {
        this(catalog, locales, channels, base, LineStyle.NONE);
    }

    /**
     * @param lines how a line an operator wrote is painted before {@link #renderLine} draws it: a consumer whose
     *     house style is a pass over the catalogue, rather than the base resolver, hands that same pass here, or
     *     the roles in a hologram or menu line reach the player as written. It is kept across every reload.
     */
    public Messages(
            MessageCatalog catalog,
            LocaleSource locales,
            Map<String, Message> channels,
            TagResolver base,
            LineStyle lines) {
        this.content = new Content(catalog, locales, channels, base, lines);
    }

    /**
     * Replace the templates alone, keeping the locale source, channels and base resolver already in use.
     *
     * <p>Reach for this only when the templates are the only thing that moved. A config that lets an operator
     * set the server's language is the common case where they are not: the new catalog carries the new words,
     * but the {@link LocaleSource} kept here still answers with the language the last one was built for, and
     * a console reading a locale-less audience keeps getting the old one. Pass all four to
     * {@link #reload(MessageCatalog, LocaleSource, Map, TagResolver)} whenever a reload re-reads a config:
     * handing it {@code Map.of()} and {@link TagResolver#empty()} is cheaper than finding this out later.
     */
    public void reload(MessageCatalog catalog) {
        Content current = content;
        reload(catalog, current.locales(), current.channels(), current.base());
    }

    /**
     * Replace everything a render reads, in one step. Sends that have already begun finish with the set they
     * started with; every send after this returns uses the new one. Pass all four even when only one changed:
     * that is what stops a reload leaving one half of what a player sees behind.
     */
    public void reload(MessageCatalog catalog, LocaleSource locales, Map<String, Message> channels, TagResolver base) {
        this.content = new Content(catalog, locales, channels, base, content.lines());
    }

    /** Render {@code key} for {@code viewer}'s locale, substituting {@code resolvers}, and deliver it. */
    public void send(Audience viewer, MessageKey key, TagResolver... resolvers) {
        Objects.requireNonNull(viewer, "viewer");
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(resolvers, "resolvers");
        Content snapshot = content;
        Message channel = channel(snapshot, key);
        if (channel instanceof Message.TitleText title) {
            showTitle(snapshot, viewer, key, title, resolvers);
            return;
        }
        channel.send(viewer, render(snapshot, viewer, key, resolvers));
    }

    /** The rendered {@link Component} for {@code key} in {@code viewer}'s locale, without delivering it. */
    public Component render(Audience viewer, MessageKey key, TagResolver... resolvers) {
        Objects.requireNonNull(viewer, "viewer");
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(resolvers, "resolvers");
        return render(content, viewer, key, resolvers);
    }

    /**
     * {@link #render(Audience, MessageKey, TagResolver...)} for a caller that knows the language and not the viewer:
     * an item view drawing on a network thread, where the player object is not to be touched. {@code viewerName}
     * fills {@code <player>} when given.
     */
    public Component render(Locale locale, @Nullable String viewerName, MessageKey key, TagResolver... resolvers) {
        Objects.requireNonNull(locale, "locale");
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(resolvers, "resolvers");
        Content snapshot = content;
        return parse(
                snapshot,
                Optional.ofNullable(viewerName),
                key.path(),
                snapshot.catalog().template(key, locale),
                resolvers);
    }

    /**
     * Draw one line from a configuration file for {@code viewer}. A line written as {@code @key name=value} reads
     * that catalogue entry in the viewer's language, its {@code {name}} tokens and {@code <name>} tags filled from
     * the arguments; any other line is painted with the {@link LineStyle} this was built with, in the viewer's
     * language. Both go through the house style every catalogue line does, so an item, a menu or a hologram an
     * owner writes looks like the rest.
     */
    public Component renderLine(Audience viewer, String line, TagResolver... resolvers) {
        Objects.requireNonNull(viewer, "viewer");
        Objects.requireNonNull(line, "line");
        Objects.requireNonNull(resolvers, "resolvers");
        Content snapshot = content;
        Optional<CatalogLine> reference = reference(snapshot, line);
        if (reference.isEmpty()) {
            return parse(
                    snapshot,
                    viewer,
                    line,
                    snapshot.lines().paint(line, snapshot.locales().localeOf(viewer)),
                    resolvers);
        }
        CatalogLine named = reference.get();
        String template = named.fill(entry(snapshot, viewer, named));
        return parse(
                snapshot, viewer, named.key(), template, OperatorLines.withArguments(named.arguments(), resolvers));
    }

    /**
     * {@link #renderLine(Audience, String, TagResolver...)} for a caller that knows the language and not the viewer:
     * an item view drawing on a network thread, where the player object is not to be touched. {@code viewerName}
     * fills {@code <player>} when given.
     */
    public Component renderLine(Locale locale, @Nullable String viewerName, String line, TagResolver... resolvers) {
        Objects.requireNonNull(locale, "locale");
        Objects.requireNonNull(line, "line");
        Objects.requireNonNull(resolvers, "resolvers");
        Content snapshot = content;
        Optional<String> name = Optional.ofNullable(viewerName);
        Optional<CatalogLine> reference = reference(snapshot, line);
        if (reference.isEmpty()) {
            return parse(snapshot, name, line, snapshot.lines().paint(line, locale), resolvers);
        }
        CatalogLine named = reference.get();
        String template = named.fill(snapshot.catalog().template(MessageKey.of(named.key(), named.key()), locale));
        return parse(snapshot, name, named.key(), template, OperatorLines.withArguments(named.arguments(), resolvers));
    }

    /**
     * {@code line} as text for {@code viewer}: the entry it names in their language with its {@code {name}}
     * tokens filled, or the line itself. For a caller with a pipeline of its own (placeholders before parsing).
     */
    public String expandLine(Audience viewer, String line) {
        Objects.requireNonNull(viewer, "viewer");
        Objects.requireNonNull(line, "line");
        Content snapshot = content;
        return expand(snapshot, snapshot.locales().localeOf(viewer), line);
    }

    /** {@link #expandLine(Audience, String)} for a caller that knows the language and not the viewer. */
    public String expandLine(Locale locale, String line) {
        Objects.requireNonNull(locale, "locale");
        Objects.requireNonNull(line, "line");
        return expand(content, locale, line);
    }

    private static String expand(Content snapshot, Locale locale, String line) {
        return reference(snapshot, line)
                .map(named -> named.fill(snapshot.catalog().template(MessageKey.of(named.key(), named.key()), locale)))
                .orElse(line);
    }

    /** Whether {@code line} names an entry some language file holds. */
    public boolean isCatalogLine(String line) {
        Objects.requireNonNull(line, "line");
        return reference(content, line).isPresent();
    }

    private static Optional<CatalogLine> reference(Content snapshot, String line) {
        return CatalogLine.parse(line).filter(named -> snapshot.catalog().declares(named.key()));
    }

    private static String entry(Content snapshot, Audience viewer, CatalogLine named) {
        Locale locale = snapshot.locales().localeOf(viewer);
        return snapshot.catalog().template(MessageKey.of(named.key(), named.key()), locale);
    }

    /**
     * The locale {@code viewer} is being served: the language every message this facade renders for them
     * comes out in.
     *
     * <p>For text a plugin computes rather than writes: a colour name built from an enum id, a lobby name
     * an operator typed into a config, anything with no catalog entry behind it. That text still has to be
     * styled for the reader's language, and asking here rather than reading a player's own locale is the
     * difference between one interface and two: a server that pins a locale, or maps an unknown language
     * onto its default, would otherwise hand somebody catalog text in one language and computed text
     * styled for another. Both answers have to come from the same place, and this is that place.
     *
     * <p>Read off the live snapshot, so a reload that swapped the {@link LocaleSource} is answered with
     * the new one.
     */
    public Locale localeOf(Audience viewer) {
        Objects.requireNonNull(viewer, "viewer");
        return content.locales().localeOf(viewer);
    }

    /**
     * {@link #localeOf} as a {@link LocaleSource}, for a layer beside the catalog that has to answer in the same
     * language: the command layer, and the command list a client is sent. Read live, like {@link #localeOf}.
     */
    public LocaleSource locales() {
        return new LocaleSource() {
            @Override
            public Locale defaultLocale() {
                return content.locales().defaultLocale();
            }

            @Override
            public Locale localeOf(Audience viewer) {
                return Messages.this.localeOf(viewer);
            }
        };
    }

    /** The catalog this facade currently reads from, for callers that need direct template access. */
    public MessageCatalog catalog() {
        return content.catalog();
    }

    private Component render(Content snapshot, Audience viewer, MessageKey key, TagResolver[] resolvers) {
        Locale locale = snapshot.locales().localeOf(viewer);
        return parse(snapshot, viewer, key.path(), snapshot.catalog().template(key, locale), resolvers);
    }

    /**
     * Say so when a value a caller supplied cannot reach the line it was meant for.
     *
     * <p>{@code <level>} is a colour role in {@code theme.conf} and it is also the natural name for a level
     * number. The style pass runs once when the plugin loads, long before any value exists, so it paints the
     * token and consumes it; the resolver then meets nothing to fill and the sentence still reads like a
     * sentence: {@code Level  of 100}. Nothing throws, and only a person looking at a screen would notice.
     *
     * <p>So the pass writes down which role tokens it ate that a value could have been meant by, and this is the
     * one place that holds those and the values a caller actually supplies at the same time. It cannot make the
     * value win, because the painting happened at load and the line no longer says {@code level}; what it can do
     * is refuse to let it be silent. Rename the value, rename the role, or name the value to
     * {@link com.uxplima.uxmlib.text.style.Styler#style(MessageCatalog, Iterable, java.util.Map, Locale,
     * java.util.function.Predicate)} and the pass will leave the token for it.
     *
     * <p>Only the caller's own resolvers are asked. The base resolver is the house style, and a house tag that
     * shares a name with a role is the house's business.
     */
    private void reportShadowed(Content snapshot, String path, TagResolver[] resolvers) {
        if (resolvers.length == 0) {
            return;
        }
        Set<String> shadowed = snapshot.catalog().shadowedRoles(path);
        if (shadowed.isEmpty()) {
            return;
        }
        for (String role : shadowed) {
            if (supplies(resolvers, role) && reportedCollisions.add(path + '/' + role)) {
                LOG.log(
                        System.Logger.Level.ERROR,
                        "The catalogue line at '" + path + "' writes <" + role + ">, which theme.conf owns as a"
                                + " colour role. The style pass painted it when the plugin loaded, so the value"
                                + " named '" + role + "' cannot reach that line and the line renders without it."
                                + " Rename the value, rename the role, or name the value to Styler.style so the"
                                + " pass leaves the token alone.");
            }
        }
    }

    private static boolean supplies(TagResolver[] resolvers, String role) {
        for (TagResolver resolver : resolvers) {
            if (resolver.has(role)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Show a title, taking both of its halves from the same place. A translator addresses the subtitle in
     * the lang file as the message's path plus {@value #SUBTITLE_SUFFIX}. The pair is looked for in the
     * viewer's own language first and the default locale second (the catalog's own tiers), and the first
     * tier that has <em>both</em> halves renders the title; when no tier does, both come from the operator's
     * {@code channels} entry, which is why a title entry must carry its {@code text}.
     *
     * <p>The choice is made per title rather than per half on purpose. Deciding each half on its own is what
     * puts a translated line above an untranslated one when a lang file has the title and not the subtitle,
     * and a half-translated title is the one outcome a player reads as broken. It is also made per locale, at
     * render time: one language's file missing a subtitle must not decide anything for the languages whose
     * files are complete.
     */
    private void showTitle(
            Content snapshot, Audience viewer, MessageKey key, Message.TitleText title, TagResolver[] resolvers) {
        MessageKey subtitleKey = subtitleKeyOf(key, title);
        Locale locale = snapshot.locales().localeOf(viewer);
        Locale fallback = snapshot.catalog().defaultLocale();
        if (showFrom(snapshot, viewer, locale, key, subtitleKey, title, resolvers)
                || showFrom(snapshot, viewer, fallback, key, subtitleKey, title, resolvers)) {
            return;
        }
        title.send(
                viewer,
                parse(snapshot, viewer, key.path(), title.template(), resolvers),
                parse(snapshot, viewer, subtitleKey.path(), title.subtitle(), resolvers));
    }

    /** Show the title from {@code locale}'s own lang file, or report that it does not hold both halves. */
    private boolean showFrom(
            Content snapshot,
            Audience viewer,
            Locale locale,
            MessageKey key,
            MessageKey subtitleKey,
            Message.TitleText title,
            TagResolver[] resolvers) {
        Optional<String> text = snapshot.catalog().find(key, locale);
        Optional<String> subtitle = snapshot.catalog().find(subtitleKey, locale);
        if (text.isEmpty() || subtitle.isEmpty()) {
            return false;
        }
        title.send(
                viewer,
                parse(snapshot, viewer, key.path(), text.get(), resolvers),
                parse(snapshot, viewer, subtitleKey.path(), subtitle.get(), resolvers));
        return true;
    }

    /**
     * Parse one template with the base resolver and the viewer's name behind the caller's own. MiniMessage gives
     * the last resolver it is handed the final say, so the base goes in first and a call site's {@code <name>}
     * beats a house {@code <name>} rather than being shadowed by it.
     *
     * <p>{@code <player>} names the viewer unless the caller names someone else, so a line that greets the
     * player it is drawn for reads right even where the call site forgot to pass the name. The name goes in as
     * text and is never read as markup.
     */
    private Component parse(Content snapshot, Audience viewer, String path, String template, TagResolver[] resolvers) {
        return parse(snapshot, nameOf(viewer), path, template, resolvers);
    }

    private Component parse(
            Content snapshot, Optional<String> viewerName, String path, String template, TagResolver[] resolvers) {
        reportShadowed(snapshot, path, resolvers);
        TagResolver[] all = new TagResolver[resolvers.length + 2];
        all[0] = snapshot.base();
        all[1] = viewerName
                .map(name -> (TagResolver) Placeholder.unparsed(VIEWER_TAG, name))
                .orElse(TagResolver.empty());
        System.arraycopy(resolvers, 0, all, 2, resolvers.length);
        return Text.mini(template, TagResolver.resolver(all));
    }

    /**
     * The viewer's name: the audience's own when it carries one, else the player's, else none. A pointer or a name
     * that answers null, as a mocked player's does, is read as no name.
     */
    private static Optional<String> nameOf(Audience viewer) {
        Optional<String> named = Objects.requireNonNullElse(viewer.get(Identity.NAME), Optional.empty());
        if (named.isPresent()) {
            return named;
        }
        return BukkitViewers.nameOf(viewer);
    }

    private static Message channel(Content snapshot, MessageKey key) {
        Message configured = snapshot.channels().get(key.path());
        return configured != null ? configured : new Message.Chat(key.defaultTemplate());
    }

    /**
     * The catalog key holding {@code key}'s subtitle. Only its path is ever read here: the halves are looked
     * up one tier at a time, so the operator's own subtitle stands in for the built-in default the interface
     * asks for.
     */
    private static MessageKey subtitleKeyOf(MessageKey key, Message.TitleText title) {
        return new SubtitleKey(key.path() + SUBTITLE_SUFFIX, title.subtitle());
    }

    /** The derived key for a title's subtitle; a record so two lookups for the same title compare equal. */
    private record SubtitleKey(String path, String defaultTemplate) implements MessageKey {}

    /**
     * Everything a reload replaces, held as one value so a send never sees half of an old set and half of a
     * new one.
     */
    private record Content(
            MessageCatalog catalog,
            LocaleSource locales,
            Map<String, Message> channels,
            TagResolver base,
            LineStyle lines) {
        Content {
            Objects.requireNonNull(catalog, "catalog");
            Objects.requireNonNull(locales, "locales");
            Objects.requireNonNull(base, "base");
            Objects.requireNonNull(lines, "lines");
            channels = Map.copyOf(Objects.requireNonNull(channels, "channels"));
        }
    }
}
