package de.knabbiii.mwlconnect.rest;

import io.javalin.Javalin;
import me.truec0der.mwhitelist.api.WhitelistAPI;
import de.knabbiii.mwlconnect.MWLConnect;
import de.knabbiii.mwlconnect.config.Messages;
import de.knabbiii.mwlconnect.config.RestApiConfig;
import de.knabbiii.mwlconnect.rest.dto.ErrorResponse;

public class RestApiServer {

    private final MWLConnect plugin;
    private final WhitelistAPI whitelistApi;
    private final RestApiConfig config;
    private final Messages messages;
    private Javalin app;

    public RestApiServer(MWLConnect plugin, WhitelistAPI whitelistApi, RestApiConfig config, Messages messages) {
        this.plugin = plugin;
        this.whitelistApi = whitelistApi;
        this.config = config;
        this.messages = messages;
    }

    public void start() {
        WhitelistController controller = new WhitelistController(plugin, whitelistApi, messages, config);

        app = Javalin.create();

        app.before(ctx -> {
            String header = ctx.header("Authorization");
            String expected = "Bearer " + config.getToken();
            if (header == null || !header.equals(expected)) {
                ctx.status(401).json(new ErrorResponse(messages.get("errors.unauthorized")));
                ctx.skipRemainingHandlers();
            }
        });

        app.get("/api/whitelist/status", controller::getStatus);
        app.post("/api/whitelist/status", controller::setStatus);
        app.get("/api/whitelist/{uuid}/check", controller::check);
        app.post("/api/whitelist/{uuid}/set-temp", controller::setTemp);
        app.post("/api/whitelist/{uuid}/extend-temp", controller::extendTemp);
        app.get("/api/whitelist/{uuid}", controller::getOne);
        app.delete("/api/whitelist/{uuid}", controller::remove);
        app.get("/api/whitelist", controller::getAll);
        app.post("/api/whitelist", controller::add);

        app.start(config.getPort());
        plugin.getLogger().info(messages.get("[mWL-Connect] rest-api-started", "port", String.valueOf(config.getPort())));
    }

    public void stop() {
        if (app != null) {
            app.stop();
        }
    }
}
