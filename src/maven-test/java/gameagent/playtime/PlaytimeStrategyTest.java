package gameagent.playtime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

class PlaytimeStrategyTest {
    @Test void generalStrategyUsesTypicalHoursWhenHistoryIsTooSmall() {
        var result = new GeneralPlaytimeStrategy().estimate("Hades", new GameEstimate(20, List.of(), true),
                List.of(new PaceSample("Celeste", 10, 8)), 12);
        assertEquals(20.0, result.personalHours());
        assertFalse(result.personalized());
        assertTrue(result.notes().get(0).contains("need 3"));
    }

    @Test void paceStrategyUsesMedianRatioRatherThanAnOutlier() {
        var samples = List.of(new PaceSample("A", 10, 8), new PaceSample("B", 10, 10),
                new PaceSample("C", 10, 14), new PaceSample("D", 10, 100));
        var result = new PacePlaytimeStrategy().estimate("Target", new GameEstimate(20, List.of(), true), samples, 5);
        assertEquals(1.2, result.paceFactor(), 0.0001);
        assertEquals(24.0, result.personalHours(), 0.0001);
        assertEquals(4, result.samples());
        assertTrue(result.notes().get(0).contains("slower than"));
    }

    @Test void paceStrategyClampsFactorsToConfiguredBounds() {
        var slow = List.of(new PaceSample("A", 10, 30), new PaceSample("B", 10, 30), new PaceSample("C", 10, 30));
        var fast = List.of(new PaceSample("A", 10, 1), new PaceSample("B", 10, 1), new PaceSample("C", 10, 1));
        assertEquals(1.6, new PacePlaytimeStrategy().estimate("Slow", new GameEstimate(10, List.of(), true), slow, 0).paceFactor());
        assertEquals(0.6, new PacePlaytimeStrategy().estimate("Fast", new GameEstimate(10, List.of(), true), fast, 0).paceFactor());
    }

    @Test void estimateMarksMinutesAndUnknownPlaceholder() {
        assertEquals(91, new GameEstimate(1.51, List.of(), true).minutes());
        assertTrue(GameEstimate.unknown().isUnknown());
        assertFalse(new GameEstimate(10, List.of("chill"), false).isUnknown());
    }

    @Test void paceSamplesExposePlayedToTypicalRatio() {
        assertEquals(1.5, new PaceSample("Game", 20, 30).ratio());
    }
}
