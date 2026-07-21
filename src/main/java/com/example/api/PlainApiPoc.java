package com.example.api;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpsConfigurator;
import com.sun.net.httpserver.HttpsServer;

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Executors;

public class PlainApiPoc {
    private static final int HTTPS_PORT = intEnv("HTTPS_PORT", 8443);
    private static final String KEYSTORE_PATH = env("KEYSTORE_PATH", "certs/local-api.p12");
    private static final String KEYSTORE_PASSWORD = env("KEYSTORE_PASSWORD", "changeit");

    public static void main(String[] args) throws Exception {
        SSLContext sslContext = buildSslContext(
                Path.of(KEYSTORE_PATH),
                KEYSTORE_PASSWORD.toCharArray());

        HttpsServer server = HttpsServer.create(new InetSocketAddress(HTTPS_PORT), 0);
        server.setHttpsConfigurator(new HttpsConfigurator(sslContext));
        server.createContext("/", PlainApiPoc::route);
        server.setExecutor(Executors.newCachedThreadPool());
        server.start();

        System.out.printf("HTTPS API running at https://localhost:%d%n", HTTPS_PORT);
        System.out.println("Press Ctrl+C to stop.");
    }

    private static SSLContext buildSslContext(Path keyStorePath, char[] password) throws Exception {
        if (!Files.exists(keyStorePath)) {
            throw new IllegalStateException("Keystore not found: " + keyStorePath.toAbsolutePath());
        }

        KeyStore keyStore = KeyStore.getInstance("PKCS12");
        try (InputStream inputStream = Files.newInputStream(keyStorePath)) {
            keyStore.load(inputStream, password);
        }

        KeyManagerFactory keyManagerFactory = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        keyManagerFactory.init(keyStore, password);

        SSLContext sslContext = SSLContext.getInstance("TLS");
        sslContext.init(keyManagerFactory.getKeyManagers(), null, null);
        return sslContext;
    }

    private static void route(HttpExchange exchange) throws IOException {
        try {
            String method = exchange.getRequestMethod();
            String path = exchange.getRequestURI().getPath();

            if ("GET".equals(method) && "/".equals(path)) {
                json(exchange, 200, Map.of(
                        "name", "poc-certificate-https-api",
                        "message", "Plain HTTP API is running. Add HTTPS/TLS when you are ready.",
                        "endpoints", new String[] {
                                "GET /health",
                                "GET /api/time",
                                "GET /api/echo?message=hola",
                                "POST /api/echo"
                        }));
                return;
            }

            if ("GET".equals(method) && "/health".equals(path)) {
                json(exchange, 200, Map.of("status", "ok", "timestamp", Instant.now().toString()));
                return;
            }

            if ("GET".equals(method) && "/api/time".equals(path)) {
                json(exchange, 200, Map.of("utc", Instant.now().toString()));
                return;
            }

            if ("GET".equals(method) && "/api/echo".equals(path)) {
                Map<String, String> query = parseQuery(exchange.getRequestURI());
                json(exchange, 200, Map.of("message", query.getOrDefault("message", "")));
                return;
            }

            if ("POST".equals(method) && "/api/echo".equals(path)) {
                String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                json(exchange, 200, Map.of("received", body));
                return;
            }

            json(exchange, 404, Map.of("error", "not_found", "path", path));
        } catch (Exception ex) {
            json(exchange, 500, Map.of("error", "internal_error", "message", Objects.toString(ex.getMessage(), "")));
        }
    }

    private static Map<String, String> parseQuery(URI uri) {
        Map<String, String> values = new LinkedHashMap<>();
        String query = uri.getRawQuery();
        if (query == null || query.isBlank()) {
            return values;
        }

        for (String pair : query.split("&")) {
            String[] parts = pair.split("=", 2);
            String key = decode(parts[0]);
            String value = parts.length > 1 ? decode(parts[1]) : "";
            values.put(key, value);
        }
        return values;
    }

    private static String decode(String value) {
        return URLDecoder.decode(value, StandardCharsets.UTF_8);
    }

    private static void json(HttpExchange exchange, int status, Object payload) throws IOException {
        byte[] bytes = toJson(payload).getBytes(StandardCharsets.UTF_8);
        Headers headers = exchange.getResponseHeaders();
        headers.set("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream outputStream = exchange.getResponseBody()) {
            outputStream.write(bytes);
        }
    }

    private static String toJson(Object value) {
        if (value == null) {
            return "null";
        }
        if (value instanceof String) {
            String text = (String) value;
            return "\"" + escape(text) + "\"";
        }
        if (value instanceof Number || value instanceof Boolean) {
            return value.toString();
        }
        if (value instanceof String[]) {
            String[] items = (String[]) value;
            StringBuilder builder = new StringBuilder("[");
            for (int i = 0; i < items.length; i++) {
                if (i > 0) {
                    builder.append(',');
                }
                builder.append(toJson(items[i]));
            }
            return builder.append(']').toString();
        }
        if (value instanceof Map) {
            Map<?, ?> map = (Map<?, ?>) value;
            StringBuilder builder = new StringBuilder("{");
            boolean first = true;
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (!first) {
                    builder.append(',');
                }
                first = false;
                builder.append(toJson(String.valueOf(entry.getKey())));
                builder.append(':');
                builder.append(toJson(entry.getValue()));
            }
            return builder.append('}').toString();
        }
        return toJson(value.toString());
    }

    private static String escape(String text) {
        return text
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t");
    }

    private static String env(String name, String defaultValue) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        return value;
    }

    private static int intEnv(String name, int defaultValue) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        return Integer.parseInt(value);
    }
}
