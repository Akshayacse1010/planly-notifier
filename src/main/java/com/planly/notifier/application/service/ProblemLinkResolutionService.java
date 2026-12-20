package com.planly.notifier.application.service;

import com.planly.notifier.domain.enums.LinkResolutionStatus;
import com.planly.notifier.domain.model.StudyTask;
import com.planly.notifier.domain.port.ProblemResourceResolver;
import com.planly.notifier.domain.port.TimeProvider;
import com.planly.notifier.infrastructure.persistence.StudyTaskRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Separates batch problem resource resolution from daily email generation.
 */
@Service
public class ProblemLinkResolutionService {

    private static final Logger log = LoggerFactory.getLogger(ProblemLinkResolutionService.class);

    private final StudyTaskRepository taskRepository;
    private final ProblemResourceResolver resolver;
    private final TimeProvider timeProvider;

    public ProblemLinkResolutionService(StudyTaskRepository taskRepository,
                                        ProblemResourceResolver resolver,
                                        TimeProvider timeProvider) {
        this.taskRepository = taskRepository;
        this.resolver = resolver;
        this.timeProvider = timeProvider;
    }

    @Transactional
    public ResolutionSummary resolveUnlinkedTasks() {
        List<StudyTask> unlinked = taskRepository.findByLinkStatus(LinkResolutionStatus.UNLINKED);
        Instant now = timeProvider.now();
        int resolvedCount = 0;

        for (StudyTask task : unlinked) {
            Optional<ProblemResourceResolver.ResolvedProblemLink> match =
                    resolver.resolve(task.getTitle(), task.getContentSlug());
            if (match.isPresent()) {
                ProblemResourceResolver.ResolvedProblemLink link = match.get();
                task.applyResolvedLink(link.url(), link.source(), link.verifiedTitle(), now);
                taskRepository.save(task);
                resolvedCount++;
            }
        }

        log.info("Batch problem link resolution completed checked={} newlyResolved={} remainingUnlinked={}",
                unlinked.size(), resolvedCount, unlinked.size() - resolvedCount);
        return new ResolutionSummary(unlinked.size(), resolvedCount, unlinked.size() - resolvedCount);
    }

    public record ResolutionSummary(int checked, int newlyResolved, int remainingUnlinked) {}
}
