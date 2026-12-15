package eu.endermite.commandwhitelist.velocity.listener;

import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.player.User;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPluginMessage;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.ServerConnection;
import eu.endermite.commandwhitelist.common.ConfigCache;

import java.nio.charset.StandardCharsets;
import java.util.Optional;

/**
 * Replaces the server brand shown in the top left of the F3 debug screen.
 *
 * <p>The client only ever sees the brand it is sent, so the forwarded brand plugin message is
 * rewritten on its way out. Mirrors what Pl-Hide does with the same config values.
 */
public class ServerBrandListener extends PacketListenerAbstract {

    private static final String CHANNEL_MODERN = "minecraft:brand";
    private static final String CHANNEL_LEGACY = "MC|Brand";

    private final ProxyServer server;
    private final ConfigCache config;

    public ServerBrandListener(ProxyServer server, ConfigCache config) {
        super(PacketListenerPriority.HIGH);
        this.server = server;
        this.config = config;
    }

    @Override
    public void onPacketSend(PacketSendEvent event) {
        if (!config.f3_server_brand_enabled) return;
        if (event.getPacketType() != PacketType.Play.Server.PLUGIN_MESSAGE) return;

        WrapperPlayServerPluginMessage packet = new WrapperPlayServerPluginMessage(event);
        String channel;
        try {
            channel = packet.getChannelName();
        } catch (Exception e) {
            // unreadable plugin message, leave it untouched
            return;
        }
        if (channel == null) return;
        // 1.12 and older use MC|Brand, everything newer minecraft:brand
        if (!channel.equals(CHANNEL_MODERN) && !channel.equals(CHANNEL_LEGACY)) return;

        User user = event.getUser();
        if (user == null) {
            event.setCancelled(true);
            return;
        }

        try {
            packet.setData(buildBrandData(user));
            event.markForReEncode(true);
        } catch (Exception e) {
            // the payload could not be rewritten, sending the original brand is better than failing
        }
    }

    private byte[] buildBrandData(User user) {
        String brand = config.f3_server_brand;
        if (user.getUUID() != null) {
            Optional<Player> player = server.getPlayer(user.getUUID());
            if (player.isPresent()) {
                String serverName = player.get().getCurrentServer()
                        .map(ServerConnection::getServerInfo)
                        .map(info -> info.getName())
                        .orElse("unknown");
                brand = brand.replace("%server%", serverName);
            }
        }
        return encodeString(translateColors(brand));
    }

    /**
     * Applies legacy color codes: &amp; codes, section sign codes and #RRGGBB hex. This is the same
     * color handling the config values use where this feature comes from. Components are not usable
     * here, the brand is a plain string on the wire.
     */
    static String translateColors(String input) {
        StringBuilder out = new StringBuilder(input.length());
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if (c == '&' && i + 1 < input.length()) {
                char next = input.charAt(i + 1);
                if (next == '#') {
                    String hex = readHex(input, i);
                    if (hex != null) {
                        out.append('§').append('x');
                        for (char digit : hex.toLowerCase(java.util.Locale.ROOT).toCharArray()) {
                            out.append('§').append(digit);
                        }
                        i += 7;
                        continue;
                    }
                } else if ("0123456789AaBbCcDdEeFfKkLlMmNnOoRrXx".indexOf(next) > -1) {
                    out.append('§').append(Character.toLowerCase(next));
                    i++;
                    continue;
                }
            }
            out.append(c);
        }
        return out.toString();
    }

    /**
     * @return the 6 hex digits of an &#38;#RRGGBB sequence starting at the given index, or null
     */
    private static String readHex(String input, int ampIndex) {
        int start = ampIndex + 2;
        if (start + 6 > input.length()) return null;
        String hex = input.substring(start, start + 6);
        for (char digit : hex.toCharArray()) {
            if (Character.digit(digit, 16) == -1) return null;
        }
        return hex;
    }

    /**
     * Writes the string the way the protocol expects it: a VarInt length followed by UTF-8 bytes.
     * This is what the client reads back out of the brand payload.
     */
    static byte[] encodeString(String value) {
        byte[] utf = value.getBytes(StandardCharsets.UTF_8);
        byte[] out = new byte[varIntSize(utf.length) + utf.length];
        int index = writeVarInt(out, 0, utf.length);
        System.arraycopy(utf, 0, out, index, utf.length);
        return out;
    }

    private static int varIntSize(int value) {
        int size = 1;
        while ((value & ~0x7F) != 0) {
            value >>>= 7;
            size++;
        }
        return size;
    }

    private static int writeVarInt(byte[] out, int index, int value) {
        while ((value & ~0x7F) != 0) {
            out[index++] = (byte) ((value & 0x7F) | 0x80);
            value >>>= 7;
        }
        out[index++] = (byte) value;
        return index;
    }
}