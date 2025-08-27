package org.example.core.webserver;

import org.example.core.utils.Log;
import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Map;
import java.util.logging.Level;

public record Response(Map<String, String> headers, String body, int responseCode) {
    // TODO support streaming body
    public static Response of(Request request) {
        return new Response(request.headers(), request.body(), 200);
    }

    public static Response of(String body, int responseCode) {
        return new Response(Collections.emptyMap(), body, responseCode);
    }

    public void flush(HttpExchange e) {
        var responseHeaders = e.getResponseHeaders();
        headers.forEach(responseHeaders::set);
        try (var os = e.getResponseBody()) {
            var toWrite = body.getBytes(StandardCharsets.UTF_8);
            e.sendResponseHeaders(this.responseCode, toWrite.length);
            os.write(toWrite);
        } catch (IOException ex) {
            Log.logger.log(Level.SEVERE, "failed to write response", ex);
        }
    }
}
