package org.example;

import org.example.router.RoundRobinRouter;
import org.example.loadbalancing.LoadBalancingStrategy;
import org.example.loadbalancing.RoundRobinStrategy;
import org.example.core.webserver.Webserver;
import org.example.core.utils.Log;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;

public class RouterServerMain {
    public static void main(String[] args) {
        int routerPort = 9000;
        List<String> backendUrls = new ArrayList<>();
        String echoEndpoint = "/echo";

        if (args.length > 0) {
            try {
                routerPort = Integer.parseInt(args[0]);
                if (args.length > 1) {
                    for (int i = 1; i < args.length; i++) {
                        backendUrls.add(args[i]);
                    }
                } else {
                    backendUrls.add("http://localhost:8080" + echoEndpoint);
                    backendUrls.add("http://localhost:8082" + echoEndpoint);
                    backendUrls.add("http://localhost:8083" + echoEndpoint);
                }
            } catch (NumberFormatException e) {
                Log.logger.log(Level.SEVERE, "Invalid port number provided. Using default ports and backend URLs.", e);
                // Fallback to defaults if parsing fails
                backendUrls.clear();
                backendUrls.add("http://localhost:8080" + echoEndpoint);
                backendUrls.add("http://localhost:8082" + echoEndpoint);
                backendUrls.add("http://localhost:8083" + echoEndpoint);
            }
        } else {
            // No arguments provided, use all defaults
            backendUrls.add("http://localhost:8080" + echoEndpoint);
            backendUrls.add("http://localhost:8082" + echoEndpoint);
            backendUrls.add("http://localhost:8083" + echoEndpoint);
        }

        // Start Round Robin Router
        try {
            Webserver routerWebserver = Webserver.of(routerPort);
            Webserver.Router router = routerWebserver.createRouter();

            LoadBalancingStrategy roundRobinStrategy = new RoundRobinStrategy();
            new RoundRobinRouter(router, backendUrls, roundRobinStrategy);

            routerWebserver.start();
            Log.logger.info("Round Robin API started on port " + routerPort);
        } catch (IOException e) {
            Log.logger.log(Level.SEVERE, "Failed to start Round Robin API", e);
        }
    }
}