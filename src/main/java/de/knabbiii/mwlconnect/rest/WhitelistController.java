package de.knabbiii.mwlconnect.rest;

import io.javalin.http.Context;
import me.truec0der.mwhitelist.api.WhitelistAPI;
import de.knabbiii.mwlconnect.MWLConnect;
import de.knabbiii.mwlconnect.config.Messages;
import de.knabbiii.mwlconnect.config.RestApiConfig;
import de.knabbiii.mwlconnect.rest.dto.AddPlayerRequest;
import de.knabbiii.mwlconnect.rest.dto.DurationRequest;
import de.knabbiii.mwlconnect.rest.dto.ErrorResponse;
import org.bukkit.Bukkit;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Supplier;

public class WhitelistController {

    private final MWLConnect plugin;
    private final WhitelistAPI api;
    private final Messages messages;
    private final RestApiConfig config;

    public WhitelistController(MWLConnect plugin, WhitelistAPI api, Messages messages, RestApiConfig config) {
        this.plugin = plugin;
        this.api = api;
        this.messages = messages;
        this.config = config;
    }

    public void getAll(Context ctx) {
        onMainThread(ctx, api::getAll, ctx::json);
    }

    public void getOne(Context ctx) {
        UUID uuid = parseUuid(ctx);
        if (uuid == null) return;

        onMainThread(ctx, () -> api.getEntry(uuid), entry -> {
            if (entry.isPresent()) {
                ctx.json(entry.get());
            } else {
                ctx.status(404).json(new ErrorResponse(messages.get("errors.not-found")));
            }
        });
    }

    public void check(Context ctx) {
        UUID uuid = parseUuid(ctx);
        if (uuid == null) return;

        onMainThread(ctx, () -> api.isWhitelisted(uuid), whitelisted -> ctx.json(new CheckResponse(whitelisted)));
    }

    public void add(Context ctx) {
        AddPlayerRequest body = ctx.bodyAsClass(AddPlayerRequest.class);

        UUID uuid;
        try {
            uuid = UUID.fromString(body.uuid());
        } catch (Exception e) {
            ctx.status(400).json(new ErrorResponse(messages.get("errors.invalid-uuid")));
            return;
        }

        UUID finalUuid = uuid;
        onMainThread(ctx, () -> body.durationMs() != null
                ? api.addPlayerTemp(finalUuid, body.name(), body.durationMs())
                : api.addPlayer(finalUuid, body.name()), added -> {
            if (added) {
                if (body.durationMs() != null) {
                    logIfEnabled(messages.get("rest-api-player-added-temp",
                            "name", body.name(), "uuid", finalUuid.toString(), "durationMs", String.valueOf(body.durationMs())));
                } else {
                    logIfEnabled(messages.get("[mWL-Connect] rest-api-player-added", "name", body.name(), "uuid", finalUuid.toString()));
                }
                ctx.status(201).json(new SuccessResponse(true));
            } else {
                ctx.status(409).json(new ErrorResponse(messages.get("errors.already-whitelisted")));
            }
        });
    }

    public void remove(Context ctx) {
        UUID uuid = parseUuid(ctx);
        if (uuid == null) return;

        onMainThread(ctx, () -> {
            String name = api.getEntry(uuid).map(entry -> entry.getName()).orElse(null);
            return new RemovalResult(api.removePlayer(uuid), name);
        }, result -> {
            if (result.removed()) {
                plugin.getAccountHandler().removeAccountAndKick(result.name(), uuid, "discord.whitelist.kick_removed");
                logIfEnabled(messages.get("[mWL-Connect] rest-api-player-removed", "uuid", uuid.toString()));
                ctx.status(200).json(new SuccessResponse(true));
            } else {
                ctx.status(404).json(new ErrorResponse(messages.get("errors.not-whitelisted")));
            }
        });
    }

    public void setTemp(Context ctx) {
        UUID uuid = parseUuid(ctx);
        if (uuid == null) return;

        DurationRequest body = ctx.bodyAsClass(DurationRequest.class);

        onMainThread(ctx, () -> api.setPlayerTemp(uuid, body.durationMs()), success -> {
            if (success) {
                logIfEnabled(messages.get("[mWL-Connect] rest-api-player-temp-set", "uuid", uuid.toString(), "durationMs", String.valueOf(body.durationMs())));
                ctx.json(new SuccessResponse(true));
            } else {
                ctx.status(404).json(new ErrorResponse(messages.get("errors.not-whitelisted")));
            }
        });
    }

    public void extendTemp(Context ctx) {
        UUID uuid = parseUuid(ctx);
        if (uuid == null) return;

        DurationRequest body = ctx.bodyAsClass(DurationRequest.class);

        onMainThread(ctx, () -> api.extendPlayerTemp(uuid, body.durationMs()), success -> {
            if (success) {
                logIfEnabled(messages.get("[mWL-Connect] rest-api-player-temp-extended", "uuid", uuid.toString(), "durationMs", String.valueOf(body.durationMs())));
                ctx.json(new SuccessResponse(true));
            } else {
                ctx.status(404).json(new ErrorResponse(messages.get("errors.not-whitelisted")));
            }
        });
    }

    public void getStatus(Context ctx) {
        onMainThread(ctx, api::isWhitelistEnabled, enabled -> ctx.json(new StatusResponse(enabled)));
    }

    public void setStatus(Context ctx) {
        StatusRequest body = ctx.bodyAsClass(StatusRequest.class);
        onMainThread(ctx, () -> api.setWhitelistEnabled(body.enabled()), ignored -> {
            logIfEnabled(messages.get("[mWL-Connect] rest-api-status-changed", "enabled", String.valueOf(body.enabled())));
            ctx.json(new StatusResponse(body.enabled()));
        });
    }

    private void logIfEnabled(String message) {
        if (config.isLoggingEnabled()) {
            plugin.getLogger().info(message);
        }
    }

    private UUID parseUuid(Context ctx) {
        try {
            return UUID.fromString(ctx.pathParam("uuid"));
        } catch (Exception e) {
            ctx.status(400).json(new ErrorResponse(messages.get("errors.invalid-uuid")));
            return null;
        }
    }

    private <T> void onMainThread(Context ctx, Supplier<T> action, Consumer<T> onResult) {
        CompletableFuture<T> future = new CompletableFuture<>();
        Bukkit.getScheduler().runTask(plugin, () -> future.complete(action.get()));
        ctx.future(() -> future.thenAccept(onResult));
    }

    private record SuccessResponse(boolean success) {
    }

    private record CheckResponse(boolean whitelisted) {
    }

    private record RemovalResult(boolean removed, String name) {
    }

    private record StatusResponse(boolean enabled) {
    }

    private record StatusRequest(boolean enabled) {
    }
}
