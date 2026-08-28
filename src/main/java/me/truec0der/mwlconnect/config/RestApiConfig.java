package me.truec0der.mwlconnect.config;

import org.bukkit.configuration.file.FileConfiguration;

public class RestApiConfig {

    private final boolean enabled;
    private final int port;
    private final String token;

    public RestApiConfig(FileConfiguration config) {
        this.enabled = config.getBoolean("rest-api.enabled", true);
        this.port = config.getInt("rest-api.port", 47823);
        this.token = config.getString("rest-api.token", "GENERATED_ON_FIRST_START");
    }

    public boolean isEnabled() {
        return enabled;
    }

    public int getPort() {
        return port;
    }

    public String getToken() {
        return token;
    }
}
