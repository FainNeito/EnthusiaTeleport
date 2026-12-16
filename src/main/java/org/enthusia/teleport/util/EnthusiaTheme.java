package org.enthusia.teleport.util;

import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextReplacementConfig;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/** Shared presentation for stock plugin text only. Never interprets dynamic values as markup. */
public final class EnthusiaTheme {
    public enum Surface { CHAT, INVENTORY_TITLE }

    private static final Pattern LEGACY_COLOR = Pattern.compile("&([0-9a-f])", Pattern.CASE_INSENSITIVE);
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{([a-z][a-z0-9-]*)}");
    private static final LegacyComponentSerializer AMPERSAND = LegacyComponentSerializer.legacyAmpersand();

    private EnthusiaTheme() {}

    public static Component chat(String legacy) {
        return chat(legacy, Map.of());
    }

    public static Component chat(String legacy, Map<String, ?> values) {
        return stock(Surface.CHAT, legacy, values);
    }

    public static Component inventoryTitle(String legacy) {
        return inventoryTitle(legacy, Map.of());
    }

    public static Component inventoryTitle(String legacy, Map<String, ?> values) {
        return stock(Surface.INVENTORY_TITLE, legacy, values);
    }

    public static void send(CommandSender sender, String legacy) {
        send(sender, legacy, Map.of());
    }

    public static void send(CommandSender sender, String legacy, Map<String, ?> values) {
        if (sender instanceof Player) {
            sender.sendMessage(chat(legacy, values));
        } else {
            String raw = legacy;
            for (var entry : values.entrySet()) {
                raw = raw.replace("{" + entry.getKey() + "}", String.valueOf(entry.getValue()));
            }
            sender.sendMessage(ChatColor.translateAlternateColorCodes('&', raw));
        }
    }

    public static Component stock(Surface surface, String legacy, Map<String, ?> values) {
        String primary = switch (surface) {
            case CHAT -> "&#FFF6E0";
            case INVENTORY_TITLE -> "&#781E19";
        };
        String rendered = LEGACY_COLOR.matcher(legacy).replaceAll(match ->
                palette(surface, match.group(1).toLowerCase(Locale.ROOT).charAt(0)));
        // In the absence of a legacy color, use the primary text color. Decoration codes still apply.
        if (!rendered.isEmpty() && !rendered.startsWith("&#")) {
            rendered = primary + rendered;
        }
        return themed(rendered, values);
    }

    static Component themed(String rendered, Map<String, ?> values) {
        Component body = AMPERSAND.deserialize(rendered);
        if (values == null || values.isEmpty()) {
            return body;
        }
        return body.replaceText(TextReplacementConfig.builder().match(PLACEHOLDER)
                .replacement((match, builder) -> values.containsKey(match.group(1))
                        ? builder.content(String.valueOf(values.get(match.group(1))))
                        : builder.content(match.group()))
                .build());
    }

    private static String palette(Surface surface, char legacy) {
        if (surface == Surface.INVENTORY_TITLE) {
            // Normal chest menus draw a light panel. Use related dark red, brown and amber shades.
            return switch (legacy) {
                case '4', 'c', '2', '5', '8' -> "&#781E19";
                case '6', 'e', 'a' -> "&#6F4518";
                case '7', 'f' -> "&#51392A";
                default -> "&#442A23";
            };
        }
        return switch (legacy) {
            case '4', 'c' -> "&#FFD0C6";
            case '6' -> "&#EDC330";
            case 'e', '2' -> "&#FFCF1F";
            case '8' -> "&#AD914B";
            case '0', '1', '3', '9', 'b', '5', 'd' -> "&#F2D887";
            default -> "&#FFF6E0";
        };
    }
}
