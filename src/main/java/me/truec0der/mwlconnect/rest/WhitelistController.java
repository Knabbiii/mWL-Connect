package me.truec0der.mwlconnect.rest;

import io.javalin.http.Context;
import me.truec0der.mwhitelist.api.WhitelistAPI;
import me.truec0der.mwhitelist.api.WhitelistEntry;
import me.truec0der.mwlconnect.MWLConnect;
import me.truec0der.mwlconnect.rest.dto.AddPlayerRequest;
import org.bukkit.Bukkit;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public class WhitelistController {

    private final MWLConnect plugin;
    private final WhitelistAPI api;

    public WhitelistController(MWLConnect plugin, WhitelistAPI api) {
        this.plugin = plugin;
        this.api = api;
    }

    public void getAll(Context ctx) {
        CompletableFuture<List<WhitelistEntry>> future = new CompletableFuture<>();
        Bukkit.getScheduler().runTask(plugin, () -> future.complete(api.getAll()));
        ctx.future(() -> future.thenAccept(ctx::json));
    }

    public void getOne(Context ctx) {
        UUID uuid = parseUuid(ctx);
        if (uuid == null) return;

        CompletableFuture<Optional<WhitelistEntry>> future = new CompletableFuture<>();
        Bukkit.getScheduler().runTask(plugin, () -> future.complete(api.getEntry(uuid)));
        ctx.future(() -> future.thenAccept(entry -> {
            if (entry.isPresent()) {
                ctx.json(entry.get());
            } else {
                ctx.status(404).json(new ErrorResponse("Nicht gefunden"));
            }
        }));
    }

    public void check(Context ctx) {
        UUID uuid = parseUuid(ctx);
        if (uuid == null) return;

        CompletableFuture<Boolean> future = new CompletableFuture<>();
        Bukkit.getScheduler().runTask(plugin, () -> future.complete(api.isWhitelisted(uuid)));
        ctx.future(() -> future.thenAccept(result -> ctx.json(new CheckResponse(result))));
    }

    public void add(Context ctx) {
        AddPlayerRequest body = ctx.bodyAsClass(AddPlayerRequest.class);

        UUID uuid;
        try {
            uuid = UUID.fromString(body.uuid());
        } catch (Exception e) {
            ctx.status(400).json(new ErrorResponse("Ungueltige UUID"));
            return;
        }

        final UUID finalUuid = uuid;
        CompletableFuture<Boolean> future = new CompletableFuture<>();
        Bukkit.getScheduler().runTask(plugin, () -> {
            boolean result = (body.durationMs() != null)
                    ? api.addPlayerTemp(finalUuid, body.name(), body.durationMs())
                    : api.addPlayer(finalUuid, body.name());
            future.complete(result);
        });

        ctx.future(() -> future.thenAccept(result -> {
            if (result) {
                ctx.status(201).json(new SuccessResponse(true));
            } else {
                ctx.status(409).json(new ErrorResponse("Bereits gelistet oder Event abgebrochen"));
            }
        }));
    }

    public void remove(Context ctx) {
        UUID uuid = parseUuid(ctx);
        if (uuid == null) return;

        CompletableFuture<Boolean> future = new CompletableFuture<>();
        Bukkit.getScheduler().runTask(plugin, () -> future.complete(api.removePlayer(uuid)));
        ctx.future(() -> future.thenAccept(result -> {
            if (result) {
                ctx.status(200).json(new SuccessResponse(true));
            } else {
                ctx.status(404).json(new ErrorResponse("Nicht gelistet oder Event abgebrochen"));
            }
        }));
    }

    public void getStatus(Context ctx) {
        CompletableFuture<Boolean> future = new CompletableFuture<>();
        Bukkit.getScheduler().runTask(plugin, () -> future.complete(api.isWhitelistEnabled()));
        ctx.future(() -> future.thenAccept(result -> ctx.json(new StatusResponse(result))));
    }

    public void setStatus(Context ctx) {
        StatusRequest body = ctx.bodyAsClass(StatusRequest.class);

        CompletableFuture<Boolean> future = new CompletableFuture<>();
        Bukkit.getScheduler().runTask(plugin, () -> future.complete(api.setWhitelistEnabled(body.enabled())));
        ctx.future(() -> future.thenAccept(result -> ctx.json(new StatusResponse(body.enabled()))));
    }

    private UUID parseUuid(Context ctx) {
        try {
            return UUID.fromString(ctx.pathParam("uuid"));
        } catch (Exception e) {
            ctx.status(400).json(new ErrorResponse("Ungueltige UUID"));
            return null;
        }
    }

    private record ErrorResponse(String error) {
    }

    private record SuccessResponse(boolean success) {
    }

    private record CheckResponse(boolean whitelisted) {
    }

    private record StatusResponse(boolean enabled) {
    }

    private record StatusRequest(boolean enabled) {
    }
}
