package com.planly.notifier.infrastructure.resources;

import static org.assertj.core.api.Assertions.assertThat;

import com.planly.notifier.domain.enums.ResourceSource;
import com.planly.notifier.infrastructure.resources.VerifiedCatalogProblemResourceResolver.CatalogEntry;
import java.util.List;
import org.junit.jupiter.api.Test;

class VerifiedCatalogProblemResourceResolverTest {

    @Test
    void prefersTakeUForwardOverLeetCodeWhenBothExist() {
        var resolver = new VerifiedCatalogProblemResourceResolver(List.of(
                new CatalogEntry("subarray-sum", "Count subarrays with given sum",
                        ResourceSource.LEETCODE, "https://leetcode.com/problems/subarray-sum-equals-k/"),
                new CatalogEntry("subarray-sum", "Count subarrays with given sum",
                        ResourceSource.TUF, "https://takeuforward.org/practice/dsa/count-subarrays-with-given-sum")
        ));

        var resolved = resolver.resolve("Count subarrays with given sum", "subarray-sum");
        assertThat(resolved).isPresent();
        assertThat(resolved.get().source()).isEqualTo(ResourceSource.TUF);
        assertThat(resolved.get().url()).isEqualTo("https://takeuforward.org/practice/dsa/count-subarrays-with-given-sum");
    }

    @Test
    void fallsBackToLeetCodeWhenTufIsAbsent() {
        var resolver = new VerifiedCatalogProblemResourceResolver(List.of(
                new CatalogEntry("two-sum", "Two Sum",
                        ResourceSource.LEETCODE, "https://leetcode.com/problems/two-sum/")
        ));

        var resolved = resolver.resolve("  Two Sum  ", "different-slug");
        assertThat(resolved).isPresent();
        assertThat(resolved.get().source()).isEqualTo(ResourceSource.LEETCODE);
    }

    @Test
    void returnsEmptyInsteadOfInventingUrlForUnknownProblem() {
        var resolver = new VerifiedCatalogProblemResourceResolver(List.of());
        assertThat(resolver.resolve("Unverified Rare Problem", "unverified-rare-problem")).isEmpty();
    }
}
