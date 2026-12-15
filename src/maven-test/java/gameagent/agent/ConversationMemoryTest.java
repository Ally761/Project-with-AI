package gameagent.agent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ConversationMemoryTest {
    @Test
    void boundsHistoryWithoutLeavingAnAssistantMessageAtTheStart() {
        ConversationMemory memory = new ConversationMemory(4);
        memory.addTurn("first", "reply one");
        memory.addTurn("second", "reply two");
        memory.addTurn("third", "reply three");

        var messages = memory.snapshot();
        assertEquals(4, messages.size());
        assertEquals("second", messages.get(0).content());
        assertEquals("third", messages.get(2).content());
    }

    @Test
    void clearRemovesAllTurns() {
        ConversationMemory memory = new ConversationMemory(4);
        memory.addTurn("hello", "hi");
        memory.clear();

        assertTrue(memory.snapshot().isEmpty());
    }
}
