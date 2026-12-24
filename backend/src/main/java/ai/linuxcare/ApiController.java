package ai.linuxcare;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
class ApiController {
    record AssistantRequest(@NotBlank @Size(max = 2000) String question, boolean useProvider) {}
    record Settings(long sampleMillis, boolean providerConfigured) {}
    private final MonitoringService monitoring;
    private final AgentClient agent;
    private final Troubleshooting assistant;
    private final LinuxCareProperties properties;

    ApiController(MonitoringService monitoring, AgentClient agent, Troubleshooting assistant,
                  LinuxCareProperties properties) {
        this.monitoring = monitoring;
        this.agent = agent;
        this.assistant = assistant;
        this.properties = properties;
    }

    @GetMapping("/overview")
    MonitoringData.Overview overview() {
        return monitoring.overview();
    }

    @GetMapping("/history")
    List<MonitoringData.Point> history(@RequestParam(defaultValue = "15") @Min(1) @Max(1440) int minutes) {
        return monitoring.history(minutes);
    }

    @GetMapping("/processes")
    MonitoringData.Processes processes() {
        return agent.processes();
    }

    @GetMapping("/packages")
    MonitoringData.Packages packages() {
        return agent.packages();
    }

    @GetMapping("/activity")
    List<MonitoringData.Activity> activity() {
        return monitoring.activity();
    }

    @GetMapping("/settings")
    Settings settings() {
        return new Settings(properties.sampleMillis(), assistant.providerConfigured());
    }

    @GetMapping("/csrf")
    CsrfToken csrf(CsrfToken csrf) {
        return csrf;
    }

    @PostMapping("/assistant")
    Troubleshooting.Answer assistant(@RequestBody @Valid AssistantRequest request) {
        return assistant.ask(request.question().strip(), request.useProvider());
    }
}
