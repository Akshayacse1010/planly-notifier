package com.planly.notifier.infrastructure.resources;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.planly.notifier.domain.enums.ResourceSource;
import com.planly.notifier.domain.port.ProblemResourceResolver;
import com.planly.notifier.infrastructure.config.AppProperties;
import java.io.IOException;
import java.io.InputStream;
import java.util.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Component;

/**
 * Resolves problem URLs strictly from a curated, verified catalog JSON file.
 * Always prefers Take U Forward (TUF) over LeetCode when both exist.
 * Never invents URLs or guesses problem slugs.
 */
@Component
public class VerifiedCatalogProblemResourceResolver implements ProblemResourceResolver {

    private static final Logger log = LoggerFactory.getLogger(VerifiedCatalogProblemResourceResolver.class);

    private final Map<String, ResolvedProblemLink> bySlug;
    private final Map<String, ResolvedProblemLink> byNormalizedTitle;

    @Autowired
    public VerifiedCatalogProblemResourceResolver(ObjectMapper objectMapper,
                                                  ResourceLoader resourceLoader,
                                                  AppProperties properties) {
        Map<String, ResolvedProblemLink> slugIndex = new HashMap<>();
        Map<String, ResolvedProblemLink> titleIndex = new HashMap<>();

        String catalogPath = properties.resources().catalogPath();
        Resource resource = resourceLoader.getResource(catalogPath);
        if (resource.exists()) {
            try (InputStream is = resource.getInputStream()) {
                List<CatalogEntry> entries = objectMapper.readValue(is, new TypeReference<>() {});
                for (CatalogEntry entry : entries) {
                    if (entry.url() == null || entry.url().isBlank() || entry.source() == null) {
                        continue;
                    }
                    ResolvedProblemLink candidate = new ResolvedProblemLink(
                            entry.url().trim(),
                            entry.source(),
                            entry.title() == null ? null : entry.title().trim()
                    );
                    if (entry.slug() != null && !entry.slug().isBlank()) {
                        putPreferred(slugIndex, entry.slug().trim().toLowerCase(Locale.ROOT), candidate);
                    }
                    if (entry.title() != null && !entry.title().isBlank()) {
                        putPreferred(titleIndex, normalizeTitle(entry.title()), candidate);
                    }
                }
                log.info("Loaded verified problem link catalog entries={} slugIndex={} titleIndex={}",
                        entries.size(), slugIndex.size(), titleIndex.size());
            } catch (IOException ex) {
                log.warn("Failed to read problem links catalog from {}: {}", catalogPath, ex.getMessage());
            }
        } else {
            log.warn("Problem links catalog not found at {}; tasks will remain unlinked until resolved", catalogPath);
        }

        this.bySlug = Map.copyOf(slugIndex);
        this.byNormalizedTitle = Map.copyOf(titleIndex);
    }

    /**
     * Package-private constructor for unit tests.
     */
    VerifiedCatalogProblemResourceResolver(List<CatalogEntry> entries) {
        Map<String, ResolvedProblemLink> slugIndex = new HashMap<>();
        Map<String, ResolvedProblemLink> titleIndex = new HashMap<>();
        for (CatalogEntry entry : entries) {
            ResolvedProblemLink candidate = new ResolvedProblemLink(entry.url(), entry.source(), entry.title());
            if (entry.slug() != null && !entry.slug().isBlank()) {
                putPreferred(slugIndex, entry.slug().trim().toLowerCase(Locale.ROOT), candidate);
            }
            if (entry.title() != null && !entry.title().isBlank()) {
                putPreferred(titleIndex, normalizeTitle(entry.title()), candidate);
            }
        }
        this.bySlug = Map.copyOf(slugIndex);
        this.byNormalizedTitle = Map.copyOf(titleIndex);
    }

    @Override
    public Optional<ResolvedProblemLink> resolve(String title, String contentSlug) {
        if (contentSlug != null && !contentSlug.isBlank()) {
            ResolvedProblemLink slugMatch = bySlug.get(contentSlug.trim().toLowerCase(Locale.ROOT));
            if (slugMatch != null) {
                return Optional.of(slugMatch);
            }
        }
        if (title != null && !title.isBlank()) {
            ResolvedProblemLink titleMatch = byNormalizedTitle.get(normalizeTitle(title));
            if (titleMatch != null) {
                return Optional.of(titleMatch);
            }
        }
        return Optional.empty();
    }

    private static void putPreferred(Map<String, ResolvedProblemLink> index,
                                     String key,
                                     ResolvedProblemLink candidate) {
        ResolvedProblemLink existing = index.get(key);
        if (existing == null || priority(candidate.source()) < priority(existing.source())) {
            index.put(key, candidate);
        }
    }

    private static int priority(ResourceSource source) {
        return switch (source) {
            case TUF -> 0;
            case MANUAL -> 1;
            case LEETCODE -> 2;
        };
    }

    static String normalizeTitle(String title) {
        return title.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", " ")
                .trim();
    }

    record CatalogEntry(String slug, String title, ResourceSource source, String url) {}
}
