package com.uxplima.uxmlib.claim;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.plugin.Plugin;

import com.uxplima.uxmlib.common.Log;
import com.uxplima.uxmlib.hook.region.UxmGuardReflection;
import com.uxplima.uxmlib.hook.region.UxmGuardReflection.GuardRegion;
import org.jspecify.annotations.NullMarked;

/**
 * {@link ClaimProvider} backed by the regions of the uxmEssentials guard module, reached by reflection through
 * {@link UxmGuardReflection}. Here a "claim" is a guard region whose ground holds the column, so land a player owns
 * or is a member of is theirs, as with {@link WorldGuardClaimProvider}.
 *
 * <p>The world-wide region is not a claim: a column covered only by it is unclaimed, or nothing could ever be set
 * in the wilderness. The guard has no per-player ban, so {@link ClaimLookup#isBanned} is always {@code false}, and
 * a region may have several owners, so {@link ClaimLookup#owner()} stays empty and callers gate on
 * {@link ClaimLookup#isOwner(UUID)}.
 */
@NullMarked
public final class UxmGuardClaimProvider implements ClaimProvider {

    private final Server server;
    private final UxmGuardReflection guard;

    public UxmGuardClaimProvider(Plugin plugin, Server server, Log log) {
        Objects.requireNonNull(plugin, "plugin");
        Objects.requireNonNull(log, "log");
        this.server = Objects.requireNonNull(server, "server");
        this.guard = new UxmGuardReflection(server);
    }

    @Override
    public boolean active() {
        // Installed rather than enabled: providers are bound once, and uxmEssentials may enable after the caller.
        // An installed guard that is not running yet answers no claim until it is.
        return UxmGuardReflection.isInstalled(server);
    }

    @Override
    public Optional<ClaimLookup> claimAt(ClaimWorld world, int blockX, int blockZ) {
        Objects.requireNonNull(world, "world");
        World bukkitWorld = server.getWorld(world.uid());
        if (bukkitWorld == null) {
            return Optional.empty();
        }
        List<GuardRegion> regions = guard.column(bukkitWorld.getName(), blockX, blockZ);
        return regions.isEmpty() ? Optional.empty() : Optional.of(new GuardClaimLookup(regions));
    }

    /** The guard regions holding one column, as the port's read-only claim view. */
    record GuardClaimLookup(List<GuardRegion> regions) implements ClaimLookup {

        GuardClaimLookup {
            regions = List.copyOf(regions);
        }

        @Override
        public boolean isTrusted(UUID player) {
            Objects.requireNonNull(player, "player");
            return regions.stream().anyMatch(region -> region.trusts(player));
        }

        @Override
        public boolean isOwner(UUID player) {
            Objects.requireNonNull(player, "player");
            return regions.stream().anyMatch(region -> region.owners().contains(player));
        }

        @Override
        public boolean isBanned(UUID player) {
            Objects.requireNonNull(player, "player");
            return false;
        }
    }
}
