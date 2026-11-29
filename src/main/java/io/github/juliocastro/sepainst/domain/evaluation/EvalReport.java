package io.github.juliocastro.sepainst.domain.evaluation;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;

import io.github.juliocastro.sepainst.domain.model.TokenUsage;

/** Results of a full evaluation run, with the aggregate metrics. */
public record EvalReport(Instant startedAt, String configuration, List<EvalResult> results) {

    public EvalReport {
        Objects.requireNonNull(startedAt, "startedAt must not be null");
        Objects.requireNonNull(configuration, "configuration must not be null");
        results = List.copyOf(results);
    }

    public List<EvalResult> answerable() {
        return results.stream().filter(result -> result.evalCase().answerable()).toList();
    }

    public List<EvalResult> unanswerable() {
        return results.stream().filter(result -> !result.evalCase().answerable()).toList();
    }

    /** Share of all cases that passed. */
    public double passRate() {
        return rate(results, EvalResult::passed);
    }

    /** Share of answerable cases whose expected section was retrieved (recall@k). */
    public double retrievalHitRate() {
        return rate(answerable(), EvalResult::retrievalHit);
    }

    /** Share of answerable cases whose answer cited an expected section. */
    public double citationHitRate() {
        return rate(answerable(), EvalResult::citationHit);
    }

    /** Share of answerable cases whose answer stated every expected fact. */
    public double factRate() {
        return rate(answerable(), EvalResult::allFactsFound);
    }

    /** Share of unanswerable cases correctly declined. */
    public double refusalRate() {
        return rate(unanswerable(), EvalResult::passed);
    }

    public TokenUsage totalUsage() {
        return results.stream().map(EvalResult::usage).reduce(TokenUsage.NONE, TokenUsage::plus);
    }

    /** Average tokens per question that reached the model (declined questions cost nothing). */
    public long averageTokensPerModelCall() {
        return Math.round(results.stream().map(EvalResult::usage).filter(usage -> usage.totalTokens() > 0)
                .mapToLong(TokenUsage::totalTokens).average().orElse(0));
    }

    public double totalCostUsd() {
        return results.stream().mapToDouble(EvalResult::costUsd).sum();
    }

    public long averageMillis() {
        return Math.round(results.stream().mapToLong(EvalResult::millis).average().orElse(0));
    }

    private static double rate(List<EvalResult> results, Predicate<EvalResult> condition) {
        return results.isEmpty() ? 0.0 : (double) results.stream().filter(condition).count() / results.size();
    }
}
