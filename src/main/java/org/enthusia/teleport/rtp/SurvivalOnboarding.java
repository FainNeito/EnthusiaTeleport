package org.enthusia.teleport.rtp;

import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.entity.Player;
import org.enthusia.teleport.EnthusiaTeleportPlugin;
import org.enthusia.teleport.domain.rtp.NewcomerRtpPolicy;
import org.enthusia.teleport.util.RetentionTheme;

/** Main-thread prompts only: never creates a home or invokes a command directly. */
public final class SurvivalOnboarding {
    private final EnthusiaTeleportPlugin plugin;

    public SurvivalOnboarding(EnthusiaTeleportPlugin plugin) {
        this.plugin = plugin;
    }

    public void firstJoin(Player player) {
        if (!enabled() || !player.isOnline() || player.hasPlayedBefore()
                || !player.hasPermission("enthusia.teleport.rtp")
                || !plugin.getPluginConfigManager().current().rtp().enabled()
                || !plugin.getRtpManager().canUse(player)) {
            return;
        }
        send(player, "onboarding.start-survival", ClickEvent.runCommand("/rtp"));
    }

    public void firstSuccessfulRtp(Player player) {
        if (!enabled() || !player.isOnline() || !withinPlaytimeWindow(player)
                || !player.hasPermission("enthusia.teleport.sethome")
                || plugin.getHomeManager().getHomeCount(player.getUniqueId()) != 0
                || plugin.getHomeManager().getHomeLimit(player) <= 0) {
            return;
        }
        send(player, "onboarding.first-home", ClickEvent.suggestCommand("/sethome base"));
    }

    private boolean withinPlaytimeWindow(Player player) {
        var newcomer = plugin.getPluginConfigManager().current().rtp().newcomer();
        long window = newcomer != null && newcomer.enabled()
                ? newcomer.windowSeconds() : NewcomerRtpPolicy.MAX_WINDOW_SECONDS;
        return NewcomerPlaytime.remainingSeconds(player, window) > 0;
    }

    private boolean enabled() {
        return plugin.getConfig().getBoolean("onboarding.enabled", false);
    }

    private void send(Player player, String key, ClickEvent click) {
        String message = plugin.getMessages().rawOr(key, RetentionTheme.stockTemplate(key));
        if (!message.isBlank()) {
            player.sendMessage(LegacyComponentSerializer.legacyAmpersand()
                    .deserialize(RetentionTheme.theme(key, message)).clickEvent(click));
        }
    }
}
