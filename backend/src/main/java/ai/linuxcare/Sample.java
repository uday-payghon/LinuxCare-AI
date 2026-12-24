package ai.linuxcare;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

@Entity
@Table(name = "metric_samples", indexes = @Index(columnList = "sampled_at"))
class Sample {
    @Id @GeneratedValue
    private Long id;
    @Column(name = "sampled_at", nullable = false)
    private Instant sampledAt;
    private Double cpu;
    private double ram;
    private double disk;
    private double swap;

    protected Sample() {}

    Sample(MonitoringData.Snapshot snapshot) {
        sampledAt = snapshot.sampledAt();
        cpu = snapshot.cpuPercent();
        ram = snapshot.ram().percent();
        disk = snapshot.disk().percent();
        swap = snapshot.swap().percent();
    }

    MonitoringData.Point point() {
        return new MonitoringData.Point(sampledAt, cpu, ram, disk, swap);
    }
}

interface SampleRepository extends JpaRepository<Sample, Long> {
    List<Sample> findBySampledAtGreaterThanEqualOrderBySampledAtAsc(Instant start);

    @Modifying
    @Transactional
    @Query("delete from Sample sample where sample.sampledAt < :cutoff")
    void removeBefore(Instant cutoff);
}
