package me.truec0der.mwlconnect.rest;

import io.javalin.Javalin;
import me.truec0der.mwhitelist.api.WhitelistAPI;
import me.truec0der.mwlconnect.MWLConnect;
import me.truec0der.mwlconnect.config.RestApiConfig;

public class RestApiServer {

    private final MWLConnect plugin;
    private final WhitelistAPI whitelistApi;
    private final RestApiConfig config;
    private Javalin app;

    public RestApiServer(MWLConnect plugin, WhitelistAPI whitelistApi, RestApiConfig config) {
        this.plugin = plugin;
        this.whitelistApi = whitelistApi;
        this.config = config;
    }

    public void start() {
        WhitelistController controller = new WhitelistController(plugin, whitelistApi);

        app = Javalin.create();

        app.before(ctx -> {
            String header = ctx.header("Authorization");
            String expected = "Bearer " + config.getToken();
            if (header == null || !header.equals(expected)) {
                ctx.status(401).json(new ErrorResponse("Unauthorized"));
                ctx.skipRemainingHandlers();
            }
        });

        app.get("/api/whitelist/status", controller::getStatus);
        app.post("/api/whitelist/status", controller::setStatus);
        app.get("/api/whitelist/{uuid}/check", controller::check);
        app.get("/api/whitelist/{uuid}", controller::getOne);
        app.delete("/api/whitelist/{uuid}", controller::remove);
        app.get("/api/whitelist", controller::getAll);
        app.post("/api/whitelist", controller::add);

        app.start(config.getPort());
        plugin.getLogger().info("mWL-Connect REST API laeuft auf Port " + config.getPort());
    }

    public void stop() {
        if (app != null) {
            app.stop();
        }
    }

    private record ErrorResponse(String error) {
    }
}
