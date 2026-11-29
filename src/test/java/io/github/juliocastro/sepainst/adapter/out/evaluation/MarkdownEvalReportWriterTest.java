package io.github.juliocastro.sepainst.adapter.out.evaluation;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.juliocastro.sepainst.domain.evaluation.EvalCase;
import io.github.juliocastro.sepainst.domain.evaluation.EvalReport;
import io.github.juliocastro.sepainst.domain.evaluation.EvalResult;
import io.github.juliocastro.sepainst.domain.model.SourceReference;
import io.github.juliocastro.sepainst.domain.model.TokenUsage;

class MarkdownEvalReportWriterTest {

    @TempDir
    Path directory;

    @Test
    void writesATimestampedReportAndLatestWithMetricsAndFailures() throws IOException {
        EvalCase passing = new EvalCase("rb-max", "Max time?", true, "EPC004-16", List.of("4.2.3"), List.of("5 seconds"));
        EvalCase failing = new EvalCase("rb-rem", "Remittance?", true, "EPC004-16", List.of("2.7"), List.of("140"));
        SourceReference source = new SourceReference("EPC004-16 Rulebook", "4.2.3 Maximum Execution Time", 27);
        EvalReport report = new EvalReport(Instant.parse("2026-11-29T21:00:00Z"), "chat model x", List.of(
                new EvalResult(passing, true, true, List.of("5 seconds"), true, "5 seconds [1]", List.of(source), 900, null,
                        new TokenUsage(1200, 150), 0.0015),
                new EvalResult(failing, false, false, List.of(), true, "Not | stated", List.of(source), 1100, null)));

        Path file = new MarkdownEvalReportWriter(directory).write(report);

        assertThat(file.getFileName()).hasToString("report-20261129-210000.md");
        String markdown = Files.readString(directory.resolve("latest.md"));
        assertThat(markdown).isEqualTo(Files.readString(file));
        assertThat(markdown).contains(
                "| Cases passed | 50% (1/2) |",
                "| PASS | `rb-max` | yes | yes | 1/1 | yes | 900 ms | 1350 | EPC004-16 4.2.3 p.27 |",
                "| Tokens (input / output) | 1200 / 150 |",
                "| Estimated cost of the run | $0.0015 |",
                "### `rb-rem`",
                "**Answer:** Not \\| stated",
                "chat model x");
    }
}
