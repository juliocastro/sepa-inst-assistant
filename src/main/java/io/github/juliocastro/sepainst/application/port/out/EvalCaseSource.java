package io.github.juliocastro.sepainst.application.port.out;

import java.util.List;

import io.github.juliocastro.sepainst.domain.evaluation.EvalCase;

/** Provides the evaluation set. */
public interface EvalCaseSource {

    List<EvalCase> load();
}
