package gameagent.news;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import gameagent.llm.LLMClient;
import gameagent.llm.LLMException;
import gameagent.llm.LLMRequest;
import gameagent.model.NewsItem;
import gameagent.profile.Category;
import gameagent.profile.ConflictResolver;
import gameagent.profile.ProfileManager;
import gameagent.profile.ProfileUpdate;
import gameagent.profile.UserProfile;

class NewsServiceTest {
    @TempDir Path temp;

    @Test void mergesDuplicateLinksSortsNewestFirstAndUsesModelRanking() throws Exception {
        var newest = item("Newest roguelike story", "https://news.test/new", Instant.parse("2026-01-02T00:00:00Z"));
        var duplicate = item("Old duplicate", "https://news.test/new", Instant.parse("2026-01-01T00:00:00Z"));
        var other = item("Other story", "https://news.test/other", Instant.parse("2025-12-31T00:00:00Z"));
        NewsService service = service("rank", List.of(source("one", List.of(duplicate, other)), source("two", List.of(newest))),
                request -> "{\"picks\":[{\"index\":0,\"why\":\"personal match\"},{\"index\":1,\"why\":\"also useful\"}]}",
                new ProfileManager(new UserProfile()));

        NewsResult result = service.getNews("roguelike", 3);

        assertTrue(result.aiRanked());
        assertEquals(2, result.items().size());
        assertEquals("Newest roguelike story", result.items().get(0).title());
        assertEquals("personal match", result.items().get(0).why());
    }

    @Test void fallsBackToKeywordRankingWhenModelIsUnavailable() throws Exception {
        ProfileManager profiles = new ProfileManager(new UserProfile());
        profiles.apply(new ProfileUpdate("user").like(Category.GENRE, "Roguelike")
                .dislike(Category.TAG, "Grinding"), ConflictResolver.NEWEST_WINS);
        NewsService service = service("keywords", List.of(source("feed", List.of(
                item("Roguelike update", "https://news.test/rogue", Instant.EPOCH),
                item("Grinding becomes popular", "https://news.test/grind", Instant.EPOCH.plusSeconds(1))))),
                request -> { throw new LLMException("offline", 503); }, profiles);

        NewsResult result = service.getNews("gaming", 5);

        assertFalse(result.aiRanked());
        assertTrue(result.warnings().stream().anyMatch(w -> w.contains("keyword")));
        assertTrue(result.items().stream().noneMatch(item -> item.title().contains("Grinding")));
        assertEquals("Roguelike update", result.items().get(0).title());
    }

    @Test void cachesFeedFetchAndRankingForRepeatedSameRequest() throws Exception {
        AtomicInteger fetches = new AtomicInteger();
        AtomicInteger modelCalls = new AtomicInteger();
        NewsSource feed = new NewsSource() {
            @Override public String name() { return "counted"; }
            @Override public List<NewsItem> fetch() { fetches.incrementAndGet(); return List.of(item("Story", "https://n.test/a", Instant.EPOCH)); }
        };
        NewsService service = service("repeat", List.of(feed), request -> {
            modelCalls.incrementAndGet();
            return "{\"picks\":[{\"index\":0,\"why\":\"fit\"}]}";
        }, new ProfileManager(new UserProfile()));

        service.getNews("", 1);
        service.getNews("", 1);
        assertEquals(1, fetches.get());
        assertEquals(1, modelCalls.get());
    }

    @Test void usesSavedNewsCacheWhenEveryFeedFails() throws Exception {
        Path cache = temp.resolve("shared-cache.json");
        NewsService first = new NewsService(List.of(source("working", List.of(item("Saved story", "https://n.test/saved", Instant.EPOCH)))),
                client(request -> "{\"picks\":[{\"index\":0,\"why\":\"ok\"}]}"), new ProfileManager(new UserProfile()), cache);
        first.getNews("", 1);
        NewsService restarted = new NewsService(List.of(new NewsSource() {
            @Override public String name() { return "down"; }
            @Override public List<NewsItem> fetch() throws NewsException { throw new NewsException("down"); }
        }), client(request -> "{\"picks\":[{\"index\":0,\"why\":\"cached pick\"}]}"), new ProfileManager(new UserProfile()), cache);

        NewsResult result = restarted.getNews("", 1);
        assertTrue(result.fromCache());
        assertEquals("Saved story", result.items().get(0).title());
        assertTrue(result.warnings().stream().anyMatch(w -> w.contains("stored news")));
    }

    @Test void reportsClearErrorWhenNoFeedOrStoredCacheIsAvailable() {
        NewsService service = service("none", List.of(), request -> "{}", new ProfileManager(new UserProfile()));
        assertThrows(NewsException.class, () -> service.getNews("", 5));
    }

    private NewsService service(String name, List<NewsSource> sources, Completion completion, ProfileManager profiles) {
        return new NewsService(sources, client(completion), profiles, temp.resolve(name + ".json"));
    }

    private static LLMClient client(Completion completion) {
        return new LLMClient() {
            @Override public String complete(LLMRequest request) throws LLMException { return completion.complete(request); }
            @Override public String name() { return "news-test"; }
        };
    }

    private static NewsSource source(String name, List<NewsItem> items) {
        return new NewsSource() {
            @Override public String name() { return name; }
            @Override public List<NewsItem> fetch() { return items; }
        };
    }

    private static NewsItem item(String title, String link, Instant published) {
        return new NewsItem(title, link, "test", published, title, "");
    }

    @FunctionalInterface private interface Completion { String complete(LLMRequest request) throws LLMException; }
}
