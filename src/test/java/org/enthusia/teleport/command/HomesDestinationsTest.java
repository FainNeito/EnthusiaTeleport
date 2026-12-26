package org.enthusia.teleport.command;

import net.kyori.adventure.text.Component;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.enthusia.teleport.home.HomeGuiManager;
import org.bukkit.entity.Player;
import org.enthusia.teleport.EnthusiaTeleportPlugin;
import org.enthusia.teleport.home.BedHome;
import org.enthusia.teleport.home.Home;
import org.junit.jupiter.api.Test;

class HomesDestinationsTest {
    private final EnthusiaTeleportPlugin plugin = mock(EnthusiaTeleportPlugin.class, RETURNS_DEEP_STUBS);
    private final Player player = mock(Player.class);
    private final Command command = mock(Command.class);
    private final TeleportTabCompleter tabs = new TeleportTabCompleter(plugin);

    HomesDestinationsTest() {
        UUID owner = UUID.randomUUID();
        when(command.getName()).thenReturn("homes");
        when(player.getUniqueId()).thenReturn(owner);
        when(player.hasPermission("enthusia.teleport.bed")).thenReturn(true);
        var home = new Home(owner, "base", "Base", "world", 1, 2, 3, 0, 0, 1);
        var bed = new BedHome(owner, "bunk", "Bunk", "world", 4, 5, 6, 4, 5, 6, 0, 0, 1, 1);
        when(plugin.getHomeManager().getHomes(owner)).thenReturn(List.of(home));
        when(plugin.getHomeManager().getHome(owner, "Base")).thenReturn(home);
        when(plugin.getHomeManager().getHome(owner, "Bunk")).thenReturn(null);
        when(plugin.getBedHomeManager().getBeds(owner)).thenReturn(List.of(bed));
        when(plugin.getBedHomeManager().getBed(owner, "Bunk")).thenReturn(bed);
    }

    @Test
    void homeSuggestionsExcludeTheSetHomeShortcut() {
        when(command.getName()).thenReturn("home");
        assertEquals(List.of("anchor", "Base", "bed"),
                tabs.onTabComplete(player, command, "home", new String[]{""}));
        assertEquals(List.of(), tabs.onTabComplete(player, command, "home", new String[]{"sethome", "ba"}));
        assertEquals(List.of(), tabs.onTabComplete(player, command, "home", new String[]{"sethome", "bed", ""}));
        when(player.hasPermission("enthusia.teleport.bed")).thenReturn(false);
        assertEquals(List.of(), tabs.onTabComplete(player, command, "home", new String[]{"bed", ""}));
    }

    @Test
    void stashIsSuggestedAndSelectedByName() {
        when(command.getName()).thenReturn("home");
        var owner = player.getUniqueId();
        var stash = new Home(owner, "stash", "stash", "world", 1, 2, 3, 0, 0, 1);
        when(plugin.getHomeManager().getHomes(owner)).thenReturn(List.of(stash));
        assertEquals(List.of("anchor", "bed", "stash"),
                tabs.onTabComplete(player, command, "home", new String[]{""}));
        assertEquals(List.of("stash"), tabs.onTabComplete(player, command, "home", new String[]{"s"}));
        new HomeCommand(plugin).onCommand(player, command, "home", new String[]{"stash"});
        verify(plugin.getHomeGuiManager()).teleportToHome(player, "stash", false);
    }

    @Test
    void sethomeIsOnlyAnOrdinarySavedName() {
        var executor = new HomeCommand(plugin);
        when(command.getName()).thenReturn("home");
        executor.onCommand(player, command, "home", new String[]{"sethome"});
        verify(plugin.getHomeGuiManager()).teleportToHome(player, "sethome", false);
        verify(plugin.getHomeGuiManager(), never()).openHomeGui(player);
        assertEquals(false, executor.onCommand(player, command, "home", new String[]{"sethome", "Base"}));
        assertEquals(false, executor.onCommand(player, command, "home", new String[]{"sethome", "bed", "force"}));
        verifyNoMoreInteractions(plugin.getHomeGuiManager());
    }

    @Test
    void unsafeLinksAlwaysTargetRegularHomes() {
        var executor = new HomeCommand(plugin);
        when(command.getName()).thenReturn("home");
        for (String name : List.of("Base", "BeD", "anchor", "sethome")) {
            String link = HomeGuiManager.forceCommand(name);
            assertEquals("/home " + (name.equals("BeD") || name.equals("anchor") ? "." : "") + name + " force", link);
            executor.onCommand(player, command, "home", link.substring(6).split(" "));
            verify(plugin.getHomeGuiManager()).teleportToHome(player, name, true);
        }
    }

    @Test
    void bedShortcutUsesRenamedBedAndHonorsPermission() {
        when(command.getName()).thenReturn("home");
        var executor = new HomeCommand(plugin);
        var bed = plugin.getBedHomeManager().getBed(player.getUniqueId(), "Bunk");
        when(plugin.getBedHomeManager().getMostRecentBed(player.getUniqueId())).thenReturn(bed);
        var world = mock(org.bukkit.World.class);
        var plugins = mock(org.bukkit.plugin.PluginManager.class);
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getPluginManager).thenReturn(plugins);
            bukkit.when(() -> Bukkit.getWorld("world")).thenReturn(world);
            var bedCommand = new BedCommand(plugin);
            when(plugin.getBedCommand()).thenReturn(bedCommand);
            when(plugin.getMessages().raw("bed.warmup-start")).thenReturn("wait");
            executor.onCommand(player, command, "home", new String[]{"bed"});
            when(player.hasPermission("enthusia.teleport.bed")).thenReturn(false);
            executor.onCommand(player, command, "home", new String[]{"bed"});
            verify(plugin.getMessages()).send(player, "generic.no-permission");
            var destination = bed.toLocation();
            verify(plugin.getTeleportManager()).startBedTeleport(eq(player), eq(destination), any(), any());
        }
    }

    @Test
    void singularHomeRoutesBedAndAnchorWithCaseInsensitiveCompletion() {
        var executor = new HomeCommand(plugin);
        when(command.getName()).thenReturn("home");
        executor.onCommand(player, command, "home", new String[]{"BeD", "Bunk"});
        verify(plugin.getBedCommand()).teleportNamedBed(player, "Bunk");
        assertEquals(List.of("Bunk"), tabs.onTabComplete(player, command, "home", new String[]{"bed", "Bu"}));
        executor.onCommand(player, command, "home", new String[]{"AnChOr"});
        when(command.getName()).thenReturn("anchor");
        executor.onCommand(player, command, "anchor", new String[0]);
        verify(plugin.getAnchorHomes(), times(2)).teleport(player);
    }

    @Test
    void overLimitStillAllowsSingularBedAndAnchorButNotRegularHomes() {
        var executor = new HomeCommand(plugin);
        when(command.getName()).thenReturn("home");
        when(plugin.getHomeManager().isOverLimit(player)).thenReturn(true);

        executor.onCommand(player, command, "home", new String[]{"bed"});
        executor.onCommand(player, command, "home", new String[]{"bed", "Bunk"});
        executor.onCommand(player, command, "home", new String[]{"anchor"});
        verify(plugin.getBedCommand()).teleportLatestBed(player);
        verify(plugin.getBedCommand()).teleportNamedBed(player, "Bunk");
        verify(plugin.getAnchorHomes()).teleport(player);
        verify(plugin.getHomeGuiManager(), never()).openLimitGui(player);

        executor.onCommand(player, command, "home", new String[0]);
        executor.onCommand(player, command, "home", new String[]{"Base"});
        executor.onCommand(player, command, "home", new String[]{".bed", "force"});
        verify(plugin.getHomeGuiManager(), times(3)).openLimitGui(player);
        verify(plugin.getHomeGuiManager(), never()).teleportToHome(eq(player), anyString(), anyBoolean());
    }

    @Test
    void playerCompletesPersonalHomesAndRenamedBedByPrefix() {
        assertEquals(List.of("Base", "Bunk"), tabs.onTabComplete(player, command, "homes", new String[]{"B"}));
        assertEquals(List.of("Bunk"), tabs.onTabComplete(player, command, "homes", new String[]{"bu"}));
        when(player.hasPermission("enthusia.teleport.bed")).thenReturn(false);
        assertEquals(List.of("Base"), tabs.onTabComplete(player, command, "homes", new String[]{""}));
    }

    @Test
    void anchorHasItsOwnSelectorEvenWhenANamedHomeIsCalledAnchor() {
        var anchor = mock(org.bukkit.Location.class);
        when(plugin.getAnchorHomes().available(player)).thenReturn(java.util.Optional.of(anchor));
        when(plugin.getHomeManager().getHome(player.getUniqueId(), "anchor")).thenReturn(null);
        when(plugin.getBedHomeManager().getBed(player.getUniqueId(), "anchor")).thenReturn(null);
        assertEquals(List.of("anchor"), tabs.onTabComplete(player, command, "homes", new String[]{"AN"}));
        var executor = new HomeCommand(plugin);
        executor.onCommand(player, command, "homes", new String[]{"anchor"});
        verify(plugin.getAnchorHomes()).teleport(player);

        when(plugin.getHomeManager().getHome(player.getUniqueId(), "anchor")).thenReturn(mock(Home.class));
        executor.onCommand(player, command, "homes", new String[]{"anchor"});
        verify(plugin.getHomeGuiManager()).teleportToHome(player, "anchor", false);
        assertEquals(List.of("respawn"), tabs.onTabComplete(player, command, "homes", new String[]{"anchor", "r"}));
        executor.onCommand(player, command, "homes", new String[]{"anchor", "respawn"});
        verify(plugin.getAnchorHomes(), times(2)).teleport(player);
    }

    @Test
    void personalHomeSuggestionIsExecutableByOrdinaryPlayer() {
        new HomeCommand(plugin).onCommand(player, command, "homes", new String[]{"Base"});
        verify(plugin.getHomeGuiManager()).teleportToHome(player, "Base", false);
    }

    @Test
    void renamedBedAndExplicitBedSelectorUseTheExistingBedTeleport() {
        var executor = new HomeCommand(plugin);
        executor.onCommand(player, command, "homes", new String[]{"Bunk"});
        executor.onCommand(player, command, "homes", new String[]{"bed", "Bunk"});
        verify(plugin.getBedCommand(), times(2)).teleportNamedBed(player, "Bunk");
        assertEquals(List.of("Bunk"), tabs.onTabComplete(player, command, "homes", new String[]{"bed", "bu"}));
    }

    @Test
    void bedOnlyMenuOpensAndClickRoutesToTheSavedBed() {
        checkMenu(false);
    }

    @Test
    void allThreeHomesHaveSeparateIconsAndAnchorClickUsesItsOwnTeleport() {
        checkMenu(true);
    }

    private void checkMenu(boolean includeHomeAndAnchor) {
        if (includeHomeAndAnchor) {
            var anchor = mock(org.bukkit.Location.class, RETURNS_DEEP_STUBS);
            when(anchor.getWorld().getName()).thenReturn("world_nether");
            when(plugin.getAnchorHomes().available(player)).thenReturn(java.util.Optional.of(anchor));
        } else {
            when(plugin.getHomeManager().getHomes(player.getUniqueId())).thenReturn(List.of());
        }
        var manager = new HomeGuiManager(plugin);
        Inventory inventory = mock(Inventory.class);
        when(inventory.getSize()).thenReturn(9);
        var materials = new java.util.ArrayList<>();
        try (var bukkit = mockStatic(Bukkit.class);
             var items = mockConstruction(ItemStack.class, (item, context) -> materials.add(context.arguments().get(0)))) {
            bukkit.when(() -> Bukkit.createInventory(any(InventoryHolder.class), eq(9), any(Component.class)))
                    .thenAnswer(call -> {
                        InventoryHolder holder = call.getArgument(0);
                        when(inventory.getHolder()).thenReturn(holder);
                        return inventory;
                    });
            when(plugin.getMessages().inventoryTitle(eq("home.gui.title"), anyString(), eq(java.util.Map.of())))
                    .thenReturn(Component.text("Your Homes"));
            manager.openHomeGui(player);
            verify(player).openInventory(inventory);
            assertEquals(includeHomeAndAnchor
                    ? List.of(Material.OAK_DOOR, Material.RED_BED, Material.RESPAWN_ANCHOR)
                    : List.of(Material.RED_BED), materials);
            var click = mock(InventoryClickEvent.class);
            when(click.getWhoClicked()).thenReturn(player);
            when(click.getInventory()).thenReturn(inventory);
            when(click.getRawSlot()).thenReturn(includeHomeAndAnchor ? 1 : 0);
            manager.onInventoryClick(click);
            verify(plugin.getBedCommand()).teleportNamedBed(player, "Bunk");
            if (includeHomeAndAnchor) {
                when(click.getRawSlot()).thenReturn(2);
                manager.onInventoryClick(click);
                verify(plugin.getAnchorHomes()).teleport(player);
            }
        }
    }
}
