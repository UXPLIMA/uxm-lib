package com.uxplima.uxmlib.hook.region;

import static com.uxplima.uxmlib.hook.region.FakeGuardServer.at;
import static com.uxplima.uxmlib.hook.region.FakeGuardServer.player;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;

import com.uxplima.uxmlib.hook.region.FakeGuardServer.Box;
import org.junit.jupiter.api.Test;

/** The uxmEssentials guard as a region provider, reached through its published API by reflection. */
class UxmGuardRegionServiceTest {

    private static final UUID OWNER = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID MEMBER = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final UUID STRANGER = UUID.fromString("00000000-0000-0000-0000-000000000003");

    /** A spawn box over an arena column, inside a world-wide region, as the lobby's import leaves one. */
    private static FakeGuardServer lobby() {
        return new FakeGuardServer()
                .region(Box.global("wg-global"))
                .region(new Box("spawn", 5, false, 0, 60, 0, 10, 70, 10, List.of(OWNER), List.of(MEMBER)))
                .region(new Box("arena", 1, false, 0, 0, 0, 20, 200, 20, List.of(STRANGER), List.of()));
    }

    private static RegionService service(FakeGuardServer fake) {
        return new UxmGuardRegionService(new UxmGuardReflection(fake.server()));
    }

    @Test
    void namesTheRegionsHoldingAPointHighestPriorityFirstWithoutTheWorldWideOne() {
        assertThat(service(lobby()).regionsAt(at(5, 65, 5))).containsExactly("spawn", "arena");
    }

    @Test
    void honoursHeightSoAPointAboveARegionIsNotInIt() {
        assertThat(service(lobby()).regionsAt(at(5, 120, 5))).containsExactly("arena");
    }

    @Test
    void readsAPointCoveredOnlyByTheWorldWideRegionAsWilderness() {
        RegionService guard = service(lobby());

        assertThat(guard.regionsAt(at(500, 65, 500))).isEmpty();
        assertThat(guard.isWilderness(at(500, 65, 500))).isTrue();
        assertThat(guard.isWilderness(at(5, 65, 5))).isFalse();
    }

    @Test
    void letsOnlyOwnersAndMembersBuildWhereTheGuardSaysSo() {
        RegionService guard = service(lobby());

        assertThat(guard.canBuild(player(OWNER), at(5, 65, 5))).isFalse(); // the arena is not theirs
        assertThat(guard.canBuild(player(STRANGER), at(15, 65, 15))).isTrue(); // their arena, outside spawn
        assertThat(guard.canBuild(player(MEMBER), at(15, 65, 15))).isFalse();
        assertThat(guard.canBuild(player(MEMBER), at(500, 65, 500))).isTrue();
    }

    @Test
    void refusesWhenThePresentGuardCannotAnswer() {
        RegionService guard = service(lobby().withFailingChecks());

        assertThat(guard.canBuild(player(OWNER), at(500, 65, 500))).isFalse();
        assertThat(guard.canInteract(player(OWNER), at(500, 65, 500))).isFalse();
    }

    @Test
    void asksInteractOfTheGuardsUseActions() {
        assertThat(service(lobby()).canInteract(player(MEMBER), at(15, 65, 15))).isTrue();
    }

    @Test
    void isAvailableOnlyWhileTheGuardModuleRuns() {
        assertThat(service(lobby()).isAvailable()).isTrue();
        assertThat(service(lobby().withGuardOff()).isAvailable()).isFalse();
        assertThat(service(lobby().withoutEssentials()).isAvailable()).isFalse();
    }

    @Test
    void answersNothingAndProtectsNothingWithoutUxmEssentials() {
        RegionService guard = service(lobby().withoutEssentials());

        assertThat(guard.regionsAt(at(5, 65, 5))).isEmpty();
        assertThat(guard.canBuild(player(STRANGER), at(5, 65, 5))).isTrue();
    }
}
