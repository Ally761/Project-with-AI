package gameagent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import gameagent.agent.AgentController;
import gameagent.data.GameDataSource;
import gameagent.llm.LLMClient;
import gameagent.llm.LLMException;
import gameagent.llm.LLMRequest;
import gameagent.model.Game;
import gameagent.news.NewsSource;
import gameagent.steam.SteamProfileSource;

class AgentControllerIntegrationTest {
    @TempDir Path dataDir;

    @Test
    void controllerRunsPreferenceToolAndRetainsConversationAcrossChats() throws Exception {
        List<LLMRequest> requests = new ArrayList<>();
        LLMClient llm = new LLMClient() {
            @Override
            public String complete(LLMRequest request) {
                requests.add(request);
                return switch (requests.size()) {
                    case 1 -> "{\"tool\":\"update_preferences\",\"args\":{\"likes\":[{\"category\":\"genre\",\"name\":\"Roguelike\"}]},\"reply\":\"\"}";
                    default -> "{\"tool\":null,\"reply\":\"I will remember that.\"}";
                };
            }

            @Override public String name() { return "offline-test"; }
        };
        GameDataSource games = new GameDataSource() {
            @Override public List<Game> search(String term, int limit) { return List.of(); }
            @Override public Optional<Game> findByName(String name) { return Optional.empty(); }
            @Override public Optional<Game> findByAppId(long id, String name) { return Optional.empty(); }
            @Override public List<Game> trending(int limit) { return List.of(); }
        };
        SteamProfileSource steam = reference -> null;
        List<NewsSource> news = List.of();

        AgentController agent = AppContext.build(llm, games, steam, news, dataDir);

        assertEquals("I will remember that.", agent.chat("I like roguelikes.").text());
        assertTrue(agent.profile().preferences().stream().anyMatch(p -> p.name().equals("Roguelike")));
        agent.chat("What games fit my taste?");

        var secondChatRequest = requests.get(2);
        assertEquals(3, secondChatRequest.messages().size());
        assertEquals("I like roguelikes.", secondChatRequest.messages().get(0).content());
        assertEquals("What games fit my taste?", secondChatRequest.messages().get(2).content());
    }
}
