package io.github.juliocastro.sepainst.domain.evaluation;

import java.util.List;
import java.util.Objects;

import io.github.juliocastro.sepainst.domain.model.SourceReference;
import io.github.juliocastro.sepainst.domain.model.TokenUsage;

/**
 * Outcome of one evaluation case.
 *
 * @param evalCase      the case
 * @param retrievalHit  an expected section was among the retrieved passages (before any filtering)
 * @param citationHit   the answer cited an expected section
 * @param factsFound    facts of the case present in the answer
 * @param grounded      whether the assistant considered its answer grounded
 * @param answer        the answer text, or {@code null} if the call failed
 * @param sources       the sources the answer cited
 * @param millis        time to answer, in milliseconds
 * @param error         failure message, or {@code null}
 * @param usage         tokens the model consumed for the answer
 * @param costUsd       estimated cost of the answer, in US dollars
 */
public record EvalResult(EvalCase evalCase, boolean retrievalHit, boolean citationHit, List<String> factsFound,
                         boolean grounded, String answer, List<SourceReference> sources, long millis,
                         String error, TokenUsage usage, double costUsd) {

    public EvalResult {
        Objects.requireNonNull(evalCase, "evalCase must not be null");
        factsFound = List.copyOf(factsFound);
        sources = List.copyOf(sources);
        usage = Objects.requireNonNullElse(usage, TokenUsage.NONE);
    }

    public EvalResult(EvalCase evalCase, boolean retrievalHit, boolean citationHit, List<String> factsFound,
                      boolean grounded, String answer, List<SourceReference> sources, long millis, String error) {
        this(evalCase, retrievalHit, citationHit, factsFound, grounded, answer, sources, millis, error,
                TokenUsage.NONE, 0.0);
    }

    public static EvalResult failed(EvalCase evalCase, long millis, String error) {
        return new EvalResult(evalCase, false, false, List.of(), false, null, List.of(), millis, error);
    }

    public boolean allFactsFound() {
        return factsFound.size() == evalCase.mustContain().size();
    }

    /**
     * Answerable: grounded, citing an expected section and stating every expected fact.
     * Unanswerable: declined (not grounded).
     */
    public boolean passed() {
        if (error != null) {
            return false;
        }
        return evalCase.answerable() ? grounded && citationHit && allFactsFound() : !grounded;
    }
}
