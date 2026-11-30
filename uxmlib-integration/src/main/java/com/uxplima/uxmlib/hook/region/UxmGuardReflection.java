package com.uxplima.uxmlib.hook.region;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import org.bukkit.Server;
import org.bukkit.plugin.Plugin;

import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * The regions of the uxmEssentials guard module, reached through uxmEssentials' published API <b>by reflection</b>:
 * nothing here compiles against uxmEssentials, so this class loads and answers "nothing" on a server without it.
 *
 * <p>The API is found in the Bukkit services manager with uxmEssentials' own class loader, and found again until it
 * is there, because a plugin that asks may enable before uxmEssentials does. Any reflective failure, such as an
 * uxmEssentials whose API changed shape, drops the binding and answers as if the guard were absent: a region filter
 * that is off is better than one that throws on every block.
 *
 * <p>The guard keeps one region per world that covers all of it (imported from WorldGuard's {@code __global__}, or
 * written as a global region). That region is the world's default rules, not a place, so it is left out of every
 * answer here, as WorldGuard leaves {@code __global__} out of its applicable regions. A point covered only by it is
 * wilderness.
 *
 * <p>Every call is safe from any thread: the guard answers from an immutable snapshot and no Bukkit world is
 * touched.
 */
@NullMarked
public final class UxmGuardReflection {

    /** The plugin's name as Bukkit knows it. */
    public static final String PLUGIN = "uxmEssentials";

    /** The action ids whose refusal means "may not build here", as the guard's WorldGuard import maps the flag. */
    public static final List<String> BUILD_ACTIONS = List.of("break", "place");

    /** The action ids whose refusal means "may not interact here", as the guard's WorldGuard import maps the flag. */
    public static final List<String> INTERACT_ACTIONS = List.of("use", "interact");

    private static final String API = "com.uxplima.uxmessentials.api.bukkit.UxmEssentialsApi";
    private static final String GUARD = "com.uxplima.uxmessentials.api.query.UxmGuardQuery";
    private static final String REGIONS = "com.uxplima.uxmessentials.api.query.UxmRegionsQuery";
    private static final String LOCATION = "com.uxplima.uxmessentials.api.view.UxmLocation";
    private static final String REGION = "com.uxplima.uxmessentials.api.view.UxmRegion";

    private final Server server;
    private volatile @Nullable Bound bound;

    /** One guard region as a caller sees it: its id, its priority, and who holds it. */
    public record GuardRegion(String id, int priority, Set<UUID> owners, Set<UUID> members) {

        public GuardRegion {
            Objects.requireNonNull(id, "id");
            owners = Set.copyOf(owners);
            members = Set.copyOf(members);
        }

        /** Whether {@code player} owns this region or is one of its members. */
        public boolean trusts(UUID player) {
            Objects.requireNonNull(player, "player");
            return owners.contains(player) || members.contains(player);
        }
    }

    /** The reflective handles, found once per binding. */
    private record Bound(
            Object api,
            Method guard,
            Method regions,
            Constructor<?> location,
            Method allowed,
            Method within,
            Method at,
            Method regionsAvailable,
            Method id,
            Method priority,
            Method owners,
            Method members) {}

    public UxmGuardReflection(Server server) {
        this.server = Objects.requireNonNull(server, "server");
    }

    /** Whether uxmEssentials is installed, enabled or not yet. A plugin that enables first still sees it later. */
    public static boolean isInstalled(Server server) {
        Objects.requireNonNull(server, "server");
        return server.getPluginManager().getPlugin(PLUGIN) != null;
    }

    /** Whether uxmEssentials is enabled and its guard module is running, so a question here gets a real answer. */
    public boolean available() {
        Bound handles = bind();
        if (handles == null) {
            return false;
        }
        try {
            return guardQuery(handles) != null && regionsQuery(handles) != null;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            bound = null;
            return false;
        }
    }

    /**
     * Whether {@code player} may do every one of {@code actions} at the point, by the guard's rules. True when the
     * guard is absent: nothing protects the point. False when the guard is there and its answer fails: a protection
     * that cannot be read is closed, not open.
     */
    public boolean allowed(UUID player, Collection<String> actions, String world, double x, double y, double z) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(actions, "actions");
        Objects.requireNonNull(world, "world");
        Bound handles = bind();
        if (handles == null) {
            return true;
        }
        try {
            Object guard = guardQuery(handles);
            if (guard == null) {
                return true;
            }
            Object where = handles.location().newInstance(world, x, y, z);
            for (String action : actions) {
                if (!Boolean.TRUE.equals(handles.allowed().invoke(guard, player, action, where))) {
                    return false;
                }
            }
            return true;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            // The guard is here and could not answer: refuse rather than wave the action through. The binding is
            // dropped, so the next question binds again, or finds the guard gone and answers as if it were absent.
            bound = null;
            return false;
        }
    }

    /**
     * The regions that hold the point, highest priority first, without the world-wide region. Empty when the guard
     * is absent or the point is wilderness.
     */
    public List<GuardRegion> covering(String world, double x, double y, double z) {
        Objects.requireNonNull(world, "world");
        Bound handles = bind();
        if (handles == null) {
            return List.of();
        }
        try {
            Object guard = guardQuery(handles);
            Object regions = regionsQuery(handles);
            if (guard == null || regions == null) {
                return List.of();
            }
            Object where = handles.location().newInstance(world, x, y, z);
            // The point query honours height and shape but holds the world-wide region; the column query leaves
            // that region out. A region in both is a placed region that holds this very point.
            Set<String> placed = new HashSet<>();
            for (Object region : list(handles.within().invoke(guard, where, 0))) {
                placed.add(String.valueOf(handles.id().invoke(region)));
            }
            List<GuardRegion> found = new ArrayList<>();
            for (Object region : list(future(handles.at().invoke(regions, where)))) {
                GuardRegion view = view(handles, region);
                if (placed.contains(view.id())) {
                    found.add(view);
                }
            }
            return List.copyOf(found);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            bound = null;
            return List.of();
        }
    }

    /**
     * The regions whose ground holds the column at {@code x}, {@code z}, at any height, highest priority first,
     * without the world-wide region. What a claim question needs: land is held regardless of height.
     */
    public List<GuardRegion> column(String world, int x, int z) {
        Objects.requireNonNull(world, "world");
        Bound handles = bind();
        if (handles == null) {
            return List.of();
        }
        try {
            Object guard = guardQuery(handles);
            if (guard == null) {
                return List.of();
            }
            Object where = handles.location().newInstance(world, x + 0.5, 64.0, z + 0.5);
            List<GuardRegion> found = new ArrayList<>();
            for (Object region : list(handles.within().invoke(guard, where, 0))) {
                found.add(view(handles, region));
            }
            found.sort(Comparator.comparingInt(GuardRegion::priority).reversed());
            return List.copyOf(found);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            bound = null;
            return List.of();
        }
    }

    private static @Nullable Object guardQuery(Bound handles) throws ReflectiveOperationException {
        return present(handles.guard().invoke(handles.api()));
    }

    private static @Nullable Object regionsQuery(Bound handles) throws ReflectiveOperationException {
        Object regions = present(handles.regions().invoke(handles.api()));
        if (regions == null || !Boolean.TRUE.equals(handles.regionsAvailable().invoke(regions))) {
            return null;
        }
        return regions;
    }

    private static @Nullable Object present(@Nullable Object optional) {
        return optional instanceof Optional<?> value ? value.orElse(null) : null;
    }

    /** A completed answer; the guard answers at once, and a pending one is read as no answer rather than waited on. */
    private static @Nullable Object future(@Nullable Object answer) {
        return answer instanceof CompletableFuture<?> pending ? pending.getNow(null) : null;
    }

    private static List<?> list(@Nullable Object value) {
        return value instanceof List<?> items ? items : List.of();
    }

    private static GuardRegion view(Bound handles, Object region) throws ReflectiveOperationException {
        return new GuardRegion(
                String.valueOf(handles.id().invoke(region)),
                ((Number) Objects.requireNonNull(handles.priority().invoke(region), "priority")).intValue(),
                uuids(handles.owners().invoke(region)),
                uuids(handles.members().invoke(region)));
    }

    /** The holders that are players. A holder the guard writes in another form is left out, never guessed at. */
    private static Set<UUID> uuids(@Nullable Object holders) {
        Set<UUID> found = new LinkedHashSet<>();
        for (Object holder : list(holders)) {
            try {
                found.add(UUID.fromString(String.valueOf(holder)));
            } catch (IllegalArgumentException notPlayer) {
                // Not a player id: skip it.
            }
        }
        return found;
    }

    private @Nullable Bound bind() {
        Bound current = bound;
        if (current != null) {
            return current;
        }
        Plugin essentials = server.getPluginManager().getPlugin(PLUGIN);
        if (essentials == null || !essentials.isEnabled()) {
            return null;
        }
        try {
            ClassLoader loader = essentials.getClass().getClassLoader();
            Class<?> apiType = Class.forName(API, true, loader);
            Object api = server.getServicesManager().load(apiType);
            if (api == null) {
                return null;
            }
            Class<?> guardType = Class.forName(GUARD, true, loader);
            Class<?> regionsType = Class.forName(REGIONS, true, loader);
            Class<?> locationType = Class.forName(LOCATION, true, loader);
            Class<?> regionType = Class.forName(REGION, true, loader);
            Bound found = new Bound(
                    api,
                    apiType.getMethod("guard"),
                    apiType.getMethod("regions"),
                    locationType.getConstructor(String.class, double.class, double.class, double.class),
                    guardType.getMethod("allowed", UUID.class, String.class, locationType),
                    guardType.getMethod("within", locationType, int.class),
                    regionsType.getMethod("at", locationType),
                    regionsType.getMethod("available"),
                    regionType.getMethod("id"),
                    regionType.getMethod("priority"),
                    regionType.getMethod("owners"),
                    regionType.getMethod("members"));
            bound = found;
            return found;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            return null;
        }
    }
}
