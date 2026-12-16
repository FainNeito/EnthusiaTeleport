package org.enthusia.teleport.rtp;

import org.bukkit.NamespacedKey;
import org.bukkit.Statistic;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.persistence.PersistentDataType;
import org.enthusia.teleport.EnthusiaTeleportPlugin;
import org.enthusia.teleport.domain.rtp.NewcomerRtpPolicy;

/** Main-thread reads of this backend's live, persisted minecraft:play_time, including AFK. */
public final class NewcomerPlaytime implements Listener {
    private static final NamespacedKey UNKNOWN_HISTORY =
            new NamespacedKey("enthusiateleport", "rtp_unknown_playtime");
    private final EnthusiaTeleportPlugin plugin;

    public NewcomerPlaytime(EnthusiaTeleportPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent event) {
        var player = event.getPlayer();
        if (!player.hasPlayedBefore()) {
            return;
        }
        var settings = plugin.getPluginConfigManager().current().rtp();
        var newcomer = settings.newcomer();
        if (!settings.enabled() || ((newcomer == null || !newcomer.enabled())
                && !plugin.getConfig().getBoolean("onboarding.enabled", false))) {
            return;
        }
        // A missing statistic also reads as zero, then starts counting this session.
        // Only mark ambiguous returning records, not fresh or healthy players.
        if (playedTicks(player) == 0) {
            player.getPersistentDataContainer().set(UNKNOWN_HISTORY, PersistentDataType.BYTE, (byte) 1);
        }
    }

    static long remainingSeconds(Player player, long windowSeconds) {
        int ticks = playedTicks(player);
        if (ticks < 0 || (ticks == 0 && player.hasPlayedBefore())
                || player.getPersistentDataContainer().has(UNKNOWN_HISTORY)) {
            return 0;
        }
        return NewcomerRtpPolicy.remainingSeconds(windowSeconds, ticks);
    }

    private static int playedTicks(Player player) {
        try {
            // Bukkit's legacy name refers to ticks, not whole minutes.
            return player.getStatistic(Statistic.PLAY_ONE_MINUTE);
        } catch (RuntimeException unavailable) {
            return -1;
        }
    }
}
