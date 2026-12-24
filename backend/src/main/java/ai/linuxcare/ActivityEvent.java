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
@Table(name = "activity_events", indexes = @Index(columnList = "occurred_at"))
class ActivityEvent {
    @Id @GeneratedValue
    private Long id;
    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;
    @Column(nullable = false)
    private String kind;
    @Column(nullable = false)
    private String message;

    protected ActivityEvent() {}

    ActivityEvent(String kind, String message) {
        occurredAt = Instant.now();
        this.kind = kind;
        this.message = message;
    }

    MonitoringData.Activity display() {
        return new MonitoringData.Activity(occurredAt, kind, message);
    }
}

interface ActivityRepository extends JpaRepository<ActivityEvent, Long> {
    List<ActivityEvent> findTop100ByOrderByOccurredAtDescIdDesc();

    @Modifying
    @Transactional
    @Query("delete from ActivityEvent activity where activity.occurredAt < :cutoff")
    void removeBefore(Instant cutoff);
}
