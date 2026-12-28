<div align="center">

![MWL Connect with discord or rest api](https://cdn.modrinth.com/data/cached_images/1563860c6686d8b94b6f2b9824d53bf471daaf01.png)

[![Modrinth Downloads](https://img.shields.io/modrinth/dt/mwl-connect?logo=modrinth&style=for-the-badge&label=Downloads&color=d004f7)](https://modrinth.com/plugin/mwl-connect)
[![License: MIT](https://img.shields.io/github/license/Knabbiii/mWL-Connect?color=d004f7&label=License&style=for-the-badge&logo=github)](https://opensource.org/licenses/MIT)
[![GitHub release](https://img.shields.io/github/v/release/knabbiii/mwl-connect?style=for-the-badge&label=Release&color=d004f7&logo=github)](https://github.com/Knabbiii/mWL-Connect/releases)

</div>

> **Manage your whitelist straight from Discord or via REST API - no in-game access needed!**

A Minecraft plugin that adds a full-featured Discord bot and a token-secured REST API to [mWL-Updated](https://modrinth.com/plugin/mwl-updated). Players apply through a form, admins decide with a click, and the whitelist nearly takes care of itself.

## Features

- **Whitelist via Discord commands** - `/whitelist user add/remove/check` by player name or UUID, with autocomplete
- **Temporary whitelist** - `addtemp`, `settemp` and `extendtemp` with durations like `2d 4h 30m 10s`
- **Application system** - Modal form with age limit; accept, reject, or reject with a reason, plus a per-user application lock (`/unlock`)
- **Discord ↔ Minecraft linking** - Minecraft and Discord accounts are stored and matched
- **Tempban system** - Banned players get a role with restricted access; expired bans are cleaned up automatically
- **Setup menu in Discord** - `/setup` assigns channels and roles with a few clicks, no config editing needed
- **Feature toggles** - `/features` switches applications and whitelist management on or off individually
- **REST API** - Control the whitelist from external tools, websites or scripts, secured with a bearer token
- **Multilingual** - German and English
- **Player heads in embeds** - Freely configurable avatar service
- **Action logs** - All actions are logged to a Discord channel
- **Lightweight** - Event-driven, minimal performance impact
- **Anonymous metrics** - Optional bStats integration (can be disabled in config)

## Installation

1. Install [mWL-Updated](https://modrinth.com/plugin/mwl-updated) (required dependency)
2. Download the latest `.jar` file from the [releases page](https://github.com/Knabbiii/mWL-Connect/releases)
3. Place it in your server's `plugins` folder
4. Restart your server
5. Configure the plugin in `plugins/mWL-Connect/config/config.yml` (REST API, metrics) and `config/discord.yml` (Discord bot)

## Discord Bot Setup

### 1. Create the bot

1. Open the [Discord Developer Portal](https://discord.com/developers/applications) and click **New Application**
2. Go to **Bot** and click **Reset Token**. Copy the token
3. Under **Privileged Gateway Intents**, enable **Server Members Intent** and **Message Content Intent**
4. Go to **OAuth2 → URL Generator**, select the scopes `bot` and `applications.commands`, and invite the bot to your server with the generated URL

### 2. Configure the plugin

On first start, the plugin creates `plugins/mWL-Connect/config/discord.yml`:

```yaml
enabled: true                     # Enable the Discord bot
token: "YOUR_BOT_TOKEN"           # Bot token from the Developer Portal
guildID: "YOUR_SERVER_ID"         # Discord: right-click your server → Copy Server ID
language: "en"                    # 'de' or 'en'

avatar-service:
  provider: "crafthead"
  url-pattern: "https://crafthead.net/avatar/{identifier}/128"
  size: 128

application:
  enabled: true                   # Enable the application system
  min-age: 18                     # Minimum age to apply
```

Restart the server.

### 3. Set up in Discord

1. Run **`/setup`** and pick the channels (e.g. logs, applications) and the **Tempban role** with a click. Entries that are already set are marked green
2. Use **`/features`** to switch applications and whitelist management on or off
3. **`/info`** shows the current configuration

> All bot commands are locked for regular members by default. Under *Server Settings → Integrations* you can allow them for specific roles.

### Discord Commands

| Command | Description |
|---------|-------------|
| `/setup` | Set channels and roles |
| `/manage` | Management panel |
| `/features` | Toggle features on and off |
| `/info` | Show configuration and whitelist entries |
| `/unlock <user>` | Reset a user's application lock |
| `/whitelist user add` | Add a player (optionally link a Discord user) |
| `/whitelist user remove` | Remove a player |
| `/whitelist user addtemp` | Add a player temporarily |
| `/whitelist user settemp` | Overwrite the expiry time |
| `/whitelist user extendtemp` | Extend the expiry time |
| `/whitelist user check` | Check whitelist status |

## REST API

The REST API starts automatically with the server and is secured with a **bearer token**. It is configured in `plugins/mWL-Connect/config/config.yml`:

```yaml
rest-api:
  enabled: true                   # Enable the REST API
  port: 8150                      # Port the API listens on
  token: "GENERATED_ON_FIRST_START"  # Replaced with a random token on first start
  logging: true                   # Log API actions to the console

metrics:
  enabled: true                   # Send anonymous usage statistics to bStats
```

You'll find the generated token in this file after the first start. Every request must send it in the header, otherwise the API answers with `401`:

```
Authorization: Bearer YOUR_TOKEN
```

### Endpoints

| Method | Path | Description |
|--------|------|-------------|
| `GET` | `/api/whitelist` | All entries |
| `POST` | `/api/whitelist` | Add a player |
| `GET` | `/api/whitelist/{uuid}` | Get a single entry |
| `DELETE` | `/api/whitelist/{uuid}` | Remove a player |
| `GET` | `/api/whitelist/{uuid}/check` | Check whitelist status |
| `POST` | `/api/whitelist/{uuid}/set-temp` | Overwrite an entry's expiry time |
| `POST` | `/api/whitelist/{uuid}/extend-temp` | Extend an entry's expiry time |
| `GET` | `/api/whitelist/status` | Is the whitelist on or off? |
| `POST` | `/api/whitelist/status` | Turn the whitelist on or off |

### Examples

```bash
# Get all entries
curl -H "Authorization: Bearer YOUR_TOKEN" http://localhost:8150/api/whitelist

# Add a player permanently
curl -X POST http://localhost:8150/api/whitelist \
  -H "Authorization: Bearer YOUR_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"uuid": "069a79f4-44e9-4726-a5be-fca90e38aaf5", "name": "Notch"}'

# Add a player for 7 days (duration in milliseconds)
curl -X POST http://localhost:8150/api/whitelist \
  -H "Authorization: Bearer YOUR_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"uuid": "069a79f4-44e9-4726-a5be-fca90e38aaf5", "name": "Notch", "durationMs": 604800000}'

# Extend the expiry time by one day
curl -X POST http://localhost:8150/api/whitelist/069a79f4-44e9-4726-a5be-fca90e38aaf5/extend-temp \
  -H "Authorization: Bearer YOUR_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"durationMs": 86400000}'
```

### Status Codes

| Code | Meaning |
|------|---------|
| `200` / `201` | Success |
| `400` | Invalid UUID |
| `401` | Token missing or wrong |
| `404` | Player not found or not whitelisted |
| `409` | Player is already whitelisted |

> **Security:** The API uses unencrypted HTTP. Do not expose the port directly to the internet. Put a reverse proxy with HTTPS in front of it or restrict access with a firewall.

## Configuration Files

| File | Contents |
|------|----------|
| `config/config.yml` | REST API and metrics |
| `config/discord.yml` | Bot token, server ID, language, avatar service, application system |
| `messages.yml` | All texts. Missing keys are added automatically on startup |

## Building

Requires JDK 17+ and the mWL-Updated jar as a compile-only dependency (not checked into the repo).

1. Place the mWL-Updated jar at `libs/mWL-Updated.jar`
2. Run `./gradlew shadowJar`
3. The finished plugin is at `build/libs/mWL-Connect-<version>.jar`

## Requirements

- **Minecraft:** 1.18.2+ (no upper version limit)
- **Server:** Paper or a fork like Purpur (plain Spigot is not supported)
- **Java:** 17+
- **Dependency:** [mWL-Updated](https://modrinth.com/plugin/mwl-updated)
- **Discord bot:** only needed if you want to use the bot

## Credits

**Developed by:** [Knabbiii](https://github.com/Knabbiii) and pinguDevelopment

**Built on:** [mWL-Updated](https://modrinth.com/plugin/mwl-updated) - the whitelist plugin this addon extends

## License

This project is licensed under the MIT License - see the [LICENSE](LICENSE) file for details.

---

*Made with care for the Minecraft community*
