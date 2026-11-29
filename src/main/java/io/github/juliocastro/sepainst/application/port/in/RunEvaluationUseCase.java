package io.github.juliocastro.sepainst.application.port.in;

import io.github.juliocastro.sepainst.domain.evaluation.EvalReport;

/** Runs the evaluation set against the assistant and reports its quality. */
public interface RunEvaluationUseCase {

    EvalReport run();
}
