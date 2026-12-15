package gameagent.llm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import gameagent.util.Json;

class LlmRequestEncodingTest {
    @Test void geminiEncodingMapsRolesAndMergesConsecutiveTurns() throws Exception {
        var req = new LLMRequest("sys", List.of(Message.user("first"), Message.user("second"), Message.assistant("answer")), true, 0.2);
        Map<String, Object> body = Json.parseObject(GeminiClient.buildBodyForTest(req, "gemini-2.5-flash", null));
        var contents = Json.list(body, "contents");
        assertEquals(2, contents.size());
        assertEquals("user", Json.str(Json.asObject(contents.get(0)), "role"));
        assertEquals("model", Json.str(Json.asObject(contents.get(1)), "role"));
        assertTrue(Json.str(Json.asObject(Json.list(Json.asObject(contents.get(0)), "parts").get(0)), "text").contains("first\n\nsecond"));
    }

    @Test void geminiThreeOmitsTemperatureAndCarriesThinkingSetting() throws Exception {
        Map<String, Object> body = Json.parseObject(GeminiClient.buildBodyForTest(LLMRequest.json("s", "u"),
                "gemini-3-flash", Map.of("thinkingLevel", "low")));
        Map<String, Object> generation = Json.obj(body, "generationConfig");
        assertFalse(generation.containsKey("temperature"));
        assertEquals("low", Json.str(Json.obj(generation, "thinkingConfig"), "thinkingLevel"));
        assertEquals("application/json", Json.str(generation, "responseMimeType"));
    }

    @Test void openAiEncodingIncludesSystemRoleHistoryAndJsonMode() throws Exception {
        var req = new LLMRequest("system", List.of(Message.user("question"), Message.assistant("prior")), true, 0.4);
        Map<String, Object> body = Json.parseObject(OpenAICompatibleClient.buildBody("local-model", req));
        var messages = Json.list(body, "messages");
        assertEquals("local-model", Json.str(body, "model"));
        assertEquals("system", Json.str(Json.asObject(messages.get(0)), "role"));
        assertEquals("assistant", Json.str(Json.asObject(messages.get(2)), "role"));
        assertEquals("json_object", Json.str(Json.obj(body, "response_format"), "type"));
    }

    @Test void geminiResponseJoinsTextPartsAndExplainsBlockedEmptyCandidate() throws Exception {
        assertEquals("one two", GeminiClient.parseResponse("{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"one \"},{\"text\":\"two\"}]}}]}"));
        LLMException error = org.junit.jupiter.api.Assertions.assertThrows(LLMException.class,
                () -> GeminiClient.parseResponse("{\"candidates\":[],\"promptFeedback\":{\"blockReason\":\"SAFETY\"}}"));
        assertTrue(error.getMessage().contains("SAFETY"));
    }
}
