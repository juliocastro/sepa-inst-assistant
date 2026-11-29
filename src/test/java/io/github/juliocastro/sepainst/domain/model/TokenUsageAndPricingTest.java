package io.github.juliocastro.sepainst.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;

class TokenUsageAndPricingTest {

    @Test
    void addsUsages() {
        assertThat(new TokenUsage(100, 20).plus(new TokenUsage(50, 5))).isEqualTo(new TokenUsage(150, 25));
        assertThat(new TokenUsage(100, 20).totalTokens()).isEqualTo(120);
    }

    @Test
    void estimatesTheCostFromPricesPerMillionTokens() {
        ModelPricing pricing = new ModelPricing(0.75, 3.75);

        assertThat(pricing.costUsd(new TokenUsage(4_000, 300))).isCloseTo(0.004125, within(1e-12));
        assertThat(pricing.costUsd(TokenUsage.NONE)).isZero();
    }

    @Test
    void rejectsNegativeValues() {
        assertThatThrownBy(() -> new TokenUsage(-1, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ModelPricing(-1, 0)).isInstanceOf(IllegalArgumentException.class);
    }
}
