package org.enthusia.teleport.command;

import net.kyori.adventure.text.event.ClickEvent;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.enthusia.teleport.EnthusiaTeleportPlugin;
import org.enthusia.teleport.teleport.TeleportManager;
import org.enthusia.teleport.util.Messages;

import java.util.Map;

import static org.enthusia.teleport.command.CommandStrings.ignoresEqualCase;

public class TpoCommand implements CommandExecutor {

    private final EnthusiaTeleportPlugin plugin;

    public TpoCommand(EnthusiaTeleportPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        Messages msg = plugin.getMessages();

        if (!(sender instanceof Player player)) {
            msg.send(sender, "generic.no-console");
            return true;
        }

        if (args.length < 1) {
            msg.send(player, "tpo.usage");
            return true;
        }

        String targetName = args[0];
        boolean force = args.length >= 2 && ignoresEqualCase(args[1], "force");
        OfflinePlayer target = Bukkit.getOfflinePlayer(targetName);

        if (target.isOnline()) {
            msg.send(player, "tpo.target-online", Map.of("target", target.getName()));
            return true;
        }

        if (!target.hasPlayedBefore()) {
            msg.send(player, "tpo.player-not-found", Map.of("target", targetName));
            return true;
        }

        Location destination = plugin.getLastLocationManager().getLastLocation(target);
        if (destination == null || destination.getWorld() == null) {
            if (!force) {
                msg.sendClickable(player, "tpo.unknown-location-warning",
                        "&cNo logout location for &e{target}&c. &e[Teleport to spawn]",
                        Map.of("target", target.getName() == null ? targetName : target.getName()),
                        ClickEvent.runCommand("/tpo " + targetName + " force"));
                return true;
            }

            destination = plugin.getSpawnManager().getSpawnLocation();
            if (destination == null || destination.getWorld() == null) {
                msg.send(player, "tpo.no-spawn");
                return true;
            }
        }

        plugin.getTeleportManager().startTeleport(
                player,
                destination,
                true,
                null,
                "teleport.warmup-start",
                null,
                TeleportManager.TeleportFlags.instant()
        );
        msg.send(player, "tpo.success", Map.of(
                "target", target.getName() == null ? targetName : target.getName(),
                "world", destination.getWorld().getName()
        ));
        return true;
    }
}
