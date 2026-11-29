package io.github.juliocastro.sepainst.adapter.in.cli;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;

import io.github.juliocastro.sepainst.domain.evaluation.EvalReport;

class EvaluationCommandLineRunnerTest {

    private final AtomicInteger runs = new AtomicInteger();
    private final EvaluationCommandLineRunner runner = new EvaluationCommandLineRunner(() -> {
        runs.incrementAndGet();
        return new EvalReport(Instant.now(), "test", List.of());
    });

    @Test
    void runsTheEvaluationOnlyWithTheEvalOption() {
        runner.run(new DefaultApplicationArguments());
        assertThat(runs).hasValue(0);

        runner.run(new DefaultApplicationArguments("--eval"));
        assertThat(runs).hasValue(1);
    }
}
