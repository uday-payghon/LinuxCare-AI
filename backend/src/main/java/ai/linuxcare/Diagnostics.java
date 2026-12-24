package ai.linuxcare;

import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
class Diagnostics {
    List<MonitoringData.Finding> inspect(MonitoringData.Snapshot snapshot) {
        var findings = new ArrayList<MonitoringData.Finding>();
        if (snapshot.cpuPercent() != null) {
            check(findings, "cpu", "CPU utilization", snapshot.cpuPercent(), 85, 95, "CPU and memory.md");
        }
        check(findings, "ram", "Memory utilization", snapshot.ram().percent(), 85, 95, "CPU and memory.md");
        check(findings, "disk", "Root disk utilization", snapshot.disk().percent(), 80, 90, "Storage.md");
        if (snapshot.swap().totalBytes() > 0) {
            check(findings, "swap", "Swap utilization", snapshot.swap().percent(), 60, 85, "CPU and memory.md");
        }
        return List.copyOf(findings);
    }

    private void check(List<MonitoringData.Finding> findings, String id, String label,
                       double value, int warning, int critical, String guide) {
        if (value >= warning) {
            findings.add(new MonitoringData.Finding(id, value >= critical ? "critical" : "warning", label,
                    "%s is at %.1f%% for the latest sample.".formatted(label, value), guide));
        }
    }
}
