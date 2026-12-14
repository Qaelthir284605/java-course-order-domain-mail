package example.learning;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class InfraiClient {
    private final HttpClient http = HttpClient.newHttpClient();
    private final ObjectMapper json;
    private final String baseUrl;
    private final String key;

    public InfraiClient(ObjectMapper json, @Value("${infrai.base-url}") String baseUrl,
                        @Value("${infrai.api-key}") String key) {
        this.json = json;
        this.baseUrl = baseUrl.replaceAll("/$", "");
        this.key = key;
    }

    public static String segment(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    public JsonNode call(String method, String path, Map<String, ?> body, String operationId) {
        if (key.isBlank()) throw new IllegalStateException("Set INFRAI_API_KEY");
        try {
            String payload = body == null ? "" : json.writeValueAsString(body);
            for (int attempt = 0; attempt < 4; attempt++) {
                HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(baseUrl + path))
                    .timeout(Duration.ofSeconds(20))
                    .header("Authorization", "Bearer " + key)
                    .header("Content-Type", "application/json");
                if (operationId != null) request.header("Idempotency-Key", operationId);
                request.method(method, body == null ? HttpRequest.BodyPublishers.noBody() :
                    HttpRequest.BodyPublishers.ofString(payload));
                HttpResponse<String> response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
                JsonNode envelope = json.readTree(response.body());
                if (response.statusCode() == 429 && attempt < 3) {
                    long delay = response.headers().firstValue("Retry-After")
                        .map(v -> { try { return Long.parseLong(v) * 1000L; } catch (NumberFormatException e) { return 0L; } })
                        .orElse(0L);
                    Thread.sleep(Math.max(delay, 500L * (1L << attempt)));
                    continue;
                }
                if (!envelope.path("ok").asBoolean(false)) {
                    JsonNode error = envelope.path("error");
                    throw new InfraiError(response.statusCode(), error.path("code").asText("REQUEST_REJECTED"), error.toString());
                }
                if (response.statusCode() >= 500) throw new IllegalStateException("Upstream HTTP " + response.statusCode());
                return envelope.path("data");
            }
            throw new IllegalStateException("Request retry limit reached");
        } catch (InfraiError e) {
            throw e;
        } catch (Exception e) {
            if (e instanceof InterruptedException) Thread.currentThread().interrupt();
            throw new IllegalStateException("Unable to complete request", e);
        }
    }

    public static class InfraiError extends RuntimeException {
        public final int status;
        public final String code;
        public InfraiError(int status, String code, String detail) {
            super(detail);
            this.status = status;
            this.code = code;
        }
    }
}
