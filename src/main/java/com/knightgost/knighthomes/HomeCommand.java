package com.knightgost.knighthomes;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public class HomeCommand implements CommandExecutor {
    public static Map<UUID, Integer> deletingHomeSlot = new HashMap<>();
    private final HomeGUI gui;
    private final JavaPlugin plugin;

    public HomeCommand(JavaPlugin plugin) {
        this.plugin = plugin;
        this.gui = new HomeGUI(plugin);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        // /home - must be player
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Only players can use this command.");
            return true;
        }

        // /home reload
        if (args.length > 0 && args[0].equalsIgnoreCase("reload")) {
            if (!sender.hasPermission("home.reload")) {
                sender.sendMessage("§cYou don't have permission to reload the config.");
                return true;
            }
            plugin.reloadConfig();
            sender.sendMessage("§aKnightHomes configuration reloaded successfully.");
            return true;
        }

        // /home share <home-number> <player>
        if (args.length > 0 && args[0].equalsIgnoreCase("share")) {

            if (args.length != 3) {
                player.sendMessage("§cUsage: /home share <home-number> <player>");
                return true;
            }

            int homeNumber;

            try {
                homeNumber = Integer.parseInt(args[1]);
            } catch (NumberFormatException e) {
                player.sendMessage("§cHome number must be between 1 and 5.");
                return true;
            }

            if (homeNumber < 1 || homeNumber > 5) {
                player.sendMessage("§cHome number must be between 1 and 5.");
                return true;
            }

            // Convert displayed home number to internal slot (0-4)
            int homeSlot = homeNumber - 1;

            // Check whether this home actually exists
            if (HomeManager.loadHome(player.getUniqueId(), homeSlot) == null) {
                player.sendMessage("§cYou don't have a home in that slot.");
                return true;
            }

            // Find the recipient
            OfflinePlayer target = Bukkit.getOfflinePlayer(args[2]);

            if (!target.isOnline() && !target.hasPlayedBefore()) {
                player.sendMessage("§cCan't find player with that name.");
                return true;
            }

            if (target.getUniqueId().equals(player.getUniqueId())) {
                player.sendMessage("§cYou cannot share a home with yourself.");
                return true;
            }

            // Add the sharing permission
            SharedHomeManager manager = KnightHomes.getInstance().getSharedHomeManager();

            boolean success = manager.addShare(
                    player.getUniqueId(),
                    homeSlot,
                    target.getUniqueId());

            if (success) {
                player.sendMessage("§aSuccessfully shared Home " + homeNumber
                        + " with §e" + target.getName() + "§a.");

                if (target.isOnline()) {
                    target.getPlayer().sendMessage("§a" + player.getName()
                            + " shared Home " + homeNumber + " with you!");
                }

            } else {

                // Check whether this exact home is already shared
                boolean alreadyShared = manager.getSharedHomes(target.getUniqueId())
                        .stream()
                        .anyMatch(sharedHome -> sharedHome.ownerUUID().equals(player.getUniqueId())
                                && sharedHome.homeSlot() == homeSlot);

                if (alreadyShared) {
                    player.sendMessage("§cThis home is already shared with that player.");

                } else if (manager.getSharedHomeCount(target.getUniqueId()) >= 5) {
                    player.sendMessage("§cThat player already has the maximum of 5 shared homes.");

                } else {
                    player.sendMessage("§cCould not share this home.");
                }
            }

            return true;
        }

        // /home unshare <home-number> <player>
        if (args.length > 0 && args[0].equalsIgnoreCase("unshare")) {

            if (args.length != 3) {
                player.sendMessage("§cUsage: /home unshare <home-number> <player>");
                return true;
            }

            int homeNumber;

            try {
                homeNumber = Integer.parseInt(args[1]);
            } catch (NumberFormatException e) {
                player.sendMessage("§cHome number must be between 1 and 5.");
                return true;
            }

            if (homeNumber < 1 || homeNumber > 5) {
                player.sendMessage("§cHome number must be between 1 and 5.");
                return true;
            }

            int homeSlot = homeNumber - 1;

            // Check whether this home exists
            if (HomeManager.loadHome(player.getUniqueId(), homeSlot) == null) {
                player.sendMessage("§cYou don't have a home in that slot.");
                return true;
            }

            // Find the recipient
            OfflinePlayer target = Bukkit.getOfflinePlayer(args[2]);

            if (!target.isOnline() && !target.hasPlayedBefore()) {
                player.sendMessage("§cCan't find player with that name.");
                return true;
            }

            SharedHomeManager manager = KnightHomes.getInstance().getSharedHomeManager();

            boolean success = manager.removeShare(
                    player.getUniqueId(),
                    homeSlot,
                    target.getUniqueId());

            if (success) {
                player.sendMessage("§aSuccessfully revoked Home " + homeNumber
                        + " access from §e" + target.getName() + "§a.");

                if (target.isOnline()) {
                    target.getPlayer().sendMessage("§c" + player.getName()
                            + " revoked your access to Home " + homeNumber + ".");
                }
            } else {
                player.sendMessage("§cThat home isn't shared with this player.");
            }

            return true;
        }

        // Open home GUI
        gui.openHomeGui(player);
        return true;
    }
}