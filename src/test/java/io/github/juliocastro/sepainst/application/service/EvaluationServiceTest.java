package io.github.juliocastro.sepainst.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.juliocastro.sepainst.application.port.in.AskQuestionUseCase;
import io.github.juliocastro.sepainst.application.port.out.EvalReportWriter;
import io.github.juliocastro.sepainst.application.port.out.PassageRetriever;
import io.github.juliocastro.sepainst.domain.evaluation.EvalCase;
import io.github.juliocastro.sepainst.domain.evaluation.EvalReport;
import io.github.juliocastro.sepainst.domain.evaluation.EvalResult;
import io.github.juliocastro.sepainst.domain.model.Answer;
import io.github.juliocastro.sepainst.domain.model.ModelPricing;
import io.github.juliocastro.sepainst.domain.model.Passage;
import io.github.juliocastro.sepainst.domain.model.SourceReference;
import io.github.juliocastro.sepainst.domain.model.TokenUsage;

class EvaluationServiceTest {

    private static final SourceReference RB_423 =
            new SourceReference("EPC004-16 SCT Inst Scheme Rulebook 2025", "4.2.3 Maximum Execution Time", 27);
    private static final SourceReference RB_27 =
            new SourceReference("EPC004-16 SCT Inst Scheme Rulebook 2025", "2.7 Remittance Data", 22);

    private static final EvalCase MAX_TIME = new EvalCase("rb-max", "What is the target maximum execution time?",
            true, "EPC004-16", List.of("4.2.3"), List.of("5 seconds"));
    private static final EvalCase REMITTANCE = new EvalCase("rb-remittance", "Maximum remittance length?",
            true, "EPC004-16", List.of("2.7"), List.of("140"));
    private static final EvalCase OUT_OF_SCOPE = new EvalCase("out", "What is the capital of France?",
            false, null, null, null);

    private final Clock clock = Clock.fixed(Instant.parse("2026-11-29T21:00:00Z"), ZoneOffset.UTC);
    private final List<EvalReport> written = new ArrayList<>();
    private final EvalReportWriter writer = report -> {
        written.add(report);
        return Path.of("target/eval/latest.md");
    };

    @Test
    void scoresRetrievalCitationFactsAndRefusals() {
        PassageRetriever retriever = (question, k) -> List.of(new Passage("text", RB_423, 0.8));
        AskQuestionUseCase assistant = question -> switch (question.text()) {
            case "What is the target maximum execution time?" ->
                    Answer.grounded("5 seconds [1]", List.of(RB_423), new TokenUsage(1_000_000, 100_000));
            case "Maximum remittance length?" -> Answer.grounded("It is not stated [1]", List.of(RB_423));
            default -> Answer.notFound();
        };

        EvalReport report = service(List.of(MAX_TIME, REMITTANCE, OUT_OF_SCOPE), retriever, assistant).run();

        assertThat(report.results()).extracting(EvalResult::passed).containsExactly(true, false, true);
        EvalResult remittance = report.results().get(1);
        assertThat(remittance.retrievalHit()).isFalse();
        assertThat(remittance.citationHit()).isFalse();
        assertThat(remittance.factsFound()).isEmpty();
        assertThat(report.passRate()).isEqualTo(2.0 / 3);
        assertThat(report.retrievalHitRate()).isEqualTo(0.5);
        assertThat(report.refusalRate()).isEqualTo(1.0);
        assertThat(report.startedAt()).isEqualTo(Instant.parse("2026-11-29T21:00:00Z"));
        assertThat(written).containsExactly(report);
        assertThat(report.results().get(0).costUsd()).isEqualTo(1.4);
        assertThat(report.totalUsage()).isEqualTo(new TokenUsage(1_000_000, 100_000));
        assertThat(report.totalCostUsd()).isEqualTo(1.4);
    }

    @Test
    void anOutOfScopeQuestionAnsweredWithSourcesFails() {
        AskQuestionUseCase assistant = question -> Answer.grounded("Paris [1]", List.of(RB_27));

        EvalReport report = service(List.of(OUT_OF_SCOPE), (question, k) -> List.of(), assistant).run();

        assertThat(report.results()).singleElement().satisfies(result -> assertThat(result.passed()).isFalse());
        assertThat(report.refusalRate()).isZero();
    }

    @Test
    void aFailingCaseIsRecordedAndDoesNotStopTheRun() {
        AskQuestionUseCase assistant = question -> {
            if (question.text().startsWith("What is the target")) {
                throw new IllegalStateException("model unavailable");
            }
            return Answer.grounded("140 characters [1]", List.of(RB_27));
        };
        PassageRetriever retriever = (question, k) -> List.of(new Passage("text", RB_27, 0.8));

        EvalReport report = service(List.of(MAX_TIME, REMITTANCE), retriever, assistant).run();

        assertThat(report.results().get(0).error()).contains("model unavailable");
        assertThat(report.results().get(0).passed()).isFalse();
        assertThat(report.results().get(1).passed()).isTrue();
    }

    private EvaluationService service(List<EvalCase> cases, PassageRetriever retriever, AskQuestionUseCase assistant) {
        return new EvaluationService(() -> cases, retriever, assistant, writer, 6, new ModelPricing(1.0, 4.0),
                "test", clock);
    }
}
