# sepa-inst-assistant

A retrieval-augmented generation (RAG) assistant for **SEPA Instant Credit Transfer (SCT Inst)** and **ISO 20022** payment messages, built with **Java 21, Spring Boot and Spring AI**.

Ask a question about the scheme, for example *"When must the beneficiary PSP send a negative pacs.002?"*, and get an answer grounded in the official EPC documents, **with the exact source** (document, section, page).

> Educational portfolio project. It uses **only publicly available documents** (European Payments Council rulebooks and implementation guidelines, the ISO 20022 message catalogue) and **synthetic data**. It is not affiliated with, and contains no code or information from, any payment institution.

## Status

| Milestone | Scope | Status |
| --- | --- | --- |
| 1. Skeleton | Spring Boot + Spring AI, PostgreSQL/pgvector, hexagonal layers, architecture tests, core use case with unit tests | Done |
| 2. First ingestion | Download EPC documents, chunk by section, embed, store with metadata | Done |
| 3. `/ask` v1 | Top-k retrieval + answer with sources (Gemini) | Done |
| 5. Evaluation | 32 questions with expected section and facts; metrics report; tune top-k / min-score | Done |
| 5b. Model comparison | Same evaluation set on Gemini and Claude | Next |
| 6. Observability | Metrics per step (search, model), tokens and estimated cost per answer, Prometheus endpoint | Done |
| Phase 2 | Reconciliation agent with tool calling and human approval | Planned |

## Architecture

```
Public sources (EPC, ISO 20022) ──► Ingestion ──► pgvector
                                                    │
Client ──► /ask ──► embed question ──► top-k search ┘──► LLM ──► answer + sources
```

### Code structure — hexagonal (ports and adapters)

```
io.github.juliocastro.sepainst
├── domain/                 Business concepts — plain Java, no framework, no I/O
│   ├── model/              Question, Answer, Passage, SourceDocument, DocumentChunk...
│   ├── chunking/           SectionAwareChunker: splits documents by numbered section
│   └── evaluation/         EvalCase, EvalResult, EvalReport: how answers are scored
├── application/            Use cases and the ports they need
│   ├── port/in/            What the app offers: AskQuestionUseCase, IngestDocumentUseCase
│   ├── port/out/           What the app needs: SourceCatalog, DocumentFetcher, DocumentReader,
│   │                       PassageStore, PassageRetriever, AnswerGenerator
│   └── service/            Use case implementations (plain Java)
├── adapter/                Technology at the edges
│   ├── in/cli/             --ingest and --eval commands
│   ├── in/web/             REST API: POST /ask, problem-detail errors
│   ├── out/ai/             Spring AI: pgvector storage, search, LLM
│   ├── observability/      Micrometer decorators around the ports: timers, tokens, cost
│   ├── out/document/       Source catalog, HTTPS download, PDF reading (PDFBox)
│   └── out/evaluation/     YAML evaluation set, Markdown reports
└── config/                 Spring wiring — the only place services meet adapters
```

Dependencies point inwards only: `adapter → application → domain`. The domain and application layers have **no Spring dependency**, so the core logic is unit-tested without a database or a model. These rules are enforced on every build by [ArchUnit](https://www.archunit.org/) tests (`ArchitectureTest`).

### Components

| Component | Role |
| --- | --- |
| Spring Boot 4.2 | REST API and operations (Actuator) |
| Spring AI 2.1 | Chat, embeddings and vector store abstractions |
| PostgreSQL + pgvector | Chunks, metadata and embeddings |
| Google Gemini (`gemini-embedding-001`) | Embeddings, 768 dimensions — hosted, nothing heavy runs locally |
| Google Gemini (`gemini-3.8-flash`) | Answer generation, only from the retrieved passages |
| Testcontainers | Integration tests against a real pgvector database |

## Running locally

Requirements: Java 21+, Docker and a Gemini API key. Maven is provided by the wrapper (`./mvnw`).

```bash
# 1. Get a free Gemini API key at https://aistudio.google.com and export it (never commit it)
export GEMINI_API_KEY=your-key

# 2. Run the app — PostgreSQL/pgvector is started automatically from compose.yaml
./mvnw spring-boot:run

# 3. Check it
curl http://localhost:8080/actuator/health
```

### Asking a question

```bash
./mvnw spring-boot:run      # with GEMINI_API_KEY exported

curl -s -X POST localhost:8080/ask -H 'Content-Type: application/json' \
  -d '{"question": "When must the beneficiary PSP send a negative pacs.002?"}'
```

The response carries the answer, whether it is grounded in the documents, and its sources (document, section, page).

How an answer is produced:

1. The question is embedded and the 10 most similar chunks are retrieved from pgvector.
2. Chunks below a minimum similarity (0.55) are discarded.
3. If none is left, the API answers `"grounded": false` **without calling the model** — it never answers from the model's memory.
4. Otherwise the model gets only those numbered passages, with instructions to answer from them alone, cite them (`[1]`, `[2][3]`) and say so when they don't contain the answer.
5. The response lists **only the passages the model cited**. An answer that cites nothing (e.g. "the passages do not say") is returned with `"grounded": false`.

`sepainst.ask.top-k` and `sepainst.ask.min-score` are tuned with the evaluation set. The chat model can be changed with `GEMINI_CHAT_MODEL`.

### Evaluating the answers

The quality of the assistant is measured, not eyeballed. [`eval/questions.yaml`](eval/questions.yaml) holds 32 questions written from the official documents:

- **28 answerable** — each with the document and section where the answer is, and the facts the answer must state (e.g. *target maximum execution time* → Rulebook `4.2.3`, must say "5 seconds");
- **4 out of scope** — the assistant must decline them;
- 2 of them in Portuguese, to check the answer comes back in the language of the question.

```bash
./mvnw spring-boot:run -Dspring-boot.run.arguments="--eval --spring.main.web-application-type=none"
```

The report is written to `target/eval/latest.md` (plus a timestamped copy per run):

| Metric | What it tells |
| --- | --- |
| Retrieval hit | The expected section was among the retrieved chunks — a miss is a **search** problem (chunking, embeddings, top-k) |
| Citation hit | The answer cited the expected section — a miss with a retrieval hit is a **generation** problem |
| All facts stated | The answer contains every expected fact |
| Out-of-scope declined | Questions outside the documents get `"grounded": false` |
| Cases passed | Grounded + expected section cited + all facts (or correctly declined) |

Settings can be compared by overriding them on the command line, e.g. `--sepainst.ask.top-k=10 --sepainst.ask.min-score=0.5`.

#### Results

Gemini `gemini-3.8-flash` for answers, `gemini-embedding-001` (768 dimensions) for embeddings, chunks of up to 2,000 characters, minimum similarity 0.55. Evaluation set of 32 questions (28 answerable, 4 out of scope).

| top-k | Cases passed | Retrieval hit | Citation hit | All facts | Out of scope declined | Avg. time |
| --- | --- | --- | --- | --- | --- | --- |
| 6 | 91% | 89% | 89% | 89% | 100% | 5.1 s |
| **10** (default) | **97%** | **96%** | **96%** | **100%** | **100%** | **4.9 s** |
| 15 | 97% | 96% | 96% | 100% | 100% | 5.0 s |

With top-k 6, all three failures were retrieval misses: short sections (`2.4 Currency`, `1.5.2 Timestamps`) or IG sections outranked by Rulebook text using the same words. In each case the model declined instead of guessing. Raising top-k to 10 fixed them; 15 brought no further gain, so 10 is the default.

### Observability

Every question is measured end to end, without touching the core: the application ports are wrapped by decorators (`adapter/observability`) that time each call with Micrometer and delegate.

| Metric | Type | What it shows |
| --- | --- | --- |
| `sepainst.ask` | timer, tag `outcome` | Questions by outcome: `answered`, `not_answered` (model called, nothing cited), `declined` (no relevant passage, model not called), `error` |
| `sepainst.retrieval` | timer | Time spent in the vector search |
| `sepainst.retrieval.passages`, `sepainst.retrieval.top.score` | summaries | How many chunks the search returned and how close the best one was |
| `sepainst.generation` | timer | Time spent in the model call |
| `sepainst.generation.tokens` | counter, tag `type` | Input and output tokens |
| `sepainst.generation.cost.usd` | counter | Estimated cost, from `sepainst.pricing.*` (US dollars per million tokens) |

Spring AI adds its own `gen_ai.client.*` and `db.vector.client.*` metrics. All of them are available at `/actuator/metrics` and, for Prometheus, at `/actuator/prometheus`:

```bash
curl -s localhost:8080/actuator/prometheus | grep sepainst_
```

Each answer also writes one log line, without the question text:

```
ask outcome=answered sources=2 inputTokens=4120 outputTokens=187 costUsd=0.003791 questionChars=58 ms=4310
```

The `/ask` response carries the token usage (`"usage": {"inputTokens": …, "outputTokens": …}`), and the evaluation report adds tokens and the estimated cost of the run.

### Using Podman instead of Docker

Either give Podman a `docker` command (Spring Boot then manages `compose.yaml` as above):

```bash
sudo dnf install podman-docker docker-compose
systemctl --user enable --now podman.socket
export DOCKER_HOST=unix:///run/user/$UID/podman/podman.sock
```

or start the database yourself and tell Spring Boot not to:

```bash
podman compose up -d
./mvnw spring-boot:run -Dspring-boot.run.arguments="--spring.docker.compose.enabled=false"
```

### Ingesting the documents

```bash
# Downloads the EPC documents listed in application.yaml (once), splits them by section,
# embeds every chunk with Gemini and stores it in pgvector. Safe to run again.
./mvnw spring-boot:run -Dspring-boot.run.arguments="--ingest=all --spring.main.web-application-type=none"
```

Use `--ingest=<id>` for a single document. If the download is blocked, save the PDF manually as `sources/<id>.pdf` — a local copy is always preferred over downloading.

| Id | Document | What it answers | How to get it |
| --- | --- | --- | --- |
| `EPC122-16-2025` | SCT Inst Inter-PSP Implementation Guidelines 2025 | Message formats: pacs.008, pacs.002, camt.056... element by element | Downloaded automatically |
| `EPC004-16-2025` | SCT Inst Scheme Rulebook 2025 | Business rules: who does what, when, time limits, reject reasons | Download the latest 2025 version from the [EPC SCT Inst page](https://www.europeanpaymentscouncil.eu/what-we-do/sepa-instant-credit-transfer) and save it as `sources/EPC004-16-2025.pdf` |

How the documents are chunked:

1. Running headers and footers repeated on most pages are removed.
2. Table-of-contents lines (`2.1 Scope ........ 7`) and table-of-contents pages are removed.
3. Every numbered heading (`2.1.3 Title`) starts a new chunk, so a chunk never mixes two sections. Numbered list items (`14. Note updated...`) are not headings, and chapter numbers must move forward one at a time, so a footnote such as `14 Barring any planned maintenance...` in chapter 4 is not taken for chapter 14. A heading with no text of its own (`2 Messages` directly followed by `2.1 ...`) is kept as context at the top of the next chunk. ISO 20022 element rows (`2.38 1..1 ...`) are not mistaken for headings.
4. Sections longer than 2,000 characters are split at line boundaries.

Each chunk is stored with its document, section, page and a stable id, so re-ingesting overwrites instead of duplicating.

On the Gemini free tier, chunks are embedded in batches of 20 with a 30-second pause, to stay within the tokens-per-minute limit. With a paid key, raise `sepainst.ingestion.batch-size` and set `sepainst.ingestion.pause-between-batches` to `0s`. Changing `EMBEDDING_DIMENSIONS` requires re-creating the `vector_store` table and re-ingesting.

## Tests

```bash
./mvnw verify
```

| Test | Type | Needs |
| --- | --- | --- |
| `AskQuestionServiceTest`, `IngestDocumentServiceTest` | Unit — use cases with fake ports | Nothing |
| `SectionAwareChunkerTest` | Unit — chunking rules | Nothing |
| `EvalCaseTest`, `EvaluationServiceTest`, `YamlEvalCaseSourceTest`, ... | Unit — evaluation scoring, the evaluation set stays valid | Nothing |
| `ObservabilityDecoratorsTest`, `TokenUsageAndPricingTest` | Unit — metrics, tokens and cost | Nothing |
| `HttpDocumentFetcherTest`, `PdfBoxDocumentReaderTest`, `VectorStorePassageStoreTest`, `ChatClientAnswerGeneratorTest`, `AskControllerTest`, ... | Adapter tests (local HTTP server, generated PDFs, mocked vector store and model) | Nothing |
| `ArchitectureTest` | Architecture rules (ArchUnit) | Nothing |
| `SepaInstAssistantApplicationTests` | Integration — app + real pgvector, `/ask` validation over HTTP | Docker |

No API key is needed for the tests: no model is called. Without Docker, the integration test is skipped instead of failing.

On Fedora with Podman instead of Docker:

```bash
systemctl --user enable --now podman.socket
export DOCKER_HOST=unix:///run/user/$UID/podman/podman.sock
export TESTCONTAINERS_RYUK_DISABLED=true
```

## Sources

Source documents are **downloaded locally and never committed** (`sources/` is git-ignored): they are public, but subject to their publishers' intellectual property rights.

- European Payments Council — [SEPA Instant Credit Transfer](https://www.europeanpaymentscouncil.eu/what-we-do/sepa-instant-credit-transfer) rulebook, implementation guidelines and clarification paper
- ISO 20022 — [Catalogue of messages](https://www.iso20022.org/iso-20022-message-definitions)
