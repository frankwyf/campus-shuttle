package app.shuttle;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.net.URI;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import static org.assertj.core.api.Assertions.*;

class ModelClientTest {
    @Test
    void boundedResponsesAndFailuresFallBack() throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/ok", exchange -> {
            byte[] body = "{\"choices\":[{\"message\":{\"content\":\"Synthetic explanation\"}}]}".getBytes();
            exchange.sendResponseHeaders(200, body.length);
            try (var out = exchange.getResponseBody()) { out.write(body); }
        });
        server.createContext("/large", exchange -> {
            byte[] body = new byte[40000];
            exchange.sendResponseHeaders(200, body.length);
            try (var out = exchange.getResponseBody()) { out.write(body); }
        });
        server.createContext("/fail", exchange -> { exchange.sendResponseHeaders(503, -1); exchange.close(); });
        server.createContext("/slow", exchange -> {
            try { Thread.sleep(1500); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            try { exchange.sendResponseHeaders(503, -1); } finally { exchange.close(); }
        });
        server.setExecutor(java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor());
        server.start();
        try {
            String base = "http://127.0.0.1:" + server.getAddress().getPort();
            var json = new ObjectMapper();
            assertThat(new ModelClient(json, URI.create(base + "/ok"), Duration.ofSeconds(3)).explain("synthetic", Map.of()))
                .contains("Synthetic explanation");
            for (String path : new String[]{"/large", "/fail", "/slow"})
                assertThat(new ModelClient(json, URI.create(base + path), Duration.ofMillis(500)).explain("synthetic", Map.of())).isEmpty();
        } finally { server.stop(0); }
    }
}
