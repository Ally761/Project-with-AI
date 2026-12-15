package gameagent.calendar;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import org.junit.jupiter.api.Test;

class SchedulingStrategyTest {
    private static final LocalDate DAY = LocalDate.of(2026, 1, 5);

    @Test void focusFinishesGamesInPriorityOrder() {
        List<Session> result = new FocusScheduling().schedule(List.of(slot(120, "")),
                List.of(game("A", 60), game("B", 60)));
        assertEquals(List.of("A", "B"), result.stream().map(Session::game).toList());
        assertTrue(result.get(0).completesGame());
        assertTrue(result.get(1).completesGame());
    }

    @Test void mixRotatesAcrossGamesAndCapsLongSessions() {
        List<Session> result = new VarietyScheduling().schedule(List.of(slot(90, ""),
                new Occurrence(DAY.plusDays(1), LocalTime.NOON, 90, "")),
                List.of(game("A", 200), game("B", 200)));
        assertEquals(List.of("A", "B"), result.stream().map(Session::game).toList());
        assertTrue(result.stream().allMatch(s -> s.minutes() <= VarietyScheduling.MAX_SESSION_MINUTES));
    }

    @Test void schedulingPrefersGameMatchingSlotVibe() {
        List<Session> result = new FocusScheduling().schedule(List.of(slot(60, "chill")),
                List.of(new PlanGame("Action game", 60, List.of("intense")),
                        new PlanGame("Cozy game", 60, List.of("chill", "relaxed"))));
        assertEquals("Cozy game", result.get(0).game());
    }

    @Test void leftoverSmallerThanMinimumChunkIsNotStarted() {
        List<Session> result = new FocusScheduling().schedule(List.of(slot(100, "")),
                List.of(game("A", 200), game("B", 200)));
        assertEquals(1, result.size());
        assertEquals(100, result.get(0).minutes());
    }

    @Test void sessionEndAndPlanTotalsAreConsistent() {
        Session session = new Session(DAY, LocalTime.of(20, 0), 90, "A", false, "chill");
        assertEquals(LocalTime.of(21, 30), session.end());
        CalendarPlan plan = new CalendarPlan(DAY, 2, ScheduleMode.FOCUS, List.of(session), List.of(), List.of(), List.of());
        assertEquals(DAY.plusDays(13), plan.end());
        assertEquals(90, plan.totalMinutes());
    }

    private static Occurrence slot(int minutes, String vibe) { return new Occurrence(DAY, LocalTime.NOON, minutes, vibe); }
    private static PlanGame game(String name, int minutes) { return new PlanGame(name, minutes, List.of()); }
}
