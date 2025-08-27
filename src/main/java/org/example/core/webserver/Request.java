package org.example.core.webserver;

import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Collectors;

public record Request(Map<String, String> headers, Map<String, String> queryParams, String body) {
    public static Request of(HttpExchange e) throws IOException {
        var headers = new HashMap<String, String>();
        e.getRequestHeaders().forEach((key, value) -> headers.put(key, value.getFirst()));
        var queryParams = parseQueryString(e.getRequestURI().getQuery());
        var body = new String(e.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        return new Request(headers, queryParams, body);
    }

    private static Map<String, String> parseQueryString(String queryString) {
        if (queryString == null || queryString.isEmpty()) {
            return Collections.emptyMap();
        }
        return Arrays.stream(queryString.split("&"))
                .map(param -> param.split("=", 2))
                .collect(Collectors.toMap(pair -> decode(pair[0]), pair -> decode(pair[1])));
    }

    private static String decode(String value) {
        try {
            return java.net.URLDecoder.decode(value, StandardCharsets.UTF_8); // Decode URL encoding
        } catch (Exception e) {
            return value;
        }
    }
}
