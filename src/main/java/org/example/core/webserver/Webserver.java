package org.example.core.webserver;

import org.example.core.utils.Log;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.concurrent.Executors;
import java.util.logging.Level;

public class Webserver {
    HttpServer server;
    Webserver(int port) throws IOException {
        this.port = port;
        server = HttpServer.create(new InetSocketAddress(port), 0);
        server.setExecutor(Executors.newFixedThreadPool(10)); // Changed from newVirtualThreadPerTaskExecutor for Java 17 compatibility
        Log.logger.info("Webserver created for port " + port);
    }

    public static Webserver of(int port) throws IOException {
        return new Webserver(port);
    }

    public Router createRouter() {
        return new Router(this, "/");
    }

    public Router createRouter(String basepath) {
        return new Router(this, basepath);
    }

    public void start() {
        server.start();
        Log.logger.info("Webserver started on port " + port);
    }

    public void stop() {
        server.stop(0);
        Log.logger.info("Webserver stopped on port " + port);
    }

    public class Router {
        private Webserver _webserver;
        private String _basepath;
        protected Router(Webserver webserver, String basepath) {
            this._webserver = webserver;
            this._basepath = basepath;
        }

        public Router addRoute(String basepath) {
            return new Router(_webserver, _basepath + basepath);
        }

        public Router addRoute(String path, RequestHandler handler) {
            String fullPath = _basepath.endsWith("/") && path.startsWith("/") ?
                    _basepath + path.substring(1) :
                    (_basepath.endsWith("/") || path.startsWith("/") ? _basepath + path : _basepath + "/" + path);
            server.createContext(fullPath, toSunHandler(handler));
            Log.logger.info("Route added: " + fullPath + " for port " + _webserver.port);
            return this;
        }

        HttpHandler toSunHandler(RequestHandler handler) {
            return (HttpExchange e) -> {
                try {
                    var request = Request.of(e);
                    Log.logger.info("Request received on port " + _webserver.port + ": " + e.getRequestURI());

                    var response = handler.handle(request);
                    response.flush(e);
                } catch (Exception exception) { // Catch all exceptions
                    Log.logger.log(Level.SEVERE, "Error handling request on port " + _webserver.port + ": " + exception.getMessage(), exception);
                    // Send a 500 Internal Server Error response, Response.flush handles its own IOException
                    Response.of("Internal Server Error: " + exception.getMessage(), 500).flush(e);
                } finally {
                    e.close(); // Ensure exchange is always closed
                }
            };
        }
    }
    private int port;
}
