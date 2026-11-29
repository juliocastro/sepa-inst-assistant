package io.github.juliocastro.sepainst.application.port.out;

import java.nio.file.Path;

import io.github.juliocastro.sepainst.domain.evaluation.EvalReport;

/** Persists an evaluation report. */
public interface EvalReportWriter {

    /** @return where the report was written */
    Path write(EvalReport report);
}
