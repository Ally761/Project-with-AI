package gameagent.recommend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import gameagent.model.Game;
import gameagent.model.Recommendation;
import gameagent.profile.ProfileEvent;

class GameCatalogTest {
    @TempDir Path temp;

    @Test void newestRecommendationsAppearFirstAndReplaceDuplicateTitles() {
        GameCatalog catalog = new GameCatalog(temp.resolve("catalog.json"));
        catalog.addAll(List.of(rec("Hades", "old"), rec("Celeste", "great")), true);
        catalog.addAll(List.of(rec("hades", "new")), true);
        assertEquals(List.of("hades", "Celeste"), catalog.all().stream().map(r -> r.game().name()).toList());
        assertEquals("new", catalog.all().get(0).reason());
    }

    @Test void catalogSavesAndReloadsRecommendationDetails() {
        Path file = temp.resolve("catalog.json");
        GameCatalog first = new GameCatalog(file);
        first.addAll(List.of(rec("Hades", "fast combat")), true);
        GameCatalog loaded = new GameCatalog(file);
        assertEquals(1, loaded.all().size());
        assertEquals("fast combat", loaded.all().get(0).reason());
        assertEquals(88, loaded.all().get(0).matchScore());
        assertTrue(loaded.all().get(0).game().verified());
    }

    @Test void profileEventsMarkCatalogStaleExceptBookkeeping() {
        GameCatalog catalog = new GameCatalog(null);
        catalog.addAll(List.of(rec("Hades", "reason")), true);
        catalog.onProfileChanged(new ProfileEvent(ProfileEvent.Type.LOG_ADDED, "chat"));
        assertFalse(catalog.isStale());
        catalog.onProfileChanged(new ProfileEvent(ProfileEvent.Type.PREFERENCES_CHANGED, "taste changed"));
        assertTrue(catalog.isStale());
    }

    @Test void clearRemovesAllPicks() {
        GameCatalog catalog = new GameCatalog(temp.resolve("clear.json"));
        catalog.addAll(List.of(rec("Hades", "reason")), true);
        catalog.clear();
        assertTrue(catalog.all().isEmpty());
        assertTrue(new GameCatalog(temp.resolve("clear.json")).all().isEmpty());
    }

    private static Recommendation rec(String name, String reason) {
        return new Recommendation(new Game(name, 1, "description", List.of("Action"), "$1", "2020", "url", true), reason, 88, null);
    }
}
