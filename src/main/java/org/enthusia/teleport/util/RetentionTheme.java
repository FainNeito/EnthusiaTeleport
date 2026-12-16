package org.enthusia.teleport.util;

import java.util.Map;

/**
 * Hand-tailored accents for the original retention templates, shared with other routes
 * when they display exactly the same stock wording. No configuration is rewritten.
 */
public final class RetentionTheme {
    private static final String CREAM = "&#FFF6E0";
    private static final String GOLD = "&#FFCF1F";
    private static final String CRIMSON = "&#C0261D";
    private static final String MUTED_GOLD = "&#F2D887";
    private static final String COPPER = "&#AD914B";
    private static final String WARNING = "&#FFD0C6";

    private static final String BAR_KEY = "rtp.newcomer-boss-bar";
    private static final String OLD_BAR =
            "&aWilderness RTPs: &f{remaining} &7| &e/rtp &7| &fNewcomer window: {time}";

    private static final Map<String, Template> STOCK = Map.ofEntries(
            stock("onboarding.start-survival", "&a&l[Start Survival] &fUse /rtp to find wilderness and build a home.",
                    CRIMSON + "&l[" + GOLD + "&lStart Survival" + CRIMSON + "&l] "
                            + CREAM + "Use " + GOLD + "/rtp" + CREAM + " to find wilderness and build a home."),
            stock("onboarding.first-home", "&aFound a place you like? &fUse &e/sethome base &fto save it, then &e/home base &fto return. &7You can explore first.",
                    GOLD + "Found a place you like? " + CREAM + "Use " + GOLD + "/sethome base "
                            + CREAM + "to save it, then " + GOLD + "/home base " + CREAM + "to return. "
                            + MUTED_GOLD + "You can explore first."),
            stock("bed.setup-tip", "&eBed home &7— Use a bed to set your home, then type &f/bed &7to return.",
                    GOLD + "Bed home " + COPPER + "— " + CREAM + "Use a bed to set your home, then type "
                            + GOLD + "/bed " + CREAM + "to return."),
            stock("respawn.help", "&7Prefer to respawn at server spawn after death? Use &f/spawn respawn spawn&7. Switch back with &f/spawn respawn bed&7.",
                    CREAM + "Prefer to respawn at server spawn after death? Use " + GOLD + "/spawn respawn spawn"
                            + CREAM + ". Switch back with " + GOLD + "/spawn respawn bed" + CREAM + "."),
            stock(BAR_KEY, "&aWilderness RTPs: &f{remaining} &7| &e/rtp &7| &fNewcomer playtime left: {time}",
                    GOLD + "Wilderness RTPs: " + CREAM + "{remaining} " + COPPER + "| " + GOLD + "/rtp " + COPPER
                            + "| " + CREAM + "Newcomer playtime left: " + MUTED_GOLD + "{time}"),
            stock("rtp.disabled", "&cRandom teleport is currently disabled.",
                    WARNING + "Random teleport is currently disabled."),
            stock("rtp.limit-reached", "&cYou have used all your random teleports (&e{limit}&c).",
                    WARNING + "You have used all your random teleports (" + GOLD + "{limit}" + WARNING + ")."),
            stock("rtp.usage", "&cUsage: &e/rtp", WARNING + "Usage: " + GOLD + "/rtp"),
            stock("rtp.search-queued", "&eSearching for a safe random location...",
                    CREAM + "Searching for a safe random location..."),
            stock("rtp.search-timeout", "&cCould not find a safe random location in time. Please try again.",
                    WARNING + "Could not find a safe random location in time. Please try again."),
            stock("teleport.warmup-start", "&eTeleporting in &6{seconds}s&e. Don't move.",
                    CREAM + "Teleporting in " + GOLD + "{seconds}s" + CREAM + ". Don't move."),
            stock("teleport.teleported", "&aTeleported.", GOLD + "Teleported."),
            stock("teleport.cooldown-active", "&cYou must wait &e{seconds}s&c before using another teleport.",
                    WARNING + "You must wait " + GOLD + "{seconds}s" + WARNING + " before using another teleport."),
            stock("teleport.combat-blocked", "&cYou cannot use teleport commands while in combat.",
                    WARNING + "You cannot use teleport commands while in combat."),
            stock("teleport.world-blocked", "&cYou cannot teleport into this world.",
                    WARNING + "You cannot teleport into this world."),
            stock("teleport.failed", "&cYour teleport was blocked by another plugin or server rule.",
                    WARNING + "Your teleport was blocked by another plugin or server rule."),
            stock("teleport.safe-fallback-failed", "&cCould not find a safe location to teleport you.",
                    WARNING + "Could not find a safe location to teleport you."),
            stock("teleport.warmup-cancelled-move", "&cTeleport cancelled because you moved.",
                    WARNING + "Teleport cancelled because you moved."),
            stock("teleport.warmup-cancelled-damage", "&cTeleport cancelled because you took damage.",
                    WARNING + "Teleport cancelled because you took damage."),
            stock("teleport.warmup-cancelled-combat", "&cTeleport cancelled because you entered combat.",
                    WARNING + "Teleport cancelled because you entered combat."),
            stock("teleport.warmup-cancelled-disconnect", "&cTeleport cancelled because the other player disconnected.",
                    WARNING + "Teleport cancelled because the other player disconnected."),
            stock("teleport.cancelled-external-state", "&eYour teleport was cancelled because a linked player entered duel watch mode.",
                    WARNING + "Your teleport was cancelled because a linked player entered duel watch mode."),
            stock("teleport.cancelled-reload", "&cYour pending teleport was cancelled because the plugin was reloaded. Please try again.",
                    WARNING + "Your pending teleport was cancelled because the plugin was reloaded. Please try again.")
    );

    private RetentionTheme() {}

    private static Map.Entry<String, Template> stock(String key, String legacy, String themed) {
        return Map.entry(key, new Template(legacy, themed));
    }

    public static String stockTemplate(String key) {
        return STOCK.get(key).legacy();
    }

    public static String theme(String key, String configured) {
        Template template = STOCK.get(key);
        if (template == null) {
            return configured;
        }
        // Keep existing installs on the same playtime wording without changing saved templates.
        boolean oldBar = BAR_KEY.equals(key) && OLD_BAR.equals(configured);
        return oldBar || template.legacy().equals(configured) ? template.themed() : configured;
    }

    private record Template(String legacy, String themed) {}
}
