package gameagent.calendar;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import gameagent.llm.LLMClient;
import gameagent.llm.LLMException;
import gameagent.llm.LLMRequest;
import gameagent.playtime.GameEstimate;
import gameagent.playtime.PlaytimeEstimator;
import gameagent.profile.Category;
import gameagent.profile.ConflictResolver;
import gameagent.profile.ProfileManager;
import gameagent.profile.ProfileUpdate;
import gameagent.profile.UserProfile;
import gameagent.recommend.GameCatalog;

class CalendarServiceTest {
    @TempDir Path temp;

    @Test void compactAvailabilityParsesWithoutCallingModel() throws Exception {
        AtomicInteger modelCalls = new AtomicInteger();
        CalendarService calendar = service("compact", names -> Map.of(), request -> {
            modelCalls.incrementAndGet();
            return "{}";
        }, new ProfileManager(new UserProfile()));
        var result = calendar.setAvailability("mon,wed 20:00-22:00 chill");
        assertEquals(2, result.size());
        assertEquals(DayOfWeek.WEDNESDAY, result.get(1).day());
        assertEquals(0, modelCalls.get());
    }

    @Test void freeTextAvailabilityUsesModelAndSkipsMalformedBlocks() throws Exception {
        CalendarService calendar = service("free-text", names -> Map.of(), request -> """
                {"slots":[
                  {"days":["Tue"],"start":"9:00","end":"10:30","vibe":"chill"},
                  {"days":["noday"],"start":"20:00","end":"21:00"},
                  {"days":["fri"],"start":"broken","end":"21:00"}]}
                """, new ProfileManager(new UserProfile()));
        var slots = calendar.setAvailability("I can play Tuesday mornings");
        assertEquals(1, slots.size());
        assertEquals(DayOfWeek.TUESDAY, slots.get(0).day());
        assertEquals(LocalTime.of(9, 0), slots.get(0).start());
        assertEquals(90, slots.get(0).minutes());
    }

    @Test void freeTextFailureExplainsCompactSyntax() {
        CalendarService calendar = service("bad-text", names -> Map.of(), request -> "{\"slots\":[]}", new ProfileManager(new UserProfile()));
        CalendarException error = assertThrows(CalendarException.class, () -> calendar.setAvailability("whenever"));
        assertTrue(error.getMessage().contains("mon,wed"));
    }

    @Test void gameInputIsValidatedAndDuplicateNamesReplaceExistingEntry() throws Exception {
        CalendarService calendar = service("game-input", names -> Map.of(), request -> "{}", new ProfileManager(new UserProfile()));
        assertThrows(CalendarException.class, () -> calendar.addGame("  ", 2.0));
        assertThrows(CalendarException.class, () -> calendar.addGame("Hades", 0.0));
        calendar.addGame("Hades", 10.0);
        calendar.addGame(" hades ", 12.0);
        assertEquals(1, calendar.games().size());
        assertEquals(12.0, calendar.games().get(0).hours());
    }

    @Test void planningRequiresValidRangeAvailabilityAndGames() throws Exception {
        CalendarService calendar = service("requirements", names -> Map.of(), request -> "{}", new ProfileManager(new UserProfile()));
        assertThrows(CalendarException.class, () -> calendar.createCalendar(1, ScheduleMode.FOCUS));
        calendar.setAvailability("mon 20:00-22:00");
        assertThrows(CalendarException.class, () -> calendar.createCalendar(0, ScheduleMode.FOCUS));
        assertThrows(CalendarException.class, () -> calendar.createCalendar(CalendarService.MAX_WEEKS + 1, ScheduleMode.FOCUS));
        assertThrows(CalendarException.class, () -> calendar.createCalendar(1, ScheduleMode.FOCUS));
    }

    @Test void focusPlanFitsUserHoursAndUsesDeterministicDate() throws Exception {
        AtomicInteger estimateCalls = new AtomicInteger();
        CalendarService calendar = service("focus", names -> {
            estimateCalls.incrementAndGet();
            return Map.of("Hades", new GameEstimate(10, List.of(), true));
        }, request -> "{}", new ProfileManager(new UserProfile()));
        calendar.setAvailability("mon 20:00-21:00 chill");
        calendar.addGame("Hades", 1.0);
        CalendarPlan plan = calendar.createCalendar(1, ScheduleMode.FOCUS);

        assertEquals(LocalDate.of(2026, 1, 5), plan.start());
        assertEquals(1, plan.sessions().size());
        assertEquals(60, plan.totalMinutes());
        assertEquals("Hades", plan.sessions().get(0).game());
        assertTrue(plan.sessions().get(0).completesGame());
        assertEquals(1, estimateCalls.get());
    }

    @Test void profilePreferenceChangesMarkExistingPlanStale() throws Exception {
        ProfileManager profiles = new ProfileManager(new UserProfile());
        CalendarService calendar = service("stale", names -> Map.of(), request -> "{}", profiles);
        profiles.addListener(calendar);
        calendar.setAvailability("mon 20:00-21:00");
        calendar.addGame("Hades", 1.0);
        calendar.createCalendar(1, ScheduleMode.FOCUS);
        assertFalse(calendar.isStale());
        profiles.apply(new ProfileUpdate("user").like(Category.GENRE, "Action"), ConflictResolver.NEWEST_WINS);
        assertTrue(calendar.isStale());
    }

    @Test void availabilityAndGamesPersistAcrossServiceRestart() throws Exception {
        CalendarService first = service("persist", names -> Map.of(), request -> "{}", new ProfileManager(new UserProfile()));
        first.setAvailability("sat 14:00-16:00 intense");
        first.addGame("Celeste", 8.0);

        CalendarService restarted = service("persist", names -> Map.of(), request -> "{}", new ProfileManager(new UserProfile()));
        assertEquals(first.availability(), restarted.availability());
        assertEquals(first.games(), restarted.games());
    }

    @Test void clearAvailabilityPersistsAndRemovesSlots() throws Exception {
        CalendarService calendar = service("clear", names -> Map.of(), request -> "{}", new ProfileManager(new UserProfile()));
        calendar.setAvailability("sun 10:00-12:00");
        calendar.clearAvailability();
        assertTrue(calendar.availability().isEmpty());
        assertTrue(service("clear", names -> Map.of(), request -> "{}", new ProfileManager(new UserProfile())).availability().isEmpty());
    }

    private CalendarService service(String name, PlaytimeEstimator estimator, Completion completion, ProfileManager profiles) {
        LLMClient llm = new LLMClient() {
            @Override public String complete(LLMRequest request) throws LLMException { return completion.complete(request); }
            @Override public String name() { return "calendar-test"; }
        };
        return new CalendarService(new CalendarStore(temp.resolve(name + ".json")),
                new GameCatalog(temp.resolve(name + "-catalog.json")), estimator, llm, profiles,
                () -> LocalDate.of(2026, 1, 5));
    }

    @FunctionalInterface private interface Completion { String complete(LLMRequest request) throws LLMException; }
}
