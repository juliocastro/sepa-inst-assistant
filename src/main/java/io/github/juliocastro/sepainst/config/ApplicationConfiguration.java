package io.github.juliocastro.sepainst.config;

import java.time.Clock;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

import io.micrometer.core.instrument.MeterRegistry;

import io.github.juliocastro.sepainst.adapter.in.cli.EvaluationCommandLineRunner;
import io.github.juliocastro.sepainst.adapter.in.cli.IngestionCommandLineRunner;
import io.github.juliocastro.sepainst.adapter.out.ai.ChatClientAnswerGenerator;
import io.github.juliocastro.sepainst.adapter.out.ai.VectorStorePassageRetriever;
import io.github.juliocastro.sepainst.adapter.out.ai.VectorStorePassageStore;
import io.github.juliocastro.sepainst.adapter.out.document.ConfiguredSourceCatalog;
import io.github.juliocastro.sepainst.adapter.out.document.HttpDocumentFetcher;
import io.github.juliocastro.sepainst.adapter.out.document.PdfBoxDocumentReader;
import io.github.juliocastro.sepainst.adapter.out.evaluation.MarkdownEvalReportWriter;
import io.github.juliocastro.sepainst.adapter.out.evaluation.YamlEvalCaseSource;
import io.github.juliocastro.sepainst.adapter.observability.ObservedAnswerGenerator;
import io.github.juliocastro.sepainst.adapter.observability.ObservedAskQuestionUseCase;
import io.github.juliocastro.sepainst.adapter.observability.ObservedPassageRetriever;
import io.github.juliocastro.sepainst.application.port.in.AskQuestionUseCase;
import io.github.juliocastro.sepainst.application.port.in.IngestDocumentUseCase;
import io.github.juliocastro.sepainst.application.port.in.RunEvaluationUseCase;
import io.github.juliocastro.sepainst.application.port.out.AnswerGenerator;
import io.github.juliocastro.sepainst.application.port.out.DocumentFetcher;
import io.github.juliocastro.sepainst.application.port.out.DocumentReader;
import io.github.juliocastro.sepainst.application.port.out.EvalCaseSource;
import io.github.juliocastro.sepainst.application.port.out.EvalReportWriter;
import io.github.juliocastro.sepainst.application.port.out.PassageRetriever;
import io.github.juliocastro.sepainst.application.port.out.PassageStore;
import io.github.juliocastro.sepainst.application.port.out.SourceCatalog;
import io.github.juliocastro.sepainst.application.service.AskQuestionService;
import io.github.juliocastro.sepainst.application.service.EvaluationService;
import io.github.juliocastro.sepainst.application.service.IngestDocumentService;
import io.github.juliocastro.sepainst.domain.chunking.SectionAwareChunker;
import io.github.juliocastro.sepainst.domain.model.ModelPricing;
import io.github.juliocastro.sepainst.domain.model.SourceDocument;

/**
 * Wires use cases to adapters. Services and adapters are plain classes instantiated here, so
 * the domain and application layers need no Spring annotations.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(SepaInstProperties.class)
class ApplicationConfiguration {

    // --- outbound adapters -------------------------------------------------------------

    @Bean
    SourceCatalog sourceCatalog(SepaInstProperties properties) {
        return new ConfiguredSourceCatalog(properties.sources().documents().stream()
                .map(document -> new SourceDocument(document.id(), document.title(), document.url()))
                .toList());
    }

    @Bean
    DocumentFetcher documentFetcher(SepaInstProperties properties) {
        return new HttpDocumentFetcher(properties.sources().directory(), properties.ingestion().downloadTimeout());
    }

    @Bean
    DocumentReader documentReader() {
        return new PdfBoxDocumentReader();
    }

    @Bean
    PassageStore passageStore(VectorStore vectorStore, SepaInstProperties properties) {
        return new VectorStorePassageStore(vectorStore, properties.ingestion().batchSize(),
                properties.ingestion().pauseBetweenBatches());
    }

    @Bean
    PassageRetriever passageRetriever(VectorStore vectorStore, MeterRegistry meterRegistry) {
        return new ObservedPassageRetriever(new VectorStorePassageRetriever(vectorStore), meterRegistry);
    }

    @Bean
    AnswerGenerator answerGenerator(ChatClient.Builder chatClientBuilder, MeterRegistry meterRegistry,
                                    ModelPricing modelPricing) {
        return new ObservedAnswerGenerator(new ChatClientAnswerGenerator(chatClientBuilder.build()), meterRegistry,
                modelPricing);
    }

    @Bean
    ModelPricing modelPricing(SepaInstProperties properties) {
        return new ModelPricing(properties.pricing().inputPerMillion(), properties.pricing().outputPerMillion());
    }

    @Bean
    EvalCaseSource evalCaseSource(SepaInstProperties properties) {
        return new YamlEvalCaseSource(properties.eval().questions());
    }

    @Bean
    EvalReportWriter evalReportWriter(SepaInstProperties properties) {
        return new MarkdownEvalReportWriter(properties.eval().reportDirectory());
    }

    // --- domain and use cases ------------------------------------------------------------

    @Bean
    AskQuestionUseCase askQuestionUseCase(PassageRetriever retriever, AnswerGenerator generator,
                                          SepaInstProperties properties, MeterRegistry meterRegistry,
                                          ModelPricing modelPricing) {
        return new ObservedAskQuestionUseCase(
                new AskQuestionService(retriever, generator, properties.ask().topK(), properties.ask().minScore()),
                meterRegistry, modelPricing);
    }

    @Bean
    SectionAwareChunker sectionAwareChunker(SepaInstProperties properties) {
        return new SectionAwareChunker(properties.ingestion().maxChunkChars());
    }

    @Bean
    IngestDocumentUseCase ingestDocumentUseCase(SourceCatalog catalog, DocumentFetcher fetcher,
                                                DocumentReader reader, SectionAwareChunker chunker,
                                                PassageStore store) {
        return new IngestDocumentService(catalog, fetcher, reader, chunker, store);
    }

    @Bean
    RunEvaluationUseCase runEvaluationUseCase(EvalCaseSource cases, PassageRetriever retriever,
                                              AskQuestionUseCase askQuestion, EvalReportWriter reportWriter,
                                              SepaInstProperties properties, ModelPricing modelPricing,
                                              Environment environment) {
        String configuration = "chat model " + environment.getProperty("spring.ai.google.genai.chat.model", "default")
                + ", embedding model " + environment.getProperty("spring.ai.google.genai.embedding.text.model", "default")
                + ", top-k " + properties.ask().topK()
                + ", min-score " + properties.ask().minScore()
                + ", max chunk " + properties.ingestion().maxChunkChars() + " chars"
                + ", price $" + modelPricing.inputPerMillion() + " / $" + modelPricing.outputPerMillion()
                + " per million tokens (input / output)";
        return new EvaluationService(cases, retriever, askQuestion, reportWriter, properties.ask().topK(),
                modelPricing, configuration, Clock.systemUTC());
    }

    // --- inbound adapters ----------------------------------------------------------------
    // The REST controller (adapter.in.web) is picked up by component scanning.

    @Bean
    IngestionCommandLineRunner ingestionCommandLineRunner(IngestDocumentUseCase ingestion) {
        return new IngestionCommandLineRunner(ingestion);
    }

    @Bean
    EvaluationCommandLineRunner evaluationCommandLineRunner(RunEvaluationUseCase evaluation) {
        return new EvaluationCommandLineRunner(evaluation);
    }
}
