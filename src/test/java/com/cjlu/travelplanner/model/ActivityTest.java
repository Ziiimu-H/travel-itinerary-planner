package com.cjlu.travelplanner.model;

import org.junit.Test;

import java.math.BigDecimal;
import java.time.LocalTime;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class ActivityTest {
    @Test
    public void overlapsReturnsTrueForIntersectingTimes() {
        Activity first = new SightseeingActivity("Museum", LocalTime.of(9, 0), LocalTime.of(11, 0), new BigDecimal("50"), "Art");
        Activity second = new TransportActivity("Train", LocalTime.of(10, 30), LocalTime.of(12, 0), new BigDecimal("30"), "Rail");

        assertTrue(first.overlaps(second));
    }

    @Test
    public void overlapsReturnsFalseWhenActivitiesOnlyTouchAtBoundary() {
        Activity first = new SightseeingActivity("Museum", LocalTime.of(9, 0), LocalTime.of(11, 0), new BigDecimal("50"), "Art");
        Activity second = new TransportActivity("Train", LocalTime.of(11, 0), LocalTime.of(12, 0), new BigDecimal("30"), "Rail");

        assertFalse(first.overlaps(second));
    }

    @Test
    public void rejectsWhitespaceOnlyTitleAndDetails() {
        assertThrows(IllegalArgumentException.class,
                () -> new SightseeingActivity("\u3000", LocalTime.of(9, 0), LocalTime.of(11, 0),
                        BigDecimal.TEN, "Details"));
        assertThrows(IllegalArgumentException.class,
                () -> new SightseeingActivity("Museum", LocalTime.of(9, 0), LocalTime.of(11, 0),
                        BigDecimal.TEN, "\u3000"));
    }
}
