package io.github.juliocastro.sepainst.domain.model;

import java.util.Objects;
import java.util.Set;

/**
 * An answer written by the model, with the passages it actually cited.
 *
 * @param text      the answer text
 * @param citations 1-based positions of the cited passages in the list the model received;
 *                  empty when the model cited nothing (typically: the passages did not answer)
 * @param usage     tokens consumed by the call
 */
public record GeneratedAnswer(String text, Set<Integer> citations, TokenUsage usage) {

    public GeneratedAnswer {
        Objects.requireNonNull(text, "text must not be null");
        citations = Set.copyOf(Objects.requireNonNull(citations, "citations must not be null"));
        usage = Objects.requireNonNullElse(usage, TokenUsage.NONE);
    }

    public GeneratedAnswer(String text, Set<Integer> citations) {
        this(text, citations, TokenUsage.NONE);
    }
}
