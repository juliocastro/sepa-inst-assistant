package io.github.juliocastro.sepainst.config;

import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Application settings under the {@code sepainst} prefix. */
@ConfigurationProperties("sepainst")
public record SepaInstProperties(@DefaultValue Sources sources, @DefaultValue Ingestion ingestion,
                                 @DefaultValue Ask ask, @DefaultValue Eval eval,
                                 @DefaultValue Pricing pricing) {

    /**
     * @param directory local folder for downloaded documents (git-ignored)
     * @param documents the public documents the assistant learns from
     */
    public record Sources(@DefaultValue("sources") Path directory, @DefaultValue List<Document> documents) {
    }

    public record Document(String id, String title, URI url) {
    }

    /**
     * @param topK     passages retrieved per question
     * @param minScore minimum similarity (0-1) for a passage to be given to the model
     */
    public record Ask(@DefaultValue("10") int topK, @DefaultValue("0.55") double minScore) {
    }

    /**
     * Price of the chat model, used to estimate the cost of answers. Prices change: check the
     * provider's pricing page.
     *
     * @param inputPerMillion  US dollars per million input tokens
     * @param outputPerMillion US dollars per million output tokens
     */
    public record Pricing(@DefaultValue("0.75") double inputPerMillion,
                          @DefaultValue("3.75") double outputPerMillion) {
    }

    /**
     * @param questions       the evaluation set
     * @param reportDirectory where evaluation reports are written
     */
    public record Eval(@DefaultValue("eval/questions.yaml") Path questions,
                       @DefaultValue("target/eval") Path reportDirectory) {
    }

    /**
     * @param maxChunkChars   maximum size of a chunk, in characters
     * @param batchSize           chunks embedded and stored per batch
     * @param pauseBetweenBatches pause between batches, to respect embedding API rate limits
     * @param downloadTimeout     timeout for downloading a source document
     */
    public record Ingestion(@DefaultValue("2000") int maxChunkChars,
                            @DefaultValue("20") int batchSize,
                            @DefaultValue("0s") Duration pauseBetweenBatches,
                            @DefaultValue("60s") Duration downloadTimeout) {
    }
}
