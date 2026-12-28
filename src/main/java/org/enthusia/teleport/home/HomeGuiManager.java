package org.enthusia.teleport.home;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.enthusia.teleport.EnthusiaTeleportPlugin;
import org.enthusia.teleport.teleport.TeleportManager;
import org.enthusia.teleport.util.EnthusiaTheme;
import org.enthusia.teleport.util.Messages;

import java.util.*;

public final class HomeGuiManager implements Listener {
    private static final String PLACEHOLDER_TARGET = "target";
    private static final String PLACEHOLDER_NAME = "name";
    private static final int INVENTORY_ROW_SIZE = 9;
    private static final int MIN_GUI_SIZE = 9;
    private static final int MAX_GUI_SIZE = 54;
    private static final int COORDINATE_DECIMAL_FACTOR = 10;

    private final EnthusiaTeleportPlugin plugin;

    public HomeGuiManager(EnthusiaTeleportPlugin plugin) {
        this.plugin = plugin;
    }

    public void openHomeGui(Player player) {
        openHomeGui(player, 0);
    }

    private void openHomeGui(Player player, int requestedPage) {
        Messages msg = plugin.getMessages();
        HomeManager hm = plugin.getHomeManager();

        if (hm.isOverLimit(player)) {
            openLimitGui(player);
            msg.send(player, "home.limit-select.required");
            return;
        }

        List<HomeGuiHolder.Destination> destinations = new ArrayList<>();
        for (Home home : hm.getHomes(player.getUniqueId())) {
            destinations.add(new HomeGuiHolder.Destination(home.getName(), home.getWorldName(),
                    home.getX(), home.getY(), home.getZ(), HomeGuiHolder.Kind.HOME));
        }
        if (player.hasPermission("enthusia.teleport.bed")) {
            for (BedHome bed : plugin.getBedHomeManager().getBeds(player.getUniqueId())) {
                destinations.add(new HomeGuiHolder.Destination(bed.getName(), bed.getWorldName(),
                        bed.getBedX(), bed.getBedY(), bed.getBedZ(), HomeGuiHolder.Kind.BED));
            }
        }
        plugin.getAnchorHomes().available(player).ifPresent(anchor -> destinations.add(
                new HomeGuiHolder.Destination("Respawn anchor", anchor.getWorld().getName(),
                        anchor.getBlockX(), anchor.getBlockY(), anchor.getBlockZ(), HomeGuiHolder.Kind.ANCHOR)));
        if (destinations.isEmpty()) {
            msg.send(player, "home.no-homes");
            return;
        }

        int capacity = destinations.size() > MAX_GUI_SIZE ? MAX_GUI_SIZE - INVENTORY_ROW_SIZE : MAX_GUI_SIZE;
        int page = Math.min(requestedPage, (destinations.size() - 1) / capacity);
        int from = page * capacity;
        int end = Math.min(from + capacity, destinations.size());
        var holder = new HomeGuiHolder(player.getUniqueId(), destinations.subList(from, end),
                page, end < destinations.size());
        int size = inventorySizeFor(destinations.size());
        Inventory inv = Bukkit.createInventory(holder, size, msg.inventoryTitle("home.gui.title", "&2Your Homes", Map.of()));
        for (var destination : holder.visible) {
            ItemStack item = new ItemStack(switch (destination.kind()) {
                case HOME -> Material.OAK_DOOR;
                case BED -> Material.RED_BED;
                case ANCHOR -> Material.RESPAWN_ANCHOR;
            });
            ItemMeta meta = item.getItemMeta();
            if (meta != null) {
                String label = destination.kind() == HomeGuiHolder.Kind.BED ? "Bed home: " + destination.name() : destination.name();
                meta.displayName(EnthusiaTheme.chat("&a{name}", Map.of("name", label)));
                meta.lore(List.of(
                        EnthusiaTheme.chat("&7World: &e{world}", Map.of("world", destination.world())),
                        EnthusiaTheme.chat("&7X: {x} Y: {y} Z: {z}",
                                Map.of("x", formatCoordinate(destination.x()), "y", formatCoordinate(destination.y()),
                                        "z", formatCoordinate(destination.z()))),
                        EnthusiaTheme.chat("&8Click to teleport.")));
                item.setItemMeta(meta);
            }
            inv.addItem(item);
        }
        if (page > 0) inv.setItem(size - INVENTORY_ROW_SIZE, pageArrow("Previous page"));
        if (holder.hasNext) inv.setItem(size - 1, pageArrow("Next page"));
        player.openInventory(inv);
    }

    private ItemStack pageArrow(String label) {
        ItemStack arrow = new ItemStack(Material.ARROW);
        ItemMeta meta = arrow.getItemMeta();
        meta.displayName(EnthusiaTheme.chat("&e{label}", Map.of("label", label)));
        arrow.setItemMeta(meta);
        return arrow;
    }

    public void openAdminHomeGui(Player viewer, OfflinePlayer target, String targetNameFallback) {
        Messages msg = plugin.getMessages();
        HomeManager hm = plugin.getHomeManager();

        String targetName = target.getName() != null ? target.getName() : targetNameFallback;
        Collection<Home> homes = hm.getHomes(target.getUniqueId());
        if (homes.isEmpty()) {
            msg.send(viewer, "admin.homes.no-homes", Map.of("target", targetName));
            return;
        }

        int size = inventorySizeFor(homes.size());

        Component title = msg.inventoryTitle("admin.homes.gui.title", "&2Homes: &e{target}", Map.of("target", targetName));

        AdminHomeGuiHolder holder = new AdminHomeGuiHolder(viewer.getUniqueId(), target.getUniqueId(), targetName);
        Inventory inv = Bukkit.createInventory(holder, size, title);

        boolean canDelete = viewer.hasPermission("enthusia.teleport.admin.homes.delete");
        for (Home home : homes) {
            inv.addItem(buildAdminHomeItem(home, canDelete));
        }

        viewer.openInventory(inv);
    }

    public void openLimitGui(Player player) {
        Messages msg = plugin.getMessages();
        HomeManager hm = plugin.getHomeManager();

        Collection<Home> homes = hm.getHomes(player.getUniqueId());
        int limit = hm.getHomeLimit(player);

        int size = inventorySizeFor(Math.max(1, homes.size()));

        Component title = msg.inventoryTitle("home.limit-select.title", "&cChoose homes to keep", Map.of());

        HomeLimitGuiHolder holder = new HomeLimitGuiHolder(player.getUniqueId(), limit);
        Inventory inv = Bukkit.createInventory(holder, size, title);

        int slot = 0;
        for (Home home : homes) {
            if (slot >= size - 1) break; // reserve last slot for confirm
            inv.setItem(slot++, buildHomeItem(home.getName(), false));
        }

        inv.setItem(size - 1, buildConfirmItem(holder.getSelected().size(), limit));
        if (size >= 2) {
            inv.setItem(size - 2, buildInfoItem(limit));
        }

        player.openInventory(inv);
    }

    private ItemStack buildHomeItem(String name, boolean selected) {
        ItemStack item = new ItemStack(Material.OAK_DOOR);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(EnthusiaTheme.chat(selected ? "&a{name}" : "&c{name}", Map.of("name", name)));
            meta.lore(List.of(EnthusiaTheme.chat(selected ? "&7Selected to keep." : "&7Click to keep this home.")));
            item.setItemMeta(meta);
        }
        return item;
    }

    private int inventorySizeFor(int itemCount) {
        int size = ((itemCount - 1) / INVENTORY_ROW_SIZE + 1) * INVENTORY_ROW_SIZE;
        return Math.min(MAX_GUI_SIZE, Math.max(MIN_GUI_SIZE, size));
    }

    private ItemStack buildAdminHomeItem(Home home, boolean canDelete) {
        ItemStack item = new ItemStack(Material.OAK_DOOR);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(EnthusiaTheme.chat("&a{name}", Map.of("name", home.getName())));
            List<Component> lore = new ArrayList<>();
            lore.add(EnthusiaTheme.chat("&7World: &e{world}", Map.of("world", home.getWorldName())));
            lore.add(EnthusiaTheme.chat("&7X: &e{x} Y: {y} Z: {z}",
                    Map.of("x", formatCoordinate(home.getX()), "y", formatCoordinate(home.getY()), "z", formatCoordinate(home.getZ()))));
            lore.add(EnthusiaTheme.chat("&8Click to teleport."));
            if (canDelete) {
                lore.add(EnthusiaTheme.chat("&8Shift+Right-click to delete."));
            }
            meta.lore(lore);
            item.setItemMeta(meta);
        }
        return item;
    }

    private String formatCoordinate(double value) {
        return Double.toString(Math.round(value * COORDINATE_DECIMAL_FACTOR) / (double) COORDINATE_DECIMAL_FACTOR);
    }

    private ItemStack buildConfirmItem(int selected, int limit) {
        boolean ready = selected == limit;
        Material mat = ready ? Material.EMERALD_BLOCK : Material.BARRIER;
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(EnthusiaTheme.chat(ready ? "&aConfirm selection" : "&cSelect homes to keep"));
            meta.lore(ready
                    ? List.of(EnthusiaTheme.chat("&7Click to remove unselected homes."))
                    : List.of(EnthusiaTheme.chat("&7Selected: &e{selected}", Map.of("selected", selected)),
                              EnthusiaTheme.chat("&7Needed: &e{limit}", Map.of("limit", limit))));
            item.setItemMeta(meta);
        }
        return item;
    }

    private ItemStack buildInfoItem(int limit) {
        ItemStack item = new ItemStack(Material.BOOK);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(EnthusiaTheme.chat("&eHome limit: {limit}", Map.of("limit", limit)));
            meta.lore(List.of(EnthusiaTheme.chat("&7Choose exactly {limit} homes.", Map.of("limit", limit))));
            item.setItemMeta(meta);
        }
        return item;
    }

    /**
     * Teleport to a home by name, with safety + /home name force support.
     */
    public void teleportToHome(Player player, String name, boolean force) {
        Messages msg = plugin.getMessages();
        HomeManager hm = plugin.getHomeManager();

        if (hm.isOverLimit(player)) {
            openLimitGui(player);
            msg.send(player, "home.limit-select.required");
            return;
        }

        Home home = hm.getHome(player.getUniqueId(), name);

        if (home == null) {
            msg.send(player, "home.unknown", Map.of("name", name));
            return;
        }

        TeleportManager tp = plugin.getTeleportManager();
        tp.startHomeTeleport(player, home.toLocation(), destination -> {
            if (hm.getHome(player.getUniqueId(), name) != home || destination == null
                    || !destination.equals(home.toLocation())) {
                msg.send(player, "home.unavailable");
                return false;
            }
            if (!force && !tp.getSafeFinder().isSafeHomeLocation(destination)) {
                String command = forceCommand(home.getName());
                // Floodgate accounts on Enthusia use the * prefix. Bedrock cannot run chat links.
                String playerName = player.getName();
                if (playerName != null && playerName.startsWith("*")) {
                    msg.send(player, "home.unsafe-teleport-bedrock",
                            Map.of("name", home.getName(), "command", command));
                } else {
                    msg.sendClickable(player, "home.unsafe-teleport-warning",
                            "&cYour home &e{name}&c is unsafe. &e[Teleport anyway]",
                            Map.of("name", home.getName()), ClickEvent.runCommand(command));
                }
                return false;
            }
            return true;
        });
    }

    public static String forceCommand(String name) {
        // Dots are forbidden in saved names, so the escape cannot shadow a real home.
        boolean reserved = "bed".equalsIgnoreCase(name) || "anchor".equalsIgnoreCase(name);
        return "/home " + (reserved ? "." : "") + name + " force";
    }

    public void teleportAdminToHome(Player player, OfflinePlayer target, Home home) {
        Messages msg = plugin.getMessages();
        if (!player.hasPermission("enthusia.teleport.admin.homes.teleport")) {
            msg.send(player, "generic.no-permission");
            return;
        }

        String targetName = target.getName() != null ? target.getName() : "unknown";
        org.bukkit.Location dest = home.toLocation();

        plugin.getTeleportManager().startTeleport(
                player,
                dest,
                false,
                null,
                "teleport.warmup-start",
                () -> {
                    msg.send(player, "admin.homes.teleported",
                            Map.of("target", targetName, "name", home.getName()));
                    plugin.getAdminLogManager().logHomeTeleport(player, target, home, dest);
                },
                TeleportManager.TeleportFlags.instant()
        );
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (event.getInventory().getHolder() instanceof HomeGuiHolder holder) {
            handleHomeGuiClick(event, player, holder);
            return;
        }

        if (event.getInventory().getHolder() instanceof AdminHomeGuiHolder holder) {
            handleAdminHomeGuiClick(event, player, holder);
            return;
        }

        if (event.getInventory().getHolder() instanceof HomeLimitGuiHolder holder) {
            handleLimitGuiClick(event, player, holder);
        }
    }

    private void handleHomeGuiClick(InventoryClickEvent event, Player player, HomeGuiHolder holder) {
        event.setCancelled(true);
        if (!holder.getOwner().equals(player.getUniqueId())) {
            return;
        }
        int slot = event.getRawSlot();
        int size = event.getInventory().getSize();
        if (slot < 0 || slot >= size) return;
        if (slot < holder.visible.size()) {
            var destination = holder.visible.get(slot);
            switch (destination.kind()) {
                case BED -> plugin.getBedCommand().teleportNamedBed(player, destination.name());
                case HOME -> teleportToHome(player, destination.name(), false);
                case ANCHOR -> plugin.getAnchorHomes().teleport(player);
            }
        } else if (holder.page > 0 && slot == size - INVENTORY_ROW_SIZE) {
            openHomeGui(player, holder.page - 1);
        } else if (holder.hasNext && slot == size - 1) {
            openHomeGui(player, holder.page + 1);
        }
    }

    private void handleAdminHomeGuiClick(InventoryClickEvent event, Player player, AdminHomeGuiHolder holder) {
        event.setCancelled(true);
        if (!holder.getViewer().equals(player.getUniqueId())) {
            return;
        }
        clickedHomeName(event).ifPresent(homeName -> handleAdminHomeSelection(event, player, holder, homeName));
    }

    private void handleAdminHomeSelection(InventoryClickEvent event, Player player, AdminHomeGuiHolder holder, String homeName) {
        HomeManager hm = plugin.getHomeManager();
        Home home = hm.getHome(holder.getTarget(), homeName);
        if (home == null) {
            plugin.getMessages().send(player, "home.unknown", Map.of(PLACEHOLDER_NAME, homeName));
            return;
        }

        if (event.isShiftClick() && event.isRightClick()) {
            deleteAdminHome(event, player, holder, hm, homeName, home);
            return;
        }

        teleportAdminToHome(player, Bukkit.getOfflinePlayer(holder.getTarget()), home);
    }

    private void deleteAdminHome(InventoryClickEvent event, Player player, AdminHomeGuiHolder holder, HomeManager hm, String homeName, Home home) {
        if (!player.hasPermission("enthusia.teleport.admin.homes.delete")) {
            plugin.getMessages().send(player, "generic.no-permission");
            return;
        }

        hm.deleteHome(holder.getTarget(), homeName);
        hm.saveAll();
        plugin.getMessages().send(player, "admin.homes.deleted",
                Map.of(PLACEHOLDER_TARGET, holder.getTargetName(), PLACEHOLDER_NAME, home.getName()));
        plugin.getAdminLogManager().logHomeDelete(player, Bukkit.getOfflinePlayer(holder.getTarget()), home);

        event.getInventory().setItem(event.getSlot(), null);
        if (isInventoryEmpty(event.getInventory())) {
            player.closeInventory();
            plugin.getMessages().send(player, "admin.homes.no-homes",
                    Map.of(PLACEHOLDER_TARGET, holder.getTargetName()));
        }
    }

    private void handleLimitGuiClick(InventoryClickEvent event, Player player, HomeLimitGuiHolder holder) {
        event.setCancelled(true);
        if (!holder.getOwner().equals(player.getUniqueId()) || isEmptyClick(event)) {
            return;
        }

        int size = event.getInventory().getSize();
        if (event.getSlot() == size - 1) {
            confirmLimitSelection(player, holder);
            return;
        }
        clickedHomeName(event).ifPresent(homeName -> toggleLimitSelection(event, holder, homeName, size));
    }

    private void confirmLimitSelection(Player player, HomeLimitGuiHolder holder) {
        if (holder.getSelected().size() != holder.getLimit()) {
            return;
        }

        HomeManager hm = plugin.getHomeManager();
        Set<String> selected = holder.getSelected();
        for (Home home : hm.getHomes(player.getUniqueId())) {
            if (!selected.contains(home.getName())) {
                hm.deleteHome(player.getUniqueId(), home.getName());
            }
        }
        hm.saveAll();

        player.closeInventory();
        plugin.getMessages().send(player, "home.limit-select.done");
    }

    private void toggleLimitSelection(InventoryClickEvent event, HomeLimitGuiHolder holder, String homeName, int size) {
        Set<String> selected = holder.getSelected();

        if (selected.contains(homeName)) {
            selected.remove(homeName);
            event.getInventory().setItem(event.getSlot(), buildHomeItem(homeName, false));
        } else {
            if (selected.size() >= holder.getLimit()) {
                return;
            }
            selected.add(homeName);
            event.getInventory().setItem(event.getSlot(), buildHomeItem(homeName, true));
        }

        event.getInventory().setItem(size - 1, buildConfirmItem(selected.size(), holder.getLimit()));
    }

    private Optional<String> clickedHomeName(InventoryClickEvent event) {
        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || clicked.getType().isAir()) {
            return Optional.empty();
        }
        ItemMeta meta = clicked.getItemMeta();
        if (meta == null) {
            return Optional.empty();
        }
        var displayName = meta.displayName();
        if (displayName == null) {
            return Optional.empty();
        }
        // Read the same plain label rather than depending on serialization of RGB section codes.
        String rawName = PlainTextComponentSerializer.plainText().serialize(displayName);
        if (rawName.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(rawName.toLowerCase(Locale.ROOT));
    }

    private boolean isEmptyClick(InventoryClickEvent event) {
        ItemStack clicked = event.getCurrentItem();
        return clicked == null || clicked.getType().isAir();
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        if (!(event.getPlayer() instanceof Player player)) return;
        if (!(event.getInventory().getHolder() instanceof HomeLimitGuiHolder holder)) return;
        if (!holder.getOwner().equals(player.getUniqueId())) return;

        HomeManager hm = plugin.getHomeManager();
        if (hm.isOverLimit(player)) {
            plugin.getMessages().send(player, "home.limit-select.required");
        }
    }

    private boolean isInventoryEmpty(Inventory inventory) {
        for (ItemStack item : inventory.getContents()) {
            if (item != null && !item.getType().isAir()) {
                return false;
            }
        }
        return true;
    }
}
