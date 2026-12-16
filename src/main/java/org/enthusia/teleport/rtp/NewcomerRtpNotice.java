package org.enthusia.teleport.rtp;

import java.util.HashSet;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.enthusia.teleport.EnthusiaTeleportPlugin;
import org.enthusia.teleport.config.PluginConfig;
import org.enthusia.teleport.util.RetentionTheme;

/** Main-thread UI adapter. Never writes protection state or the shared action bar. */
@SuppressWarnings("PMD.UseConcurrentHashMap") // TaskCoordinator and Paper events access this only on the main thread.
public final class NewcomerRtpNotice implements Listener {
    private static final String TITLE_KEY = "rtp.newcomer-boss-bar";
    private static final long SECONDS_PER_MINUTE = 60L;
    private static final long SECONDS_PER_HOUR = 3600L;
    private final EnthusiaTeleportPlugin plugin;
    private final Map<UUID, Display> displays = new java.util.HashMap<>();

    public NewcomerRtpNotice(EnthusiaTeleportPlugin plugin) {
        this.plugin = plugin;
    }

    public void tick() {
        var online = new HashSet<UUID>();
        long now = System.currentTimeMillis();
        for (Player player : Bukkit.getOnlinePlayers()) {
            online.add(player.getUniqueId());
            refresh(player, now);
        }
        for (UUID id : new HashSet<>(displays.keySet())) {
            if (!online.contains(id)) {
                remove(id);
            }
        }
    }

    void refresh(Player player, long now) {
        PluginConfig.RtpSettings settings = plugin.getPluginConfigManager().current().rtp();
        PluginConfig.NewcomerRtpSettings newcomer = settings.newcomer();
        if (!eligible(player, settings, now)) {
            remove(player.getUniqueId());
            return;
        }
        // Only a completed /rtp counts, never a queued, cancelled or failed search.
        var rtp = plugin.getRtpManager();
        int used = rtp.getUses(player.getUniqueId());
        int limit = rtp.getLimit(player);
        if (used == 0 || (limit >= 0 && used >= limit)) {
            remove(player.getUniqueId());
            return;
        }
        String template = plugin.getMessages().rawOr(TITLE_KEY, RetentionTheme.stockTemplate(TITLE_KEY));
        if (template.isBlank()) {
            remove(player.getUniqueId());
            return;
        }
        String themed = RetentionTheme.theme(TITLE_KEY, template);
        var title = LegacyComponentSerializer.legacyAmpersand().deserialize(themed
                .replace("{remaining}", limit < 0 ? "unlimited" : (limit - used) + " left")
                .replace("{time}", remainingTime(newcomer, player.getFirstPlayed(), now)));
        show(player, title, themed.equals(template) ? BossBar.Color.GREEN : BossBar.Color.RED);
    }

    private boolean eligible(Player player, PluginConfig.RtpSettings settings, long now) {
        var newcomer = settings.newcomer();
        return player.isOnline() && player.hasPermission("enthusia.teleport.rtp")
                && settings.enabled() && newcomer != null && noticeEnabled(newcomer)
                && validWindow(newcomer, player.getFirstPlayed(), now);
    }

    private boolean noticeEnabled(PluginConfig.NewcomerRtpSettings newcomer) {
        return newcomer.enabled() && newcomer.bossBarEnabled() && newcomer.maxUses() > 0
                && newcomer.windowSeconds() > 0 && newcomer.windowSeconds() <= Long.MAX_VALUE / 1000L;
    }

    private boolean validWindow(PluginConfig.NewcomerRtpSettings newcomer, long first, long now) {
        return first > 0 && now >= first && now - first < newcomer.windowSeconds() * 1000L;
    }

    private String remainingTime(PluginConfig.NewcomerRtpSettings newcomer, long first, long now) {
        long millis = newcomer.windowSeconds() * 1000L - (now - first);
        long seconds = millis / 1000L + (millis % 1000L == 0 ? 0 : 1);
        if (seconds >= SECONDS_PER_HOUR) return (seconds / SECONDS_PER_HOUR) + "h " + ((seconds % SECONDS_PER_HOUR) / SECONDS_PER_MINUTE) + "m";
        if (seconds >= SECONDS_PER_MINUTE) return (seconds / SECONDS_PER_MINUTE) + "m " + (seconds % SECONDS_PER_MINUTE) + "s";
        return seconds + "s";
    }

    private void show(Player player, net.kyori.adventure.text.Component title, BossBar.Color color) {
        Display display = displays.get(player.getUniqueId());
        if (display != null && display.player() != player) {
            remove(player.getUniqueId());
            create(player, title, color);
            return;
        }
        if (display == null) {
            create(player, title, color);
        } else {
            display.bar().name(title);
            if (display.bar().color() != color) {
                display.bar().color(color);
            }
        }
    }

    private void create(Player player, net.kyori.adventure.text.Component title, BossBar.Color color) {
        BossBar bar = BossBar.bossBar(title, 1.0f, color, BossBar.Overlay.PROGRESS);
        displays.put(player.getUniqueId(), new Display(player, bar));
        player.showBossBar(bar);
    }

    private void remove(UUID id) {
        Display display = displays.remove(id);
        if (display != null) {
            display.player().hideBossBar(display.bar());
        }
    }

    public void clear() {
        for (UUID id : new HashSet<>(displays.keySet())) {
            remove(id);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        remove(event.getPlayer().getUniqueId());
    }

    private record Display(Player player, BossBar bar) { }
}
