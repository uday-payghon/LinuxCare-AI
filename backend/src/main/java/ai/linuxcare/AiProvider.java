package ai.linuxcare;

import com.fasterxml.jackson.databind.JsonNode;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

interface AiProvider {
    Optional<String> answer(String question, List<TrustedGuides.Guide> guides);

    static Optional<AiProvider> create(LinuxCareProperties properties, RestClient.Builder builder) {
        String type = properties.aiProvider();
        if (type.isBlank()) {
            type = properties.aiUrl().isBlank() && properties.aiModel().isBlank() ? "offline" : "compatible";
        }
        return switch (type) {
            case "offline" -> Optional.empty();
            case "ollama" -> Optional.of(httpProvider(properties, client(builder, 45), true));
            case "compatible" -> Optional.of(httpProvider(properties, client(builder, 15), false));
            default -> throw new IllegalArgumentException("Set the AI provider to offline, ollama or compatible");
        };
    }

    private static RestClient client(RestClient.Builder builder, int timeoutSeconds) {
        var transport = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(4)).build());
        transport.setReadTimeout(Duration.ofSeconds(timeoutSeconds));
        return builder.requestFactory(transport).build();
    }

    static AiProvider httpProvider(LinuxCareProperties properties, RestClient client, boolean ollama) {
        String configuredUrl = properties.aiUrl();
        URI endpoint = URI.create(ollama && configuredUrl.isBlank()
                ? "http://127.0.0.1:11434/api/chat" : configuredUrl);
        boolean loopback = LinuxCareProperties.isLoopback(endpoint);
        boolean http = "http".equals(endpoint.getScheme());
        boolean https = "https".equals(endpoint.getScheme());
        boolean validOrigin = ollama ? loopback && (http || https) : https || (http && loopback);
        String model = properties.aiModel();
        if (!validOrigin || endpoint.getHost() == null || endpoint.getUserInfo() != null
                || endpoint.getQuery() != null || endpoint.getFragment() != null || model.isBlank()
                || (ollama && (!"/api/chat".equals(endpoint.getPath()) || model.endsWith("-cloud")
                        || model.endsWith(":cloud")))) {
            throw new IllegalArgumentException("Configure a model and a valid AI endpoint. Ollama requires "
                    + "a locally installed model and a loopback /api/chat URL.");
        }
        return (question, guides) -> {
            var payload = new HashMap<String, Object>();
            payload.put("model", model);
            payload.put("messages", messages(question, guides));
            payload.put("stream", false);
            if (ollama) {
                payload.put("options", Map.of("num_predict", 600));
            }
            JsonNode result = client.post().uri(endpoint).headers(headers -> {
                if (!ollama && !properties.aiKey().isBlank()) {
                    headers.setBearerAuth(properties.aiKey());
                }
            }).body(payload).retrieve().body(JsonNode.class);
            if (result == null) {
                return Optional.empty();
            }
            JsonNode message = ollama ? result.path("message") : result.path("choices").path(0).path("message");
            String answer = message.path("content").asText("").strip();
            return answer.isEmpty() ? Optional.empty() : Optional.of(answer.substring(0, Math.min(12000, answer.length())));
        };
    }

    private static List<Map<String, String>> messages(String question, List<TrustedGuides.Guide> guides) {
        String references = String.join("\n\n", guides.stream()
                .map(guide -> guide.name() + "\n" + guide.text()).toList());
        return List.of(
                Map.of("role", "system", "content",
                        "Provide concise, read-only Linux or macOS troubleshooting based on the supplied "
                        + "guides. Ask for missing context and explain checks. You have no system access. "
                        + "Do not instruct system modifications or claim to have run commands.\n\n" + references),
                Map.of("role", "user", "content", question));
    }
}
