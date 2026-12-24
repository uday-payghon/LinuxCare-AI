package ai.linuxcare;

import java.time.Instant;
import java.util.List;

final class MonitoringData {
    private MonitoringData() {}

    record Host(String hostname, String system, String release, String architecture, int cores) {}

    record Usage(long totalBytes, long usedBytes) {
        double percent() {
            return totalBytes > 0 ? usedBytes * 100.0 / totalBytes : 0;
        }
    }

    record Snapshot(Instant sampledAt, Host host, Double cpuPercent, Usage ram, Usage disk, Usage swap,
                    List<Double> load) {}

    record Process(int pid, double cpuPercent, double memoryPercent, String name) {}

    record Processes(int total, List<Process> items) {}

    record InstalledPackage(String name, String version) {}

    record Packages(String manager, int total, List<InstalledPackage> items) {}

    record Point(Instant time, Double cpu, double ram, double disk, double swap) {}

    record Finding(String id, String severity, String title, String detail, String guide) {}

    record Activity(Instant time, String kind, String message) {}

    record Overview(String agentStatus, Snapshot snapshot, List<Finding> findings) {}
}
