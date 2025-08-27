package org.example.echo;

import org.example.core.utils.Json;
import org.example.core.utils.Log;
import org.example.core.webserver.Response;
import org.example.core.webserver.Webserver;

import java.io.IOException;
import java.util.Map;
import java.util.logging.Level;

public class Echo {
    public Echo(Webserver.Router router, String path, int port) {
        router.addRoute(path, (req) -> {
            Log.logger.info("Received echo request on thread:" + Thread.currentThread().threadId() + " on port " + port);
            try {
                Map<String, Object> payload = Json.parse(req.body(), Map.class);
                payload.put("echoServerPort", port);
                return Response.of(Json.stringify(payload), 200);
            } catch (IOException e) {
                Log.logger.log(Level.SEVERE, "Error processing echo request JSON: " + e.getMessage(), e);
                return Response.of("Invalid JSON payload", 400);
            }
        });
    }
}
