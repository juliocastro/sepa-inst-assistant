package io.github.juliocastro.sepainst.domain.evaluation;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import io.github.juliocastro.sepainst.domain.model.SourceReference;

/**
 * One question of the evaluation set, with what a correct answer looks like.
 *
 * @param id               stable identifier, used in reports
 * @param question         the question to ask
 * @param answerable       {@code false} for questions outside the documents, which must be declined
 * @param expectedDocument part of the title of the document the answer must come from
 * @param expectedSections section numbers where the answer is ("4.2.3" matches "4.2.3 Maximum ...")
 * @param mustContain      facts the answer must state; "a|b" accepts either a or b, case-insensitive
 */
public record EvalCase(String id, String question, boolean answerable, String expectedDocument,
                       List<String> expectedSections, List<String> mustContain) {

    public EvalCase {
        Objects.requireNonNull(id, "id must not be null");
        Objects.requireNonNull(question, "question must not be null");
        expectedSections = List.copyOf(Objects.requireNonNullElse(expectedSections, List.of()));
        mustContain = List.copyOf(Objects.requireNonNullElse(mustContain, List.of()));
        if (answerable && (expectedDocument == null || expectedDocument.isBlank() || expectedSections.isEmpty())) {
            throw new IllegalArgumentException(
                    "Answerable case '" + id + "' needs an expected document and at least one section");
        }
    }

    /** Whether a source is where this case expects the answer to be. */
    public boolean isExpectedSource(SourceReference source) {
        if (expectedDocument == null || !source.document().contains(expectedDocument) || source.section() == null) {
            return false;
        }
        return expectedSections.stream().anyMatch(expected ->
                source.section().equals(expected)
                        || source.section().startsWith(expected + " ")
                        || source.section().startsWith(expected + "."));
    }

    /** Facts of {@link #mustContain()} that the answer states. */
    public List<String> factsFoundIn(String answer) {
        String text = answer.toLowerCase(Locale.ROOT);
        return mustContain.stream()
                .filter(fact -> Arrays.stream(fact.split("\\|"))
                        .map(alternative -> alternative.strip().toLowerCase(Locale.ROOT))
                        .anyMatch(text::contains))
                .toList();
    }
}
