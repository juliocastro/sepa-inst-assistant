package io.github.juliocastro.sepainst.adapter.out.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.juliocastro.sepainst.domain.evaluation.EvalCase;

class YamlEvalCaseSourceTest {

    @TempDir
    Path tempDir;

    @Test
    void readsAnswerableAndUnanswerableCases() throws IOException {
        Path file = Files.writeString(tempDir.resolve("questions.yaml"), """
                cases:
                  - id: rb-max
                    question: What is the target maximum execution time?
                    document: EPC004-16
                    sections: ["4.2.3"]
                    mustContain: ["5 seconds|five seconds"]
                  - id: out
                    question: What is the capital of France?
                    answerable: false
                """);

        List<EvalCase> cases = new YamlEvalCaseSource(file).load();

        assertThat(cases).hasSize(2);
        assertThat(cases.get(0)).isEqualTo(new EvalCase("rb-max", "What is the target maximum execution time?", true,
                "EPC004-16", List.of("4.2.3"), List.of("5 seconds|five seconds")));
        assertThat(cases.get(1).answerable()).isFalse();
    }

    @Test
    void rejectsDuplicateIds() throws IOException {
        Path file = Files.writeString(tempDir.resolve("questions.yaml"), """
                cases:
                  - {id: a, question: q1, answerable: false}
                  - {id: a, question: q2, answerable: false}
                """);

        assertThatThrownBy(() -> new YamlEvalCaseSource(file).load())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Duplicate");
    }

    @Test
    void rejectsAFileWithoutCases() throws IOException {
        Path file = Files.writeString(tempDir.resolve("questions.yaml"), "something: else\n");

        assertThatThrownBy(() -> new YamlEvalCaseSource(file).load())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("cases");
    }

    /** Guards the real evaluation set: it must stay loadable and well-formed. */
    @Test
    void theProjectEvaluationSetIsValid() {
        List<EvalCase> cases = new YamlEvalCaseSource(Path.of("eval/questions.yaml")).load();

        assertThat(cases).hasSizeGreaterThanOrEqualTo(20);
        assertThat(cases).filteredOn(EvalCase::answerable)
                .allSatisfy(evalCase -> assertThat(evalCase.mustContain()).isNotEmpty());
        assertThat(cases).filteredOn(evalCase -> !evalCase.answerable()).isNotEmpty();
    }
}
