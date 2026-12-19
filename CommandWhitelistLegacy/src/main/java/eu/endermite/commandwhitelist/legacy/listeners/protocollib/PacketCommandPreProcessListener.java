package eu.endermite.commandwhitelist.legacy.listeners.protocollib;

import com.comphenix.protocol.PacketType;
import com.comphenix.protocol.ProtocolLibrary;
import com.comphenix.protocol.ProtocolManager;
import com.comphenix.protocol.events.ListenerPriority;
import com.comphenix.protocol.events.PacketAdapter;
import com.comphenix.protocol.events.PacketContainer;
import com.comphenix.protocol.events.PacketEvent;
import eu.endermite.commandwhitelist.common.CWPermission;
import eu.endermite.commandwhitelist.common.CommandUtil;
import eu.endermite.commandwhitelist.common.ConfigCache;
import eu.endermite.commandwhitelist.common.commands.CWCommand;
import eu.endermite.commandwhitelist.legacy.CommandWhitelistLegacy;
import net.kyori.adventure.platform.bukkit.BukkitAudiences;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.HashSet;

/**
 * ProtocolLib based filtering for 1.8 servers, where neither PlayerCommandSendEvent nor
 * TabCompleteEvent exist.
 *
 * <p>Every packet layout is read defensively: 1.8 - 1.12 moved these fields around between
 * versions and ProtocolLib exposes them through different modifiers.
 */
public class PacketCommandPreProcessListener {

    public static void register(Plugin plugin) {
        ProtocolManager protocolManager = ProtocolLibrary.getProtocolManager();
        commandExecListener(protocolManager, plugin);
        tabCompleteListener(protocolManager, plugin);
        commandListListener(protocolManager, plugin);
    }

    private static void commandExecListener(ProtocolManager protocolManager, Plugin plugin) {
        protocolManager.addPacketListener(new PacketAdapter(plugin, ListenerPriority.HIGHEST, PacketType.Play.Client.CHAT) {
            @Override
            public void onPacketReceiving(PacketEvent event) {
                PacketContainer packet = event.getPacket();
                String string = packet.getStrings().read(0);
                if (string == null || !string.startsWith("/")) return;
                Player player = event.getPlayer();
                if (CommandWhitelistLegacy.isOp(player)) return;
                if (player.hasPermission(CWPermission.BYPASS.permission())) return;
                ConfigCache config = CommandWhitelistLegacy.getConfigCache();
                String caseSensitiveLabel = CommandUtil.getCommandLabel(string);
                String label = caseSensitiveLabel.toLowerCase();
                // Proxy commands are the proxy's business, only backend plugin commands are managed here
                if (!CommandWhitelistLegacy.isPluginCommand(label)) return;
                packet.getStrings().write(0, string.replaceFirst(caseSensitiveLabel, label));

                HashSet<String> commands = CommandWhitelistLegacy.getCommands(player);
                BukkitAudiences audiences = CommandWhitelistLegacy.getAudiences();
                if (!commands.contains(label)) {
                    event.setCancelled(true);
                    audiences.player(player).sendMessage(CWCommand.getParsedErrorMessage(
                            string.substring(1),
                            config.prefix + CommandWhitelistLegacy.getCommandDeniedMessage(label)
                    ));
                    return;
                }
                HashSet<String> bannedSubCommands = CommandWhitelistLegacy.getSuggestions(player);
                String commandWithoutSlash = string.toLowerCase().substring(1);
                for (String bannedSubCommand : bannedSubCommands) {
                    if (commandWithoutSlash.startsWith(bannedSubCommand)) {
                        event.setCancelled(true);
                        audiences.player(player).sendMessage(CWCommand.miniMessage.deserialize(config.prefix + config.subcommand_denied));
                        return;
                    }
                }
            }
        });
    }

    private static void tabCompleteListener(ProtocolManager protocolManager, Plugin plugin) {
        protocolManager.addPacketListener(new PacketAdapter(plugin, ListenerPriority.HIGHEST, PacketType.Play.Client.TAB_COMPLETE) {
            @Override
            public void onPacketReceiving(PacketEvent event) {
                Player player = event.getPlayer();
                if (CommandWhitelistLegacy.isOp(player)) return;
                if (player.hasPermission(CWPermission.BYPASS.permission())) return;
                String buffer;
                try {
                    buffer = event.getPacket().getStrings().read(0);
                } catch (Exception e) {
                    // 1.13+ moved the text out of a plain string modifier
                    try {
                        buffer = event.getPacket().getModifier().read(0).toString();
                    } catch (Exception ignored) {
                        return;
                    }
                }
                if (buffer == null || !buffer.startsWith("/")) return;

                HashSet<String> commands = CommandWhitelistLegacy.getCommands(player);
                int space = buffer.indexOf(' ');
                String label = (space < 0 ? buffer.substring(1) : buffer.substring(1, space)).toLowerCase();
                if (!commands.contains(label)) {
                    CommandWhitelistLegacy.getConfigCache().debug(
                            "Actively prevented " + player.getName() + "'s tab completion (sus packet)");
                    event.setCancelled(true);
                }
            }
        });
    }

    /**
     * Strips commands the player cannot use out of the command list packet. On 1.8 - 1.12 this is
     * what populates the client's command list and, in turn, the root tab completion suggestions.
     */
    private static void commandListListener(ProtocolManager protocolManager, Plugin plugin) {
        protocolManager.addPacketListener(new PacketAdapter(plugin, ListenerPriority.HIGHEST, PacketType.Play.Server.COMMANDS) {
            @Override
            public void onPacketSending(PacketEvent event) {
                if (event.getPacketType() != PacketType.Play.Server.COMMANDS) return;
                Player player = event.getPlayer();
                if (CommandWhitelistLegacy.isOp(player)) return;
                if (player.hasPermission(CWPermission.BYPASS.permission())) return;
                PacketContainer packet = event.getPacket();
                HashSet<String> allowed = CommandWhitelistLegacy.getCommands(player);
                try {
                    // 1.13+ ships a list of command nodes, 1.8 - 1.12 a String[] of command names
                    String[] commands = packet.getSpecificModifier(String[].class).readSafely(0);
                    if (commands == null) return;
                    java.util.List<String> filtered = new java.util.ArrayList<>();
                    for (String command : commands) {
                        if (command == null) continue;
                        String name = command.startsWith("/") ? command.substring(1) : command;
                        if (allowed.contains(name.toLowerCase())) filtered.add(command);
                    }
                    packet.getSpecificModifier(String[].class).writeSafely(0, filtered.toArray(new String[0]));
                } catch (Exception e) {
                    // command list packets are not available in every version this module supports
                }
            }
        });
    }
}