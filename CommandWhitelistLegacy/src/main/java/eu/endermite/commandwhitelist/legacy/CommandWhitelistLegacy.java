package eu.endermite.commandwhitelist.legacy;

import eu.endermite.commandwhitelist.common.CWGroup;
import eu.endermite.commandwhitelist.common.ConfigCache;
import eu.endermite.commandwhitelist.common.commands.CWCommand;
import eu.endermite.commandwhitelist.legacy.command.LegacyCommandExecutor;
import eu.endermite.commandwhitelist.legacy.listeners.LegacyCommandPreProcessListener;
import eu.endermite.commandwhitelist.legacy.listeners.protocollib.PacketCommandPreProcessListener;
import net.kyori.adventure.platform.bukkit.BukkitAudiences;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandMap;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.help.HelpTopic;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * CommandWhitelist for 1.8 - 1.12 servers.
 *
 * <p>This module is compiled against the 1.8.8 API on purpose. Anything that the 1.8 API does not
 * provide (hiding commands before they reach the client, filtering tab completions, action bar
 * styling) is handled through ProtocolLib or adventure, or degrades gracefully.
 */
public class CommandWhitelistLegacy extends JavaPlugin {

    private static CommandWhitelistLegacy plugin;
    private static ConfigCache configCache;
    private static BukkitAudiences audiences;
    private boolean protocolLibAvailable;

    @Override
    public void onEnable() {
        plugin = this;
        audiences = BukkitAudiences.create(this);

        // Without PlayerCommandSendEvent/TabCompleteEvent, ProtocolLib is the only way to reach a
        // 1.8 client's tab completions and stale command list, so it is used whenever available.
        Plugin protocolLib = getServer().getPluginManager().getPlugin("ProtocolLib");
        protocolLibAvailable = protocolLib != null && protocolLib.isEnabled();

        loadConfig(protocolLibAvailable);

        if (protocolLibAvailable) {
            PacketCommandPreProcessListener.register(this);
            getLogger().info("Using ProtocolLib to hide denied commands and tab completions.");
        } else {
            getLogger().warning("ProtocolLib not found. Commands are still blocked, but denied commands");
            getLogger().warning("stay visible to clients in the /help list and tab completion.");
        }

        getServer().getPluginManager().registerEvents(new LegacyCommandPreProcessListener(), this);

        PluginCommand command = getCommand("commandwhitelist");
        if (command != null) {
            LegacyCommandExecutor executor = new LegacyCommandExecutor();
            command.setExecutor(executor);
            command.setTabCompleter(executor);
        }
    }

    private void loadConfig(boolean canDoProtocolLib) {
        File configFile = new File("plugins/CommandWhitelist/config.yml");
        if (configCache == null) {
            configCache = new ConfigCache(configFile, canDoProtocolLib, true, null);
            return;
        }
        configCache.reloadConfig();
    }

    public void reloadPluginConfig(CommandSender sender) {
        CompletableFuture.runAsync(() -> {
            loadConfig(protocolLibAvailable);
            refreshCommands();
            audiences.sender(sender).sendMessage(CWCommand.miniMessage.deserialize(configCache.prefix + configCache.config_reloaded));
        });
    }

    /**
     * Player#updateCommands does not exist on 1.8, so it is looked up at runtime. Servers that have
     * it (1.13+) resend the command list, older ones simply keep their existing one.
     */
    private void refreshCommands() {
        try {
            Method updateCommands = Player.class.getMethod("updateCommands");
            for (Player player : Bukkit.getOnlinePlayers()) {
                updateCommands.invoke(player);
            }
        } catch (ReflectiveOperationException ignored) {
        }
    }

    public static CommandWhitelistLegacy getPlugin() {
        return plugin;
    }

    public static ConfigCache getConfigCache() {
        return configCache;
    }

    public static BukkitAudiences getAudiences() {
        return audiences;
    }

    /**
     * Operators may use anything, the whitelist is meant to restrict regular players.
     *
     * @param player Bukkit Player
     * @return true when the player is an operator
     */
    public static boolean isOp(Player player) {
        return player.isOp();
    }

    /**
     * Whether a label belongs to a command registered by a plugin, which includes every backend
     * plugin command. Used to leave proxied commands alone.
     *
     * @param label command label without the slash
     * @return true when the label is a known plugin command
     */
    public static boolean isPluginCommand(String label) {
        CommandMap commandMap = getCommandMap();
        if (commandMap == null) return false;
        Command command = commandMap.getCommand(label);
        return command instanceof PluginCommand;
    }

    /**
     * 1.8 has no Bukkit#getCommandMap, so the map is taken from the server instance reflectively.
     *
     * @return the command map, or null when it cannot be reached
     */
    private static CommandMap getCommandMap() {
        try {
            Object server = Bukkit.getServer();
            if (server == null) return null;
            Object commandMap = server.getClass().getMethod("getCommandMap").invoke(server);
            return commandMap instanceof CommandMap ? (CommandMap) commandMap : null;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /**
     * @param player Bukkit Player
     * @return commands available to the player
     */
    public static HashSet<String> getCommands(Player player) {
        HashSet<String> commandList = new HashSet<>();
        HashMap<String, CWGroup> groups = configCache.getGroupList();
        for (Map.Entry<String, CWGroup> s : groups.entrySet()) {
            if (s.getKey().equalsIgnoreCase("default"))
                commandList.addAll(s.getValue().getCommands());
            else if (player.hasPermission(s.getValue().getPermission()))
                commandList.addAll(s.getValue().getCommands());
        }
        return commandList;
    }

    /**
     * @param player Bukkit Player
     * @return subcommands unavailable for the player
     */
    public static HashSet<String> getSuggestions(Player player) {
        HashSet<String> suggestionList = new HashSet<>();
        HashMap<String, CWGroup> groups = configCache.getGroupList();
        for (Map.Entry<String, CWGroup> s : groups.entrySet()) {
            if (s.getKey().equalsIgnoreCase("default"))
                suggestionList.addAll(s.getValue().getSubCommands());
            if (!player.hasPermission(s.getValue().getPermission())) continue;
            suggestionList.addAll(s.getValue().getSubCommands());
        }
        return suggestionList;
    }

    /**
     * @return Command denied message. Will use custom if command exists in any group.
     */
    public static String getCommandDeniedMessage(String command) {
        String commandDeniedMessage = configCache.command_denied;
        HashMap<String, CWGroup> groups = configCache.getGroupList();
        for (CWGroup group : groups.values()) {
            if (group.getCommands().contains(command)) {
                if (group.getCommandDeniedMessage() == null || group.getCommandDeniedMessage().isEmpty()) continue;
                commandDeniedMessage = group.getCommandDeniedMessage();
                break; // get first message we find
            }
        }
        return commandDeniedMessage;
    }

    /**
     * 1.8 has no Bukkit#getCommandMap, so the map is reached through the known commands of the
     * server's help topics instead. Commands from the "dump" subcommand are only a convenience, so
     * the help topic list is a good enough source here.
     */
    public static ArrayList<String> getServerCommands() {
        HashSet<String> commands = new HashSet<>();
        for (HelpTopic topic : Bukkit.getHelpMap().getHelpTopics()) {
            String cmd = topic.getName();
            if (cmd.isEmpty() || Character.isUpperCase(cmd.charAt(0))) continue;
            commands.add(cmd);
        }
        return new ArrayList<>(commands);
    }
}