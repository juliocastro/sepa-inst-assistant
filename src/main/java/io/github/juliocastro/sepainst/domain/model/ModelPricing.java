package io.github.juliocastro.sepainst.domain.model;

/**
 * Price of a model, used to estimate the cost of answers. Prices change: keep them in configuration.
 *
 * @param inputPerMillion  price per million input tokens, in US dollars
 * @param outputPerMillion price per million output tokens, in US dollars
 */
public record ModelPricing(double inputPerMillion, double outputPerMillion) {

    public ModelPricing {
        if (inputPerMillion < 0 || outputPerMillion < 0) {
            throw new IllegalArgumentException("prices must not be negative");
        }
    }

    /** Estimated cost of a call, in US dollars. */
    public double costUsd(TokenUsage usage) {
        return (usage.inputTokens() * inputPerMillion + usage.outputTokens() * outputPerMillion) / 1_000_000;
    }
}
