package gameagent.agent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import gameagent.llm.LLMClient;
import gameagent.llm.LLMException;
import gameagent.llm.LLMRequest;
import gameagent.profile.ProfileManager;
import gameagent.profile.UserProfile;

class ChatAgentToolLoopTest {
    @Test void returnsFinalModelAnswerWithoutInvokingTools() throws Exception {
        var llm = scripted(request -> "{\"tool\":null,\"reply\":\"hello back\"}");
        var agent = new ChatAgent(llm, new ToolRegistry(), new ProfileManager(new UserProfile()), new ConversationMemory(6));
        AgentReply reply = agent.chat("hello");
        assertEquals("hello back", reply.text());
        assertTrue(reply.context().toolsUsed.isEmpty());
    }

    @Test void executesRequestedToolAndFeedsObservationBackToModel() throws Exception {
        List<LLMRequest> requests = new ArrayList<>();
        AtomicInteger calls = new AtomicInteger();
        LLMClient llm = new LLMClient() {
            @Override public String complete(LLMRequest request) {
                requests.add(request);
                return calls.getAndIncrement() == 0
                        ? "{\"tool\":\"lookup\",\"args\":{\"name\":\"Hades\"}}"
                        : "{\"tool\":null,\"reply\":\"found it\"}";
            }
            @Override public String name() { return "chat-test"; }
        };
        AtomicInteger toolCalls = new AtomicInteger();
        ToolRegistry tools = new ToolRegistry().register(tool("lookup", (args, context) -> {
            toolCalls.incrementAndGet();
            return ToolResult.ok("Game found: " + args.get("name"));
        }));
        ChatAgent agent = new ChatAgent(llm, tools, new ProfileManager(new UserProfile()), new ConversationMemory(6));

        AgentReply reply = agent.chat("Find Hades");

        assertEquals("found it", reply.text());
        assertEquals(1, toolCalls.get());
        assertEquals(List.of("lookup"), reply.context().toolsUsed);
        assertTrue(requests.get(1).messages().stream().anyMatch(m -> m.content().contains("Game found: Hades")));
    }

    @Test void repeatedIdenticalToolCallIsRejectedWithoutSecondExecution() throws Exception {
        AtomicInteger llmCalls = new AtomicInteger();
        AtomicInteger toolCalls = new AtomicInteger();
        LLMClient llm = scripted(request -> llmCalls.getAndIncrement() < 2
                ? "{\"tool\":\"lookup\",\"args\":{\"id\":1}}"
                : "{\"tool\":null,\"reply\":\"done\"}");
        ToolRegistry tools = new ToolRegistry().register(tool("lookup", (args, context) -> {
            toolCalls.incrementAndGet();
            return ToolResult.ok("one result");
        }));
        ChatAgent agent = new ChatAgent(llm, tools, new ProfileManager(new UserProfile()), new ConversationMemory(6));
        assertEquals("done", agent.chat("go").text());
        assertEquals(1, toolCalls.get());
    }

    @Test void malformedJsonGetsOneRepairAttemptThenFallsBackToPlainText() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        ChatAgent agent = new ChatAgent(scripted(request -> calls.getAndIncrement() == 0 ? "not json" : "still not json"),
                new ToolRegistry(), new ProfileManager(new UserProfile()), new ConversationMemory(4));
        assertEquals("not json", agent.chat("test").text());
        assertEquals(2, calls.get());
    }

    @Test void unknownToolIsReturnedAsObservationThenAgentCanFinish() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        List<LLMRequest> requests = new ArrayList<>();
        LLMClient llm = new LLMClient() {
            @Override public String complete(LLMRequest r) {
                requests.add(r);
                return calls.getAndIncrement() == 0 ? "{\"tool\":\"missing\",\"args\":{}}"
                        : "{\"tool\":null,\"reply\":\"finished\"}";
            }
            @Override public String name() { return "chat-test"; }
        };
        ChatAgent agent = new ChatAgent(llm, new ToolRegistry(), new ProfileManager(new UserProfile()), new ConversationMemory(4));
        assertEquals("finished", agent.chat("try it").text());
        assertTrue(requests.get(1).messages().stream().anyMatch(m -> m.content().contains("Unknown tool")));
    }

    private static LLMClient scripted(Completion c) {
        return new LLMClient() {
            @Override public String complete(LLMRequest request) throws LLMException { return c.complete(request); }
            @Override public String name() { return "chat-script"; }
        };
    }

    private static Tool tool(String name, Execute execute) {
        return new Tool() {
            @Override public String name() { return name; }
            @Override public String description() { return "test tool"; }
            @Override public ToolResult execute(Map<String, Object> args, ToolContext context) { return execute.apply(args, context); }
        };
    }

    @FunctionalInterface private interface Completion { String complete(LLMRequest request) throws LLMException; }
    @FunctionalInterface private interface Execute { ToolResult apply(Map<String, Object> args, ToolContext context); }
}
