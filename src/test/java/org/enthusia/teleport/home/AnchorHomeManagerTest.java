package org.enthusia.teleport.home;

import com.destroystokyo.paper.event.player.PlayerSetSpawnEvent;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.type.RespawnAnchor;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.enthusia.teleport.EnthusiaTeleportPlugin;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AnchorHomeManagerTest {
    @Test
    void coldAnchorLookupDoesNotReadBlocksBeforeWarmup() {
        var plugin = mock(EnthusiaTeleportPlugin.class, RETURNS_DEEP_STUBS);
        var manager = new AnchorHomeManager(plugin);
        var player = mock(Player.class, RETURNS_DEEP_STUBS);
        var world = mock(World.class);
        UUID id = UUID.randomUUID();
        when(world.isRespawnAnchorWorks()).thenReturn(true);
        when(player.getPersistentDataContainer().get(any(), eq(PersistentDataType.LONG_ARRAY)))
                .thenReturn(new long[]{id.getMostSignificantBits(), id.getLeastSignificantBits(), 15, 64, 0});
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getWorld(id)).thenReturn(world);
            assertTrue(manager.available(player).isPresent());
            manager.teleport(player);
            verify(world, never()).getBlockAt(any(Location.class));
            verify(world, never()).getBlockAt(anyInt(), anyInt(), anyInt());
            ArgumentCaptor<java.util.function.Function<Location, Location>> resolve = ArgumentCaptor.captor();
            var origin = new Location(world, 15, 64, 0);
            verify(plugin.getTeleportManager()).startAnchorTeleport(eq(player), eq(origin), resolve.capture());
            var block = mock(Block.class);
            var anchor = mock(RespawnAnchor.class);
            when(world.isChunkLoaded(0, 0)).thenReturn(true);
            when(world.getBlockAt(any(Location.class))).thenReturn(block);
            when(world.getBlockAt(15, 64, 0)).thenReturn(block);
            when(block.getBlockData()).thenReturn(anchor);
            assertNull(resolve.getValue().apply(origin));
            when(anchor.getCharges()).thenReturn(1);
            assertNull(resolve.getValue().apply(origin));
            var landing = new Location(world, 16.5, 64, 0.5);
            when(plugin.getTeleportManager().getSafeFinder().isSafeHomeLocation(landing)).thenReturn(true);
            assertEquals(landing, resolve.getValue().apply(origin));
            when(anchor.getCharges()).thenReturn(0);
            assertNull(resolve.getValue().apply(origin));
        }
    }

    @Test
    void onlyAnchorBindingsUpdateTheIndependentSlotAndChargeIsCheckedOnEveryVisit() {
        var manager = new AnchorHomeManager(mock(EnthusiaTeleportPlugin.class));
        var player = mock(Player.class);
        var data = mock(PersistentDataContainer.class);
        var world = mock(World.class);
        var block = mock(Block.class);
        var anchor = mock(RespawnAnchor.class);
        var event = mock(PlayerSetSpawnEvent.class);
        UUID id = UUID.randomUUID();
        when(world.getUID()).thenReturn(id);
        when(world.isChunkLoaded(anyInt(), anyInt())).thenReturn(true);
        when(world.isRespawnAnchorWorks()).thenReturn(true);
        when(world.getBlockAt(any(Location.class))).thenReturn(block);
        when(world.getBlockAt(11, 22, -33)).thenReturn(block);
        when(block.getBlockData()).thenReturn(anchor);
        when(anchor.getCharges()).thenReturn(2);
        when(event.getPlayer()).thenReturn(player);
        when(player.getPersistentDataContainer()).thenReturn(data);
        when(event.getLocation()).thenReturn(new Location(world, 11, 22, -33));
        when(event.getCause()).thenReturn(PlayerSetSpawnEvent.Cause.BED);
        manager.onSpawnSet(event);
        verifyNoInteractions(data);
        when(event.getCause()).thenReturn(PlayerSetSpawnEvent.Cause.RESPAWN_ANCHOR);
        manager.onSpawnSet(event);
        var position = ArgumentCaptor.forClass(long[].class);
        verify(data).set(any(), eq(PersistentDataType.LONG_ARRAY), position.capture());
        when(data.get(any(), eq(PersistentDataType.LONG_ARRAY))).thenReturn(position.getValue());
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getWorld(id)).thenReturn(world);
            assertEquals(event.getLocation(), manager.available(player).orElseThrow());
            when(anchor.getCharges()).thenReturn(0);
            assertTrue(manager.available(player).isEmpty());
            when(anchor.getCharges()).thenReturn(1);
            assertTrue(manager.available(player).isPresent());
        }
    }
}
