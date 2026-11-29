package io.github.juliocastro.sepainst.adapter.out.evaluation;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

import io.github.juliocastro.sepainst.application.port.out.EvalCaseSource;
import io.github.juliocastro.sepainst.domain.evaluation.EvalCase;

/** Reads the evaluation set from a YAML file (see {@code eval/questions.yaml}). */
public class YamlEvalCaseSource implements EvalCaseSource {

    private final Path file;

    public YamlEvalCaseSource(Path file) {
        this.file = Objects.requireNonNull(file, "file must not be null");
    }

    @Override
    public List<EvalCase> load() {
        Object document;
        try (Reader reader = Files.newBufferedReader(file)) {
            document = new Yaml(new SafeConstructor(new LoaderOptions())).load(reader);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read the evaluation set " + file.toAbsolutePath(), e);
        }
        if (!(document instanceof Map<?, ?> root) || !(root.get("cases") instanceof List<?> entries)) {
            throw new IllegalArgumentException(file + " must contain a 'cases' list");
        }
        List<EvalCase> cases = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        for (Object entry : entries) {
            EvalCase evalCase = toCase(entry);
            if (!ids.add(evalCase.id())) {
                throw new IllegalArgumentException("Duplicate case id in " + file + ": " + evalCase.id());
            }
            cases.add(evalCase);
        }
        return cases;
    }

    private EvalCase toCase(Object entry) {
        if (!(entry instanceof Map<?, ?> map)) {
            throw new IllegalArgumentException("Every case in " + file + " must be a mapping");
        }
        return new EvalCase(
                text(map, "id"),
                text(map, "question"),
                !Boolean.FALSE.equals(map.get("answerable")),
                map.get("document") == null ? null : map.get("document").toString(),
                texts(map.get("sections")),
                texts(map.get("mustContain")));
    }

    private String text(Map<?, ?> map, String key) {
        Object value = map.get(key);
        if (value == null || value.toString().isBlank()) {
            throw new IllegalArgumentException("A case in " + file + " has no '" + key + "'");
        }
        return value.toString();
    }

    private static List<String> texts(Object value) {
        if (value == null) {
            return List.of();
        }
        if (value instanceof List<?> list) {
            return list.stream().map(Object::toString).toList();
        }
        return List.of(value.toString());
    }
}
