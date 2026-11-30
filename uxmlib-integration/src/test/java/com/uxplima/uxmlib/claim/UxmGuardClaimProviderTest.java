package com.uxplima.uxmlib.claim;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.UUID;
import java.util.logging.Logger;

import org.bukkit.plugin.Plugin;

import com.uxplima.uxmlib.common.Log;
import com.uxplima.uxmlib.hook.region.FakeGuardServer;
import com.uxplima.uxmlib.hook.region.FakeGuardServer.Box;
import org.junit.jupiter.api.Test;

/** uxmEssentials guard regions as claims: land a player owns or is a member of. */
class UxmGuardClaimProviderTest {

    private static final UUID OWNER = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID MEMBER = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final UUID STRANGER = UUID.fromString("00000000-0000-0000-0000-000000000003");
    private static final ClaimWorld WORLD = new ClaimWorld(FakeGuardServer.WORLD_ID, FakeGuardServer.WORLD);

    private static ClaimProvider provider(FakeGuardServer fake) {
        Plugin caller = (Plugin) Proxy.newProxyInstance(
                UxmGuardClaimProviderTest.class.getClassLoader(), new Class<?>[] {Plugin.class}, (self, m, a) -> null);
        return new UxmGuardClaimProvider(caller, fake.server(), Log.of(Logger.getLogger("test")));
    }

    private static FakeGuardServer spawn() {
        return new FakeGuardServer()
                .region(Box.global("wg-global"))
                .region(new Box("spawn", 5, false, 0, 60, 0, 10, 70, 10, List.of(OWNER), List.of(MEMBER)));
    }

    @Test
    void holdsAColumnAtAnyHeightForItsOwnersAndMembers() {
        ClaimProvider.ClaimLookup claim = provider(spawn()).claimAt(WORLD, 5, 5).orElseThrow();

        assertThat(claim.isOwner(OWNER)).isTrue();
        assertThat(claim.isTrusted(MEMBER)).isTrue();
        assertThat(claim.isOwner(MEMBER)).isFalse();
        assertThat(claim.isTrusted(STRANGER)).isFalse();
        assertThat(claim.isBanned(STRANGER)).isFalse();
    }

    @Test
    void leavesLandCoveredOnlyByTheWorldWideRegionUnclaimed() {
        assertThat(provider(spawn()).claimAt(WORLD, 500, 500)).isEmpty();
    }

    @Test
    void isActiveWhenUxmEssentialsIsInstalledAndAnswersNothingWithoutIt() {
        assertThat(provider(spawn()).active()).isTrue();
        ClaimProvider absent = provider(spawn().withoutEssentials());

        assertThat(absent.active()).isFalse();
        assertThat(absent.claimAt(WORLD, 5, 5)).isEmpty();
    }

    @Test
    void isOneOfTheProvidersAnOperatorCanTurnOff() {
        assertThat(ClaimProviders.candidateKeys()).contains("uxmessentials");
        assertThat(ClaimProviders.candidatePluginNames()).contains("uxmEssentials");
    }
}
