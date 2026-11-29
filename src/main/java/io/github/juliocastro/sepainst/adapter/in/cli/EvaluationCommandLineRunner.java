package io.github.juliocastro.sepainst.adapter.in.cli;

import java.util.Locale;
import java.util.Objects;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;

import io.github.juliocastro.sepainst.application.port.in.RunEvaluationUseCase;
import io.github.juliocastro.sepainst.domain.evaluation.EvalReport;

/** Command-line entry point for the evaluation: {@code --eval}. */
public class EvaluationCommandLineRunner implements ApplicationRunner {

    static final String OPTION = "eval";

    private static final Logger log = LoggerFactory.getLogger(EvaluationCommandLineRunner.class);

    private final RunEvaluationUseCase evaluation;

    public EvaluationCommandLineRunner(RunEvaluationUseCase evaluation) {
        this.evaluation = Objects.requireNonNull(evaluation, "evaluation must not be null");
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!args.containsOption(OPTION)) {
            return;
        }
        EvalReport report = evaluation.run();
        log.info("Evaluation finished: {} cases, {} passed", report.results().size(), percent(report.passRate()));
        log.info("  retrieval hit {} | citation hit {} | all facts {} | declined out-of-scope {} | avg {} ms",
                percent(report.retrievalHitRate()), percent(report.citationHitRate()), percent(report.factRate()),
                percent(report.refusalRate()), report.averageMillis());
        report.results().stream().filter(result -> !result.passed())
                .forEach(result -> log.info("  FAIL {}", result.evalCase().id()));
    }

    private static String percent(double rate) {
        return String.format(Locale.ROOT, "%.0f%%", rate * 100);
    }
}
