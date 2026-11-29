package io.github.juliocastro.sepainst.adapter.observability;

import java.util.List;
import java.util.Objects;

import io.github.juliocastro.sepainst.application.port.out.AnswerGenerator;
import io.github.juliocastro.sepainst.domain.model.GeneratedAnswer;
import io.github.juliocastro.sepainst.domain.model.ModelPricing;
import io.github.juliocastro.sepainst.domain.model.Passage;
import io.github.juliocastro.sepainst.domain.model.Question;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;

/** Measures the model call: duration, tokens consumed and estimated cost. */
public class ObservedAnswerGenerator implements AnswerGenerator {

    private final AnswerGenerator delegate;
    private final MeterRegistry registry;
    private final ModelPricing pricing;

    public ObservedAnswerGenerator(AnswerGenerator delegate, MeterRegistry registry, ModelPricing pricing) {
        this.delegate = Objects.requireNonNull(delegate, "delegate must not be null");
        this.registry = Objects.requireNonNull(registry, "registry must not be null");
        this.pricing = Objects.requireNonNull(pricing, "pricing must not be null");
    }

    @Override
    public GeneratedAnswer generate(Question question, List<Passage> passages) {
        Timer.Sample sample = Timer.start(registry);
        try {
            GeneratedAnswer answer = delegate.generate(question, passages);
            sample.stop(registry.timer("sepainst.generation", "outcome", "success"));
            registry.counter("sepainst.generation.tokens", "type", "input").increment(answer.usage().inputTokens());
            registry.counter("sepainst.generation.tokens", "type", "output").increment(answer.usage().outputTokens());
            registry.counter("sepainst.generation.cost.usd").increment(pricing.costUsd(answer.usage()));
            return answer;
        } catch (RuntimeException e) {
            sample.stop(registry.timer("sepainst.generation", "outcome", "error"));
            throw e;
        }
    }
}
