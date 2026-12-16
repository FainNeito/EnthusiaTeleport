package org.enthusia.teleport.rtp;

import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.entity.Player;
import org.enthusia.teleport.EnthusiaTeleportPlugin;
import org.enthusia.teleport.util.RetentionTheme;

/** Main-thread prompts only: never creates a home or invokes a command directly. */
public final class SurvivalOnboarding {
    private final EnthusiaTeleportPlugin plugin;

    public SurvivalOnboarding(EnthusiaTeleportPlugin plugin) {
        this.plugin = plugin;
    }

    public void firstJoin(Player player) {
        if (!enabled() || !player.isOnline() || !player.hasPermission("enthusia.teleport.rtp")
                || !plugin.getPluginConfigManager().current().rtp().enabled()
                || !plugin.getRtpManager().canUse(player)) {
            return;
        }
        send(player, "onboarding.start-survival", ClickEvent.runCommand("/rtp"));
    }

    public void firstSuccessfulRtp(Player player, long now) {
        if (!enabled() || !player.isOnline() || !withinFirstDay(player.getFirstPlayed(), now)
                || !player.hasPermission("enthusia.teleport.sethome")
                || plugin.getHomeManager().getHomeCount(player.getUniqueId()) != 0
                || plugin.getHomeManager().getHomeLimit(player) <= 0) {
            return;
        }
        send(player, "onboarding.first-home", ClickEvent.suggestCommand("/sethome base"));
    }

    private boolean withinFirstDay(long first, long now) {
        return first > 0 && now >= first && now - first < 86_400_000L;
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
