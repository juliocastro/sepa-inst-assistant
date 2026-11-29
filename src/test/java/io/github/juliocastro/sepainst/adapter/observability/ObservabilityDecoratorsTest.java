package io.github.juliocastro.sepainst.adapter.observability;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import io.github.juliocastro.sepainst.domain.model.Answer;
import io.github.juliocastro.sepainst.domain.model.GeneratedAnswer;
import io.github.juliocastro.sepainst.domain.model.ModelPricing;
import io.github.juliocastro.sepainst.domain.model.Passage;
import io.github.juliocastro.sepainst.domain.model.Question;
import io.github.juliocastro.sepainst.domain.model.SourceReference;
import io.github.juliocastro.sepainst.domain.model.TokenUsage;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

class ObservabilityDecoratorsTest {

    private static final Question QUESTION = new Question("What is the target maximum execution time?");
    private static final SourceReference RB = new SourceReference("EPC004-16 Rulebook", "4.2.3 Maximum", 27);
    private static final ModelPricing PRICING = new ModelPricing(1.0, 4.0);

    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();

    @Test
    void retrieverRecordsDurationPassageCountAndBestScore() {
        ObservedPassageRetriever retriever = new ObservedPassageRetriever((question, k) -> List.of(
                new Passage("a", RB, 0.81), new Passage("b", RB, 0.64)), registry);

        List<Passage> passages = retriever.findRelevant(QUESTION, 10);

        assertThat(passages).hasSize(2);
        assertThat(registry.get("sepainst.retrieval").tag("outcome", "success").timer().count()).isEqualTo(1);
        assertThat(registry.get("sepainst.retrieval.passages").summary().totalAmount()).isEqualTo(2);
        assertThat(registry.get("sepainst.retrieval.top.score").summary().max()).isEqualTo(0.81);
    }

    @Test
    void generatorRecordsTokensAndEstimatedCost() {
        ObservedAnswerGenerator generator = new ObservedAnswerGenerator(
                (question, passages) -> new GeneratedAnswer("5 seconds [1]", Set.of(1), new TokenUsage(4_000, 300)),
                registry, PRICING);

        generator.generate(QUESTION, List.of());

        assertThat(registry.get("sepainst.generation").tag("outcome", "success").timer().count()).isEqualTo(1);
        assertThat(registry.get("sepainst.generation.tokens").tag("type", "input").counter().count()).isEqualTo(4_000);
        assertThat(registry.get("sepainst.generation.tokens").tag("type", "output").counter().count()).isEqualTo(300);
        assertThat(registry.get("sepainst.generation.cost.usd").counter().count()).isCloseTo(0.0052, within(1e-12));
    }

    @Test
    void generatorRecordsErrorsAndRethrows() {
        ObservedAnswerGenerator generator = new ObservedAnswerGenerator((question, passages) -> {
            throw new IllegalStateException("model unavailable");
        }, registry, PRICING);

        assertThatThrownBy(() -> generator.generate(QUESTION, List.of())).hasMessage("model unavailable");
        assertThat(registry.get("sepainst.generation").tag("outcome", "error").timer().count()).isEqualTo(1);
    }

    @Test
    void useCaseTagsEachQuestionWithItsOutcome() {
        new ObservedAskQuestionUseCase(q -> Answer.grounded("5 seconds [1]", List.of(RB), new TokenUsage(10, 2)),
                registry, PRICING).ask(QUESTION);
        new ObservedAskQuestionUseCase(q -> new Answer("Not stated.", List.of(), false, new TokenUsage(10, 2)),
                registry, PRICING).ask(QUESTION);
        new ObservedAskQuestionUseCase(q -> Answer.notFound(), registry, PRICING).ask(QUESTION);

        assertThat(registry.get("sepainst.ask").tag("outcome", "answered").timer().count()).isEqualTo(1);
        assertThat(registry.get("sepainst.ask").tag("outcome", "not_answered").timer().count()).isEqualTo(1);
        assertThat(registry.get("sepainst.ask").tag("outcome", "declined").timer().count()).isEqualTo(1);
    }

    @Test
    void useCaseRecordsErrors() {
        ObservedAskQuestionUseCase useCase = new ObservedAskQuestionUseCase(q -> {
            throw new IllegalStateException("store down");
        }, registry, PRICING);

        assertThatThrownBy(() -> useCase.ask(QUESTION)).hasMessage("store down");
        assertThat(registry.get("sepainst.ask").tag("outcome", "error").timer().count()).isEqualTo(1);
    }
}
