package com.cjlu.travelplanner.model;

import org.junit.Test;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import static org.junit.Assert.*;

public class TripTest {
    @Test public void remainingBudgetSubtractsAllActivityCosts() {
        Trip trip = new Trip("Kyoto", LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 3), new BigDecimal("500"));
        trip.addActivity(LocalDate.of(2026, 10, 1), activity("Temple", "09:00", "11:00", "100"));
        assertEquals(0, new BigDecimal("400").compareTo(trip.getRemainingBudget()));
    }
    @Test public void detectsConflictForSameDay() {
        Trip trip = new Trip("Kyoto", LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 3), new BigDecimal("500"));
        LocalDate date = LocalDate.of(2026, 10, 1);
        trip.addActivity(date, activity("Temple", "09:00", "11:00", "100"));
        assertEquals(1, trip.findConflicts(date, activity("Train", "10:00", "12:00", "30")).size());
    }
    @Test public void removeLastActivityAlsoRemovesTheEmptyDay() {
        Trip trip = new Trip("Kyoto", LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 3), new BigDecimal("500"));
        LocalDate date = LocalDate.of(2026, 10, 1);
        trip.addActivity(date, activity("Temple", "09:00", "11:00", "100"));

        trip.removeActivity(date, 0);

        assertTrue(trip.getDays().isEmpty());
    }

    @Test public void rejectsWhitespaceOnlyDestination() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> new Trip("\u3000", LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 3),
                        new BigDecimal("500")));

        assertEquals("Destination is required", error.getMessage());
    }

    private Activity activity(String title, String start, String end, String cost) {
        return new SightseeingActivity(title, LocalTime.parse(start), LocalTime.parse(end), new BigDecimal(cost), "test");
    }
}
