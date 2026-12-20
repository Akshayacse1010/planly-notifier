package com.planly.notifier.domain.model;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "motivational_quotes",
        uniqueConstraints = @UniqueConstraint(name = "uq_motivational_quote_text", columnNames = "quote_text"))
public class MotivationalQuote {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "quote_text", nullable = false)
    private String quoteText;

    @Column(name = "author", length = 160)
    private String author;

    @Column(name = "times_used", nullable = false)
    private int timesUsed;

    @Column(name = "last_used_date")
    private LocalDate lastUsedDate;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected MotivationalQuote() {
    }

    public MotivationalQuote(String quoteText, String author, Instant now) {
        this.quoteText = quoteText;
        this.author = (author == null || author.isBlank()) ? null : author.trim();
        this.timesUsed = 0;
        this.createdAt = now;
    }

    public void markUsedOn(LocalDate date) {
        this.timesUsed += 1;
        this.lastUsedDate = date;
    }

    public Long getId() { return id; }
    public String getQuoteText() { return quoteText; }
    public String getAuthor() { return author; }
    public int getTimesUsed() { return timesUsed; }
    public LocalDate getLastUsedDate() { return lastUsedDate; }
    public Instant getCreatedAt() { return createdAt; }
}
