package de.knabbiii.mwlconnect.utils;

import de.knabbiii.mwlconnect.MWLConnect;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.Locale;
import java.util.UUID;

public final class AvatarUtil {

    public static final String DEFAULT_URL_PATTERN = "https://crafthead.net/avatar/{identifier}/{size}";
    public static final int DEFAULT_SIZE = 128;
    public static final String FALLBACK_IDENTIFIER = "MHF_Steve";

    private AvatarUtil() {
    }

    public static String getAvatarUrl(UUID uuid) {
        return getAvatarUrl(null, uuid);
    }

    public static String getAvatarUrl(String usernameOrUuid) {
        if (usernameOrUuid == null || usernameOrUuid.isBlank()) {
            return getAvatarUrl(null, (UUID) null);
        }
        UUID uuid = parseUuid(usernameOrUuid);
        if (uuid != null) {
            return getAvatarUrl(null, uuid);
        }
        return getAvatarUrl(usernameOrUuid, (UUID) null);
    }

    public static String getAvatarUrl(String username, String uuidString) {
        UUID uuid = parseUuid(uuidString);
        return getAvatarUrl(username, uuid);
    }

    public static String getAvatarUrl(String username, UUID uuid) {
        String pattern = getConfiguredPattern();
        int size = getConfiguredSize();
        return formatUrl(pattern, username, uuid, size);
    }

    public static String formatUrl(String pattern, String username, UUID uuid, int size) {
        if (pattern == null || pattern.isBlank()) {
            pattern = DEFAULT_URL_PATTERN;
        }
        if (size <= 0) {
            size = DEFAULT_SIZE;
        }

        String uuidStr = uuid != null ? uuid.toString() : null;
        String trimmedUuid = uuid != null ? uuid.toString().replace("-", "") : null;
        String name = (username != null && !username.isBlank()) ? username.trim() : null;

        if (uuid == null && name != null) {
            UUID parsed = parseUuid(name);
            if (parsed != null) {
                uuid = parsed;
                uuidStr = uuid.toString();
                trimmedUuid = uuid.toString().replace("-", "");
            }
        }

        String identifier;
        if (uuidStr != null) {
            identifier = uuidStr;
        } else if (name != null) {
            identifier = name;
        } else {
            identifier = FALLBACK_IDENTIFIER;
        }

        String effectiveName = name != null ? name : (uuidStr != null ? uuidStr : FALLBACK_IDENTIFIER);
        String effectiveUuid = uuidStr != null ? uuidStr : (name != null ? name : FALLBACK_IDENTIFIER);
        String effectiveTrimmedUuid = trimmedUuid != null ? trimmedUuid : (name != null ? name : FALLBACK_IDENTIFIER);

        return pattern
                .replace("{identifier}", identifier)
                .replace("{name}", effectiveName)
                .replace("{username}", effectiveName)
                .replace("{uuid}", effectiveUuid)
                .replace("{trimmed_uuid}", effectiveTrimmedUuid)
                .replace("{size}", String.valueOf(size));
    }

    public static String getConfiguredPattern() {
        FileConfiguration config = getDiscordConfig();
        if (config != null) {
            String pattern = config.getString("avatar-service.url-pattern");
            if (pattern != null && !pattern.isBlank()) {
                return pattern.trim();
            }

            String provider = config.getString("avatar-service.provider", "crafthead");
            if (provider != null) {
                return getPatternForProvider(provider);
            }
        }
        return DEFAULT_URL_PATTERN;
    }

    public static int getConfiguredSize() {
        FileConfiguration config = getDiscordConfig();
        if (config != null) {
            int size = config.getInt("avatar-service.size", DEFAULT_SIZE);
            if (size > 0) {
                return size;
            }
        }
        return DEFAULT_SIZE;
    }

    public static String getPatternForProvider(String provider) {
        if (provider == null) {
            return DEFAULT_URL_PATTERN;
        }
        return switch (provider.trim().toLowerCase(Locale.ROOT)) {
            case "crafthead" -> "https://crafthead.net/avatar/{identifier}/{size}";
            case "crafatar" -> "https://crafatar.com/avatars/{identifier}?size={size}&overlay";
            case "minotar" -> "https://minotar.net/helm/{identifier}/{size}.png";
            case "mc-heads", "mcheads", "mc-head" -> "https://mc-heads.net/avatar/{identifier}/{size}";
            default -> DEFAULT_URL_PATTERN;
        };
    }

    public static UUID parseUuid(String input) {
        if (input == null || input.isBlank()) {
            return null;
        }
        String clean = input.trim();
        if (clean.length() == 36) {
            try {
                return UUID.fromString(clean);
            } catch (IllegalArgumentException ignored) {
            }
        } else if (clean.length() == 32) {
            try {
                String formatted = clean.substring(0, 8) + "-" +
                        clean.substring(8, 12) + "-" +
                        clean.substring(12, 16) + "-" +
                        clean.substring(16, 20) + "-" +
                        clean.substring(20, 32);
                return UUID.fromString(formatted);
            } catch (IllegalArgumentException ignored) {
            }
        }
        return null;
    }

    private static FileConfiguration getDiscordConfig() {
        try {
            MWLConnect plugin = MWLConnect.getPlugin(MWLConnect.class);
            if (plugin != null) {
                return plugin.getDiscordConfig();
            }
        } catch (Throwable ignored) {
        }
        return null;
    }
}
