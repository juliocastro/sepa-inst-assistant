package io.github.juliocastro.sepainst.application.service;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import io.github.juliocastro.sepainst.application.port.in.AskQuestionUseCase;
import io.github.juliocastro.sepainst.application.port.in.RunEvaluationUseCase;
import io.github.juliocastro.sepainst.application.port.out.EvalCaseSource;
import io.github.juliocastro.sepainst.application.port.out.EvalReportWriter;
import io.github.juliocastro.sepainst.application.port.out.PassageRetriever;
import io.github.juliocastro.sepainst.domain.evaluation.EvalCase;
import io.github.juliocastro.sepainst.domain.evaluation.EvalReport;
import io.github.juliocastro.sepainst.domain.evaluation.EvalResult;
import io.github.juliocastro.sepainst.domain.model.Answer;
import io.github.juliocastro.sepainst.domain.model.ModelPricing;
import io.github.juliocastro.sepainst.domain.model.Passage;
import io.github.juliocastro.sepainst.domain.model.Question;

/**
 * Asks every question of the evaluation set through the real use case and scores the answers.
 * Retrieval is also measured on its own, before any filtering, to tell search problems apart from
 * generation problems. One failing case never stops the run.
 */
public class EvaluationService implements RunEvaluationUseCase {

    /** JDK logging keeps this layer free of frameworks; Spring Boot routes it to the application log. */
    private static final Logger log = System.getLogger(EvaluationService.class.getName());

    private final EvalCaseSource cases;
    private final PassageRetriever retriever;
    private final AskQuestionUseCase askQuestion;
    private final EvalReportWriter reportWriter;
    private final int topK;
    private final ModelPricing pricing;
    private final String configuration;
    private final Clock clock;

    public EvaluationService(EvalCaseSource cases, PassageRetriever retriever, AskQuestionUseCase askQuestion,
                             EvalReportWriter reportWriter, int topK, ModelPricing pricing, String configuration,
                             Clock clock) {
        this.cases = Objects.requireNonNull(cases, "cases must not be null");
        this.retriever = Objects.requireNonNull(retriever, "retriever must not be null");
        this.askQuestion = Objects.requireNonNull(askQuestion, "askQuestion must not be null");
        this.reportWriter = Objects.requireNonNull(reportWriter, "reportWriter must not be null");
        this.pricing = Objects.requireNonNull(pricing, "pricing must not be null");
        this.configuration = Objects.requireNonNull(configuration, "configuration must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
        if (topK < 1) {
            throw new IllegalArgumentException("topK must be at least 1");
        }
        this.topK = topK;
    }

    @Override
    public EvalReport run() {
        var startedAt = clock.instant();
        List<EvalCase> evalCases = cases.load();
        log.log(Level.INFO, "Evaluating {0} cases ({1})", evalCases.size(), configuration);
        List<EvalResult> results = new ArrayList<>();
        for (EvalCase evalCase : evalCases) {
            EvalResult result = evaluate(evalCase);
            results.add(result);
            log.log(Level.INFO, "[{0}/{1}] {2} {3} ({4} ms)", results.size(), evalCases.size(),
                    result.passed() ? "PASS" : "FAIL", evalCase.id(), result.millis());
        }
        EvalReport report = new EvalReport(startedAt, configuration, results);
        reportWriter.write(report);
        return report;
    }

    private EvalResult evaluate(EvalCase evalCase) {
        long start = System.nanoTime();
        try {
            Question question = new Question(evalCase.question());
            boolean retrievalHit = retriever.findRelevant(question, topK).stream()
                    .map(Passage::source)
                    .anyMatch(evalCase::isExpectedSource);
            Answer answer = askQuestion.ask(question);
            boolean citationHit = answer.sources().stream().anyMatch(evalCase::isExpectedSource);
            return new EvalResult(evalCase, retrievalHit, citationHit, evalCase.factsFoundIn(answer.text()),
                    answer.grounded(), answer.text(), answer.sources(), elapsedMillis(start), null,
                    answer.usage(), pricing.costUsd(answer.usage()));
        } catch (RuntimeException e) {
            return EvalResult.failed(evalCase, elapsedMillis(start), e.getClass().getSimpleName() + ": " + e.getMessage());
        }
    }

    private static long elapsedMillis(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000;
    }
}
