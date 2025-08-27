package org.example.echo;

import org.example.core.webserver.Webserver;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.example.core.utils.Json;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class EchoTest {

    private static final int ECHO_PORT = 8081;
    private static final String ECHO_URL = "http://localhost:" + ECHO_PORT + "/echo";
    private static Webserver echoWebserver;
    private static HttpClient httpClient;

    @BeforeAll
    static void setup() throws IOException, InterruptedException {
        httpClient = HttpClient.newBuilder().executor(Executors.newSingleThreadExecutor()).build();
        echoWebserver = Webserver.of(ECHO_PORT);
        new Echo(echoWebserver.createRouter(), "/echo", ECHO_PORT); // Use specific constructor for testing
        echoWebserver.start();
        waitForServer(ECHO_URL, 10, 2000);
        System.out.println("Echo server is up and running.");
    }

    @AfterAll
    static void tearDown() {
        if (echoWebserver != null) {
            echoWebserver.stop();
        }
    }

    @Test
    void echoEndpointReturnsSamePayload() throws IOException, InterruptedException {
        String payload = "{\"game\":\"Mobile Legends\", \"gamerID\":\"GYUTDTE\", \"points\":20}";
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(ECHO_URL))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(payload, StandardCharsets.UTF_8))
                .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

        assertEquals(200, response.statusCode());

        // Parse both expected and actual response to compare
        Map<String, Object> expectedPayloadMap = Json.parse(payload, Map.class);
        Map<String, Object> actualResponseMap = Json.parse(response.body(), Map.class);

        // Verify that original fields are present and match
        assertEquals(expectedPayloadMap.get("game"), actualResponseMap.get("game"));
        assertEquals(expectedPayloadMap.get("gamerID"), actualResponseMap.get("gamerID"));
        assertEquals(expectedPayloadMap.get("points"), actualResponseMap.get("points"));

        // Verify the added echoServerPort field
        assertTrue(actualResponseMap.containsKey("echoServerPort"));
        assertEquals(ECHO_PORT, actualResponseMap.get("echoServerPort"));
    }

    private static void waitForServer(String url, int maxRetries, long delayMillis) {
        URI uri = URI.create(url);
        String host = uri.getHost();
        int port = uri.getPort();

        for (int i = 0; i < maxRetries; i++) {
            try (java.net.Socket socket = new java.net.Socket()) {
                socket.connect(new java.net.InetSocketAddress(host, port), (int) delayMillis); // Connect with timeout
                System.out.println("Server at " + url + " is up and reachable via socket.");
                return;
            } catch (IOException e) {
                System.out.println("Waiting for server " + url + " to start... (Attempt " + (i + 1) + ")");
            }
            try {
                Thread.sleep(delayMillis);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
        throw new RuntimeException("Server " + url + " did not start within the expected time.");
    }
}
