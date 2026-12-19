package eu.endermite.commandwhitelist.legacy.listeners;

import eu.endermite.commandwhitelist.common.CWPermission;
import eu.endermite.commandwhitelist.common.CommandUtil;
import eu.endermite.commandwhitelist.common.ConfigCache;
import eu.endermite.commandwhitelist.common.commands.CWCommand;
import eu.endermite.commandwhitelist.legacy.CommandWhitelistLegacy;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.platform.bukkit.BukkitAudiences;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;

import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.Locale;

public class LegacyCommandPreProcessListener implements Listener {

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerCommandPreprocess(PlayerCommandPreprocessEvent event) {
        Player player = event.getPlayer();
        // Operators are never restricted
        if (CommandWhitelistLegacy.isOp(player)) return;
        if (player.hasPermission(CWPermission.BYPASS.permission())) return;
        String caseSensitiveLabel = CommandUtil.getCommandLabel(event.getMessage());
        String label = caseSensitiveLabel.toLowerCase();
        String messageWithoutSlash = event.getMessage().startsWith("/") ? event.getMessage().substring(1) : event.getMessage();

        // Proxy commands are the proxy's business, only backend plugin commands are managed here
        if (!CommandWhitelistLegacy.isPluginCommand(label)) return;

        BukkitAudiences audiences = CommandWhitelistLegacy.getAudiences();
        ConfigCache config = CommandWhitelistLegacy.getConfigCache();

        HashSet<String> commands = CommandWhitelistLegacy.getCommands(player);
        if (!commands.contains(label)) {
            event.setCancelled(true);
            Component message = CWCommand.getParsedErrorMessage(
                    messageWithoutSlash,
                    config.prefix + CommandWhitelistLegacy.getCommandDeniedMessage(label)
            );
            switch (config.messageType) {
                case CHAT:
                    audiences.player(player).sendMessage(message);
                    break;
                case ACTIONBAR:
                    audiences.player(player).sendActionBar(message);
                    break;
                case CHAT_AND_ACTIONBAR:
                    audiences.player(player).sendMessage(message);
                    audiences.player(player).sendActionBar(message);
                    break;
            }
            playDeniedSound(player, config);
            return;
        }

        HashSet<String> bannedSubCommands = CommandWhitelistLegacy.getSuggestions(player);
        for (String bannedSubCommand : bannedSubCommands) {
            if (messageWithoutSlash.startsWith(bannedSubCommand)) {
                event.setCancelled(true);
                audiences.player(player).sendMessage(CWCommand.miniMessage.deserialize(config.prefix + config.subcommand_denied));
                return;
            }
        }
    }

    private void playDeniedSound(Player player, ConfigCache config) {
        if (!config.command_denied_sound_enabled) return;
        BukkitAudiences audiences = CommandWhitelistLegacy.getAudiences();
        try {
            Key sound = Key.key(config.command_denied_sound_key);
            audiences.player(player).playSound(Sound.sound(
                    sound,
                    Sound.Source.UI,
                    config.command_denied_sound_volume,
                    config.command_denied_sound_pitch
            ));
        } catch (Exception e) {
            playBukkitSound(player, config);
        }
    }

    /**
     * adventure sends sound packets through the version specific server internals, which 1.8 does
     * not expose in the shape it probes for. The Bukkit API can play the same sound key there, so
     * it is used as a fallback instead of dropping the sound feature on 1.8.
     */
    private void playBukkitSound(Player player, ConfigCache config) {
        try {
            Method getSound = org.bukkit.Sound.class.getMethod("valueOf", String.class);
            Object sound = getSound.invoke(null, config.command_denied_sound_key
                    .replace('.', '_')
                    .replace(':', '_')
                    .toUpperCase(Locale.ENGLISH));
            player.playSound(player.getLocation(), (org.bukkit.Sound) sound,
                    config.command_denied_sound_volume, config.command_denied_sound_pitch);
        } catch (Exception e) {
            config.warn("Invalid sound. unable to play sound!");
        }
    }
}