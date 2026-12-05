package com.telemetry.unit;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.telemetry.config.OllamaConfig.OllamaProperties;
import java.util.List;
import org.junit.jupiter.api.Test;

class OllamaPropertiesTests {
    private final OllamaProperties props = new OllamaProperties(
            "http://localhost:11434", "qwen3:8b", false, List.of("bge-m3", "embeddinggemma:300m"), 600, 900);

    @Test
    void excludesConfiguredModelsAndDefaultLatestTag() {
        assertTrue(props.isModelExcluded("bge-m3"));
        assertTrue(props.isModelExcluded("bge-m3:latest"));
        assertTrue(props.isModelExcluded("embeddinggemma:300m"));
    }

    @Test
    void doesNotExcludeOtherModelTags() {
        assertFalse(props.isModelExcluded("bge-m3:8b"));
        assertFalse(props.isModelExcluded("qwen3:8b"));
    }
}
