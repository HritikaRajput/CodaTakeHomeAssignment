package org.example.router;

import org.example.echo.Echo;
import org.example.core.webserver.Webserver;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach; // Import BeforeEach
import org.junit.jupiter.api.Test;
import org.example.loadbalancing.LoadBalancingStrategy;
import org.example.loadbalancing.RoundRobinStrategy;
import org.example.core.utils.Json;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class RoundRobinRouterTest {

    private static final int ROUTER_PORT = 9000; // Hardcoded port for router
    private static final String ROUTER_URL = "http://localhost:" + ROUTER_PORT;
    private static final List<Integer> ECHO_PORTS = Arrays.asList(8080, 8081, 8082); // Hardcoded ports for tests
    private final List<Webserver> echoServers = new ArrayList<>(); 
    private Webserver routerWebserver;
    private HttpClient httpClient;
    private static final String ECHO_ENDPOINT = "/echo";
    private RoundRobinRouter roundRobinRouterInstance;

    @BeforeEach // Setup for each test
    void setupEach() throws IOException, InterruptedException {
        httpClient = HttpClient.newBuilder().executor(Executors.newSingleThreadExecutor()).build();

        // Start Echo API instances with hardcoded ports
        for (Integer port : ECHO_PORTS) {
            Webserver echoWebserver = Webserver.of(port);
            new Echo(echoWebserver.createRouter(), ECHO_ENDPOINT, port); // Pass port to Echo constructor
            echoWebserver.start();
            echoServers.add(echoWebserver);
            waitForServer("http://localhost:" + port + ECHO_ENDPOINT, 10, 2000);
        }

        // Start Round Robin Router
        routerWebserver = Webserver.of(ROUTER_PORT);
        List<String> backendUrls = ECHO_PORTS.stream()
                .map(p -> "http://localhost:" + p + ECHO_ENDPOINT)
                .toList();

        LoadBalancingStrategy roundRobinStrategy = new RoundRobinStrategy();
        roundRobinRouterInstance = new RoundRobinRouter(routerWebserver.createRouter(), backendUrls, roundRobinStrategy);
        routerWebserver.start();
        waitForServer(ROUTER_URL + "/route", 10, 2000);

        System.out.println("All servers are up and running for test.");
    }

    @AfterEach // Teardown after each test
    void tearDownEach() {
        if (routerWebserver != null) {
            routerWebserver.stop();
        }
        for (Webserver server : echoServers) {
            server.stop();
        }
        if (httpClient != null && httpClient.executor().isPresent()) {
            ((java.util.concurrent.ExecutorService) httpClient.executor().get()).shutdownNow();
        }
        echoServers.clear();
    }

    @Test
    void roundRobinDistribution() throws IOException, InterruptedException {
        String payload = "{\"test\":\"roundrobin\"}";
        ConcurrentLinkedQueue<Integer> respondedPorts = new ConcurrentLinkedQueue<>();

        // Send requests and verify round robin distribution
        for (int i = 0; i < ECHO_PORTS.size() * 2; i++) { // Send 2 rounds of requests
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(ROUTER_URL + "/route"))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(payload, StandardCharsets.UTF_8))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            assertEquals(200, response.statusCode());
            Map<String, Object> responsePayload = Json.parse(response.body(), Map.class);
            assertTrue(responsePayload.containsKey("echoServerPort"));
            Integer respondingPort = (Integer) responsePayload.get("echoServerPort");
            respondedPorts.add(respondingPort);
        }
        assertEquals(ECHO_PORTS.size() * 2, respondedPorts.size());
        for (Integer port : ECHO_PORTS) {
            assertTrue(respondedPorts.contains(port), "Port " + port + " did not receive requests.");
        }
    }

    @Test
    void handlesInstanceDowntime() throws IOException, InterruptedException {
        String payload = "{\"test\":\"downtime\"}";
        ConcurrentLinkedQueue<Integer> respondedPorts = new ConcurrentLinkedQueue<>();

        // Shut down the first echo instance
        Integer downedPort = null;
        if (!echoServers.isEmpty()) {
            Webserver serverToStop = echoServers.get(0);
            downedPort = ECHO_PORTS.get(0);
            serverToStop.stop();
            System.out.println("Shut down Echo API on port " + downedPort);
            Thread.sleep(2000); // Give time for the Round Robin Router to potentially detect it
        }

        // Send requests, the Round Robin Router should skip the down instance
        // We send more requests than active instances to ensure full cycle of remaining active instances
        for (int i = 0; i < (ECHO_PORTS.size() - 1) * 2; i++) { 
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(ROUTER_URL + "/route"))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(payload, StandardCharsets.UTF_8))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            assertEquals(200, response.statusCode());

            // Verify payload includes echo server port and downed instance is skipped
            Map<String, Object> responsePayload = Json.parse(response.body(), Map.class);
            assertTrue(responsePayload.containsKey("echoServerPort"));
            Integer respondingPort = (Integer) responsePayload.get("echoServerPort");
            respondedPorts.add(respondingPort);
            assertFalse(downedPort != null && downedPort.equals(respondingPort), "Request routed to downed instance: " + respondingPort);
        }

        // Assert that requests were distributed among the *remaining* active instances
        assertEquals((ECHO_PORTS.size() - 1) * 2, respondedPorts.size());
        for (Integer port : ECHO_PORTS) {
            if (downedPort != null && downedPort.equals(port)) {
                assertFalse(respondedPorts.contains(port), "Downed port " + port + " unexpectedly received requests.");
            } else {
                assertTrue(respondedPorts.contains(port), "Active port " + port + " did not receive requests.");
            }
        }
    }

    @Test
    void testHandlesInstanceAdded() throws IOException, InterruptedException {
        String payload = "{\"test\":\"newinstance\"}";
        ConcurrentLinkedQueue<Integer> respondedPorts = new ConcurrentLinkedQueue<>();

        // Add a new Echo API instance on a dynamically assigned port
        int newEchoPort = findAvailablePort();
        Webserver newEchoWebserver = Webserver.of(newEchoPort);
        new Echo(newEchoWebserver.createRouter(), ECHO_ENDPOINT, newEchoPort);
        newEchoWebserver.start();
        echoServers.add(newEchoWebserver);
        waitForServer("http://localhost:" + newEchoPort + ECHO_ENDPOINT, 10, 2000);
        System.out.println("Added new Echo API instance on port " + newEchoPort);

        // Add the new instance's URL to the Round Robin Router
        String newEchoUrl = "http://localhost:" + newEchoPort + ECHO_ENDPOINT;
        roundRobinRouterInstance.addInstance(newEchoUrl);
        System.out.println("Added new instance URL to Round Robin Router: " + newEchoUrl);

        // Send requests to the router, it should now include the new instance
        // We send enough requests to ensure the new instance is hit multiple times
        List<Integer> allActivePorts = new ArrayList<>(ECHO_PORTS);
        allActivePorts.add(newEchoPort);

        for (int i = 0; i < allActivePorts.size() * 2; i++) {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(ROUTER_URL + "/route"))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(payload, StandardCharsets.UTF_8))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            assertEquals(200, response.statusCode());

            Map<String, Object> responsePayload = Json.parse(response.body(), Map.class);
            assertTrue(responsePayload.containsKey("echoServerPort"));
            Integer respondingPort = (Integer) responsePayload.get("echoServerPort");
            respondedPorts.add(respondingPort);
        }

        // Assert that the new instance received requests, and all original instances still receive requests
        assertTrue(respondedPorts.contains(newEchoPort), "Newly added instance port " + newEchoPort + " did not receive requests.");
        for (Integer port : ECHO_PORTS) {
            assertTrue(respondedPorts.contains(port), "Original instance port " + port + " did not receive requests after new instance added.");
        }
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

    private static int findAvailablePort() {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        } catch (IOException e) {
            throw new RuntimeException("Failed to find an available port", e);
        }
    }
}
