package io.github.juliocastro.sepainst.adapter.out.evaluation;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Objects;
import java.util.stream.Collectors;

import io.github.juliocastro.sepainst.application.port.out.EvalReportWriter;
import io.github.juliocastro.sepainst.domain.evaluation.EvalReport;
import io.github.juliocastro.sepainst.domain.evaluation.EvalResult;
import io.github.juliocastro.sepainst.domain.model.SourceReference;

/**
 * Writes the evaluation report as Markdown: a timestamped file per run plus {@code latest.md},
 * so runs can be compared over time.
 */
public class MarkdownEvalReportWriter implements EvalReportWriter {

    private static final DateTimeFormatter FILE_TIMESTAMP =
            DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneOffset.UTC);

    private final Path directory;

    public MarkdownEvalReportWriter(Path directory) {
        this.directory = Objects.requireNonNull(directory, "directory must not be null");
    }

    @Override
    public Path write(EvalReport report) {
        String markdown = render(report);
        try {
            Files.createDirectories(directory);
            Path file = directory.resolve("report-" + FILE_TIMESTAMP.format(report.startedAt()) + ".md");
            Files.writeString(file, markdown);
            Files.writeString(directory.resolve("latest.md"), markdown);
            return file;
        } catch (IOException e) {
            throw new UncheckedIOException("Could not write the evaluation report to " + directory, e);
        }
    }

    static String render(EvalReport report) {
        StringBuilder md = new StringBuilder();
        md.append("# Evaluation report\n\n")
                .append("Run: ").append(report.startedAt()).append("  \n")
                .append("Configuration: ").append(report.configuration()).append("\n\n")
                .append("| Metric | Value |\n| --- | --- |\n")
                .append(row("Cases passed", report.passRate(), report.results().size()))
                .append(row("Retrieval hit (expected section retrieved)", report.retrievalHitRate(), report.answerable().size()))
                .append(row("Citation hit (expected section cited)", report.citationHitRate(), report.answerable().size()))
                .append(row("All facts stated", report.factRate(), report.answerable().size()))
                .append(row("Out-of-scope questions declined", report.refusalRate(), report.unanswerable().size()))
                .append("| Average time per question | ").append(report.averageMillis()).append(" ms |\n")
                .append("| Tokens (input / output) | ").append(report.totalUsage().inputTokens()).append(" / ")
                .append(report.totalUsage().outputTokens()).append(" |\n")
                .append("| Average tokens per model call | ").append(report.averageTokensPerModelCall()).append(" |\n")
                .append("| Estimated cost of the run | ")
                .append(String.format(Locale.ROOT, "$%.4f", report.totalCostUsd())).append(" |\n\n")
                .append("## Cases\n\n")
                .append("| Result | Case | Retrieved | Cited | Facts | Grounded | Time | Tokens | Sources |\n")
                .append("| --- | --- | --- | --- | --- | --- | --- | --- | --- |\n");
        for (EvalResult result : report.results()) {
            md.append("| ").append(result.passed() ? "PASS" : "FAIL")
                    .append(" | `").append(result.evalCase().id()).append('`')
                    .append(" | ").append(result.evalCase().answerable() ? mark(result.retrievalHit()) : "-")
                    .append(" | ").append(result.evalCase().answerable() ? mark(result.citationHit()) : "-")
                    .append(" | ").append(result.factsFound().size()).append('/').append(result.evalCase().mustContain().size())
                    .append(" | ").append(mark(result.grounded()))
                    .append(" | ").append(result.millis()).append(" ms")
                    .append(" | ").append(result.usage().totalTokens())
                    .append(" | ").append(sources(result))
                    .append(" |\n");
        }
        md.append("\n## Failures\n\n");
        report.results().stream().filter(result -> !result.passed()).forEach(result -> md
                .append("### `").append(result.evalCase().id()).append("`\n\n")
                .append("**Question:** ").append(result.evalCase().question()).append("  \n")
                .append("**Expected:** ").append(expected(result)).append("  \n")
                .append(result.error() != null
                        ? "**Error:** " + result.error()
                        : "**Answer:** " + oneLine(result.answer()))
                .append("\n\n"));
        return md.toString();
    }

    private static String row(String metric, double rate, int count) {
        return "| " + metric + " | " + String.format(Locale.ROOT, "%.0f%%", rate * 100)
                + " (" + Math.round(rate * count) + "/" + count + ") |\n";
    }

    private static String mark(boolean value) {
        return value ? "yes" : "no";
    }

    private static String sources(EvalResult result) {
        return result.sources().stream().map(MarkdownEvalReportWriter::source).collect(Collectors.joining("; "));
    }

    private static String source(SourceReference source) {
        String document = source.document().split(" ")[0];
        return document + (source.section() == null ? "" : " " + source.section().split(" ")[0])
                + (source.page() == null ? "" : " p." + source.page());
    }

    private static String expected(EvalResult result) {
        if (!result.evalCase().answerable()) {
            return "declined (outside the documents)";
        }
        return result.evalCase().expectedDocument() + " " + String.join(" or ", result.evalCase().expectedSections())
                + "; facts: " + String.join(", ", result.evalCase().mustContain())
                + "; found: " + (result.factsFound().isEmpty() ? "none" : String.join(", ", result.factsFound()));
    }

    private static String oneLine(String text) {
        return text == null ? "" : text.replaceAll("\\s+", " ").replace("|", "\\|");
    }
}
