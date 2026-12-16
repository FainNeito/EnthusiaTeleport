package org.enthusia.teleport.config;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.logging.Logger;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.Statistic;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataContainer;
import org.enthusia.teleport.EnthusiaTeleportPlugin;
import org.enthusia.teleport.rtp.RtpManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class RtpRankPolicyTest {
    private static final String RANKS = "rtp.rank-limits";
    private static final String HIGH = "enthusia.rtp.10";
    private static final String HIGHER = "enthusia.rtp.20";
    private static final String UNLIMITED = "enthusia.rtp.unlimited";
    private static final String CONFIG = "config.yml";
    @TempDir Path directory;

    @Test
    void fullPermissionNodesOutrankThePilotWithoutGrantingTheParent() throws Exception {
        var yaml = defaults();
        yaml.set("rtp.max-uses-default", 1);
        yaml.set("rtp.newcomer.enabled", true);
        var plugin = migrate(yaml);
        var rtp = new RtpManager(plugin);
        var player = mock(Player.class);
        when(player.getPersistentDataContainer()).thenReturn(mock(PersistentDataContainer.class));
        var permissions = new HashSet<String>();
        when(player.hasPermission(anyString())).thenAnswer(call -> permissions.contains(call.<String>getArgument(0)));
        String[] nodes = {HIGH, HIGHER, UNLIMITED};
        int[] limits = {1, 10, 20, 20, -1, -1, -1, -1};
        for (int mask = 0; mask < limits.length; mask++) {
            permissions.clear();
            permissions.add("enthusia.teleport.rtp");
            for (int i = 0; i < nodes.length; i++) {
                if ((mask & (1 << i)) != 0) permissions.add(nodes[i]);
            }
            when(player.getStatistic(Statistic.PLAY_ONE_MINUTE)).thenReturn(20);
            assertEquals(mask == 0 ? 3 : limits[mask], rtp.getLimit(player));
            when(player.getStatistic(Statistic.PLAY_ONE_MINUTE)).thenReturn(1_728_000);
            assertEquals(limits[mask], rtp.getLimit(player));
        }
        verify(player, never()).hasPermission("enthusia");
        verify(player, never()).hasPermission("enthusia.rtp");
    }

    @Test
    void explicitEmptyPolicyStaysEmptyAcrossMigrationAndReload() throws Exception {
        var yaml = defaults();
        yaml.createSection(RANKS);
        assertTrue(ranksAfterMigration(yaml).isEmpty());
    }

    @Test
    void onlyExplicitIntegerLeavesAreGrantsAndAbsentSettingsStillMigrate() throws Exception {
        var yaml = defaults();
        var ranks = yaml.createSection(RANKS);
        ranks.set("custom.member.rtp", 15);
        ranks.set("regular", 4);
        ranks.set("wrong.overflow", 4_294_967_295L);
        ranks.set("wrong.fraction", -1.1);
        ranks.set("wrong.text", "-1");
        yaml.set("rtp.newcomer.window-seconds", null);
        var migrated = migrate(yaml).getPluginConfigManager().current().rtp();
        assertEquals(Map.of("custom.member.rtp", 15, "regular", 4), migrated.rankLimits());
        assertEquals(86400L, migrated.newcomer().windowSeconds());
        assertEquals(86400L, YamlConfiguration.loadConfiguration(directory.resolve(CONFIG).toFile())
                .getLong("rtp.newcomer.window-seconds"));
    }

    @Test
    void absentPolicyGetsAllBundledRankNodes() throws Exception {
        var yaml = defaults();
        yaml.set(RANKS, null);
        assertEquals(Map.of(HIGH, 10, HIGHER, 20, UNLIMITED, -1), ranksAfterMigration(yaml));
    }

    private Map<String, Integer> ranksAfterMigration(YamlConfiguration yaml) throws Exception {
        return migrate(yaml).getPluginConfigManager().current().rtp().rankLimits();
    }

    private YamlConfiguration defaults() throws Exception {
        var yaml = new YamlConfiguration();
        try (var input = Objects.requireNonNull(getClass().getResourceAsStream("/" + CONFIG))) {
            yaml.loadFromString(new String(input.readAllBytes(), StandardCharsets.UTF_8));
        }
        return yaml;
    }

    private EnthusiaTeleportPlugin migrate(YamlConfiguration yaml) throws Exception {
        var file = directory.resolve(CONFIG);
        yaml.save(file.toFile());
        var host = mock(EnthusiaTeleportPlugin.class);
        when(host.getDataFolder()).thenReturn(directory.toFile());
        when(host.getLogger()).thenReturn(Logger.getLogger("rtp-policy-test"));
        when(host.getResource(CONFIG)).thenAnswer(call -> getClass().getResourceAsStream("/" + CONFIG));
        when(host.getConfig()).thenAnswer(call -> {
            var disk = YamlConfiguration.loadConfiguration(file.toFile());
            disk.setDefaults(defaults());
            return disk;
        });
        var manager = new PluginConfigManager(host);
        when(host.getPluginConfigManager()).thenReturn(manager);
        var first = manager.current().rtp().rankLimits();
        var saved = Files.readAllBytes(file);
        manager.reload();
        assertArrayEquals(saved, Files.readAllBytes(file));
        assertEquals(first, manager.current().rtp().rankLimits());
        return host;
    }
}
