package io.github.juliocastro.sepainst.adapter.observability;

import java.util.List;
import java.util.Objects;

import io.github.juliocastro.sepainst.application.port.out.PassageRetriever;
import io.github.juliocastro.sepainst.domain.model.Passage;
import io.github.juliocastro.sepainst.domain.model.Question;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;

/** Measures the vector search: duration, number of passages and best similarity score. */
public class ObservedPassageRetriever implements PassageRetriever {

    private final PassageRetriever delegate;
    private final MeterRegistry registry;

    public ObservedPassageRetriever(PassageRetriever delegate, MeterRegistry registry) {
        this.delegate = Objects.requireNonNull(delegate, "delegate must not be null");
        this.registry = Objects.requireNonNull(registry, "registry must not be null");
    }

    @Override
    public List<Passage> findRelevant(Question question, int maxResults) {
        Timer.Sample sample = Timer.start(registry);
        try {
            List<Passage> passages = delegate.findRelevant(question, maxResults);
            sample.stop(registry.timer("sepainst.retrieval", "outcome", "success"));
            registry.summary("sepainst.retrieval.passages").record(passages.size());
            passages.stream().mapToDouble(Passage::score).max()
                    .ifPresent(score -> registry.summary("sepainst.retrieval.top.score").record(score));
            return passages;
        } catch (RuntimeException e) {
            sample.stop(registry.timer("sepainst.retrieval", "outcome", "error"));
            throw e;
        }
    }
}
