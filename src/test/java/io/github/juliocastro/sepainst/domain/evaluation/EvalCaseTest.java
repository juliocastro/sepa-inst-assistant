package io.github.juliocastro.sepainst.domain.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.juliocastro.sepainst.domain.model.SourceReference;

class EvalCaseTest {

    private static final EvalCase CASE = new EvalCase("rb-max", "What is the target maximum execution time?", true,
            "EPC004-16", List.of("4.2.3", "4.2.1"), List.of("5 seconds|five seconds", "Time Stamp"));

    @Test
    void matchesSourcesBySectionNumberPrefixInTheExpectedDocument() {
        assertThat(CASE.isExpectedSource(new SourceReference("EPC004-16 SCT Inst Scheme Rulebook 2025",
                "4.2.3 Maximum Execution Time", 27))).isTrue();
        assertThat(CASE.isExpectedSource(new SourceReference("EPC004-16 SCT Inst Scheme Rulebook 2025",
                "4.2.1 Commencement", 26))).isTrue();
    }

    @Test
    void rejectsOtherSectionsOtherDocumentsAndLookAlikeNumbers() {
        assertThat(CASE.isExpectedSource(new SourceReference("EPC004-16 Rulebook", "4.2.4 Charging Principles", 33)))
                .isFalse();
        assertThat(CASE.isExpectedSource(new SourceReference("EPC004-16 Rulebook", "4.2.30 Something", 33)))
                .isFalse();
        assertThat(CASE.isExpectedSource(new SourceReference("EPC122-16 IG", "4.2.3 Maximum Execution Time", 27)))
                .isFalse();
        assertThat(CASE.isExpectedSource(new SourceReference("EPC004-16 Rulebook", null, 27))).isFalse();
    }

    @Test
    void findsFactsCaseInsensitivelyWithAlternatives() {
        assertThat(CASE.factsFoundIn("The target is FIVE SECONDS after the time stamp."))
                .containsExactly("5 seconds|five seconds", "Time Stamp");
        assertThat(CASE.factsFoundIn("It takes 7 seconds.")).isEmpty();
    }

    @Test
    void answerableCasesNeedAnExpectedDocumentAndSection() {
        assertThatThrownBy(() -> new EvalCase("bad", "q", true, null, List.of("4.2.3"), List.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("bad");
        assertThatThrownBy(() -> new EvalCase("bad", "q", true, "EPC004-16", List.of(), List.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void unanswerableCasesNeedNoExpectations() {
        EvalCase outOfScope = new EvalCase("out", "Capital of France?", false, null, null, null);

        assertThat(outOfScope.expectedSections()).isEmpty();
        assertThat(outOfScope.mustContain()).isEmpty();
    }
}
