package com.cjlu.travelplanner.repository;

import com.cjlu.travelplanner.model.Activity;
import com.cjlu.travelplanner.model.ActivityType;
import com.cjlu.travelplanner.model.Trip;
import com.cjlu.travelplanner.service.ActivityFactory;
import com.cjlu.travelplanner.service.TripCatalogService;
import org.junit.After;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class DerbyTripDaoTest {
    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    private Path database;

    @After
    public void shutDownTestDatabase() throws SQLException {
        if (database != null && Files.isDirectory(database)) {
            SQLException shutdown = assertThrows(SQLException.class,
                    () -> DriverManager.getConnection("jdbc:derby:" + database + ";shutdown=true"));
            assertEquals("08006", shutdown.getSQLState());
        }
    }

    @Test
    public void createsAnEmptyDatabaseOnFirstUse() throws IOException {
        assertTrue(newDao().findAll().isEmpty());
        assertTrue(Files.isDirectory(database));
    }

    @Test
    public void readsTripBackThroughANewServiceAndDatabaseConnection() throws IOException {
        TripCatalogService service = new TripCatalogService(newDao());
        LocalDate start = LocalDate.of(1500, 3, 1);
        LocalDate end = start.plusDays(2);
        Trip created = service.createTrip(" Xi'an ", start, end, new BigDecimal("1250.75"));

        List<Trip> stored = new TripCatalogService(new DerbyTripDao(database)).listTrips();
        assertEquals(1, stored.size());
        Trip restored = stored.get(0);
        assertEquals(created.getId(), restored.getId());
        assertEquals("Xi'an", restored.getDestination());
        assertEquals(start, restored.getStartDate());
        assertEquals(end, restored.getEndDate());
        assertEquals(new BigDecimal("1250.75"), restored.getBudget());
    }

    @Test
    public void rejectsADuplicateIdWithoutReplacingTheSavedTrip() throws IOException {
        DerbyTripDao dao = newDao();
        LocalDate day = LocalDate.of(2026, 12, 1);
        Trip saved = new TripCatalogService(dao).createTrip("Hangzhou", day, day, BigDecimal.TEN);
        Trip duplicate = Trip.restore(saved.getId(), "Shanghai", day, day, BigDecimal.TEN);

        assertThrows(IOException.class, () -> dao.insert(duplicate));

        List<Trip> trips = dao.findAll();
        assertEquals(1, trips.size());
        assertEquals("Hangzhou", trips.get(0).getDestination());
    }

    @Test
    public void rejectsInvalidDatesAndFractionalCentsWithoutSavingARow() throws IOException {
        TripCatalogService service = new TripCatalogService(newDao());
        LocalDate day = LocalDate.of(2026, 12, 1);

        IllegalArgumentException invalidDates = assertThrows(IllegalArgumentException.class,
                () -> service.createTrip("Hangzhou", day, day.minusDays(1), BigDecimal.TEN));
        assertEquals("End date must be on or after the start date.", invalidDates.getMessage());
        assertThrows(IllegalArgumentException.class,
                () -> service.createTrip("Hangzhou", day, day, new BigDecimal("0.001")));
        assertTrue(service.listTrips().isEmpty());
    }

    @Test
    public void savesActivitiesOnTheCorrectTripAndRestoresTheirDetails() throws IOException {
        TripCatalogService service = new TripCatalogService(newDao());
        LocalDate day = LocalDate.of(2026, 12, 1);
        Trip trip = service.createTrip("Hangzhou", day, day.plusDays(1), new BigDecimal("150.00"));
        Trip other = service.createTrip("Shanghai", day, day, BigDecimal.TEN);
        Activity walk = activity(ActivityType.SIGHTSEEING, "West Lake", "09:00:00.123456789", "10:30", "42.25");
        Activity train = activity(ActivityType.TRANSPORT, "Train", "08:00", "08:30", "12.50");

        service.addActivity(trip, day.plusDays(1), walk);
        service.addActivity(trip, day, train);

        List<Trip> saved = new TripCatalogService(new DerbyTripDao(database)).listTrips();
        Trip reloaded = saved.stream().filter(t -> t.getId().equals(trip.getId())).findFirst().orElseThrow();
        assertTrue(saved.stream().filter(t -> t.getId().equals(other.getId()))
                .findFirst().orElseThrow().getDays().isEmpty());
        assertEquals(day, reloaded.getDays().get(0).getDate());
        assertEquals(ActivityType.TRANSPORT, reloaded.getDays().get(0).getActivities().get(0).getType());
        Activity restored = reloaded.getDays().get(1).getActivities().get(0);
        assertEquals(walk.getType(), restored.getType());
        assertEquals(walk.getTitle(), restored.getTitle());
        assertEquals(walk.getStartTime(), restored.getStartTime());
        assertEquals(walk.getEndTime(), restored.getEndTime());
        assertEquals(walk.getCost(), restored.getCost());
        assertEquals(walk.getDetails(), restored.getDetails());
        assertEquals(new BigDecimal("54.75"), reloaded.getPlannedCost());
        assertEquals(new BigDecimal("95.25"), reloaded.getRemainingBudget());
    }

    @Test
    public void warnsAboutSameDayOverlapWhileAllowingAdjacentActivities() throws IOException {
        TripCatalogService service = new TripCatalogService(newDao());
        LocalDate day = LocalDate.of(2026, 12, 1);
        Trip trip = service.createTrip("Hangzhou", day, day.plusDays(1), BigDecimal.TEN);
        Activity first = activity(ActivityType.SIGHTSEEING, "Walk", "09:00", "10:00", "0");
        Activity adjacent = activity(ActivityType.TRANSPORT, "Train", "10:00", "11:00", "0");
        Activity overlapping = activity(ActivityType.ACCOMMODATION, "Hotel", "09:45", "10:00", "0");

        assertTrue(service.addActivity(trip, day, first).isEmpty());
        assertTrue(service.addActivity(trip, day, adjacent).isEmpty());
        assertTrue(service.addActivity(trip, day.plusDays(1), overlapping).isEmpty());
        assertEquals(List.of(first), service.addActivity(trip, day, overlapping));
        assertEquals(3, service.listTrips().get(0).getDays().get(0).getActivities().size());
    }

    @Test
    public void rejectsOutOfRangeDatesAndLeavesMemoryUntouchedWhenInsertFails() throws IOException {
        TripCatalogService service = new TripCatalogService(newDao());
        LocalDate day = LocalDate.of(2026, 12, 1);
        Trip trip = service.createTrip("Hangzhou", day, day, BigDecimal.TEN);
        Trip unsaved = new Trip("Shanghai", day, day, BigDecimal.TEN);
        Activity train = activity(ActivityType.TRANSPORT, "Train", "08:00", "09:00", "12.50");

        assertThrows(IllegalArgumentException.class, () -> service.addActivity(trip, day.plusDays(1), train));
        assertThrows(IOException.class, () -> service.addActivity(unsaved, day, train));
        assertTrue(trip.getDays().isEmpty());
        assertTrue(unsaved.getDays().isEmpty());
        assertTrue(service.listTrips().get(0).getDays().isEmpty());
    }

    @Test
    public void upgradesADatabaseThatContainsOnlyTheTripsTable() throws IOException, SQLException {
        TripCatalogService service = new TripCatalogService(newDao());
        LocalDate day = LocalDate.of(2026, 12, 1);
        Trip trip = service.createTrip("Hangzhou", day, day, BigDecimal.TEN);
        try (Connection connection = DriverManager.getConnection("jdbc:derby:" + database);
             Statement statement = connection.createStatement()) {
            statement.executeUpdate("DROP TABLE trip_activities");
        }

        TripCatalogService upgraded = new TripCatalogService(new DerbyTripDao(database));
        Trip restored = upgraded.listTrips().get(0);
        assertEquals(trip.getId(), restored.getId());
        upgraded.addActivity(restored, day, activity(ActivityType.TRANSPORT, "Train", "08:00", "09:00", "2.00"));
        assertEquals("Train", upgraded.listTrips().get(0).getDays().get(0).getActivities().get(0).getTitle());
    }

    private static Activity activity(ActivityType type, String title, String start, String end, String cost) {
        return new ActivityFactory().create(type, title, LocalTime.parse(start), LocalTime.parse(end),
                new BigDecimal(cost), "Gate A, bring the booking");
    }

    private DerbyTripDao newDao() throws IOException {
        database = folder.getRoot().toPath().resolve("data").resolve("itinerary-db");
        return new DerbyTripDao(database);
    }
}
