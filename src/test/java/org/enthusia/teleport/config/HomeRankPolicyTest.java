package org.enthusia.teleport.config;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.logging.Logger;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.enthusia.teleport.EnthusiaTeleportPlugin;
import org.enthusia.teleport.home.HomeManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class HomeRankPolicyTest {
    private static final String RANKS = "homes.rank-limits";
    private static final String CONFIG = "config.yml";
    @TempDir Path directory;

    @Test
    void bundledPermissionNodesRaiseTheHomeLimitWithoutGrantingTheParent() throws Exception {
        var homes = new HomeManager(migrate(defaults()));
        var player = mock(Player.class);
        var permissions = new HashSet<String>();
        when(player.hasPermission(anyString())).thenAnswer(call -> permissions.contains(call.<String>getArgument(0)));
        String[] nodes = {"enthusia.homes.5", "enthusia.homes.10", "enthusia.homes.20"};
        int[] limits = {2, 5, 10, 10, 20, 20, 20, 20};
        for (int mask = 0; mask < limits.length; mask++) {
            permissions.clear();
            for (int i = 0; i < nodes.length; i++) {
                if ((mask & (1 << i)) != 0) permissions.add(nodes[i]);
            }
            assertEquals(limits[mask], homes.getHomeLimit(player), "permissions " + permissions);
        }
        verify(player, never()).hasPermission("enthusia");
        verify(player, never()).hasPermission("enthusia.homes");
    }

    @Test
    void explicitEmptyPolicyStaysEmptyAcrossMigrationAndReload() throws Exception {
        var yaml = defaults();
        yaml.createSection(RANKS);
        assertEquals(Map.of(), ranksAfterMigration(yaml));
    }

    @Test
    void customPolicyKeepsOnlyItsIntegerLeaves() throws Exception {
        var yaml = defaults();
        var ranks = yaml.createSection(RANKS);
        ranks.set("custom.member.homes", 15);
        ranks.set("regular", 4);
        ranks.set("wrong.overflow", 4_294_967_295L);
        ranks.set("wrong.fraction", 7.5);
        ranks.set("wrong.text", "9");
        assertEquals(Map.of("custom.member.homes", 15, "regular", 4), ranksAfterMigration(yaml));
    }

    @Test
    void absentPolicyGetsAllBundledRankNodes() throws Exception {
        var yaml = defaults();
        yaml.set(RANKS, null);
        assertEquals(Map.of("enthusia.homes.5", 5, "enthusia.homes.10", 10, "enthusia.homes.20", 20),
                ranksAfterMigration(yaml));
    }

    private Map<String, Integer> ranksAfterMigration(YamlConfiguration yaml) throws Exception {
        return migrate(yaml).getPluginConfigManager().current().homes().rankLimits();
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
        when(host.getLogger()).thenReturn(Logger.getLogger("home-policy-test"));
        when(host.getResource(CONFIG)).thenAnswer(call -> getClass().getResourceAsStream("/" + CONFIG));
        when(host.getConfig()).thenAnswer(call -> {
            var disk = YamlConfiguration.loadConfiguration(file.toFile());
            disk.setDefaults(defaults());
            return disk;
        });
        var manager = new PluginConfigManager(host);
        when(host.getPluginConfigManager()).thenReturn(manager);
        var first = manager.current().homes().rankLimits();
        var saved = Files.readAllBytes(file);
        manager.reload();
        assertArrayEquals(saved, Files.readAllBytes(file));
        assertEquals(first, manager.current().homes().rankLimits());
        return host;
    }
}
