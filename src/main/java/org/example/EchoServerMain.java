package org.example;

import org.example.echo.Echo;
import org.example.core.webserver.Webserver;
import org.example.core.utils.Log;

import java.io.IOException;
import java.util.logging.Level;

public class EchoServerMain {
    private static final String ECHO_ENDPOINT = "/echo"; // Hardcoded endpoint

    public static void main(String[] args) {
        if (args.length < 1) {
            Log.logger.log(Level.SEVERE, "Usage: java EchoServerMain <port>");
            return;
        }

        int port = Integer.parseInt(args[0]);

        try {
            Webserver echoWebserver = Webserver.of(port);
            new Echo(echoWebserver.createRouter(), ECHO_ENDPOINT, port);
            echoWebserver.start();
            Log.logger.info("Echo API started on port " + port + " with endpoint " + ECHO_ENDPOINT);
        } catch (IOException e) {
            Log.logger.log(Level.SEVERE, "Failed to start Echo API on port " + port, e);
        }
    }
}
