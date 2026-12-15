Command  Whitelist is a plugin that allows you to control 
precisely what commands players can see and use.

[![CodeFactor Grade](https://img.shields.io/codefactor/grade/github/youhavetrouble/commandwhitelist?style=flat-square)](https://www.codefactor.io/repository/github/youhavetrouble/commandwhitelist)
[![GitHub all releases](https://img.shields.io/github/downloads/youhavetrouble/commandwhitelist/total?style=flat-square&label=direct%20release%20downloads)](https://github.com/YouHaveTrouble/CommandWhitelist/releases)
[![Discord](https://img.shields.io/discord/821565102108573706?style=flat-square&color=%237289da&label=Discord)](https://discord.gg/j8KK5dGBps)
[![Spiget Rating](https://img.shields.io/spiget/rating/81326?label=Spigot%20rating&style=flat-square)](https://www.spigotmc.org/resources/81326/)

![bStats Servers](https://img.shields.io/bstats/servers/8705?label=Bukkit%20servers%20using%20CW&style=flat-square)
![bStats Servers](https://img.shields.io/bstats/servers/8704?label=Proxy%20servers%20using%20CW&style=flat-square)

<h3>Plugin Features</h3>
<ul>
<li>Lock selected commands behind permission
<li>Overwrite default "no such command" message with your branding
<li>Play configurable sounds when a command is denied</li>
<li>Block tab completion</li>
<li>Block command execution</li>
<li>Block completion and execution of specified subcommands</li>
<li>Set a custom F3 debug screen server brand on Velocity (requires PacketEvents)</li>
<li>Set a custom server list version text on Velocity</li>
</ul>

<b>Compatible versions</b>: 1.8+

<b>Compatible software</b>:
- Bukkit-based servers (Spigot, Paper, Airplane, Purpur, etc)
- Waterfall (NOT Bungeecord!)
- Velocity

<b>Which jar to install</b>:
- `CommandWhitelist-Bukkit` - 1.13+ Bukkit-based servers
- `CommandWhitelist-Legacy` - 1.8 - 1.12 Bukkit-based servers. Install ProtocolLib for it to also hide denied commands and tab completions; without it commands are still blocked, but they stay visible in `/help` and tab completion.
- `CommandWhitelist-Waterfall` - Waterfall proxies
- `CommandWhitelist-Velocity` - Velocity proxies

All features work on 1.8 except hiding denied commands from the client's command list and tab completion,
which needs ProtocolLib on those old versions.

<b>F3 server brand (Velocity only)</b>: install <a href="https://www.spigotmc.org/resources/packetevents-api.80279/">PacketEvents</a>
and configure `f3_server_brand` in `config.yml`:

```yaml
f3_server_brand:
  enabled: true
  # %server% is replaced with the name of the server the player is on
  brand: '&3My &7Server'
```

Colors accept `&` codes and `#RRGGBB` hex.

<b>Server list version (Velocity only)</b>: replaces the text shown when hovering the ping of the
server in the multiplayer list, which is normally something like `Velocity 1.7.2-26.3`.

```yaml
server_list_version:
  enabled: true
  version: 'My Server 1.8 - 26.3'
  # -1 keeps the proxy protocol, which is what tells clients they can join.
  # Set it only if you know the number the clients should see (769 is 1.21.4).
  protocol: -1
```

[Download latest release](https://github.com/YouHaveTrouble/CommandWhitelist/releases/latest)

Having some issues? Make sure to check out <a href="https://github.com/YouHaveTrouble/CommandWhitelist/wiki">Plugin Wiki</a>.

Found a bug or you think plugin is missing an important feature? <a href="https://github.com/YouHaveTrouble/CommandWhitelist/issues">Create an issue</a>.
