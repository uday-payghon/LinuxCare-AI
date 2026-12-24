package ai.linuxcare;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

interface AgentClient {
    MonitoringData.Snapshot snapshot();
    MonitoringData.Processes processes();
    MonitoringData.Packages packages();
}

@Component
class HttpAgentClient implements AgentClient {
    private final RestClient client;

    @Autowired
    HttpAgentClient(RestClient.Builder builder, LinuxCareProperties properties) {
        this(configure(builder.requestFactory(transport()), properties).build());
    }

    HttpAgentClient(RestClient client) {
        this.client = client;
    }

    static RestClient.Builder configure(RestClient.Builder builder, LinuxCareProperties properties) {
        URI endpoint = URI.create(properties.agentUrl());
        if (!LinuxCareProperties.isLoopback(endpoint) || !"http".equals(endpoint.getScheme())
                || endpoint.getUserInfo() != null || endpoint.getQuery() != null
                || endpoint.getFragment() != null || !endpoint.getPath().matches("/?")) {
            throw new IllegalArgumentException("The agent URL must be a loopback HTTP origin");
        }
        return builder.baseUrl(endpoint.toString().replaceFirst("/$", ""))
                .defaultHeaders(headers -> headers.setBearerAuth(properties.agentToken()));
    }

    private static JdkClientHttpRequestFactory transport() {
        var transport = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(2)).build());
        transport.setReadTimeout(Duration.ofSeconds(10));
        return transport;
    }

    @Override
    public MonitoringData.Snapshot snapshot() {
        return get("/v1/snapshot", MonitoringData.Snapshot.class);
    }

    @Override
    public MonitoringData.Processes processes() {
        return get("/v1/processes", MonitoringData.Processes.class);
    }

    @Override
    public MonitoringData.Packages packages() {
        return get("/v1/packages", MonitoringData.Packages.class);
    }

    private <T> T get(String path, Class<T> result) {
        try {
            T payload = client.get().uri(path).retrieve().body(result);
            if (payload == null) {
                throw new AgentUnavailableException();
            }
            return payload;
        } catch (RestClientException exception) {
            throw new AgentUnavailableException();
        }
    }
}

class AgentUnavailableException extends RuntimeException {
    AgentUnavailableException() {
        super("The monitoring agent is unavailable. Check its process, URL and token.");
    }
}
