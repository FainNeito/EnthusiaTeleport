package org.enthusia.teleport.home;

import java.util.Map;
import java.util.UUID;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.enthusia.teleport.EnthusiaTeleportPlugin;
import org.enthusia.teleport.util.EnthusiaTheme;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class HomeMenuThemeTest {
    @Test
    void coloredHomeLabelStillSelectsItsExactCaseInsensitiveStorageName() {
        var owner = UUID.randomUUID();
        var plugin = mock(EnthusiaTeleportPlugin.class);
        var player = mock(Player.class);
        var inventory = mock(Inventory.class);
        var holder = new HomeLimitGuiHolder(owner, 1);
        var event = mock(InventoryClickEvent.class);
        var clicked = mock(ItemStack.class);
        var meta = mock(ItemMeta.class);
        when(player.getUniqueId()).thenReturn(owner);
        when(inventory.getHolder()).thenReturn(holder);
        when(inventory.getSize()).thenReturn(9);
        when(event.getWhoClicked()).thenReturn(player);
        when(event.getInventory()).thenReturn(inventory);
        when(event.getCurrentItem()).thenReturn(clicked);
        // Paper material predicates need a live registry; this is only a label-dispatch test.
        var nonAir = mock(Material.class);
        when(nonAir.isAir()).thenReturn(false);
        when(clicked.getType()).thenReturn(nonAir);
        when(clicked.getItemMeta()).thenReturn(meta);
        when(meta.displayName()).thenReturn(EnthusiaTheme.chat("&e{name}", Map.of("name", "River&bank")));
        var gui = new HomeGuiManager(plugin);
        try (var items = mockConstruction(ItemStack.class)) {
            gui.onInventoryClick(event);
            assertEquals(java.util.Set.of("river&bank"), holder.getSelected());
            gui.onInventoryClick(event);
            assertTrue(holder.getSelected().isEmpty());
        }
        verify(plugin, never()).getHomeManager();
    }
}
