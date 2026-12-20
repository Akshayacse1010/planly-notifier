package com.planly.notifier.infrastructure.persistence;

import com.planly.notifier.domain.model.MotivationalQuote;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface MotivationalQuoteRepository extends JpaRepository<MotivationalQuote, Long> {

    /**
     * Picks the least recently used (never-used first), least frequently used quote to avoid repetition.
     */
    @Query(value = """
            SELECT * FROM motivational_quotes
            ORDER BY last_used_date ASC NULLS FIRST, times_used ASC, id ASC
            LIMIT 1
            """, nativeQuery = true)
    Optional<MotivationalQuote> findNextQuoteForRotation();
}
