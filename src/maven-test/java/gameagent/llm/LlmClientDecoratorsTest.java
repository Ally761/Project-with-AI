package gameagent.llm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

class LlmClientDecoratorsTest {
    @Test
    void resilientClientRetriesRetryableFailuresAndNotifies() throws Exception {
        AtomicInteger attempts = new AtomicInteger();
        List<String> notices = new ArrayList<>();
        LLMClient flaky = client("flaky", request -> {
            if (attempts.incrementAndGet() == 1) throw new LLMException("busy", 503);
            return "ready";
        });

        String result = new ResilientLLMClient(flaky, 0, 2, 0, notices::add)
                .complete(LLMRequest.json("system", "hello"));

        assertEquals("ready", result);
        assertEquals(2, attempts.get());
        assertEquals(1, notices.size());
        assertTrue(notices.get(0).contains("retry 1/2"));
    }

    @Test
    void fallbackMovesToNextClientAfterRetryableFailure() throws Exception {
        List<String> notices = new ArrayList<>();
        LLMClient primary = client("primary", request -> { throw new LLMException("overloaded", 503); });
        LLMClient fallback = client("fallback", request -> "fallback answer");

        String result = new FallbackLLMClient(List.of(primary, fallback), notices::add)
                .complete(LLMRequest.json("system", "hello"));

        assertEquals("fallback answer", result);
        assertEquals(1, notices.size());
        assertTrue(notices.get(0).contains("switching to fallback"));
    }

    private static LLMClient client(String name, Completion completion) {
        return new LLMClient() {
            @Override public String complete(LLMRequest request) throws LLMException { return completion.complete(request); }
            @Override public String name() { return name; }
        };
    }

    @FunctionalInterface
    private interface Completion { String complete(LLMRequest request) throws LLMException; }
}
