package com.cjlu.travelplanner.service;

import com.cjlu.travelplanner.model.*;
import com.cjlu.travelplanner.repository.TripRepository;
import org.junit.Test;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertEquals;

public class TripServiceTest {
    @Test public void addActivityReportsTimeConflict() throws Exception {
        TripService service = new TripService(new MemoryRepository(), new ActivityFactory());
        LocalDate date = LocalDate.of(2026, 10, 1);
        Trip trip = service.createTrip("Kyoto", date, date.plusDays(2), new BigDecimal("500"));
        service.addActivity(trip.getId(), date, activity("Temple", "09:00", "11:00"));
        assertTrue(service.addActivity(trip.getId(), date, activity("Train", "10:00", "12:00")).hasConflicts());
    }
    @Test public void createTripAutomaticallySavesChanges() {
        MemoryRepository repository = new MemoryRepository();
        TripService service = new TripService(repository, new ActivityFactory());

        service.createTrip("Kyoto", LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 3), new BigDecimal("500"));

        assertEquals(1, repository.saveCount);
    }
    private Activity activity(String title, String start, String end) { return new SightseeingActivity(title, LocalTime.parse(start), LocalTime.parse(end), BigDecimal.TEN, "test"); }
    private static class MemoryRepository implements TripRepository {
        private int saveCount;
        public List<Trip> loadAll() { return new ArrayList<>(); }
        public void saveAll(List<Trip> trips) { saveCount++; }
    }
}
