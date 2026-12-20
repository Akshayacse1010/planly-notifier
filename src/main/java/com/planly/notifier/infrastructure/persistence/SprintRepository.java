package com.planly.notifier.infrastructure.persistence;

import com.planly.notifier.domain.model.Sprint;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SprintRepository extends JpaRepository<Sprint, Long> {
    List<Sprint> findByScheduleIdOrderBySprintNoAsc(Long scheduleId);
    Optional<Sprint> findByScheduleIdAndExternalSprintId(Long scheduleId, long externalSprintId);
}
