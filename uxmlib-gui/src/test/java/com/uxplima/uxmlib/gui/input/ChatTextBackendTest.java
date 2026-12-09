package com.uxplima.uxmlib.gui.input;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import net.kyori.adventure.text.Component;

import org.junit.jupiter.api.Test;

/** A chat prompt closes the menu the player is in before it asks, since a client cannot open chat over a container. */
class ChatTextBackendTest {

    private final List<String> calls = new ArrayList<>();
    private final UUID id = UUID.randomUUID();

    @Test
    void openingAChatPromptClosesTheMenuThenAsks() {
        ChatTextBackend backend = new ChatTextBackend(fake(Plugin.class));

        backend.open(player(), Component.text("name?"), null, result -> {});

        assertThat(calls).containsSubsequence("closeInventory", "sendMessage");
        assertThat(calls.indexOf("closeInventory")).isLessThan(calls.indexOf("sendMessage"));
    }

    private Player player() {
        return (Player) Proxy.newProxyInstance(
                Player.class.getClassLoader(), new Class<?>[] {Player.class}, (proxy, method, args) -> {
                    calls.add(method.getName());
                    return switch (method.getName()) {
                        case "getUniqueId" -> id;
                        case "hashCode" -> System.identityHashCode(proxy);
                        case "equals" -> proxy == args[0];
                        default -> null;
                    };
                });
    }

    private static <T> T fake(Class<T> type) {
        return type.cast(
                Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (proxy, method, args) -> null));
    }
}
