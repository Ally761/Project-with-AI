package gameagent.calendar;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.DayOfWeek;

import org.junit.jupiter.api.Test;

class AvailabilityParserTest {
    @Test
    void expandsWeekdaysAndPreservesDurationAndVibe() throws Exception {
        var slots = AvailabilityParser.parse("weekdays 19:00-20:30 chill");

        assertEquals(5, slots.size());
        assertEquals(DayOfWeek.MONDAY, slots.get(0).day());
        assertEquals(90, slots.get(0).minutes());
        assertEquals("chill", slots.get(0).vibe());
        assertEquals(DayOfWeek.FRIDAY, slots.get(4).day());
    }

    @Test
    void rejectsInvalidAndCrossMidnightRanges() {
        assertThrows(CalendarException.class, () -> AvailabilityParser.parse("mon 24:00-25:00"));
        assertThrows(CalendarException.class, () -> AvailabilityParser.parse("sat 23:00-01:00"));
    }
}
