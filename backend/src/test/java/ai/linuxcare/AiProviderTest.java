package ai.linuxcare;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.headerDoesNotExist;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class AiProviderTest {
    @Test
    void sendsOnlyQuestionAndGuideToLoopbackOllamaAndReadsNonstreamingResponse() throws Exception {
        var builder = RestClient.builder();
        var mock = MockRestServiceServer.bindTo(builder).build();
        var provider = AiProvider.httpProvider(properties("", "qwen2.5:3b"), builder.build(), true);
        mock.expect(requestTo("http://127.0.0.1:11434/api/chat"))
                .andExpect(headerDoesNotExist("Authorization"))
                .andExpect(jsonPath("$.model").value("qwen2.5:3b"))
                .andExpect(jsonPath("$.stream").value(false))
                .andExpect(jsonPath("$.messages[1].content").value("disk full"))
                .andExpect(jsonPath("$.tools").doesNotExist())
                .andRespond(withSuccess("""
                        {"message":{"role":"assistant","content":"Review root disk utilization."},"done":true}
                        """, MediaType.APPLICATION_JSON));
        var guides = new TrustedGuides().retrieve("disk full");
        assertThat(provider.answer("disk full", guides)).contains("Review root disk utilization.");
        mock.verify();
    }

    @Test
    void rejectsNonLoopbackEndpointsAndCloudModelNames() {
        var client = RestClient.create();
        assertThatIllegalArgumentException().isThrownBy(() ->
                AiProvider.httpProvider(properties("https://example.com/api/chat", "test"), client, true));
        assertThatIllegalArgumentException().isThrownBy(() ->
                AiProvider.httpProvider(properties("", "test:cloud"), client, true));
    }

    @Test
    void blankModelResponseAllowsOfflineFallback() {
        var builder = RestClient.builder();
        var mock = MockRestServiceServer.bindTo(builder).build();
        AiProvider provider = AiProvider.httpProvider(properties("", "qwen2.5:3b"), builder.build(), true);
        mock.expect(requestTo("http://127.0.0.1:11434/api/chat"))
                .andRespond(withSuccess("{\"message\":{\"content\":\" \"}}", MediaType.APPLICATION_JSON));
        assertThat(provider.answer("disk full", List.of())).isEmpty();
        mock.verify();
    }

    private LinuxCareProperties properties(String url, String model) {
        return new LinuxCareProperties("http://127.0.0.1:8765", "fixture-only-agent-token",
                "operator", "fixture-only-password", 5000, false, "ollama", url, "fixture-key", model);
    }
}
