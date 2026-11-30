package com.uxplima.uxmlib.hook.region;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import org.bukkit.Location;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.ServicesManager;

import com.uxplima.uxmessentials.api.bukkit.UxmEssentialsApi;
import com.uxplima.uxmessentials.api.query.UxmGuardQuery;
import com.uxplima.uxmessentials.api.query.UxmRegionsQuery;
import com.uxplima.uxmessentials.api.view.UxmLocation;
import com.uxplima.uxmessentials.api.view.UxmRegion;
import org.jspecify.annotations.Nullable;

/**
 * A server with uxmEssentials and its guard, as far as the guard binding sees one: the plugin, the API in the services
 * manager, and one world of regions. The guard behaves as the real one does at its surface: {@code at} holds every
 * region with the point inside, the world-wide one included, highest priority first; {@code within} holds the placed
 * regions whose ground holds the column; build actions in a region are for its owners and members only.
 */
public final class FakeGuardServer {

    public static final String WORLD = "world";
    public static final UUID WORLD_ID = UUID.fromString("00000000-0000-0000-0000-00000000000a");

    /** A region of the fake guard: a box, or the whole world when {@code global}. */
    public record Box(
            String id,
            int priority,
            boolean global,
            int minX,
            int minY,
            int minZ,
            int maxX,
            int maxY,
            int maxZ,
            List<UUID> owners,
            List<UUID> members) {

        public static Box global(String id) {
            return new Box(id, 0, true, 0, 0, 0, 0, 0, 0, List.of(), List.of());
        }

        boolean holds(double x, double y, double z) {
            return global || (holdsColumn(x, z) && y >= minY && y < maxY + 1);
        }

        boolean holdsColumn(double x, double z) {
            return !global && x >= minX && x < maxX + 1 && z >= minZ && z < maxZ + 1;
        }

        UxmRegion view() {
            return new UxmRegion(
                    WORLD,
                    id,
                    priority,
                    owners.stream().map(UUID::toString).toList(),
                    members.stream().map(UUID::toString).toList());
        }
    }

    private final List<Box> regions = new ArrayList<>();
    private boolean installed = true;
    private boolean guardRunning = true;
    private boolean checksFail;

    public FakeGuardServer region(Box box) {
        regions.add(box);
        return this;
    }

    /** A server where uxmEssentials is not installed at all. */
    public FakeGuardServer withoutEssentials() {
        installed = false;
        return this;
    }

    /** A guard whose checks throw, as an uxmEssentials in trouble would. */
    public FakeGuardServer withFailingChecks() {
        checksFail = true;
        return this;
    }

    /** uxmEssentials enabled with its guard module off. */
    public FakeGuardServer withGuardOff() {
        guardRunning = false;
        return this;
    }

    public Server server() {
        Plugin plugin = proxy(Plugin.class, (method, args) -> switch (method) {
            case "isEnabled" -> true;
            case "getName" -> "uxmEssentials";
            default -> null;
        });
        UxmEssentialsApi api = new Api();
        PluginManager plugins = proxy(PluginManager.class, (method, args) -> switch (method) {
            case "getPlugin" -> installed && "uxmEssentials".equals(args[0]) ? plugin : null;
            case "isPluginEnabled" -> installed && "uxmEssentials".equals(args[0]);
            default -> null;
        });
        ServicesManager services = proxy(ServicesManager.class, (method, args) -> switch (method) {
            case "load" -> args[0] == UxmEssentialsApi.class ? api : null;
            default -> null;
        });
        World world = world();
        return proxy(Server.class, (method, args) -> switch (method) {
            case "getPluginManager" -> plugins;
            case "getServicesManager" -> services;
            case "getWorld" -> WORLD_ID.equals(args[0]) || WORLD.equals(args[0]) ? world : null;
            default -> null;
        });
    }

    public static World world() {
        return proxy(World.class, (method, args) -> switch (method) {
            case "getName" -> WORLD;
            case "getUID" -> WORLD_ID;
            default -> null;
        });
    }

    public static Location at(double x, double y, double z) {
        return new Location(world(), x, y, z);
    }

    public static Player player(UUID id) {
        return proxy(Player.class, (method, args) -> switch (method) {
            case "getUniqueId" -> id;
            default -> null;
        });
    }

    private final class Api implements UxmEssentialsApi {

        @Override
        public Optional<UxmGuardQuery> guard() {
            return guardRunning ? Optional.of(new Guard()) : Optional.empty();
        }

        @Override
        public Optional<UxmRegionsQuery> regions() {
            return Optional.of(new Regions());
        }
    }

    private final class Guard implements UxmGuardQuery {

        @Override
        public boolean allowed(UUID player, String action, UxmLocation where) {
            if (checksFail) {
                throw new IllegalStateException("the guard could not answer");
            }
            if (!Set.of("break", "place").contains(action)) {
                return true;
            }
            return regions.stream()
                    .filter(box -> !box.global() && box.holds(where.x(), where.y(), where.z()))
                    .allMatch(box ->
                            box.owners().contains(player) || box.members().contains(player));
        }

        @Override
        public List<UxmRegion> within(UxmLocation where, int radius) {
            return regions.stream()
                    .filter(box -> box.holdsColumn(where.x(), where.z()))
                    .map(Box::view)
                    .toList();
        }
    }

    private final class Regions implements UxmRegionsQuery {

        @Override
        public boolean available() {
            return guardRunning;
        }

        @Override
        public CompletableFuture<List<UxmRegion>> at(UxmLocation where) {
            return CompletableFuture.completedFuture(regions.stream()
                    .filter(box -> box.holds(where.x(), where.y(), where.z()))
                    .sorted(Comparator.comparingInt(Box::priority).reversed())
                    .map(Box::view)
                    .toList());
        }
    }

    @FunctionalInterface
    private interface Answer {
        @Nullable Object answer(String method, @Nullable Object[] args);
    }

    private static <T> T proxy(Class<T> type, Answer answer) {
        return type.cast(Proxy.newProxyInstance(
                FakeGuardServer.class.getClassLoader(), new Class<?>[] {type}, (self, method, args) -> {
                    if (method.getName().equals("hashCode")) {
                        return System.identityHashCode(self);
                    }
                    if (method.getName().equals("equals")) {
                        return self == args[0];
                    }
                    if (method.getName().equals("toString")) {
                        return type.getSimpleName();
                    }
                    return answer.answer(method.getName(), args == null ? new Object[0] : args);
                }));
    }
}
