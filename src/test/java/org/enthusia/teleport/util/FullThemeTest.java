package org.enthusia.teleport.util;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class FullThemeTest {
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacyAmpersand();
    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();
    private static final Pattern TOKEN = Pattern.compile("\\{([a-z][a-z0-9-]*)}");
    private static final Set<Integer> CHAT_COLORS = Set.of(
            0xFFF6E0, 0xFFCF1F, 0xC0261D, 0xF2D887, 0xEDC330, 0xAD914B, 0xFFD0C6);
    @TempDir Path directory;

    @Test
    void ordinaryHomeSuccessUsesGoldAndKeepsTheOriginalWords() throws Exception {
        var messages = install(defaults());
        var result = emitted(p -> messages.send(p, "home.set.success", Map.of("name", "base")));
        assertEquals("Set home base.", PLAIN.serialize(result));
        assertEquals(Set.of(0xFFF6E0, 0xFFCF1F), colors(result));
    }

    @Test
    void stockStaffAndCombatWarningsAreLightAndReadable() throws Exception {
        var messages = install(defaults());
        for (var entry : Map.of("generic.no-permission", "You do not have permission to do that.",
                "teleport.combat-blocked", "You cannot use teleport commands while in combat.").entrySet()) {
            var result = emitted(p -> messages.send(p, entry.getKey()));
            assertEquals(entry.getValue(), PLAIN.serialize(result));
            assertEquals(Set.of(0xFFD0C6), colors(result));
        }
    }

    @Test
    void everyBundledLeafPreservesWordsPlaceholdersAndUsesOnlyTheReviewedPalette() throws Exception {
        var yaml = defaults();
        var messages = install(yaml);
        int inspected = 0;
        for (var entry : yaml.getValues(true).entrySet()) {
            if (!(entry.getValue() instanceof String stock)) {
                continue;
            }
            String key = entry.getKey();
            var tokens = new HashMap<String, String>();
            TOKEN.matcher(stock).results().forEach(match -> tokens.put(match.group(1), "value-" + match.group(1)));
            var rendered = emitted(p -> messages.send(p, key, tokens));
            String expected = PLAIN.serialize(LEGACY.deserialize(stock));
            for (var token : tokens.entrySet()) {
                expected = expected.replace("{" + token.getKey() + "}", token.getValue());
            }
            assertEquals(expected, PLAIN.serialize(rendered), key);
            assertFalse(colors(rendered).isEmpty(), key);
            assertTrue(CHAT_COLORS.containsAll(colors(rendered)), key + " " + colors(rendered));
            assertEquals(stock, messages.raw(key), key);
            inspected++;
        }
        assertEquals(123, inspected);
        assertEquals(yaml.getValues(true).keySet(), saved().getValues(true).keySet());
    }

    @Test
    void existingMessageFilesGainTheBedrockCommandWithoutChangingTheJavaPrompt() throws Exception {
        var yaml = defaults();
        yaml.set("home.unsafe-teleport-bedrock", null);
        yaml.set("home.unsafe-teleport-warning", "Custom Java warning");
        var messages = install(yaml);
        var warning = emitted(p -> messages.send(p, "home.unsafe-teleport-bedrock",
                Map.of("name", "base", "command", "/home base force")));
        assertEquals("Your home base is unsafe. To teleport anyway, type /home base force", PLAIN.serialize(warning));
        assertEquals("Custom Java warning", saved().getString("home.unsafe-teleport-warning"));
    }

    @Test
    void inventoryTitlesHaveDarkForegroundAndLeaveOldCustomAndBlankTitlesAlone() throws Exception {
        var yaml = defaults();
        yaml.set("home.gui.title", "&5&lOur home list");
        yaml.set("home.limit-select.title", "");
        var messages = install(yaml);
        var staff = messages.inventoryTitle("admin.homes.gui.title", "&2Homes: &e{target}", Map.of("target", "Fain"));
        assertEquals("Homes: Fain", PLAIN.serialize(staff));
        assertEquals(Set.of(0x781E19, 0x6F4518), colors(staff));
        var custom = messages.inventoryTitle("home.gui.title", "&2Your Homes", Map.of());
        assertEquals(LEGACY.deserialize("&5&lOur home list"), custom);
        var blank = messages.inventoryTitle("home.limit-select.title", "&cChoose homes to keep", Map.of());
        assertEquals("", PLAIN.serialize(blank));
        assertEquals("", saved().getString("home.limit-select.title"));
    }

    @Test
    void stockAndCustomClickActionsRemainExactAndBlankKeepsNoVisibleText() throws Exception {
        var yaml = defaults();
        yaml.set("invsee.opened-inv", "&5Inventory override [{target}]");
        yaml.set("invsee.opened-ender", "");
        var messages = install(yaml);

        record Route(String key, String fallback, String placeholder, String value, String text, String command, boolean custom) { }
        for (var route : new Route[]{
            new Route("home.unsafe-teleport-warning", "fallback", "name", "base",
                    "Your home base is unsafe. [Teleport anyway]", "/home base force", false),
            new Route("tpo.unknown-location-warning", "fallback", "target", "OfflineUser",
                    "No tracked logout location for OfflineUser. [Teleport to spawn]", "/tpo OfflineUser force", false),
            new Route("invsee.opened-inv", "fallback", "target", "CurrentUser",
                    "Inventory override [CurrentUser]", "/endersee CurrentUser", true),
            new Route("invsee.opened-ender", "fallback", "target", "CurrentUser",
                    "", "/invsee CurrentUser", true)
        }) {
            var action = ClickEvent.runCommand(route.command());
            var result = emitted(p -> messages.sendClickable(p, route.key(), route.fallback(),
                    Map.of(route.placeholder(), route.value()), action));
            assertEquals(route.text(), PLAIN.serialize(result), route.key());
            assertEquals(action, result.clickEvent(), route.key());
            if (!route.custom()) {
                assertEquals(Set.of(0xFFD0C6, 0xFFCF1F), colors(result), route.key());
            } else if (!route.text().isEmpty()) {
                assertEquals(LEGACY.deserialize("&5Inventory override [CurrentUser]").clickEvent(action), result);
            }
        }
    }

    @Test
    void dynamicTextIsNeverReparsedOrTreatedAsAnotherPlaceholder() {
        String crafted = "&ctext &#20f8ec {world} <click:run_command:'/home other'>";
        var result = EnthusiaTheme.chat("&7Home &e{name} &7in {world}", Map.of("name", crafted, "world", "plain"));
        assertEquals("Home " + crafted + " in plain", PLAIN.serialize(result));
        assertEquals(Set.of(0xFFF6E0, 0xFFCF1F), colors(result));
        assertNull(result.clickEvent());
        result.children().forEach(child -> assertNull(child.clickEvent()));
    }

    private Set<Integer> colors(Component entry) {
        var colors = new java.util.HashSet<Integer>();
        if (entry.color() != null) colors.add(entry.color().value());
        entry.children().forEach(child -> colors.addAll(colors(child)));
        return colors;
    }

    private Component emitted(Consumer<Player> invoke) {
        var player = mock(Player.class);
        var capture = ArgumentCaptor.forClass(Component.class);
        invoke.accept(player);
        verify(player).sendMessage(capture.capture());
        return capture.getValue();
    }

    private Messages install(YamlConfiguration yaml) throws Exception {
        yaml.save(directory.resolve("messages.yml").toFile());
        var plugin = mock(Plugin.class);
        when(plugin.getDataFolder()).thenReturn(directory.toFile());
        when(plugin.getResource("messages.yml")).thenAnswer(i -> getClass().getResourceAsStream("/messages.yml"));
        return new Messages(plugin);
    }

    private YamlConfiguration defaults() throws Exception {
        try (var reader = new InputStreamReader(Objects.requireNonNull(getClass().getResourceAsStream("/messages.yml")),
                StandardCharsets.UTF_8)) {
            return YamlConfiguration.loadConfiguration(reader);
        }
    }

    private YamlConfiguration saved() {
        return YamlConfiguration.loadConfiguration(directory.resolve("messages.yml").toFile());
    }
}
