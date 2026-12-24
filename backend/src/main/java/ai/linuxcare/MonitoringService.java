package ai.linuxcare;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Service
class MonitoringService {
    private final AgentClient agent;
    private final SampleRepository samples;
    private final ActivityRepository activities;
    private final Diagnostics diagnostics;
    private final LinuxCareProperties properties;
    private final TransactionTemplate transaction;
    private volatile MonitoringData.Overview current = new MonitoringData.Overview("starting", null, List.of());

    MonitoringService(AgentClient agent, SampleRepository samples, ActivityRepository activities,
                      Diagnostics diagnostics, LinuxCareProperties properties, PlatformTransactionManager manager) {
        this.agent = agent;
        this.samples = samples;
        this.activities = activities;
        this.diagnostics = diagnostics;
        this.properties = properties;
        transaction = new TransactionTemplate(manager);
    }

    @Scheduled(fixedDelayString = "${linuxcare.sample-millis}")
    void scheduledPoll() {
        if (properties.samplingEnabled()) {
            poll();
        }
    }

    synchronized void poll() {
        MonitoringData.Overview previous = current;
        MonitoringData.Snapshot snapshot;
        try {
            snapshot = agent.snapshot();
        } catch (AgentUnavailableException exception) {
            if (!"offline".equals(previous.agentStatus())) {
                activities.save(new ActivityEvent("agent", "Monitoring agent became unavailable"));
            }
            current = new MonitoringData.Overview("offline", previous.snapshot(), previous.findings());
            return;
        }
        var findings = diagnostics.inspect(snapshot);
        transaction.executeWithoutResult(status -> saveSample(snapshot, previous, findings));
        current = new MonitoringData.Overview("online", snapshot, findings);
    }

    private void saveSample(MonitoringData.Snapshot snapshot, MonitoringData.Overview previous,
                            List<MonitoringData.Finding> findings) {
        samples.save(new Sample(snapshot));
        if (!"online".equals(previous.agentStatus())) {
            activities.save(new ActivityEvent("agent", "Monitoring agent connected"));
        }
        Map<String, String> oldSeverity = previous.findings().stream()
                .collect(Collectors.toMap(MonitoringData.Finding::id, MonitoringData.Finding::severity));
        for (var finding : findings) {
            String prior = oldSeverity.remove(finding.id());
            if (!finding.severity().equals(prior)) {
                activities.save(new ActivityEvent("diagnostic", finding.title() + " reached " + finding.severity()));
            }
        }
        oldSeverity.keySet().forEach(id -> activities.save(new ActivityEvent("diagnostic", id + " alert cleared")));
    }

    @Scheduled(fixedDelay = 3600000)
    void prune() {
        samples.removeBefore(Instant.now().minus(Duration.ofHours(24)));
        activities.removeBefore(Instant.now().minus(Duration.ofDays(30)));
    }

    MonitoringData.Overview overview() {
        return current;
    }

    List<MonitoringData.Point> history(int minutes) {
        return samples.findBySampledAtGreaterThanEqualOrderBySampledAtAsc(
                Instant.now().minus(Duration.ofMinutes(minutes))).stream().map(Sample::point).toList();
    }

    List<MonitoringData.Activity> activity() {
        return activities.findTop100ByOrderByOccurredAtDescIdDesc().stream().map(ActivityEvent::display).toList();
    }
}
