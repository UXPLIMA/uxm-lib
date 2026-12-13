package com.uxplima.uxmlib.menu.runtime;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Proxy;
import java.util.Map;

import org.bukkit.entity.Player;

import org.junit.jupiter.api.Test;

/** A binding that builds a tile in code learns where the tile sits, and every later copy of the context keeps it. */
class MenuContextSlotTest {

    private final Player viewer = (Player) Proxy.newProxyInstance(
            getClass().getClassLoader(),
            new Class<?>[] {Player.class},
            (proxy, method, args) -> switch (method.getName()) {
                case "hashCode" -> System.identityHashCode(proxy);
                case "equals" -> proxy == args[0];
                default -> null;
            });

    @Test
    void anOpenKnowsNoSlotUntilAnItemIsDrawn() {
        assertThat(MenuContext.of(viewer, null, 0).slot()).isEqualTo(-1);
    }

    @Test
    void theItemDrawnInASlotIsToldWhichOne() {
        MenuContext drawn = MenuContext.of(viewer, null, 0).withSlot(12);

        assertThat(drawn.slot()).isEqualTo(12);
        assertThat(drawn.withEntry("row")
                        .withPage(2)
                        .withLocalPlaceholders(Map.of("a", "b"))
                        .slot())
                .isEqualTo(12);
    }
}
