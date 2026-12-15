package gameagent.profile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import gameagent.model.GameFeedback;
import gameagent.model.OwnedGame;
import gameagent.model.SteamLink;

class ProfileManagerTest {
    @TempDir Path temp;

    @Test void latestOpinionWinsAcrossCaseAndWhitespaceVariants() {
        ProfileManager manager = new ProfileManager(new UserProfile());
        manager.apply(new ProfileUpdate("user").like(Category.GENRE, "  Action   RPG "), ConflictResolver.NEWEST_WINS);
        manager.apply(new ProfileUpdate("chat").dislike(Category.GENRE, "action rpg"), ConflictResolver.NEWEST_WINS);

        var preference = manager.profile().find(Category.GENRE, "Action RPG").orElseThrow();
        assertEquals(Sentiment.DISLIKE, preference.sentiment());
        assertEquals(1, manager.profile().preferences().size());
    }

    @Test void keepExistingResolverDoesNotOverrideAnExistingOpinion() {
        ProfileManager manager = new ProfileManager(new UserProfile());
        manager.apply(new ProfileUpdate("user").like(Category.TAG, "Co-op"), ConflictResolver.NEWEST_WINS);
        var result = manager.apply(new ProfileUpdate("steam").dislike(Category.TAG, "Co-op"), ConflictResolver.KEEP_EXISTING);

        assertEquals(Sentiment.LIKE, manager.profile().find(Category.TAG, "Co-op").orElseThrow().sentiment());
        assertEquals(1, result.skipped().size());
    }

    @Test void reinforcesLikesUpToMaximumWeight() {
        ProfileManager manager = new ProfileManager(new UserProfile());
        for (int i = 0; i < 10; i++) manager.apply(new ProfileUpdate("user").like(Category.GAME, "Hades"), ConflictResolver.NEWEST_WINS);
        assertEquals(Preference.MAX_WEIGHT, manager.profile().find(Category.GAME, "Hades").orElseThrow().weight());
    }

    @Test void duplicateNotesAreIgnoredCaseInsensitively() {
        ProfileManager manager = new ProfileManager(new UserProfile());
        manager.apply(new ProfileUpdate("user").note("Short sessions"), ConflictResolver.NEWEST_WINS);
        var result = manager.apply(new ProfileUpdate("user").note("short sessions"), ConflictResolver.NEWEST_WINS);
        assertEquals(List.of("Short sessions"), manager.profile().notes());
        assertEquals(1, result.skipped().size());
    }

    @Test void observersReceiveRelevantChangesAndReset() {
        ProfileManager manager = new ProfileManager(new UserProfile());
        List<ProfileEvent.Type> events = new ArrayList<>();
        manager.addListener(event -> events.add(event.type()));
        manager.apply(new ProfileUpdate("user").like(Category.GENRE, "Puzzle"), ConflictResolver.NEWEST_WINS);
        manager.log("chat", "hello");
        manager.reset();
        assertEquals(List.of(ProfileEvent.Type.PREFERENCES_CHANGED, ProfileEvent.Type.LOG_ADDED, ProfileEvent.Type.RESET), events);
    }

    @Test void feedbackReplacesPriorRatingForSameGame() {
        ProfileManager manager = new ProfileManager(new UserProfile());
        manager.recordFeedback(new GameFeedback("Hades", 3, "okay", Instant.EPOCH));
        manager.recordFeedback(new GameFeedback("hades", 5, "excellent", Instant.EPOCH.plusSeconds(1)));
        assertEquals(1, manager.profile().feedback().size());
        assertEquals(5, manager.profile().feedback().get(0).rating());
    }

    @Test void profileRepositoryRoundTripsPreferencesNotesAndShownGames() throws Exception {
        var repo = new JsonProfileRepository(temp.resolve("profile.json"));
        ProfileManager manager = new ProfileManager(new UserProfile());
        manager.apply(new ProfileUpdate("user").like(Category.GENRE, "Puzzle").note("short sessions"), ConflictResolver.NEWEST_WINS);
        manager.markShown(List.of("Celeste", "Hades"));
        repo.save(manager.profile());

        UserProfile loaded = repo.load();
        assertEquals(Sentiment.LIKE, loaded.find(Category.GENRE, "puzzle").orElseThrow().sentiment());
        assertEquals(List.of("short sessions"), loaded.notes());
        assertTrue(loaded.shownGames().contains("Celeste"));
        assertTrue(loaded.isSparse());
    }

    @Test void linkedLibrarySupportsOwnershipAndUnlinkingImportedPreferences() {
        ProfileManager manager = new ProfileManager(new UserProfile());
        manager.apply(new ProfileUpdate("steam").like(Category.GENRE, "Action"), ConflictResolver.NEWEST_WINS);
        manager.linkSteam(new SteamLink("id", "Player", "url", Instant.EPOCH), List.of(new OwnedGame(1, "Hades", 10, 1)));
        assertTrue(manager.profile().owns("  HADES "));
        assertEquals(1, manager.unlinkSteam(true).size());
        assertFalse(manager.profile().owns("Hades"));
        assertTrue(manager.profile().preferences().isEmpty());
    }
}
