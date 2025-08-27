package org.example.router;

import org.example.core.utils.Log;
import org.example.core.webserver.Request;
import org.example.core.webserver.Response;
import org.example.core.webserver.Webserver;
import org.example.loadbalancing.LoadBalancingStrategy;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.logging.Level;

public class RoundRobinRouter {

    private final CopyOnWriteArrayList<String> activeInstances;
    private final CopyOnWriteArrayList<String> allInstances;
    private final HttpClient httpClient;
    private final LoadBalancingStrategy loadBalancingStrategy;

    public RoundRobinRouter(Webserver.Router router, List<String> backendUrls, LoadBalancingStrategy loadBalancingStrategy) {
        this.allInstances = new CopyOnWriteArrayList<>(backendUrls);
        this.activeInstances = new CopyOnWriteArrayList<>(backendUrls);
        this.httpClient = HttpClient.newBuilder()
                .executor(Executors.newFixedThreadPool(10))
                .connectTimeout(Duration.ofSeconds(5))
                .build();
        this.loadBalancingStrategy = loadBalancingStrategy;

        router.addRoute("/route", (req) -> {
            try {
                return this.handleRouteRequest(req);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                Log.logger.log(Level.WARNING, "Request handling interrupted for /route: " + e.getMessage());
                return Response.of("Service Unavailable", 503);
            } catch (IOException e) {
                Log.logger.log(Level.SEVERE, "Error in handleRouteRequest: " + e.getMessage(), e);
                return Response.of("Internal Server Error", 500);
            }
        });
    }

    private Response handleRouteRequest(Request clientRequest) throws IOException, InterruptedException {
        if (activeInstances.isEmpty()) {
            return Response.of("No active application instances available.", 503);
        }

        int initialInstanceCount = activeInstances.size();
        for (int i = 0; i < initialInstanceCount; i++) {
            String instanceUrl = loadBalancingStrategy.getNextInstance(activeInstances);
            if (instanceUrl == null) {
                continue;
            }

            try {
                HttpRequest targetRequest = HttpRequest.newBuilder()
                        .uri(URI.create(instanceUrl))
                        .header("Content-Type", clientRequest.headers().getOrDefault("Content-Type", "application/json"))
                        .POST(HttpRequest.BodyPublishers.ofString(clientRequest.body(), StandardCharsets.UTF_8))
                        .timeout(Duration.ofSeconds(10))
                        .build();

                HttpResponse<String> targetResponse = httpClient.send(targetRequest, HttpResponse.BodyHandlers.ofString());

                return Response.of(targetResponse.body(), targetResponse.statusCode());
            } catch (IOException e) {
                Log.logger.log(Level.WARNING, "Instance " + instanceUrl + " is unreachable: " + e.getMessage());
                markInstanceAsDown(instanceUrl);
            } catch (InterruptedException e) {
                Log.logger.log(Level.WARNING, "Request to instance " + instanceUrl + " was interrupted: " + e.getMessage());
                markInstanceAsDown(instanceUrl);
                Thread.currentThread().interrupt(); // Restore the interrupted status
            } catch (Exception e) {
                Log.logger.log(Level.SEVERE, "Unexpected error forwarding request to instance " + instanceUrl + ": " + e.getMessage(), e);
            }
        }
        return Response.of("No healthy application instances could process the request.", 503);
    }

    private synchronized void markInstanceAsDown(String url) {
        if (activeInstances.remove(url)) {
            Log.logger.info("Removed instance: " + url + " from active list. Remaining active instances: " + activeInstances.size());
        }
    }

    public synchronized void addInstance(String url) {
        if (!allInstances.contains(url)) {
            allInstances.add(url);
        }
        if (!activeInstances.contains(url)) {
            activeInstances.add(url);
            Log.logger.info("Added instance: " + url + " to active list. Total active instances: " + activeInstances.size());
        }
    }

    public List<String> getActiveInstances() {
        return activeInstances;
    }

    // Expose the LoadBalancingStrategy for testing purposes
    public LoadBalancingStrategy getLoadBalancingStrategy() {
        return loadBalancingStrategy;
    }
}
