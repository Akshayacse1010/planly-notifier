package com.planly.notifier.infrastructure.persistence;

import com.planly.notifier.domain.enums.LinkResolutionStatus;
import com.planly.notifier.domain.model.StudyTask;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StudyTaskRepository extends JpaRepository<StudyTask, Long> {
    List<StudyTask> findByScheduleId(Long scheduleId);
    List<StudyTask> findByPlanDayIdOrderBySortOrderAscIdAsc(Long planDayId);
    List<StudyTask> findByLinkStatus(LinkResolutionStatus linkStatus);
    Optional<StudyTask> findByExternalTaskId(long externalTaskId);
    long countByScheduleId(Long scheduleId);
}
