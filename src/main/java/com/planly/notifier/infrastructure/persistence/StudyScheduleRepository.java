package com.planly.notifier.infrastructure.persistence;

import com.planly.notifier.domain.enums.ScheduleSourceType;
import com.planly.notifier.domain.model.StudySchedule;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StudyScheduleRepository extends JpaRepository<StudySchedule, Long> {
    Optional<StudySchedule> findBySourceTypeAndExternalSlug(ScheduleSourceType sourceType, String externalSlug);
    Optional<StudySchedule> findByExternalSlug(String externalSlug);
    Optional<StudySchedule> findFirstByOrderByLastImportedAtDesc();
}
