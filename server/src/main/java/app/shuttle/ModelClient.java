package app.shuttle;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
class ModelClient {
    private final URI endpoint;
    private final Duration timeout;
    private final HttpClient client;
    private final ObjectMapper json;
    @org.springframework.beans.factory.annotation.Autowired
    ModelClient(ObjectMapper json) {
        this(json, URI.create("https://api.openai.com/v1/chat/completions"), Duration.ofSeconds(15));
    }
    ModelClient(ObjectMapper json, URI endpoint, Duration timeout) {
        this.json = json; this.endpoint = endpoint; this.timeout = timeout;
        client = HttpClient.newBuilder().connectTimeout(timeout).followRedirects(HttpClient.Redirect.NEVER).build();
    }
    Optional<String> explain(String key, Object payload) {
        try {
            var request = HttpRequest.newBuilder(endpoint).timeout(timeout)
                .header("Authorization", "Bearer " + key).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(payload))).build();
            var pending = client.sendAsync(request, info -> new ExternalBody());
            java.net.http.HttpResponse<byte[]> response;
            try { response = pending.get(timeout.toMillis(), TimeUnit.MILLISECONDS); }
            finally { if (!pending.isDone()) pending.cancel(true); }
            if (response.statusCode() != 200) return Optional.empty();
            String text = json.readTree(response.body()).path("choices").path(0).path("message").path("content").asText();
            return text.isBlank() || text.length() > 4000 ? Optional.empty() : Optional.of(text);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } catch (Exception unavailable) {
            // The caller retains the deterministic timetable answer.
        }
        return Optional.empty();
    }
}
