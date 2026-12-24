package ai.linuxcare;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServiceUnavailable;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class AgentClientTest {
    @Test
    void decodesPythonAgentPayloadAndHandlesOutage() {
        var properties = new LinuxCareProperties("http://127.0.0.1:8765/", "fixture-only-agent-token",
                "operator", "fixture-only-password", 5000, false, "", "", "", "");
        var builder = HttpAgentClient.configure(RestClient.builder(), properties);
        var server = MockRestServiceServer.bindTo(builder).build();
        var client = new HttpAgentClient(builder.build());

        server.expect(requestTo("http://127.0.0.1:8765/v1/snapshot"))
                .andExpect(header("Authorization", "Bearer fixture-only-agent-token"))
                .andRespond(withSuccess("""
                        {
                          "sampledAt": "2026-12-01T08:00:00+00:00",
                          "host": {"hostname": "test", "system": "Linux", "release": "Debian",
                                   "architecture": "aarch64", "cores": 4},
                          "cpuPercent": null,
                          "ram": {"totalBytes": 1024, "usedBytes": 512},
                          "disk": {"totalBytes": 4096, "usedBytes": 2048},
                          "swap": {"totalBytes": 0, "usedBytes": 0},
                          "load": [0.1, 0.03, 0.0]
                        }
                        """, MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://127.0.0.1:8765/v1/packages")).andRespond(withServiceUnavailable());
        var sample = client.snapshot();
        assertThat(sample.sampledAt()).isEqualTo(Instant.parse("2026-12-01T08:00:00Z"));
        assertThat(sample.cpuPercent()).isNull();
        assertThat(sample.ram().percent()).isEqualTo(50);
        assertThatThrownBy(client::packages).isInstanceOf(AgentUnavailableException.class);
        server.verify();
    }
}
