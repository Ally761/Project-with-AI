package gameagent.config;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class AppConfigTest {
    @Test
    void usesGeminiDefaultsAndFiltersFallbackDuplicates() {
        AppConfig config = new AppConfig(Map.of(
                "LLM_MODEL", "gemini-3.5-flash",
                "LLM_FALLBACK_MODELS", "gemini-3.5-flash, gemini-3.5-flash-lite, gemini-3.5-flash-lite"));

        assertEquals("gemini", config.provider());
        assertEquals("gemini-3.5-flash", config.model());
        assertEquals(List.of("gemini-3.5-flash-lite"), config.fallbackModels());
    }
}
