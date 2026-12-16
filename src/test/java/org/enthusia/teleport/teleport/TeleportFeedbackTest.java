package org.enthusia.teleport.teleport;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitScheduler;
import org.bukkit.scheduler.BukkitTask;
import org.enthusia.teleport.EnthusiaTeleportPlugin;
import org.enthusia.teleport.api.CancelReason;
import org.enthusia.teleport.combat.CombatTagManager;
import org.enthusia.teleport.config.PluginConfig;
import org.enthusia.teleport.config.PluginConfigManager;
import org.enthusia.teleport.debug.PerformanceMonitor;
import org.enthusia.teleport.util.Messages;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.mockito.Mockito.*;

final class TeleportFeedbackTest {
    @Test
    void scheduledRtpThenOrdinaryTeleportUseTheirOwnFeedbackAndRespectTheSameSuccessPath() {
        var f = new Fixture(1.6);
        var rtp = mock(Runnable.class);
        var ordinary = mock(Runnable.class);
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getScheduler).thenReturn(f.scheduler);
            var manager = new TeleportManager(f.plugin);
            manager.startRtpTeleport(f.player, f.destination, rtp, ignored -> true);
            f.lastWarmup(1).run();
            manager.startTeleport(f.player, f.destination, false, null, "teleport.warmup-start", ordinary);
            f.lastWarmup(2).run();

            verify(f.player, times(2)).teleport(f.destination);
            verify(rtp).run();
            verify(ordinary).run();
            verify(f.messages).sendRetention(f.player, "teleport.warmup-start", Map.of("seconds", "1.6"));
            verify(f.messages).sendRetention(f.player, "teleport.teleported");
            verify(f.messages).send(f.player, "teleport.warmup-start", Map.of("seconds", "1.6"));
            verify(f.messages).send(f.player, "teleport.teleported");
        }
    }

    @Test
    void cancellingRtpDoesNotMoveOrLeakThemedFeedbackIntoTheNextWarmup() {
        var f = new Fixture(1.6);
        var success = mock(Runnable.class);
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getScheduler).thenReturn(f.scheduler);
            bukkit.when(() -> Bukkit.getPlayer(f.id)).thenReturn(f.player);
            var manager = new TeleportManager(f.plugin);
            manager.startRtpTeleport(f.player, f.destination, success, ignored -> true);
            manager.cancelTeleport(f.id, CancelReason.MOVE);
            f.lastWarmup(1).run();
            manager.startTeleport(f.player, f.destination, false, null, "teleport.warmup-start", success);
            manager.cancelTeleport(f.id, CancelReason.MOVE);
            f.lastWarmup(2).run();

            verify(f.task, times(2)).cancel();
            verify(f.player, never()).teleport(any(Location.class));
            verifyNoInteractions(success);
            verify(f.messages).sendRetention(f.player, "teleport.warmup-cancelled-move");
            verify(f.messages).send(f.player, "teleport.warmup-cancelled-move");
        }
    }

    @Test
    void instantGuardKeepsItsSafetyFailureWithoutCallingRtpSuccess() {
        var f = new Fixture(0);
        var success = mock(Runnable.class);
        var manager = new TeleportManager(f.plugin);
        manager.startRtpTeleport(f.player, f.destination, success, ignored -> false);
        verify(f.player, never()).teleport(any(Location.class));
        verifyNoInteractions(success);
        verify(f.messages).sendRetention(f.player, "teleport.safe-fallback-failed");
    }

    private static final class Fixture {
        final EnthusiaTeleportPlugin plugin = mock(EnthusiaTeleportPlugin.class);
        final Player player = mock(Player.class);
        final Messages messages = mock(Messages.class);
        final BukkitScheduler scheduler = mock(BukkitScheduler.class);
        final BukkitTask task = mock(BukkitTask.class);
        final World world = mock(World.class);
        final UUID id = UUID.randomUUID();
        final Location destination = new Location(world, 100, 64, 100);

        Fixture(double seconds) {
            var api = mock(PluginConfigManager.class);
            var config = mock(PluginConfig.class);
            var settings = mock(PluginConfig.TeleportSettings.class);
            when(plugin.getPluginConfigManager()).thenReturn(api);
            when(api.current()).thenReturn(config);
            when(config.teleport()).thenReturn(settings);
            when(settings.warmupSeconds()).thenReturn(seconds);
            when(settings.blockedTargetWorlds()).thenReturn(Set.of());
            when(plugin.getMessages()).thenReturn(messages);
            when(plugin.getCombatManager()).thenReturn(mock(CombatTagManager.class));
            when(plugin.getPerformanceMonitor()).thenReturn(mock(PerformanceMonitor.class));
            when(world.getName()).thenReturn("world");
            when(player.getUniqueId()).thenReturn(id);
            when(player.isOnline()).thenReturn(true);
            when(player.getLocation()).thenReturn(new Location(world, 0, 64, 0));
            when(player.teleport(destination)).thenReturn(true);
            when(scheduler.runTaskLater(eq(plugin), any(Runnable.class), anyLong())).thenReturn(task);
        }

        Runnable lastWarmup(int count) {
            var capture = ArgumentCaptor.forClass(Runnable.class);
            verify(scheduler, times(count)).runTaskLater(eq(plugin), capture.capture(), anyLong());
            return capture.getValue();
        }
    }
}
