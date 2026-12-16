package org.enthusia.teleport.command;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.command.Command;
import org.bukkit.entity.Player;
import org.enthusia.teleport.EnthusiaTeleportPlugin;
import org.enthusia.teleport.util.Messages;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class ThemedSpawnUsageTest {
    @Test
    void onlyTheStockSpawnUsageGetsThePalette() {
        var plugin = mock(EnthusiaTeleportPlugin.class);
        var player = mock(Player.class);
        var command = mock(Command.class);
        when(plugin.getMessages()).thenReturn(mock(Messages.class));
        when(command.getUsage()).thenReturn("/spawn [respawn [bed|spawn]]", "/custom", "");
        var spawn = new SpawnCommand(plugin);
        assertTrue(spawn.onCommand(player, command, "spawn", new String[]{"wrong"}));
        assertFalse(spawn.onCommand(player, command, "spawn", new String[]{"wrong"}));
        assertFalse(spawn.onCommand(player, command, "spawn", new String[]{"wrong"}));
        var capt = ArgumentCaptor.forClass(Component.class);
        verify(player).sendMessage(capt.capture());
        assertEquals("/spawn [respawn [bed|spawn]]", PlainTextComponentSerializer.plainText().serialize(capt.getValue()));
        assertEquals(0xFFCF1F, capt.getValue().color().value());
        verify(plugin, never()).getSpawnManager();
    }
}
