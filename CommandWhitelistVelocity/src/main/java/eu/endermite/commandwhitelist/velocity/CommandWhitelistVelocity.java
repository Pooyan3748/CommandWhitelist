package eu.endermite.commandwhitelist.velocity;

import com.google.inject.Inject;
import com.google.inject.Injector;
import com.mojang.brigadier.Command;
import com.velocitypowered.api.command.CommandSource;
import com.velocitypowered.api.event.PostOrder;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.command.CommandExecuteEvent;
import com.velocitypowered.api.event.command.PlayerAvailableCommandsEvent;
import com.velocitypowered.api.event.player.TabCompleteEvent;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.plugin.annotation.DataDirectory;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import eu.endermite.commandwhitelist.common.CWGroup;
import eu.endermite.commandwhitelist.common.CWPermission;
import eu.endermite.commandwhitelist.common.CommandUtil;
import eu.endermite.commandwhitelist.common.ConfigCache;
import eu.endermite.commandwhitelist.common.commands.CWCommand;
import eu.endermite.commandwhitelist.velocity.command.VelocityMainCommand;
import eu.endermite.commandwhitelist.velocity.listener.ServerListVersionListener;
import org.bstats.charts.SimplePie;
import org.bstats.velocity.Metrics;
import org.slf4j.Logger;

import java.nio.file.Path;
import java.util.*;

public class CommandWhitelistVelocity {

    private final ProxyServer server;
    private ConfigCache configCache;
    private final Path folder;
    private final Logger logger;
    private final Metrics.Factory metricsFactory;
    private final Injector injector;
    private Object brandListener;
    private boolean packetEventsAvailable;

    @Inject
    public CommandWhitelistVelocity(
            ProxyServer server,
            Logger logger,
            @DataDirectory final Path folder,
            Metrics.Factory metricsFactory,
            Injector injector
    ) {
        this.server = server;
        this.folder = folder;
        this.logger = logger;
        this.metricsFactory = metricsFactory;
        this.injector = injector;
    }

    private void reloadConfig() {
        if (configCache == null)
            configCache = new ConfigCache(folder.resolve("config.yml").toFile(), false, false, packetEventsAvailable, logger);
        else
            configCache.reloadConfig();
    }

    public int reloadConfig(CommandSource source) {
        server.getScheduler().buildTask(this, () -> {
            reloadConfig();
            source.sendMessage(CWCommand.miniMessage.deserialize(getConfigCache().prefix + getConfigCache().config_reloaded));
        }).schedule();
        return Command.SINGLE_SUCCESS;
    }

    @Subscribe
    public void onProxyInitialization(ProxyInitializeEvent event) {
        packetEventsAvailable = server.getPluginManager().getPlugin("packetevents").isPresent();
        reloadConfig();
        injector.getInstance(VelocityMainCommand.class).register();
        registerBrandListener();
        // the ping is a regular proxy event, it needs no PacketEvents
        server.getEventManager().register(this, new ServerListVersionListener(configCache));
        Metrics metrics = metricsFactory.make(this, 8704);
        metrics.addCustomChart(new SimplePie("proxy", () -> "Velocity"));
    }

    /**
     * Registered once and always kept up to date through ConfigCache, so toggling the feature only
     * needs a config reload. Loaded reflectively so the proxy still starts without PacketEvents.
     */
    private void registerBrandListener() {
        if (!packetEventsAvailable) {
            logger.warn("PacketEvents not found, f3_server_brand is unavailable.");
            return;
        }
        try {
            Class<?> listenerClass = Class.forName("eu.endermite.commandwhitelist.velocity.listener.ServerBrandListener");
            brandListener = listenerClass.getConstructor(ProxyServer.class, ConfigCache.class)
                    .newInstance(server, configCache);
            registerBrandListener(brandListener);
        } catch (ReflectiveOperationException | RuntimeException e) {
            // a brand override must never stop the plugin from loading
            logger.warn("Could not register the f3 server brand listener, f3_server_brand is unavailable.", e);
        }
    }

    private void registerBrandListener(Object listener) throws ReflectiveOperationException {
        Class<?> eventsClass = Class.forName("com.github.retrooper.packetevents.PacketEvents");
        Object api = eventsClass.getMethod("getAPI").invoke(null);
        Object eventManager = api.getClass().getMethod("getEventManager").invoke(api);
        // PacketListener only exists on later PacketEvents releases, PacketListenerCommon is the
        // stable registration type across versions
        Class<?> listenerType = Class.forName("com.github.retrooper.packetevents.event.PacketListenerCommon");
        eventManager.getClass()
                .getMethod("registerListener", listenerType)
                .invoke(eventManager, listener);
    }

    @Subscribe(order = PostOrder.LAST)
    @SuppressWarnings("UnstableApiUsage")
    public void onUserCommandSendEvent(PlayerAvailableCommandsEvent event) {
        Player player = event.getPlayer();
        if (player.hasPermission(CWPermission.BYPASS.permission())) return;
        HashSet<String> allowedCommands = getCommands(player);
        event.getRootNode().getChildren().removeIf((commandNode) ->
                server.getCommandManager().hasCommand(commandNode.getName())
                        && !allowedCommands.contains(commandNode.getName())
        );
    }

    @Subscribe
    public void onUserCommandExecuteEvent(CommandExecuteEvent event) {
        if (!(event.getCommandSource() instanceof Player)) return;
        Player player = (Player) event.getCommandSource();

        if (player.hasPermission(CWPermission.BYPASS.permission())) return;

        // Workaround for velocity executing "/ command" as valid command
        String command = event.getCommand().trim();
        if (command.startsWith("/")) command = command.substring(1);
        String label = CommandUtil.getCommandLabel(command);

        // Only proxy commands are managed here, backend commands belong to the backend server
        if (!server.getCommandManager().hasCommand(label)) return;

        HashSet<String> allowedCommands = getCommands(player);
        if (!allowedCommands.contains(label)) {
            event.setResult(CommandExecuteEvent.CommandResult.forwardToServer());
            return;
        }

        HashSet<String> bannedSubCommands = getSuggestions(player);

        for (String bannedSubCommand : bannedSubCommands) {
            if (command.startsWith(bannedSubCommand)) {
                event.setResult(CommandExecuteEvent.CommandResult.denied());
                player.sendMessage(CWCommand.miniMessage.deserialize(configCache.prefix + configCache.subcommand_denied));
                return;
            }
        }
    }

    /**
     * THIS IS FOR CLIENTS ON 1.12 AND BELOW, NOT GUARANTEED TO WORK, IF IT DOESN'T, PR OF GTFO
     */
    @Subscribe
    public void onUserTabCompleteEvent(TabCompleteEvent event) {
        Player player = event.getPlayer();
        if (player.hasPermission(CWPermission.BYPASS.permission())) return;
        String buffer = event.getPartialMessage();

        if (event.getSuggestions().isEmpty()) return;

        List<String> newSuggestions = CommandUtil.filterSuggestions(
                buffer,
                event.getSuggestions(),
                getSuggestions(player)
        );

        event.getSuggestions().clear();
        event.getSuggestions().addAll(newSuggestions);
    }

    public ConfigCache getConfigCache() {
        return configCache;
    }

    /**
     * @param player Velocity Player
     * @return commands available to the player
     */
    public HashSet<String> getCommands(Player player) {
        HashMap<String, CWGroup> groups = configCache.getGroupList();
        HashSet<String> commandList = new HashSet<>();
        for (Map.Entry<String, CWGroup> s : groups.entrySet()) {
            CWGroup group = s.getValue();
            if (s.getKey().equalsIgnoreCase("default"))
                commandList.addAll(group.getCommands());
            else if (player.hasPermission(group.getPermission()))
                commandList.addAll(group.getCommands());
        }
        return commandList;
    }

    /**
     * @param player Velocity Player
     * @return subcommands unavailable for the player
     */
    public HashSet<String> getSuggestions(Player player) {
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

    public ArrayList<String> getServerCommands() {
        return new ArrayList<>(server.getCommandManager().getAliases());
    }

}
