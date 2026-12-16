package org.enthusia.teleport.util;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Map;
import java.util.Objects;
import java.util.logging.Logger;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.ChatColor;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class RetentionThemeTest {
    private static final LegacyComponentSerializer AMP = LegacyComponentSerializer.legacyAmpersand();
    private static final LegacyComponentSerializer SECTION = LegacyComponentSerializer.legacySection();
    @TempDir Path directory;

    @Test
    void onlyTheExactPreviousStockBarUpgradesToTheThemedPlaytimeTitle() {
        String key = "rtp.newcomer-boss-bar";
        String old = "&aWilderness RTPs: &f{remaining} &7| &e/rtp &7| &fNewcomer window: {time}";
        String current = RetentionTheme.stockTemplate(key);
        String expected = "&#FFCF1FWilderness RTPs: &#FFF6E0{remaining} &#AD914B| &#FFCF1F/rtp "
                + "&#AD914B| &#FFF6E0Newcomer playtime left: &#F2D887{time}";
        assertEquals(expected, RetentionTheme.theme(key, old));
        assertEquals(expected, RetentionTheme.theme(key, current));
        assertEquals(old, RetentionTheme.theme("rtp.usage", old));
        assertEquals(old + " ", RetentionTheme.theme(key, old + " "));
        assertEquals(current + "!", RetentionTheme.theme(key, current + "!"));
        assertNull(RetentionTheme.theme(key, null));
    }

    @Test
    void everyApprovedRouteChangesOnlyPresentationAndRecognizesItsBundledValue() throws Exception {
        var defaults = defaults();
        for (String key : new String[]{
            "onboarding.start-survival", "onboarding.first-home", "bed.setup-tip", "respawn.help",
            "rtp.newcomer-boss-bar", "rtp.disabled", "rtp.usage", "rtp.limit-reached", "rtp.search-queued",
            "rtp.search-timeout", "teleport.warmup-start", "teleport.teleported", "teleport.cooldown-active",
            "teleport.combat-blocked", "teleport.world-blocked", "teleport.failed", "teleport.safe-fallback-failed",
            "teleport.warmup-cancelled-move", "teleport.warmup-cancelled-damage", "teleport.warmup-cancelled-combat",
            "teleport.warmup-cancelled-disconnect", "teleport.cancelled-external-state", "teleport.cancelled-reload"
        }) {
            var original = defaults.getString(key);
            assertNotNull(original, key);
            var themed = RetentionTheme.theme(key, original);
            assertEquals(original, RetentionTheme.stockTemplate(key), key);
            assertNotEquals(original, themed, key);
            assertEquals(plain(original), plain(themed), key);
            assertEquals("&dCustom {limit}", RetentionTheme.theme(key, "&dCustom {limit}"), key);
            assertEquals("", RetentionTheme.theme(key, ""), key);
        }
        String nonRetention = defaults.getString("home.set.success");
        assertEquals(nonRetention, RetentionTheme.theme("home.set.success", nonRetention));
    }

    @Test
    void sharedTemplateIsThemedForPlayersOnlyAndStockDiskValuesRemainUntouched() throws Exception {
        String key = "teleport.warmup-start";
        String original = defaults().getString(key);
        var messages = install(defaults());
        var player = mock(Player.class);
        var seconds = Map.of("seconds", "1.6");
        var console = mock(ConsoleCommandSender.class);
        messages.send(player, key, seconds);
        messages.send(console, key, seconds);
        var expected = AMP.deserialize("&#FFF6E0Teleporting in &#FFCF1F1.6s&#FFF6E0. Don't move.");
        verify(player).sendMessage(org.mockito.ArgumentMatchers.<Component>argThat(
                actual -> actual != null && expected.compact().equals(actual.compact())));
        verify(console).sendMessage(ChatColor.translateAlternateColorCodes('&', original.replace("{seconds}", "1.6")));
        assertEquals(original, messages.raw(key));
        assertEquals(original, saved().getString(key));
    }

    @Test
    void customAndBlankOverridesStayEffectiveOnBothPathsAfterReload() throws Exception {
        var yaml = defaults();
        yaml.set("teleport.warmup-start", "&dCustom {seconds}s &lkeep still.");
        yaml.set("teleport.teleported", "");
        yaml.set("rtp.limit-reached", "&bNo trips left ({limit}).");
        yaml.set("rtp.search-timeout", "");
        var messages = install(yaml);
        messages.reload();
        var player = mock(Player.class);
        var seconds = Map.of("seconds", "1.6");
        messages.send(player, "teleport.warmup-start", seconds);
        messages.send(player, "teleport.warmup-start", seconds);
        messages.send(player, "rtp.limit-reached", Map.of("limit", "3"));
        messages.send(player, "teleport.teleported");
        messages.send(player, "teleport.teleported");
        messages.send(player, "rtp.search-timeout");
        verify(player, times(2)).sendMessage(ChatColor.LIGHT_PURPLE + "Custom 1.6s " + ChatColor.BOLD + "keep still.");
        verify(player).sendMessage(ChatColor.AQUA + "No trips left (3).");
        verify(player, never()).sendMessage(any(Component.class));
        verifyNoMoreInteractions(player);
        var saved = saved();
        assertEquals(yaml.getString("teleport.warmup-start"), saved.getString("teleport.warmup-start"));
        assertEquals("", saved.getString("rtp.search-timeout"));
        assertEquals("", saved.getString("teleport.teleported"));
    }

    @Test
    void freshDefaultsAndLegacyStockProduceTheSameGoldLimitAndLightWarning() throws Exception {
        var messages = install(new YamlConfiguration());
        var player = mock(Player.class);
        messages.send(player, "rtp.limit-reached", Map.of("limit", "3"));
        verify(player).sendMessage(AMP.deserialize(
                "&#FFD0C6You have used all your random teleports (&#FFCF1F3&#FFD0C6)."));
    }

    private String plain(String legacy) {
        return ChatColor.stripColor(SECTION.serialize(AMP.deserialize(legacy)));
    }

    private YamlConfiguration defaults() throws Exception {
        try (var reader = new InputStreamReader(
                Objects.requireNonNull(getClass().getResourceAsStream("/messages.yml")), StandardCharsets.UTF_8)) {
            var yaml = new YamlConfiguration();
            yaml.load(reader);
            return yaml;
        }
    }

    private Messages install(YamlConfiguration existing) throws Exception {
        existing.save(directory.resolve("messages.yml").toFile());
        var plugin = mock(Plugin.class);
        when(plugin.getDataFolder()).thenReturn(directory.toFile());
        when(plugin.getLogger()).thenReturn(Logger.getLogger("retention-theme-test"));
        when(plugin.getResource("messages.yml")).thenAnswer(call -> getClass().getResourceAsStream("/messages.yml"));
        return new Messages(plugin);
    }

    private YamlConfiguration saved() {
        return YamlConfiguration.loadConfiguration(directory.resolve("messages.yml").toFile());
    }
}
