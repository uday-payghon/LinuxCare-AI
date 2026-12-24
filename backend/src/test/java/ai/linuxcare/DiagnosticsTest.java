package ai.linuxcare;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class DiagnosticsTest {
    @Test
    void reportsCriticalCpuAndStorageWithoutAlertingOnUnconfiguredSwap() {
        var snapshot = new MonitoringData.Snapshot(Instant.now(), null, 95.0,
                new MonitoringData.Usage(100, 48), new MonitoringData.Usage(100, 90),
                new MonitoringData.Usage(0, 0), List.of());
        assertThat(new Diagnostics().inspect(snapshot))
                .extracting(MonitoringData.Finding::id).containsExactly("cpu", "disk");
        assertThat(new Diagnostics().inspect(snapshot)).allMatch(finding -> finding.severity().equals("critical"));
    }

    @Test
    void ranksTrustedGuidesAndFallsBackOnUnfamiliarQuestions() throws Exception {
        var guides = new TrustedGuides();
        assertThat(guides.retrieve("why is disk storage full?").getFirst().name()).isEqualTo("Storage.md");
        assertThat(guides.retrieve("abcxyz").getFirst().name()).isEqualTo("First checks.md");
    }
}
