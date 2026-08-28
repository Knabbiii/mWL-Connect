# mWL WhitelistAPI – Kurzreferenz

## 1. Setup im Addon

**plugin.yml:**
```yaml
depend: [ mWL-Updated ]
```

**API holen:**
```java
WhitelistAPI api = MWhitelist.getAPI();
// oder entkoppelt:
RegisteredServiceProvider<WhitelistAPI> p = Bukkit.getServicesManager().getRegistration(WhitelistAPI.class);
WhitelistAPI api = p != null ? p.getProvider() : null;
```

## 2. Methoden (`me.truec0der.mwhitelist.api.WhitelistAPI`)

| Methode | Rückgabe | Beschreibung |
|---|---|---|
| `addPlayer(UUID uuid, String name)` | `boolean` | Dauerhaft hinzufügen |
| `removePlayer(UUID uuid)` | `boolean` | Entfernen |
| `isWhitelisted(UUID uuid)` | `boolean` | Gelistet & nicht abgelaufen? |
| `addPlayerTemp(UUID uuid, String name, long durationMs)` | `boolean` | Befristet hinzufügen (jetzt + Dauer) |
| `setPlayerTemp(UUID uuid, long durationMs)` | `boolean` | Ablauf überschreiben (nur bestehender Eintrag) |
| `extendPlayerTemp(UUID uuid, long durationMs)` | `boolean` | Ablauf verlängern (nur bestehender Eintrag) |
| `getEntry(UUID uuid)` | `Optional<WhitelistEntry>` | Einzelnen Eintrag holen |
| `getAll()` | `List<WhitelistEntry>` | Alle Einträge |
| `getWhitelistSize()` | `int` | Anzahl Einträge |
| `isWhitelistEnabled()` | `boolean` | Globaler Status |
| `setWhitelistEnabled(boolean)` | `boolean` | Status umschalten |
| `addPlayer(String name)` | `CompletableFuture<Boolean>` | async, löst Name→UUID (Mojang) |
| `removePlayer(String name)` | `CompletableFuture<Boolean>` | async |
| `isWhitelisted(String name)` | `CompletableFuture<Boolean>` | async |

`false` bei den `boolean`-Methoden heißt: Bedingung nicht erfüllt (schon/nicht gelistet) **oder** ein Event wurde abgebrochen (`cancelled`).

## 3. `WhitelistEntry` (DTO)

```java
UUID uuid; String name; long addedAt; long expiresAt; boolean permanent;
```
`expiresAt < 0` bzw. `permanent == true` → dauerhaft.

## 4. Events (`me.truec0der.mwhitelist.api.event`), alle normale Bukkit-Events

| Event | Cancellable | Felder |
|---|---|---|
| `PlayerWhitelistAddEvent` | ✅ | `uuid`, `name`, `isTemp` |
| `PlayerWhitelistRemoveEvent` | ✅ | `uuid`, `name` |
| `PlayerWhitelistExpiredEvent` | ❌ | `uuid`, `name` |
| `WhitelistStatusChangeEvent` | ✅ | `enabled` |

## 5. Minimal-Template

```java
public class MyAddon extends JavaPlugin {
    private WhitelistAPI whitelistApi;

    @Override
    public void onEnable() {
        RegisteredServiceProvider<WhitelistAPI> provider =
                Bukkit.getServicesManager().getRegistration(WhitelistAPI.class);
        if (provider == null) {
            getLogger().severe("mWL API nicht gefunden!");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        whitelistApi = provider.getProvider();

        Bukkit.getPluginManager().registerEvents(new Listener() {
            @EventHandler
            public void onExpired(PlayerWhitelistExpiredEvent e) {
                // z.B. eigenes Logging/Discord-Webhook
            }
        }, this);
    }
}
```

**Wichtig:** Nur `UUID`-basierte Methoden sind synchron/main-thread-sicher; `String`-Varianten laufen async (Mojang-Call) — Bukkit-API-Zugriffe im Callback per `Bukkit.getScheduler().runTask(this, ...)` zurück auf den Hauptthread holen.
