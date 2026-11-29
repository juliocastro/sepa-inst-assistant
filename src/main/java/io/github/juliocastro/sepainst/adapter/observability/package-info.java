/**
 * Observability decorators: they wrap the application ports, measure every call with Micrometer
 * and delegate. The domain and application layers stay unaware of metrics.
 *
 * <p>Metrics (all prefixed {@code sepainst}):
 * <ul>
 *   <li>{@code sepainst.ask} — timer per question, tag {@code outcome}: answered, not_answered
 *       (model called, nothing cited), declined (no relevant passage, model not called), error</li>
 *   <li>{@code sepainst.retrieval} — timer of the vector search; {@code sepainst.retrieval.passages}
 *       and {@code sepainst.retrieval.top.score} — what the search returned</li>
 *   <li>{@code sepainst.generation} — timer of the model call; {@code sepainst.generation.tokens}
 *       (tag {@code type}: input, output) and {@code sepainst.generation.cost.usd} — estimated cost</li>
 * </ul>
 * Spring AI adds its own {@code gen_ai.client.*} and {@code db.vector.client.*} metrics.
 */
package io.github.juliocastro.sepainst.adapter.observability;
