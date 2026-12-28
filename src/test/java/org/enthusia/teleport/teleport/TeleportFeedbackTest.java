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
    void anchorWaitsForNeighborBeforeSelectingLanding() {
        var f = new Fixture(2.5);
        var block = new Location(f.world, 95, 64, 100);
        var landing = new Location(f.world, 96.5, 64, 100.5);
        when(f.world.isChunkLoaded(6, 6)).thenReturn(false);
        when(f.world.getChunkAtAsync(6, 6, true)).thenReturn(new java.util.concurrent.CompletableFuture<>());
        when(f.player.teleport(landing)).thenReturn(true);
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getScheduler).thenReturn(f.scheduler);
            var calls = new java.util.concurrent.atomic.AtomicInteger();
            new TeleportManager(f.plugin).startAnchorTeleport(f.player, block, origin -> {
                calls.incrementAndGet();
                return landing;
            });
            var tick = f.lastWarmup(1);
            tick.run();
            org.junit.jupiter.api.Assertions.assertEquals(0, calls.get());
            when(f.world.isChunkLoaded(6, 6)).thenReturn(true);
            tick.run();
            verify(f.player).teleport(landing);
        }
    }

    @Test
    void validColdBedMovesOnceToSafeLanding() {
        var f = new Fixture(2.5);
        when(f.world.isChunkLoaded(6, 6)).thenReturn(false);
        when(f.world.getChunkAtAsync(6, 6, true)).thenReturn(new java.util.concurrent.CompletableFuture<>());
        var landing = new Location(f.world, 100.5, 64, 100.5);
        when(f.player.teleport(landing)).thenReturn(true);
        try (var bukkit = mockStatic(Bukkit.class);
             var finders = mockConstruction(SafeLocationFinder.class, (finder, context) ->
                     when(finder.findSafeTeleportLocation(f.destination)).thenReturn(landing))) {
            bukkit.when(Bukkit::getScheduler).thenReturn(f.scheduler);
            new TeleportManager(f.plugin).startBedTeleport(f.player, f.destination, f.destination, target -> true);
            var tick = f.lastWarmup(1);
            tick.run();
            verify(finders.constructed().getFirst(), never()).findSafeTeleportLocation(any());
            when(f.world.isChunkLoaded(6, 6)).thenReturn(true);
            tick.run();
            tick.run();
            verify(f.player).teleport(landing);
        }
    }

    @Test
    void coldBedRetriesOnlyMissingChunksAndValidatesAfterLoading() {
        var f = new Fixture(2.5);
        var bed = new Location(f.world, 112, 64, 100);
        var pending = new java.util.concurrent.CompletableFuture<org.bukkit.Chunk>();
        when(f.world.isChunkLoaded(7, 6)).thenReturn(false);
        when(f.world.getChunkAtAsync(7, 6, true)).thenReturn(pending);
        when(f.world.getChunkAtAsync(7, 6, true, true)).thenReturn(pending);
        var checks = new java.util.concurrent.atomic.AtomicInteger();
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getScheduler).thenReturn(f.scheduler);
            var manager = new TeleportManager(f.plugin);
            manager.startBedTeleport(f.player, f.destination, bed, target -> {
                checks.incrementAndGet();
                return false;
            });
            var tick = f.lastWarmup(1);
            for (int i = 0; i <= 20; i++) tick.run();
            verify(f.world).getChunkAtAsync(7, 6, true, true);
            verify(f.world, never()).getChunkAtAsync(6, 6, true, true);
            org.junit.jupiter.api.Assertions.assertEquals(0, checks.get());
            when(f.world.isChunkLoaded(7, 6)).thenReturn(true);
            tick.run();
            org.junit.jupiter.api.Assertions.assertEquals(1, checks.get());
            verify(f.player, never()).teleport(any(Location.class));
        }
    }

    @Test
    void cancelledPriorityLoadCannotMovePlayerAfterLateCompletion() {
        var f = new Fixture(2.5);
        var urgent = new java.util.concurrent.CompletableFuture<org.bukkit.Chunk>();
        when(f.world.isChunkLoaded(6, 6)).thenReturn(false);
        when(f.world.getChunkAtAsync(6, 6, true))
                .thenReturn(java.util.concurrent.CompletableFuture.failedFuture(new IllegalStateException()));
        when(f.world.getChunkAtAsync(6, 6, true, true)).thenReturn(urgent);
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getScheduler).thenReturn(f.scheduler);
            var manager = new TeleportManager(f.plugin);
            manager.startHomeTeleport(f.player, f.destination, target -> true);
            f.lastWarmup(1).run();
            verify(f.world).getChunkAtAsync(6, 6, true, true);
            manager.cancelTeleport(f.id, null);
            bukkit.when(Bukkit::isPrimaryThread).thenReturn(true);
            when(f.world.isChunkLoaded(6, 6)).thenReturn(true);
            urgent.complete(mock(org.bukkit.Chunk.class));
            verify(f.world, never()).addPluginChunkTicket(6, 6, f.plugin);
            f.lastWarmup(2).run();
            verify(f.player, never()).teleport(any(Location.class));
            verify(f.messages, never()).send(f.player, "teleport.load-failed");
        }
    }

    @Test
    void bothHomeRequestsFailOnceWithoutMovingOrRetrying() {
        var f = new Fixture(2.5);
        var failed = java.util.concurrent.CompletableFuture.<org.bukkit.Chunk>failedFuture(new IllegalStateException());
        when(f.world.isChunkLoaded(6, 6)).thenReturn(false);
        when(f.world.getChunkAtAsync(6, 6, true)).thenReturn(failed);
        when(f.world.getChunkAtAsync(6, 6, true, true)).thenReturn(failed);
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getScheduler).thenReturn(f.scheduler);
            new TeleportManager(f.plugin).startHomeTeleport(f.player, f.destination, target -> true);
            var tick = f.lastWarmup(1);
            tick.run();
            tick.run();
            verify(f.world).getChunkAtAsync(6, 6, true, true);
            verify(f.messages).send(f.player, "teleport.load-failed");
            verify(f.plugin.getLogger()).warning(contains("normal=failed, urgent=failed"));
            verify(f.player, never()).teleport(any(Location.class));
        }
    }

    @Test
    void stalledHomeEscalatesOnceAndRevalidatesBeforeMoving() {
        var f = new Fixture(2.5);
        var cold = new java.util.concurrent.CompletableFuture<org.bukkit.Chunk>();
        var urgent = new java.util.concurrent.CompletableFuture<org.bukkit.Chunk>();
        when(f.world.isChunkLoaded(6, 6)).thenReturn(false);
        when(f.world.getChunkAtAsync(6, 6, true)).thenReturn(cold);
        when(f.world.getChunkAtAsync(6, 6, true, true)).thenReturn(urgent);
        var checks = new java.util.concurrent.atomic.AtomicInteger();
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getScheduler).thenReturn(f.scheduler);
            new TeleportManager(f.plugin).startHomeTeleport(f.player, f.destination,
                    target -> checks.incrementAndGet() == 1);
            var tick = f.lastWarmup(1);
            for (int i = 0; i < 20; i++) tick.run();
            verify(f.world, never()).getChunkAtAsync(6, 6, true, true);
            tick.run();
            verify(f.world).getChunkAtAsync(6, 6, true, true);
            org.junit.jupiter.api.Assertions.assertEquals(0, checks.get());
            when(f.world.isChunkLoaded(6, 6)).thenReturn(true);
            urgent.complete(mock(org.bukkit.Chunk.class));
            tick.run();
            cold.complete(mock(org.bukkit.Chunk.class));
            tick.run();
            verify(f.player).teleport(f.destination);
            org.junit.jupiter.api.Assertions.assertEquals(1, checks.get());
        }
    }

    @Test
    void completedButUnloadedHomeDoesNotFloodPaperOrExtendDeadline() {
        var f = new Fixture(2.5);
        var done = java.util.concurrent.CompletableFuture.completedFuture(mock(org.bukkit.Chunk.class));
        when(f.world.isChunkLoaded(6, 6)).thenReturn(false);
        when(f.world.getChunkAtAsync(6, 6, true)).thenReturn(done);
        when(f.world.getChunkAtAsync(6, 6, true, true)).thenReturn(done);
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getScheduler).thenReturn(f.scheduler);
            new TeleportManager(f.plugin).startHomeTeleport(f.player, f.destination, target -> {
                throw new AssertionError("validated a cold home");
            });
            var tick = f.lastWarmup(1);
            for (int i = 0; i < 199; i++) tick.run();
            verify(f.messages, never()).send(f.player, "teleport.load-failed");
            tick.run();
            verify(f.messages).send(f.player, "teleport.load-failed");
            verify(f.world).getChunkAtAsync(6, 6, true);
            verify(f.world).getChunkAtAsync(6, 6, true, true);
            verify(f.plugin.getLogger()).warning(contains("urgent=completed"));
            verify(f.player, never()).teleport(any(Location.class));
        }
    }

    @Test
    void homesDoNotReadColdBlocksBeforeWarmupAndRespectDeletedHomes() {
        var f = new Fixture(2.5);
        var homes = mock(org.enthusia.teleport.home.HomeManager.class);
        var home = mock(org.enthusia.teleport.home.Home.class);
        when(home.toLocation()).thenReturn(f.destination);
        when(homes.getHome(f.id, "base")).thenReturn(home);
        when(f.plugin.getHomeManager()).thenReturn(homes);
        when(f.world.isChunkLoaded(6, 6)).thenReturn(false);
        when(f.world.getChunkAtAsync(6, 6, true)).thenReturn(new java.util.concurrent.CompletableFuture<>());
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getScheduler).thenReturn(f.scheduler);
            var manager = new TeleportManager(f.plugin);
            when(f.plugin.getTeleportManager()).thenReturn(manager);
            new org.enthusia.teleport.home.HomeGuiManager(f.plugin).teleportToHome(f.player, "base", false);
            verify(f.world, never()).getBlockAt(anyInt(), anyInt(), anyInt());
            verify(f.world).getChunkAtAsync(6, 6, true);
            manager.cancelTeleport(f.id, null);
            when(f.world.isChunkLoaded(6, 6)).thenReturn(true);
            new org.enthusia.teleport.home.HomeGuiManager(f.plugin).teleportToHome(f.player, "base", true);
            when(homes.getHome(f.id, "base")).thenReturn(null);
            f.lastWarmup(2).run();
            verify(f.player, never()).teleport(any(Location.class));
        }
    }

    @Test
    void homesCheckSafetyAtCompletionAndKeepTheUnsafePrompt() {
        var f = new Fixture(2.5);
        var homes = mock(org.enthusia.teleport.home.HomeManager.class);
        var home = mock(org.enthusia.teleport.home.Home.class);
        when(home.getName()).thenReturn("base");
        when(home.toLocation()).thenReturn(f.destination);
        when(homes.getHome(f.id, "base")).thenReturn(home);
        when(f.plugin.getHomeManager()).thenReturn(homes);
        var finder = mock(SafeLocationFinder.class);
        when(finder.isSafeHomeLocation(f.destination)).thenReturn(false, true);
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getScheduler).thenReturn(f.scheduler);
            var manager = spy(new TeleportManager(f.plugin));
            doReturn(finder).when(manager).getSafeFinder();
            when(f.plugin.getTeleportManager()).thenReturn(manager);
            var gui = new org.enthusia.teleport.home.HomeGuiManager(f.plugin);
            gui.teleportToHome(f.player, "base", false);
            verifyNoInteractions(finder);
            f.lastWarmup(1).run();
            verify(f.messages).sendClickable(eq(f.player), eq("home.unsafe-teleport-warning"),
                    anyString(), eq(Map.of("name", "base")), any());
            verify(f.player, never()).teleport(any(Location.class));
            gui.teleportToHome(f.player, "base", false);
            f.lastWarmup(2).run();
            verify(f.player).teleport(f.destination);
        }
    }

    @Test
    void bedrockUnsafeHomeShowsTheExactCommandAndRequiresExplicitForce() {
        var f = new Fixture(2.5);
        when(f.player.getName()).thenReturn("*Builder");
        var homes = mock(org.enthusia.teleport.home.HomeManager.class);
        var home = mock(org.enthusia.teleport.home.Home.class);
        when(home.getName()).thenReturn("anchor");
        when(home.toLocation()).thenReturn(f.destination);
        when(homes.getHome(f.id, "anchor")).thenReturn(home);
        when(f.plugin.getHomeManager()).thenReturn(homes);
        var finder = mock(SafeLocationFinder.class);
        when(finder.isSafeHomeLocation(f.destination)).thenReturn(false, false);
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getScheduler).thenReturn(f.scheduler);
            var manager = spy(new TeleportManager(f.plugin));
            doReturn(finder).when(manager).getSafeFinder();
            when(f.plugin.getTeleportManager()).thenReturn(manager);
            var gui = new org.enthusia.teleport.home.HomeGuiManager(f.plugin);
            gui.teleportToHome(f.player, "anchor", false);
            verifyNoInteractions(finder);
            f.lastWarmup(1).run();
            verify(f.messages).send(f.player, "home.unsafe-teleport-bedrock",
                    Map.of("name", "anchor", "command", "/home .anchor force"));
            verify(f.messages, never()).sendClickable(any(), anyString(), anyString(), anyMap(), any());
            verify(f.player, never()).teleport(any(Location.class));
            gui.teleportToHome(f.player, "anchor", true);
            f.lastWarmup(2).run();
            verify(f.player).teleport(f.destination);
        }
    }

    @Test
    void homeRecoversWhenPrefetchFailedButChunkIsReadyByWarmupEnd() {
        var f = new Fixture(2.5);
        when(f.world.isChunkLoaded(6, 6)).thenReturn(false, true);
        when(f.world.getChunkAtAsync(6, 6, true))
                .thenReturn(java.util.concurrent.CompletableFuture.failedFuture(new IllegalStateException()));
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getScheduler).thenReturn(f.scheduler);
            var manager = new TeleportManager(f.plugin);
            manager.startHomeTeleport(f.player, f.destination, ignored -> true);
            f.lastWarmup(1).run();
            verify(f.player).teleport(f.destination);
        }
    }

    @Test
    void serverCancellationIsRespectedAndNeverRetried() {
        var f = new Fixture(0);
        var manager = new TeleportManager(f.plugin);
        var event = mock(org.bukkit.event.player.PlayerTeleportEvent.class);
        when(event.getPlayer()).thenReturn(f.player);
        when(event.getCause()).thenReturn(org.bukkit.event.player.PlayerTeleportEvent.TeleportCause.PLUGIN);
        when(event.isCancelled()).thenReturn(true);
        when(f.player.teleport(f.destination)).thenAnswer(invocation -> {
            manager.observeTeleport(event);
            return false;
        }).thenReturn(false);
        manager.startHomeTeleport(f.player, f.destination, ignored -> true);
        verify(f.player).teleport(f.destination);
        verify(f.messages).send(f.player, "teleport.failed");
        manager.startHomeTeleport(f.player, f.destination, ignored -> true);
        verify(f.messages).send(f.player, "teleport.move-failed");
        verify(f.player, times(2)).teleport(f.destination);
        verify(f.messages, never()).send(f.player, "teleport.teleported");
    }

    @Test
    void failedChunkRequestDoesNotCheckOrDeleteABed() {
        var f = new Fixture(1.6);
        when(f.world.isChunkLoaded(6, 6)).thenReturn(false);
        var failure = java.util.concurrent.CompletableFuture.<org.bukkit.Chunk>failedFuture(new IllegalStateException());
        when(f.world.getChunkAtAsync(6, 6, true)).thenReturn(failure);
        when(f.world.getChunkAtAsync(6, 6, true, true)).thenReturn(failure);
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getScheduler).thenReturn(f.scheduler);
            var manager = new TeleportManager(f.plugin);
            manager.startBedTeleport(f.player, f.destination, f.destination, target -> {
                throw new AssertionError("Bed checked before chunk was available");
            });
            f.lastWarmup(1).run();
            verify(f.messages).send(f.player, "teleport.load-failed");
            verify(f.player, never()).teleport(any(Location.class));
        }
    }

    @Test
    void coldDestinationRevalidatesAndFinishesExactlyOnce() {
        var f = new Fixture(1.6);
        var pending = new java.util.concurrent.CompletableFuture<org.bukkit.Chunk>();
        when(f.world.isChunkLoaded(6, 6)).thenReturn(false);
        when(f.world.getChunkAtAsync(6, 6, true)).thenReturn(pending);
        var success = mock(Runnable.class);
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getScheduler).thenReturn(f.scheduler);
            var manager = new TeleportManager(f.plugin);
            manager.startTeleport(f.player, f.destination, false, null, "teleport.warmup-start", success);
            f.lastWarmup(1).run();
            verifyNoInteractions(success);
            when(f.world.isChunkLoaded(6, 6)).thenReturn(true);
            pending.complete(mock(org.bukkit.Chunk.class));
            var retry = f.lastWarmup(2);
            retry.run();
            retry.run();
            verify(success).run();
            verify(f.player).teleport(f.destination);
        }
    }

    @Test
    void safetySearchCoversNegativeBordersAndSeparateBedChunk() {
        var world = mock(World.class);
        when(world.getChunkAtAsync(anyInt(), anyInt(), eq(true)))
                .thenReturn(new java.util.concurrent.CompletableFuture<>());
        DestinationChunks.load(new Location(world, 0, 64, 0), 4, new Location(world, -17, 64, 0));
        for (int x = -1; x <= 0; x++) {
            for (int z = -1; z <= 0; z++) verify(world).getChunkAtAsync(x, z, true);
        }
        verify(world).getChunkAtAsync(-2, 0, true);
        verify(world, never()).getBlockAt(anyInt(), anyInt(), anyInt());
    }

    @Test
    void unloadedDestinationWaitsForChunksAndCanBeCancelled() {
        var f = new Fixture(1.6);
        var pending = new java.util.concurrent.CompletableFuture<org.bukkit.Chunk>();
        when(f.world.isChunkLoaded(6, 6)).thenReturn(false);
        when(f.world.getChunkAtAsync(6, 6, true)).thenReturn(pending);
        var success = mock(Runnable.class);
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getScheduler).thenReturn(f.scheduler);
            var manager = new TeleportManager(f.plugin);
            manager.startTeleport(f.player, f.destination, false, null, "teleport.warmup-start", success);
            f.lastWarmup(1).run();
            verify(f.player, never()).teleport(any(Location.class));
            verify(f.world).getChunkAtAsync(6, 6, true);
            manager.cancelTeleport(f.id, null);
            pending.complete(mock(org.bukkit.Chunk.class));
            f.lastWarmup(2).run();
            verifyNoInteractions(success);
            verify(f.player, never()).teleport(any(Location.class));
        }
    }

    @Test
    void guardedAndOrdinaryTeleportShareFeedbackAndSuccessPath() {
        var f = new Fixture(1.6);
        var rtp = mock(Runnable.class);
        var ordinary = mock(Runnable.class);
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getScheduler).thenReturn(f.scheduler);
            var manager = new TeleportManager(f.plugin);
            manager.startTeleportGuarded(f.player, f.destination, false, null, "teleport.warmup-start", rtp, ignored -> true);
            f.lastWarmup(1).run();
            manager.startTeleport(f.player, f.destination, false, null, "teleport.warmup-start", ordinary);
            f.lastWarmup(2).run();

            verify(f.player, times(2)).teleport(f.destination);
            verify(rtp).run();
            verify(ordinary).run();
            verify(f.messages, times(2)).send(f.player, "teleport.warmup-start", Map.of("seconds", "1.6"));
            verify(f.messages, times(2)).send(f.player, "teleport.teleported");
        }
    }

    @Test
    void cancellingEitherTeleportKeepsTheExistingFeedbackAndDoesNotMove() {
        var f = new Fixture(1.6);
        var success = mock(Runnable.class);
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getScheduler).thenReturn(f.scheduler);
            bukkit.when(() -> Bukkit.getPlayer(f.id)).thenReturn(f.player);
            var manager = new TeleportManager(f.plugin);
            manager.startTeleportGuarded(f.player, f.destination, false, null, "teleport.warmup-start", success, ignored -> true);
            manager.cancelTeleport(f.id, CancelReason.MOVE);
            f.lastWarmup(1).run();
            manager.startTeleport(f.player, f.destination, false, null, "teleport.warmup-start", success);
            manager.cancelTeleport(f.id, CancelReason.MOVE);
            f.lastWarmup(2).run();

            verify(f.task, times(2)).cancel();
            verify(f.player, never()).teleport(any(Location.class));
            verifyNoInteractions(success);
            verify(f.messages, times(2)).send(f.player, "teleport.warmup-cancelled-move");
        }
    }

    @Test
    void instantGuardKeepsItsSafetyFailureWithoutCallingSuccess() {
        var f = new Fixture(0);
        var success = mock(Runnable.class);
        var manager = new TeleportManager(f.plugin);
        manager.startTeleportGuarded(f.player, f.destination, false, null, "teleport.warmup-start", success, ignored -> false);
        verify(f.player, never()).teleport(any(Location.class));
        verifyNoInteractions(success);
        verify(f.messages).send(f.player, "teleport.safe-fallback-failed");
    }

    @Test
    void coldHomeRetainedAcrossWarmupUntilMove() {
        var f = new Fixture(2.5);
        var future = new java.util.concurrent.CompletableFuture<org.bukkit.Chunk>();
        var live = new java.util.concurrent.atomic.AtomicBoolean();
        var held = new java.util.concurrent.atomic.AtomicBoolean();
        when(f.world.isChunkLoaded(6, 6)).thenAnswer(i -> live.get() || held.get());
        when(f.world.getChunkAtAsync(6, 6, true)).thenReturn(future);
        when(f.world.addPluginChunkTicket(6, 6, f.plugin)).thenAnswer(i -> held.compareAndSet(false, true));
        when(f.world.removePluginChunkTicket(6, 6, f.plugin)).thenAnswer(i -> held.compareAndSet(true, false));
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getScheduler).thenReturn(f.scheduler);
            bukkit.when(Bukkit::isPrimaryThread).thenReturn(true);
            new TeleportManager(f.plugin).startHomeTeleport(f.player, f.destination, target -> held.get());
            live.set(true);
            future.complete(mock(org.bukkit.Chunk.class));
            live.set(false);
            f.lastWarmup(1).run();
            verify(f.player).teleport(f.destination);
            verify(f.world).removePluginChunkTicket(6, 6, f.plugin);
        }
    }

    @Test
    void slabAtActualFootHeightSupportsHomeButObstructionStillBlocks() {
        var f = new Fixture(1);
        var slab = mock(org.bukkit.block.Block.class);
        var air = mock(org.bukkit.block.Block.class);
        var shape = mock(org.bukkit.util.VoxelShape.class);
        var empty = mock(org.bukkit.util.VoxelShape.class);
        when(f.world.getBlockAt(anyInt(), anyInt(), anyInt())).thenReturn(air);
        when(f.world.getBlockAt(100, 64, 100)).thenReturn(slab);
        when(slab.getRelative(any(org.bukkit.block.BlockFace.class))).thenReturn(air);
        var material = mock(org.bukkit.Material.class);
        when(material.isSolid()).thenReturn(true);
        when(slab.getType()).thenReturn(material);
        when(air.getType()).thenReturn(org.bukkit.Material.AIR);
        when(slab.getCollisionShape()).thenReturn(shape);
        when(air.getCollisionShape()).thenReturn(empty);
        when(shape.getBoundingBoxes()).thenReturn(java.util.List.of(new org.bukkit.util.BoundingBox(0,0,0,1,0.5,1)));
        var finder = new SafeLocationFinder(0);
        var point = new Location(f.world, 100.5, 64.5, 100.5);
        org.junit.jupiter.api.Assertions.assertTrue(finder.isSafeHomeLocation(point));
        org.junit.jupiter.api.Assertions.assertFalse(finder.isSafeHomeLocation(point.clone().subtract(0, 0.1, 0)));
        org.junit.jupiter.api.Assertions.assertFalse(finder.isSafeHomeLocation(point.clone().add(0, 0.1, 0)));
        var data = mock(org.bukkit.block.data.Waterlogged.class);
        when(slab.getBlockData()).thenReturn(data);
        when(data.isWaterlogged()).thenReturn(true);
        org.junit.jupiter.api.Assertions.assertFalse(finder.isSafeHomeLocation(point));
        when(data.isWaterlogged()).thenReturn(false);
        when(f.world.getBlockAt(100, 66, 100)).thenReturn(slab);
        org.junit.jupiter.api.Assertions.assertFalse(finder.isSafeHomeLocation(point));
    }

    @Test
    void sharedHomeTicketReleasedOnlyAfterLastCancellation() {
        var f = new Fixture(2.5);
        var second = mock(Player.class);
        var id = UUID.randomUUID();
        when(second.getUniqueId()).thenReturn(id);
        when(second.isOnline()).thenReturn(true);
        when(second.getLocation()).thenReturn(f.destination);
        when(f.world.addPluginChunkTicket(6, 6, f.plugin)).thenReturn(true);
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getScheduler).thenReturn(f.scheduler);
            var manager = new TeleportManager(f.plugin);
            manager.startHomeTeleport(f.player, f.destination, target -> true);
            manager.startHomeTeleport(second, f.destination, target -> true);
            manager.cancelTeleport(f.id, null);
            verify(f.world, never()).removePluginChunkTicket(6, 6, f.plugin);
            manager.cancelTeleport(id, null);
            verify(f.world).addPluginChunkTicket(6, 6, f.plugin);
            verify(f.world).removePluginChunkTicket(6, 6, f.plugin);
        }
    }

    @Test
    void coldBedWithinFootprintNeverGetsSynchronousTicket() {
        var f = new Fixture(2.5);
        when(f.world.isChunkLoaded(6, 6)).thenReturn(false);
        when(f.world.getChunkAtAsync(6, 6, true)).thenReturn(new java.util.concurrent.CompletableFuture<>());
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getScheduler).thenReturn(f.scheduler);
            new TeleportManager(f.plugin).startBedTeleport(f.player, f.destination, f.destination, loc -> true);
            verify(f.world, never()).addPluginChunkTicket(6, 6, f.plugin);
        }
    }

    @Test
    void centeredHomeAtChunkEdgeDoesNotWaitForUntouchedNeighbor() {
        var f = new Fixture(2.5);
        when(f.world.isChunkLoaded(5, 6)).thenReturn(false);
        when(f.world.getChunkAtAsync(5, 6, true)).thenReturn(new java.util.concurrent.CompletableFuture<>());
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getScheduler).thenReturn(f.scheduler);
            new TeleportManager(f.plugin).startHomeTeleport(f.player, new Location(f.world, 96.5, 64, 100), loc -> true);
            verify(f.world, never()).getChunkAtAsync(5, 6, true);
        }
    }

    @Test
    void mixedFloorCannotHideHazardsUnderPartOfPlayer() {
        var f = new Fixture(1);
        var air = mock(org.bukkit.block.Block.class);
        var stone = mock(org.bukkit.block.Block.class);
        var hot = mock(org.bukkit.block.Block.class);
        var shape = mock(org.bukkit.util.VoxelShape.class);
        when(shape.getBoundingBoxes()).thenReturn(java.util.List.of(new org.bukkit.util.BoundingBox(0,0,0,1,1,1)));
        var empty = mock(org.bukkit.util.VoxelShape.class);
        when(air.getCollisionShape()).thenReturn(empty);
        when(stone.getCollisionShape()).thenReturn(shape);
        when(hot.getCollisionShape()).thenReturn(shape);
        when(stone.getType()).thenReturn(org.bukkit.Material.STONE);
        when(hot.getType()).thenReturn(org.bukkit.Material.MAGMA_BLOCK);
        when(f.world.getBlockAt(anyInt(), anyInt(), anyInt())).thenReturn(air);
        when(f.world.getBlockAt(99, 63, 100)).thenReturn(stone);
        when(f.world.getBlockAt(100, 63, 100)).thenReturn(hot);
        var finder = new SafeLocationFinder(0);
        org.junit.jupiter.api.Assertions.assertFalse(finder.isSafeHomeLocation(new Location(f.world, 100, 64, 100.5)));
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
            when(plugin.getLogger()).thenReturn(mock(java.util.logging.Logger.class));
            when(plugin.getPluginConfigManager()).thenReturn(api);
            when(api.current()).thenReturn(config);
            when(config.teleport()).thenReturn(settings);
            when(settings.warmupSeconds()).thenReturn(seconds);
            when(settings.blockedTargetWorlds()).thenReturn(Set.of());
            when(plugin.getMessages()).thenReturn(messages);
            when(plugin.getCombatManager()).thenReturn(mock(CombatTagManager.class));
            when(plugin.getPerformanceMonitor()).thenReturn(mock(PerformanceMonitor.class));
            when(world.isChunkLoaded(anyInt(), anyInt())).thenReturn(true);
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
    @Test
    void homeChunkReadyWhileFuturePending() {
        var f = new Fixture(2.5);
        when(f.world.isChunkLoaded(6, 6)).thenReturn(false, true);
        when(f.world.getChunkAtAsync(6, 6, true))
                .thenReturn(new java.util.concurrent.CompletableFuture<org.bukkit.Chunk>());
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getScheduler).thenReturn(f.scheduler);
            var manager = new TeleportManager(f.plugin);
            manager.startHomeTeleport(f.player, f.destination, ignored -> true);
            f.lastWarmup(1).run();
            verify(f.player).teleport(f.destination);
        }
    }
}
