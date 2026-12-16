package org.enthusia.teleport.rtp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.*;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.Statistic;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.scheduler.BukkitScheduler;
import org.bukkit.scheduler.BukkitTask;
import org.enthusia.teleport.EnthusiaTeleportPlugin;
import org.enthusia.teleport.combat.CombatTagManager;
import org.enthusia.teleport.config.PluginConfig;
import org.enthusia.teleport.config.PluginConfigManager;
import org.enthusia.teleport.teleport.TeleportManager;
import org.enthusia.teleport.util.Messages;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;

final class RtpWarmupRegionTest {
    private static final String PERMISSION = "enthusia.teleport.rtp";
    @TempDir Path directory;

    enum Change { REGION, PERMISSION_REVOKED, WINDOW_EXPIRED }

    @ParameterizedTest
    @EnumSource(Change.class)
    void changedEligibilityDuringWarmupBlocksTeleportAndSuccessfulUseCallback(Change change) {
        var plugin = mock(EnthusiaTeleportPlugin.class);
        var configManager = mock(PluginConfigManager.class);
        var config = mock(PluginConfig.class);
        var settings = mock(PluginConfig.TeleportSettings.class);
        var messages = mock(Messages.class);
        var player = mock(Player.class);
        var scheduler = mock(BukkitScheduler.class);
        var task = mock(BukkitTask.class);
        var world = mock(World.class);
        var point = new Location(world, 300, 100, 300);
        when(world.getName()).thenReturn("world");
        when(plugin.getMessages()).thenReturn(messages);
        when(plugin.getDataFolder()).thenReturn(directory.toFile());
        var yaml = new YamlConfiguration();
        yaml.set("rtp.excluded-regions", List.of());
        when(plugin.getConfig()).thenReturn(yaml);
        var policy = mock(PluginConfig.RtpSettings.class);
        when(config.rtp()).thenReturn(policy);
        when(policy.enabled()).thenReturn(true);
        when(policy.rankLimits()).thenReturn(Map.of());
        when(policy.maxUsesDefault()).thenReturn(0);
        when(policy.newcomer()).thenReturn(new PluginConfig.NewcomerRtpSettings(true, 3, 86400));
        when(player.getPersistentDataContainer()).thenReturn(mock(PersistentDataContainer.class));
        when(player.getStatistic(Statistic.PLAY_ONE_MINUTE)).thenReturn(1_727_999);
        when(player.hasPermission(PERMISSION)).thenReturn(true);
        when(plugin.getPluginConfigManager()).thenReturn(configManager);
        when(plugin.getCombatManager()).thenReturn(mock(CombatTagManager.class));
        when(configManager.current()).thenReturn(config);
        when(config.teleport()).thenReturn(settings);
        when(settings.warmupSeconds()).thenReturn(5.0);
        when(settings.blockedTargetWorlds()).thenReturn(Set.of());
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(player.getLocation()).thenReturn(point);
        when(player.isOnline()).thenReturn(true);
        when(scheduler.runTaskLater(eq(plugin), any(Runnable.class), eq(100L))).thenReturn(task);
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getScheduler).thenReturn(scheduler);
            var teleport = new TeleportManager(plugin);
            when(plugin.getTeleportManager()).thenReturn(teleport);
            var rtp = spy(new RtpManager(plugin));
            assertTrue(rtp.canUse(player));
            rtp.startRtpWarmup(player, point);
            var capture = ArgumentCaptor.forClass(Runnable.class);
            verify(scheduler).runTaskLater(eq(plugin), capture.capture(), eq(100L));
            switch (change) {
                case REGION -> {
                    yaml.set("rtp.excluded-regions", List.of("spawn"));
                    var server = mock(Server.class, RETURNS_DEEP_STUBS);
                    when(plugin.getServer()).thenReturn(server);
                    when(server.getPluginManager().getPlugin("WorldGuard")).thenReturn(null);
                }
                case PERMISSION_REVOKED -> when(player.hasPermission(PERMISSION)).thenReturn(false);
                case WINDOW_EXPIRED -> when(player.getStatistic(Statistic.PLAY_ONE_MINUTE)).thenReturn(1_728_000);
            }
            capture.getValue().run();
            // Bukkit's Location keeps a weak reference to its world.
            assertSame(world, point.getWorld());
            verify(player, never()).teleport(any(Location.class));
            verify(rtp, never()).recordSuccessfulRtp(player);
            assertEquals(0, rtp.getUses(player.getUniqueId()));
            verify(messages).send(player, "teleport.safe-fallback-failed");
        }
    }
}
