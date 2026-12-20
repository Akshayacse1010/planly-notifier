package com.planly.notifier.domain.port;

import com.planly.notifier.domain.enums.ResourceSource;
import java.util.Optional;

/**
 * Resolves verified problem resource URLs (preferring Take U Forward, falling back to LeetCode).
 * Implementations must never fabricate or guess problem URLs.
 */
public interface ProblemResourceResolver {

    Optional<ResolvedProblemLink> resolve(String title, String contentSlug);

    record ResolvedProblemLink(
            String url,
            ResourceSource source,
            String verifiedTitle
    ) {}
}
