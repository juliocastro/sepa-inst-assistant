package io.github.juliocastro.sepainst.adapter.observability;

import java.util.Locale;
import java.util.Objects;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.github.juliocastro.sepainst.application.port.in.AskQuestionUseCase;
import io.github.juliocastro.sepainst.domain.model.Answer;
import io.github.juliocastro.sepainst.domain.model.ModelPricing;
import io.github.juliocastro.sepainst.domain.model.Question;
import io.github.juliocastro.sepainst.domain.model.TokenUsage;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;

/**
 * Measures every question end to end and writes one log line per answer. The question text is
 * not logged: only its length, the outcome, the sources, the tokens and the estimated cost.
 */
public class ObservedAskQuestionUseCase implements AskQuestionUseCase {

    private static final Logger log = LoggerFactory.getLogger(ObservedAskQuestionUseCase.class);

    private final AskQuestionUseCase delegate;
    private final MeterRegistry registry;
    private final ModelPricing pricing;

    public ObservedAskQuestionUseCase(AskQuestionUseCase delegate, MeterRegistry registry, ModelPricing pricing) {
        this.delegate = Objects.requireNonNull(delegate, "delegate must not be null");
        this.registry = Objects.requireNonNull(registry, "registry must not be null");
        this.pricing = Objects.requireNonNull(pricing, "pricing must not be null");
    }

    @Override
    public Answer ask(Question question) {
        long start = System.nanoTime();
        Timer.Sample sample = Timer.start(registry);
        try {
            Answer answer = delegate.ask(question);
            String outcome = outcome(answer);
            sample.stop(registry.timer("sepainst.ask", "outcome", outcome));
            log.info("ask outcome={} sources={} inputTokens={} outputTokens={} costUsd={} questionChars={} ms={}",
                    outcome, answer.sources().size(), answer.usage().inputTokens(), answer.usage().outputTokens(),
                    String.format(Locale.ROOT, "%.6f", pricing.costUsd(answer.usage())),
                    question.text().length(), (System.nanoTime() - start) / 1_000_000);
            return answer;
        } catch (RuntimeException e) {
            sample.stop(registry.timer("sepainst.ask", "outcome", "error"));
            log.warn("ask outcome=error error={} questionChars={} ms={}", e.getClass().getSimpleName(),
                    question.text().length(), (System.nanoTime() - start) / 1_000_000);
            throw e;
        }
    }

    static String outcome(Answer answer) {
        if (answer.grounded()) {
            return "answered";
        }
        return TokenUsage.NONE.equals(answer.usage()) ? "declined" : "not_answered";
    }
}
