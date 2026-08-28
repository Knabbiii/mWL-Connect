package de.knabbiii.mwlconnect.rest;

import io.javalin.http.Context;
import me.truec0der.mwhitelist.api.WhitelistAPI;
import de.knabbiii.mwlconnect.MWLConnect;
import de.knabbiii.mwlconnect.rest.dto.AddPlayerRequest;
import de.knabbiii.mwlconnect.rest.dto.ErrorResponse;
import org.bukkit.Bukkit;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Supplier;

public class WhitelistController {

    private final MWLConnect plugin;
    private final WhitelistAPI api;

    public WhitelistController(MWLConnect plugin, WhitelistAPI api) {
        this.plugin = plugin;
        this.api = api;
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
                ctx.status(404).json(new ErrorResponse("Nicht gefunden"));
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
            ctx.status(400).json(new ErrorResponse("Ungueltige UUID"));
            return;
        }

        UUID finalUuid = uuid;
        onMainThread(ctx, () -> body.durationMs() != null
                ? api.addPlayerTemp(finalUuid, body.name(), body.durationMs())
                : api.addPlayer(finalUuid, body.name()), added -> {
            if (added) {
                ctx.status(201).json(new SuccessResponse(true));
            } else {
                ctx.status(409).json(new ErrorResponse("Bereits gelistet oder Event abgebrochen"));
            }
        });
    }

    public void remove(Context ctx) {
        UUID uuid = parseUuid(ctx);
        if (uuid == null) return;

        onMainThread(ctx, () -> api.removePlayer(uuid), removed -> {
            if (removed) {
                ctx.status(200).json(new SuccessResponse(true));
            } else {
                ctx.status(404).json(new ErrorResponse("Nicht gelistet oder Event abgebrochen"));
            }
        });
    }

    public void getStatus(Context ctx) {
        onMainThread(ctx, api::isWhitelistEnabled, enabled -> ctx.json(new StatusResponse(enabled)));
    }

    public void setStatus(Context ctx) {
        StatusRequest body = ctx.bodyAsClass(StatusRequest.class);
        onMainThread(ctx, () -> api.setWhitelistEnabled(body.enabled()), ignored -> ctx.json(new StatusResponse(body.enabled())));
    }

    private UUID parseUuid(Context ctx) {
        try {
            return UUID.fromString(ctx.pathParam("uuid"));
        } catch (Exception e) {
            ctx.status(400).json(new ErrorResponse("Ungueltige UUID"));
            return null;
        }
    }

    /**
     * Bukkit-API darf nur auf dem Main-Thread angefasst werden, Javalin ruft die Handler aber
     * auf eigenen Worker-Threads auf -- also erst zurueck auf den Main-Thread, dann die Antwort
     * asynchron ueber Javalin's ctx.future() rausschicken.
     */
    private <T> void onMainThread(Context ctx, Supplier<T> action, Consumer<T> onResult) {
        CompletableFuture<T> future = new CompletableFuture<>();
        Bukkit.getScheduler().runTask(plugin, () -> future.complete(action.get()));
        ctx.future(() -> future.thenAccept(onResult));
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
