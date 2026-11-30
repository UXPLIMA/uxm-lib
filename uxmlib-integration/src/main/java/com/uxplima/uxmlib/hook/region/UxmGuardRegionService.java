package com.uxplima.uxmlib.hook.region;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.entity.Player;

/**
 * A {@link RegionService} backed by the uxmEssentials guard module, the replacement for WorldGuard on a server that
 * runs uxmEssentials. Build means the guard's {@code break} and {@code place} actions, interact its {@code use} and
 * {@code interact} actions: the same split its WorldGuard import makes of WorldGuard's {@code build} and
 * {@code interact} flags, so a filter written for one reads the same on the other.
 *
 * <p>The world-wide region is not a region here, as WorldGuard's {@code __global__} is not: a point covered only by
 * it is wilderness. See {@link UxmGuardReflection}.
 *
 * <p>Found when uxmEssentials is installed, even before it enables, and asked whether it is available on every
 * call, so a plugin that enables first still reaches the guard once it runs.
 */
public final class UxmGuardRegionService implements RegionService {

    private final UxmGuardReflection guard;

    UxmGuardRegionService(UxmGuardReflection guard) {
        this.guard = Objects.requireNonNull(guard, "guard");
    }

    /** The guard region service, or empty when uxmEssentials is not installed. */
    public static Optional<RegionService> find() {
        Server server = Bukkit.getServer();
        if (server == null || !UxmGuardReflection.isInstalled(server)) {
            return Optional.empty();
        }
        return Optional.of(new UxmGuardRegionService(new UxmGuardReflection(server)));
    }

    @Override
    public String pluginName() {
        return UxmGuardReflection.PLUGIN;
    }

    @Override
    public boolean isAvailable() {
        return guard.available();
    }

    @Override
    public boolean canBuild(Player player, Location location) {
        return allowed(player, location, UxmGuardReflection.BUILD_ACTIONS);
    }

    @Override
    public boolean canInteract(Player player, Location location) {
        return allowed(player, location, UxmGuardReflection.INTERACT_ACTIONS);
    }

    @Override
    public Set<String> regionsAt(Location location) {
        Objects.requireNonNull(location, "location");
        World world = location.getWorld();
        if (world == null) {
            return Set.of();
        }
        Set<String> ids = new LinkedHashSet<>();
        for (UxmGuardReflection.GuardRegion region :
                guard.covering(world.getName(), location.getX(), location.getY(), location.getZ())) {
            ids.add(region.id());
        }
        return ids;
    }

    @Override
    public boolean isWilderness(Location location) {
        return regionsAt(location).isEmpty();
    }

    private boolean allowed(Player player, Location location, List<String> actions) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(location, "location");
        World world = location.getWorld();
        // A world-less point has no region to consult; permit it, as the WorldGuard service does.
        if (world == null) {
            return true;
        }
        return guard.allowed(
                player.getUniqueId(), actions, world.getName(), location.getX(), location.getY(), location.getZ());
    }
}
