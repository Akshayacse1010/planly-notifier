package com.planly.notifier.infrastructure.persistence;

import com.planly.notifier.domain.model.PlanDay;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PlanDayRepository extends JpaRepository<PlanDay, Long> {

    List<PlanDay> findByScheduleId(Long scheduleId);

    List<PlanDay> findByScheduleIdOrderByCalendarDateAsc(Long scheduleId);

    @Query("""
            SELECT d FROM PlanDay d
            JOIN FETCH d.sprint s
            JOIN FETCH d.schedule sc
            WHERE sc.id = :scheduleId AND d.calendarDate = :date
            """)
    Optional<PlanDay> findByScheduleIdAndCalendarDateWithContext(@Param("scheduleId") Long scheduleId,
                                                                 @Param("date") LocalDate date);

    @Query("""
            SELECT d FROM PlanDay d
            JOIN FETCH d.sprint s
            JOIN FETCH d.schedule sc
            WHERE d.calendarDate = :date
            ORDER BY sc.lastImportedAt DESC
            """)
    List<PlanDay> findAllByCalendarDateWithContext(@Param("date") LocalDate date);
}
