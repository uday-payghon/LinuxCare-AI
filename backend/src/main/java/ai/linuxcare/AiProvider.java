package ai.linuxcare;

import com.fasterxml.jackson.databind.JsonNode;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

interface AiProvider {
    Optional<String> answer(String question, List<TrustedGuides.Guide> guides);

    static Optional<AiProvider> create(LinuxCareProperties properties, RestClient.Builder builder) {
        if (properties.aiUrl().isBlank() && properties.aiModel().isBlank()) {
            return Optional.empty();
        }
        URI url = URI.create(properties.aiUrl());
        boolean validScheme = "https".equals(url.getScheme())
                || ("http".equals(url.getScheme()) && LinuxCareProperties.isLoopback(url));
        if (!validScheme || url.getHost() == null || url.getUserInfo() != null || url.getQuery() != null
                || url.getFragment() != null || properties.aiModel().isBlank()) {
            throw new IllegalArgumentException("Configure an AI model and an HTTPS or loopback HTTP endpoint");
        }
        var transport = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(4)).build());
        transport.setReadTimeout(Duration.ofSeconds(15));
        RestClient client = builder.requestFactory(transport).build();
        return Optional.of((question, guides) -> {
            String references = String.join("\n\n", guides.stream()
                    .map(guide -> guide.name() + "\n" + guide.text()).toList());
            var payload = Map.of("model", properties.aiModel(), "messages", List.of(
                    Map.of("role", "system", "content",
                            "Provide concise, read-only Linux or macOS troubleshooting based on the supplied "
                            + "guides. Ask for missing context and explain checks. You have no system access. "
                            + "Do not instruct system modifications or claim to have run commands.\n\n" + references),
                    Map.of("role", "user", "content", question)));
            JsonNode result = client.post().uri(url).headers(headers -> {
                if (!properties.aiKey().isBlank()) {
                    headers.setBearerAuth(properties.aiKey());
                }
            }).body(payload).retrieve().body(JsonNode.class);
            String answer = result == null ? "" : result.path("choices").path(0).path("message")
                    .path("content").asText("").strip();
            return answer.isEmpty() ? Optional.empty() : Optional.of(answer.substring(0, Math.min(12000, answer.length())));
        });
    }
}
