package org.example.core.webserver;

import java.io.IOException;

public interface RequestHandler {
    Response handle(Request req) throws IOException;
}
