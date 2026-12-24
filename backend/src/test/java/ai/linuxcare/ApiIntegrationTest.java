package ai.linuxcare;

import static org.hamcrest.Matchers.hasItems;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:linuxcare-test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "linuxcare.username=operator",
        "linuxcare.password=fixture-only-password",
        "linuxcare.agent-token=fixture-only-agent-token",
        "linuxcare.sampling-enabled=false",
        "linuxcare.ai-provider=ollama",
        "linuxcare.ai-url=http://127.0.0.1:1/api/chat",
        "linuxcare.ai-model=fixture-local-model"
})
@AutoConfigureMockMvc
class ApiIntegrationTest {
    private static final String AUTH = "Basic " + Base64.getEncoder().encodeToString(
            "operator:fixture-only-password".getBytes(StandardCharsets.UTF_8));

    @Autowired MockMvc mvc;
    @Autowired MonitoringService monitoring;
    @Autowired ObjectMapper json;
    @TestBean(methodName = "fakeAgent") AgentClient agent;

    static AgentClient fakeAgent() {
        return new FakeAgent();
    }

    static class FakeAgent implements AgentClient {
        MonitoringData.Snapshot sample;

        @Override
        public MonitoringData.Snapshot snapshot() {
            if (sample == null) {
                throw new AgentUnavailableException();
            }
            return sample;
        }

        @Override
        public MonitoringData.Processes processes() {
            throw new AgentUnavailableException();
        }

        @Override
        public MonitoringData.Packages packages() {
            return new MonitoringData.Packages("dpkg", 0, List.of());
        }
    }

    @Test
    void overviewAndHistoryReflectSamplesAndAgentOutages() throws Exception {
        FakeAgent mock = (FakeAgent) agent;
        mock.sample = new MonitoringData.Snapshot(Instant.now(),
                new MonitoringData.Host("test-host", "Linux", "Test OS", "aarch64", 4), 88.0,
                new MonitoringData.Usage(1000, 250), new MonitoringData.Usage(1000, 500),
                new MonitoringData.Usage(0, 0), List.of(1.0, 1.1, 1.2));
        monitoring.poll();
        mvc.perform(get("/api/overview").header("Authorization", AUTH))
                .andExpect(status().isOk()).andExpect(jsonPath("$.agentStatus").value("online"))
                .andExpect(jsonPath("$.findings[0].id").value("cpu"));
        mvc.perform(get("/api/history").header("Authorization", AUTH))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].ram").value(25.0));
        mock.sample = null;
        monitoring.poll();
        mvc.perform(get("/api/overview").header("Authorization", AUTH))
                .andExpect(status().isOk()).andExpect(jsonPath("$.agentStatus").value("offline"))
                .andExpect(jsonPath("$.snapshot.host.hostname").value("test-host"));
        mvc.perform(get("/api/activity").header("Authorization", AUTH))
                .andExpect(status().isOk()).andExpect(jsonPath("$[*].kind", hasItems("agent", "diagnostic")));
        mvc.perform(get("/api/processes").header("Authorization", AUTH))
                .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.detail").exists());
    }

    @Test
    void validatesAuthenticationInputsAndCsrfThenReturnsOfflineGuidance() throws Exception {
        mvc.perform(get("/api/overview")).andExpect(status().isUnauthorized());
        mvc.perform(get("/openapi.json")).andExpect(status().isOk())
                .andExpect(jsonPath("$.openapi").value("3.1.0"))
                .andExpect(jsonPath("$.paths['/api/assistant'].post").exists());
        mvc.perform(get("/api/history?minutes=0").header("Authorization", AUTH))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.detail").exists());
        mvc.perform(post("/api/assistant").header("Authorization", AUTH)
                .contentType("application/json").content("{\"question\":\"disk full\"}"))
                .andExpect(status().isForbidden());

        var csrf = mvc.perform(get("/api/csrf").header("Authorization", AUTH))
                .andExpect(status().isOk()).andReturn();
        MockHttpSession session = (MockHttpSession) csrf.getRequest().getSession(false);
        var token = json.readTree(csrf.getResponse().getContentAsString());
        String header = token.get("headerName").asText();
        mvc.perform(post("/api/assistant").session(session).header("Authorization", AUTH)
                .header(header, token.get("token").asText()).contentType("application/json")
                .content("{\"question\":\" \"}")).andExpect(status().isBadRequest());
        mvc.perform(post("/api/assistant").session(session).header("Authorization", AUTH)
                .header(header, token.get("token").asText()).contentType("application/json")
                .content("{\"question\":\"disk full\"}")).andExpect(status().isOk())
                .andExpect(jsonPath("$.mode").value("offline"))
                .andExpect(jsonPath("$.sources[0]").value("Storage.md"));
        mvc.perform(post("/api/assistant").session(session).header("Authorization", AUTH)
                .header(header, token.get("token").asText()).contentType("application/json")
                .content("{\"question\":\"disk full\",\"useProvider\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mode").value("fallback"))
                .andExpect(jsonPath("$.sources[0]").value("Storage.md"));
    }
}
