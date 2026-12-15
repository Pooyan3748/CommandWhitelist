package eu.endermite.commandwhitelist.velocity.listener;

import com.velocitypowered.api.event.PostOrder;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.proxy.ProxyPingEvent;
import com.velocitypowered.api.proxy.server.ServerPing;
import eu.endermite.commandwhitelist.common.ConfigCache;

/**
 * Replaces the version text shown when hovering a server's ping in the server list, for example
 * "Velocity 1.7.2-26.3".
 *
 * <p>Only the display name is changed by default. The protocol number tells the client whether it
 * can play, so it keeps the proxy's own value unless the config asks for a specific one.
 */
public class ServerListVersionListener {

    private final ConfigCache config;

    public ServerListVersionListener(ConfigCache config) {
        this.config = config;
    }

    @Subscribe(order = PostOrder.LATE)
    public void onProxyPing(ProxyPingEvent event) {
        if (!config.server_list_version_enabled) return;
        if (config.server_list_version.isEmpty() && config.server_list_protocol < 0) return;

        ServerPing ping = event.getPing();
        ServerPing.Version current = ping.getVersion();
        String name = config.server_list_version.isEmpty() ? current.getName() : config.server_list_version;
        int protocol = config.server_list_protocol >= 0 ? config.server_list_protocol : current.getProtocol();

        event.setPing(ping.asBuilder()
                .version(new ServerPing.Version(protocol, name))
                .build());
    }
}