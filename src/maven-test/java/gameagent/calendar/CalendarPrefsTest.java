package gameagent.calendar;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.DayOfWeek;
import java.util.EnumSet;
import java.util.List;

import org.junit.jupiter.api.Test;

class CalendarPrefsTest {
    @Test void noneHasNoAdjustments() {
        assertEquals("none", CalendarPrefs.none().describe());
    }

    @Test void mergeCombinesBlockedDaysAndDeduplicatesNamesIgnoringCase() {
        CalendarPrefs left = new CalendarPrefs(EnumSet.of(DayOfWeek.FRIDAY), 60,
                List.of("Hades"), List.of("Dead Cells"));
        CalendarPrefs right = new CalendarPrefs(EnumSet.of(DayOfWeek.MONDAY), 45,
                List.of("hades", "Celeste"), List.of("dead cells", "Risk of Rain 2"));
        CalendarPrefs merged = left.merge(right, false);
        assertEquals(EnumSet.of(DayOfWeek.FRIDAY, DayOfWeek.MONDAY), merged.blockedDays());
        assertEquals(45, merged.maxSessionMinutes());
        assertEquals(List.of("Hades", "Celeste"), merged.priority());
        assertEquals(List.of("Dead Cells", "Risk of Rain 2"), merged.excluded());
    }

    @Test void resetMergeReplacesEarlierAdjustments() {
        CalendarPrefs old = new CalendarPrefs(EnumSet.of(DayOfWeek.FRIDAY), 60, List.of("Hades"), List.of());
        CalendarPrefs replacement = new CalendarPrefs(EnumSet.of(DayOfWeek.MONDAY), 0, List.of(), List.of("Celeste"));
        CalendarPrefs merged = old.merge(replacement, true);
        assertEquals(EnumSet.of(DayOfWeek.MONDAY), merged.blockedDays());
        assertEquals(0, merged.maxSessionMinutes());
        assertTrue(merged.priority().isEmpty());
        assertEquals(List.of("Celeste"), merged.excluded());
    }

    @Test void exclusionsCompareNormalizedNames() {
        CalendarPrefs prefs = new CalendarPrefs(EnumSet.noneOf(DayOfWeek.class), 0, List.of(), List.of("Hades II"));
        assertTrue(prefs.isExcluded(" hades  ii "));
        assertFalse(prefs.isExcluded("Hades"));
    }

    @Test void scheduleModeAliasesAreLenientAndUnknownDefaultsToFocus() {
        assertEquals(ScheduleMode.MIX, ScheduleMode.parse("rotate"));
        assertEquals(ScheduleMode.MIX, ScheduleMode.parse("VARIETY"));
        assertEquals(ScheduleMode.FOCUS, ScheduleMode.parse("unknown"));
        assertTrue(ScheduleMode.isModeWord("mix"));
        assertFalse(ScheduleMode.isModeWord("mixed"));
    }
}
