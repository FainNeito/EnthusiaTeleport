package org.enthusia.teleport.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;

public class Messages {

    private final Plugin plugin;
    private File file;
    private FileConfiguration config;
    private FileConfiguration bundled;

    public Messages(Plugin plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        if (file == null) {
            file = new File(plugin.getDataFolder(), "messages.yml");
        }

        if (!file.exists()) {
            file.getParentFile().mkdirs();
            plugin.saveResource("messages.yml", false);
        }

        config = YamlConfiguration.loadConfiguration(file);
        bundled = null;

        try (InputStream defaultsStream = plugin.getResource("messages.yml")) {
            if (defaultsStream == null) {
                return;
            }
            YamlConfiguration defaults = YamlConfiguration.loadConfiguration(
                    new InputStreamReader(defaultsStream, StandardCharsets.UTF_8)
            );
            bundled = defaults;
            config.setDefaults(defaults);
            config.options().copyDefaults(true);
            try {
                config.save(file);
            } catch (IOException e) {
                plugin.getLogger().warning("Failed to save messages.yml defaults: " + e.getMessage());
            }
        } catch (IOException e) {
            plugin.getLogger().warning("Failed to close messages.yml defaults: " + e.getMessage());
        }
    }

    public String raw(String key) {
        if (config == null) return null;
        return config.getString(key);
    }

    public String rawOr(String key, String def) {
        String v = raw(key);
        return v != null ? v : def;
    }

    public String color(String input) {
        if (input == null) return "";
        return ChatColor.translateAlternateColorCodes('&', input);
    }

    private String applyPlaceholders(String message, Map<String, String> placeholders) {
        if (message == null) return null;
        if (placeholders == null || placeholders.isEmpty()) return message;

        String out = message;
        for (Map.Entry<String, String> e : placeholders.entrySet()) {
            String token = "{" + e.getKey() + "}";
            out = out.replace(token, e.getValue());
        }
        return out;
    }

    public void send(CommandSender sender, String key) {
        send(sender, key, Map.of());
    }

    public void send(CommandSender sender, String key, Map<String, String> placeholders) {
        String configured = raw(key);
        if (configured == null || configured.isEmpty()) {
            return;
        }
        if (sender instanceof Player && unchangedStock(key, configured)) {
            sender.sendMessage(renderStock(EnthusiaTheme.Surface.CHAT, key, configured, placeholders));
        } else {
            sender.sendMessage(color(applyPlaceholders(configured, placeholders)));
        }
    }

    public Component inventoryTitle(String key, String fallback, Map<String, String> placeholders) {
        return render(EnthusiaTheme.Surface.INVENTORY_TITLE, key, fallback, placeholders);
    }

    public void sendClickable(Player player, String key, String fallback, Map<String, String> placeholders,
                              ClickEvent clickEvent) {
        player.sendMessage(render(EnthusiaTheme.Surface.CHAT, key, fallback, placeholders).clickEvent(clickEvent));
    }

    private Component render(EnthusiaTheme.Surface surface, String key, String fallback,
                             Map<String, String> placeholders) {
        String configured = raw(key);
        if (configured == null || unchangedStock(key, configured)) {
            return renderStock(surface, key, configured == null ? fallback : configured, placeholders);
        }
        // Retain legacy interpretation and existing empty behavior for operator values.
        return LegacyComponentSerializer.legacySection().deserialize(color(applyPlaceholders(configured, placeholders)));
    }

    private Component renderStock(EnthusiaTheme.Surface surface, String key, String value, Map<String, String> placeholders) {
        if (surface == EnthusiaTheme.Surface.CHAT) {
            String tailored = RetentionTheme.theme(key, value);
            if (!tailored.equals(value)) {
                return EnthusiaTheme.themed(tailored, placeholders);
            }
        }
        return EnthusiaTheme.stock(surface, value, placeholders);
    }

    private boolean unchangedStock(String key, String configured) {
        return bundled != null && configured.equals(bundled.getString(key));
    }
}
