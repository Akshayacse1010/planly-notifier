package com.planly.notifier.application.service;

import com.planly.notifier.domain.model.MotivationalQuote;
import com.planly.notifier.infrastructure.persistence.MotivationalQuoteRepository;
import java.time.LocalDate;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Selects motivational quotes using least-recently-used rotation to avoid frequent repetition.
 * Kept strictly separate from email formatting.
 */
@Service
public class QuoteSelectionService {

    private static final MotivationalQuote FALLBACK_QUOTE = new MotivationalQuote(
            "Small daily improvements over time lead to stunning results.",
            null,
            java.time.Instant.EPOCH
    );

    private final MotivationalQuoteRepository quoteRepository;

    public QuoteSelectionService(MotivationalQuoteRepository quoteRepository) {
        this.quoteRepository = quoteRepository;
    }

    /**
     * Reads the next quote in rotation without mutating usage counters (used for previews / dry runs).
     */
    @Transactional(readOnly = true)
    public QuoteView peekNextQuote() {
        MotivationalQuote quote = quoteRepository.findNextQuoteForRotation().orElse(FALLBACK_QUOTE);
        return new QuoteView(quote.getId(), quote.getQuoteText(), quote.getAuthor());
    }

    /**
     * Reserves the next quote in rotation and records {@code date} as its last used date.
     */
    @Transactional
    public QuoteView selectAndMarkUsed(LocalDate date) {
        Optional<MotivationalQuote> quoteOpt = quoteRepository.findNextQuoteForRotation();
        if (quoteOpt.isEmpty()) {
            return new QuoteView(null, FALLBACK_QUOTE.getQuoteText(), FALLBACK_QUOTE.getAuthor());
        }
        MotivationalQuote quote = quoteOpt.get();
        quote.markUsedOn(date);
        quoteRepository.save(quote);
        return new QuoteView(quote.getId(), quote.getQuoteText(), quote.getAuthor());
    }

    public record QuoteView(Long id, String text, String author) {}
}
