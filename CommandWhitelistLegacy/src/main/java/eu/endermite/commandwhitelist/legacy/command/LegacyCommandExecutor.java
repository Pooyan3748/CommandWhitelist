package eu.endermite.commandwhitelist.legacy.command;

import eu.endermite.commandwhitelist.common.CWPermission;
import eu.endermite.commandwhitelist.common.CommandUtil;
import eu.endermite.commandwhitelist.common.ConfigCache;
import eu.endermite.commandwhitelist.common.commands.CWCommand;
import eu.endermite.commandwhitelist.legacy.CommandWhitelistLegacy;
import net.kyori.adventure.platform.bukkit.BukkitAudiences;
import net.kyori.adventure.text.Component;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class LegacyCommandExecutor implements TabExecutor {

    private static final String ADD_USAGE = " add <group> <command>";
    private static final String REMOVE_USAGE = " remove <group> <command>";

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        BukkitAudiences audiences = CommandWhitelistLegacy.getAudiences();
        ConfigCache config = CommandWhitelistLegacy.getConfigCache();

        if (args.length == 0) {
            audiences.sender(sender).sendMessage(CWCommand.helpComponent(label,
                    sender.hasPermission(CWPermission.RELOAD.permission()),
                    sender.hasPermission(CWPermission.ADMIN.permission())));
            return true;
        }
        try {
            CWCommand.CommandType commandType = CWCommand.CommandType.valueOf(args[0].toUpperCase());
            switch (commandType) {
                case RELOAD:
                    if (!sender.hasPermission(CWPermission.RELOAD.permission())) {
                        audiences.sender(sender).sendMessage(CWCommand.miniMessage.deserialize(config.prefix + config.no_permission));
                        return true;
                    }
                    CommandWhitelistLegacy.getPlugin().reloadPluginConfig(sender);
                    return true;
                case ADD:
                    if (!sender.hasPermission(CWPermission.ADMIN.permission())) {
                        audiences.sender(sender).sendMessage(CWCommand.miniMessage.deserialize(config.prefix + config.no_permission));
                        return true;
                    }
                    if (args.length == 3) {
                        if (CWCommand.addToWhitelist(config, args[2], args[1])) {
                            audiences.sender(sender).sendMessage(CWCommand.miniMessage.deserialize(
                                    String.format(config.prefix + config.added_to_whitelist, args[2], args[1])));
                        } else {
                            audiences.sender(sender).sendMessage(CWCommand.miniMessage.deserialize(
                                    String.format(config.prefix + config.group_doesnt_exist, args[1])));
                        }
                    } else {
                        audiences.sender(sender).sendMessage(Component.text("/" + label + ADD_USAGE));
                    }
                    return true;
                case REMOVE:
                    if (!sender.hasPermission(CWPermission.ADMIN.permission())) {
                        audiences.sender(sender).sendMessage(CWCommand.miniMessage.deserialize(config.prefix + config.no_permission));
                        return true;
                    }
                    if (args.length == 3) {
                        if (CWCommand.removeFromWhitelist(config, args[2], args[1])) {
                            audiences.sender(sender).sendMessage(CWCommand.miniMessage.deserialize(
                                    String.format(config.prefix + config.removed_from_whitelist, args[2], args[1])));
                        } else {
                            audiences.sender(sender).sendMessage(CWCommand.miniMessage.deserialize(
                                    String.format(config.prefix + config.group_doesnt_exist, args[1])));
                        }
                    } else {
                        audiences.sender(sender).sendMessage(Component.text("/" + label + REMOVE_USAGE));
                    }
                    return true;
                case DUMP:
                    if (!sender.hasPermission(CWPermission.ADMIN.permission())) {
                        audiences.sender(sender).sendMessage(CWCommand.miniMessage.deserialize(config.prefix + config.no_permission));
                        return true;
                    }
                    audiences.sender(sender).sendMessage(Component.text("Dumping all available commands to a file..."));
                    if (CommandUtil.dumpAllBukkitCommands(CommandWhitelistLegacy.getServerCommands(),
                            new File("plugins/CommandWhitelist/command_dump.yml"))) {
                        audiences.sender(sender).sendMessage(Component.text("Commands dumped to command_dump.yml"));
                    } else {
                        audiences.sender(sender).sendMessage(Component.text("Failed to save the file."));
                    }
                    return true;
                case HELP:
                default:
                    audiences.sender(sender).sendMessage(CWCommand.helpComponent(label,
                            sender.hasPermission(CWPermission.RELOAD.permission()),
                            sender.hasPermission(CWPermission.ADMIN.permission())));
            }
        } catch (IllegalArgumentException e) {
            audiences.sender(sender).sendMessage(CWCommand.helpComponent(label,
                    sender.hasPermission(CWPermission.RELOAD.permission()),
                    sender.hasPermission(CWPermission.ADMIN.permission())));
        }
        return true;
    }

    /**
     * 1.8 sends a null tab completion list when it has nothing to suggest, which Bukkit then hands
     * to the completer. Returning null is treated as "no suggestions" by every supported version.
     */
    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> suggestions = CWCommand.commandSuggestions(
                CommandWhitelistLegacy.getConfigCache(),
                CommandWhitelistLegacy.getServerCommands(),
                args,
                sender.hasPermission(CWPermission.RELOAD.permission()),
                sender.hasPermission(CWPermission.ADMIN.permission()),
                CWCommand.ImplementationType.BUKKIT
        );
        if (suggestions.isEmpty()) return Collections.emptyList();
        return new ArrayList<>(suggestions);
    }
}