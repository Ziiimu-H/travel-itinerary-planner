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
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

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
    public void searchesSavedDestinationsByLiteralSubstringIgnoringCase() throws IOException {
        TripCatalogService service = new TripCatalogService(newDao());
        LocalDate day = LocalDate.of(2026, 12, 1);
        Trip expected = service.createTrip("North_50% Coast", day, day, BigDecimal.TEN);
        service.createTrip("NorthA50X Coast", day.plusDays(1), day.plusDays(1), BigDecimal.TEN);
        service.addActivity(expected, day, activity(ActivityType.TRANSPORT, "Train", "08:00", "09:00", "2.50"));

        List<Trip> matches = service.searchByDestination(" north_50% ");

        assertEquals(List.of(expected.getId()), matches.stream().map(Trip::getId).toList());
        assertEquals(new BigDecimal("2.50"), matches.get(0).getPlannedCost());
        assertTrue(service.searchByDestination("no match").isEmpty());
        assertThrows(IllegalArgumentException.class, () -> service.searchByDestination(" "));
    }

    @Test
    public void findsTripsOnBothEndsOfTheDateRange() throws IOException {
        TripCatalogService service = new TripCatalogService(newDao());
        LocalDate start = LocalDate.of(2026, 12, 1);
        LocalDate end = start.plusDays(2);
        Trip expected = service.createTrip("Hangzhou", start, end, BigDecimal.TEN);
        service.createTrip("Shanghai", end.plusDays(1), end.plusDays(1), BigDecimal.TEN);

        assertEquals(expected.getId(), service.findTripsOn(start).get(0).getId());
        assertEquals(expected.getId(), service.findTripsOn(end).get(0).getId());
        assertTrue(service.findTripsOn(start.minusDays(1)).isEmpty());
        assertThrows(IllegalArgumentException.class, () -> service.findTripsOn(LocalDate.of(0, 1, 1)));
    }

    @Test
    public void editsATripInPlaceAndKeepsItsActivities() throws IOException {
        TripCatalogService service = new TripCatalogService(newDao());
        LocalDate day = LocalDate.of(2026, 12, 1);
        Trip trip = service.createTrip("Hangzhou", day, day, new BigDecimal("50.00"));
        service.addActivity(trip, day, activity(ActivityType.TRANSPORT, "Train", "08:00", "09:00", "12.75"));

        Trip edited = service.editTrip(trip, " West Lake ", day, day.plusDays(2), new BigDecimal("75.00"));

        assertEquals(trip.getId(), edited.getId());
        assertEquals("West Lake", edited.getDestination());
        assertEquals(new BigDecimal("62.25"), edited.getRemainingBudget());
        Trip reloaded = new TripCatalogService(new DerbyTripDao(database)).listTrips().get(0);
        assertEquals(trip.getId(), reloaded.getId());
        assertEquals(day.plusDays(2), reloaded.getEndDate());
        assertEquals("Train", reloaded.getDays().get(0).getActivities().get(0).getTitle());
        assertEquals(new BigDecimal("62.25"), reloaded.getRemainingBudget());
    }

    @Test
    public void rejectsAnEditThatWouldLeaveAnActivityOutsideTheTrip() throws IOException {
        TripCatalogService service = new TripCatalogService(newDao());
        LocalDate day = LocalDate.of(2026, 12, 1);
        Trip trip = service.createTrip("Hangzhou", day, day.plusDays(2), BigDecimal.TEN);
        service.addActivity(trip, day.plusDays(2), activity(ActivityType.SIGHTSEEING, "Walk", "08:00", "09:00", "2.50"));

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.editTrip(trip, "New name", day, day.plusDays(1), BigDecimal.ONE));

        assertTrue(error.getMessage().contains(day.plusDays(2).toString()));
        Trip saved = service.listTrips().get(0);
        assertEquals("Hangzhou", saved.getDestination());
        assertEquals(day.plusDays(2), saved.getEndDate());
        assertEquals(new BigDecimal("7.50"), saved.getRemainingBudget());
    }

    @Test
    public void rejectsAnEditOverlappingAnotherTripOnABoundaryDay() throws IOException {
        TripCatalogService service = new TripCatalogService(newDao());
        LocalDate day = LocalDate.of(2026, 12, 1);
        Trip trip = service.createTrip("Hangzhou", day, day.plusDays(1), BigDecimal.TEN);
        service.createTrip("Shanghai", day.plusDays(2), day.plusDays(3), BigDecimal.TEN);

        assertThrows(IllegalArgumentException.class,
                () -> service.editTrip(trip, "Hangzhou", day, day.plusDays(2), BigDecimal.TEN));

        assertEquals(day.plusDays(1), service.listTrips().get(0).getEndDate());
    }

    @Test
    public void movesAnActivityAndRecalculatesTheBudgetWithoutChangingItsIdentity() throws IOException {
        TripCatalogService service = new TripCatalogService(newDao());
        LocalDate day = LocalDate.of(2026, 12, 1);
        Trip trip = service.createTrip("Hangzhou", day, day.plusDays(1), new BigDecimal("100.00"));
        service.addActivity(trip, day, activity(ActivityType.TRANSPORT, "Train", "08:00", "09:00", "12.75"));
        long activityId = trip.getDays().get(0).getActivities().get(0).getId();

        service.editActivity(trip, activityId, day.plusDays(1),
                activity(ActivityType.ACCOMMODATION, "Hotel", "08:00", "09:00", "25.50"));

        assertEquals(new BigDecimal("25.50"), trip.getPlannedCost());
        assertEquals(new BigDecimal("74.50"), trip.getRemainingBudget());
        Trip reloaded = new TripCatalogService(new DerbyTripDao(database)).listTrips().get(0);
        assertEquals(1, reloaded.getDays().size());
        assertEquals(day.plusDays(1), reloaded.getDays().get(0).getDate());
        Activity edited = reloaded.getDays().get(0).getActivities().get(0);
        assertEquals(activityId, edited.getId());
        assertEquals(ActivityType.ACCOMMODATION, edited.getType());
        assertEquals("Hotel", edited.getTitle());
    }

    @Test
    public void editedActivityReloadsWithAllFieldsAndTheSameDateStructure() throws IOException {
        TripCatalogService service = new TripCatalogService(newDao());
        LocalDate day = LocalDate.of(2026, 12, 1);
        Trip trip = service.createTrip("Hangzhou", day, day.plusDays(2), new BigDecimal("500.00"));
        service.addActivity(trip, day, activity(ActivityType.SIGHTSEEING, "West Lake", "09:00", "10:30", "42.25"));
        long activityId = trip.getDays().get(0).getActivities().get(0).getId();
        Activity edited = activity(
                ActivityType.ACCOMMODATION,
                "Boutique hotel",
                "18:15:00.123456789",
                "19:45",
                "188.88",
                "Lobby desk\nLate check-in confirmed");

        service.editActivity(trip, activityId, day.plusDays(2), edited);

        assertEditedActivity(trip, day.plusDays(2), activityId);
        Trip reloaded = new TripCatalogService(new DerbyTripDao(database)).listTrips().get(0);
        assertEditedActivity(reloaded, day.plusDays(2), activityId);
    }

    @Test
    public void rejectsAnOverlappingEditButAllowsTheOriginalTime() throws IOException {
        TripCatalogService service = new TripCatalogService(newDao());
        LocalDate day = LocalDate.of(2026, 12, 1);
        Trip trip = service.createTrip("Hangzhou", day, day, BigDecimal.TEN);
        Activity train = activity(ActivityType.TRANSPORT, "Train", "08:00", "09:00", "2.50");
        service.addActivity(trip, day, train);
        service.addActivity(trip, day, activity(ActivityType.SIGHTSEEING, "Walk", "09:00", "10:00", "0"));
        long activityId = trip.getDays().get(0).getActivities().get(0).getId();

        service.editActivity(trip, activityId, day, train);
        IllegalArgumentException conflict = assertThrows(IllegalArgumentException.class,
                () -> service.editActivity(trip, activityId, day,
                        activity(ActivityType.TRANSPORT, "Train", "08:00", "09:30", "8.00")));

        assertTrue(conflict.getMessage().contains("09:00 to 10:00"));
        assertEquals(new BigDecimal("7.50"), trip.getRemainingBudget());
        Trip reloaded = service.listTrips().get(0);
        Activity saved = reloaded.getDays().get(0).getActivities().get(0);
        assertEquals(activityId, saved.getId());
        assertEquals(LocalTime.of(9, 0), saved.getEndTime());
        assertEquals(new BigDecimal("7.50"), reloaded.getRemainingBudget());
    }

    @Test
    public void staleTripCannotSaveActivitiesOutsideTheCurrentDates() throws IOException {
        TripCatalogService service = new TripCatalogService(newDao());
        LocalDate day = LocalDate.of(2026, 12, 1);
        Trip trip = service.createTrip("Hangzhou", day, day.plusDays(2), BigDecimal.TEN);
        Activity train = activity(ActivityType.TRANSPORT, "Train", "08:00", "09:00", "2.50");
        service.addActivity(trip, day, train);
        long activityId = trip.getDays().get(0).getActivities().get(0).getId();
        service.editTrip(trip, "Hangzhou", day, day, BigDecimal.TEN);

        assertThrows(IllegalArgumentException.class, () -> service.addActivity(trip, day.plusDays(2), train));
        assertThrows(IllegalArgumentException.class,
                () -> service.editActivity(trip, activityId, day.plusDays(2), train));

        Trip saved = service.listTrips().get(0);
        assertEquals(day, saved.getDays().get(0).getDate());
        assertEquals(1, saved.getDays().get(0).getActivities().size());
        assertEquals(new BigDecimal("2.50"), trip.getPlannedCost());
    }

    @Test
    public void rejectsADuplicateIdWithoutReplacingTheSavedTrip() throws IOException {
        DerbyTripDao dao = newDao();
        LocalDate day = LocalDate.of(2026, 12, 1);
        Trip saved = new TripCatalogService(dao).createTrip("Hangzhou", day, day, BigDecimal.TEN);
        Trip duplicate = Trip.restore(saved.getId(), "Shanghai", day.plusDays(1), day.plusDays(1), BigDecimal.TEN);

        assertThrows(IOException.class, () -> dao.insertOrFindDateConflict(duplicate));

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
        Trip other = service.createTrip("Shanghai", day.plusDays(2), day.plusDays(2), BigDecimal.TEN);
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
    public void rejectsSameDayOverlapWhileAllowingAdjacentActivities() throws IOException {
        TripCatalogService service = new TripCatalogService(newDao());
        LocalDate day = LocalDate.of(2026, 12, 1);
        Trip trip = service.createTrip("Hangzhou", day, day.plusDays(1), BigDecimal.TEN);
        Activity first = activity(ActivityType.SIGHTSEEING, "Walk", "09:00", "10:00", "0");
        Activity adjacent = activity(ActivityType.TRANSPORT, "Train", "10:00", "11:00", "0");
        Activity overlapping = activity(ActivityType.ACCOMMODATION, "Hotel", "09:45", "10:00", "3.00");

        service.addActivity(trip, day, first);
        service.addActivity(trip, day, adjacent);
        service.addActivity(trip, day.plusDays(1), overlapping);
        IllegalArgumentException conflict = assertThrows(IllegalArgumentException.class,
                () -> service.addActivity(trip, day, overlapping));

        assertTrue(conflict.getMessage().contains("09:00 to 10:00"));
        assertEquals(new BigDecimal("7.00"), trip.getRemainingBudget());
        Trip reloaded = service.listTrips().get(0);
        assertEquals(List.of("Walk", "Train"), reloaded.getDays().get(0).getActivities()
                .stream().map(Activity::getTitle).toList());
        assertEquals(new BigDecimal("7.00"), reloaded.getRemainingBudget());
    }

    @Test
    public void concurrentActivityCreationCannotSaveBothOverlappingActivities() throws Exception {
        TripCatalogService first = new TripCatalogService(newDao());
        TripCatalogService second = new TripCatalogService(new DerbyTripDao(database));
        LocalDate day = LocalDate.of(2026, 12, 1);
        Trip trip = first.createTrip("Hangzhou", day, day, BigDecimal.TEN);
        Trip secondSnapshot = second.listTrips().get(0);
        Activity walk = activity(ActivityType.SIGHTSEEING, "Walk", "09:00", "10:00", "2.50");
        Activity train = activity(ActivityType.TRANSPORT, "Train", "09:30", "10:30", "2.50");
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService workers = Executors.newFixedThreadPool(2);
        try {
            Future<Boolean> firstSaved = workers.submit(tryActivityCreation(first, trip, day, walk, start));
            Future<Boolean> secondSaved = workers.submit(tryActivityCreation(second, secondSnapshot, day, train, start));
            start.countDown();

            assertTrue(firstSaved.get(10, TimeUnit.SECONDS) != secondSaved.get(10, TimeUnit.SECONDS));
            Trip reloaded = first.listTrips().get(0);
            assertEquals(1, reloaded.getDays().get(0).getActivities().size());
            assertEquals(new BigDecimal("7.50"), reloaded.getRemainingBudget());
        } finally {
            workers.shutdownNow();
        }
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

    @Test
    public void deletingTheSelectedOccurrenceUpdatesBothBudgetFiguresAndPersists()
            throws IOException, SQLException {
        TripCatalogService service = new TripCatalogService(newDao());
        LocalDate day = LocalDate.of(2026, 12, 1);
        Trip original = service.createTrip("Hangzhou", day, day, new BigDecimal("100.00"));
        Activity ticket = activity(ActivityType.TRANSPORT, "Train", "08:00", "09:00", "12.75");
        service.addActivity(original, day, ticket);
        long firstId = original.getDays().get(0).getActivities().get(0).getId();
        // An older planner could save the same activity twice.
        String duplicate = """
                INSERT INTO trip_activities (trip_id, activity_date, activity_type, title, start_time, end_time,
                                             cost, details)
                SELECT trip_id, activity_date, activity_type, title, start_time, end_time, cost, details
                FROM trip_activities WHERE activity_id = ?
                """;
        try (Connection connection = DriverManager.getConnection("jdbc:derby:" + database);
             PreparedStatement statement = connection.prepareStatement(duplicate)) {
            statement.setLong(1, firstId);
            assertEquals(1, statement.executeUpdate());
        }
        Trip trip = service.listTrips().get(0);
        long secondId = trip.getDays().get(0).getActivities().get(1).getId();

        service.deleteActivity(trip, secondId);

        assertEquals(firstId, trip.getDays().get(0).getActivities().get(0).getId());
        assertEquals(1, trip.getDays().get(0).getActivities().size());
        assertEquals(new BigDecimal("12.75"), trip.getPlannedCost());
        assertEquals(new BigDecimal("87.25"), trip.getRemainingBudget());
        Trip reloaded = new TripCatalogService(new DerbyTripDao(database)).listTrips().get(0);
        assertEquals(List.of(firstId), reloaded.getDays().get(0).getActivities()
                .stream().map(Activity::getId).toList());

        service.deleteActivity(reloaded, firstId);

        assertEquals(0, reloaded.getPlannedCost().signum());
        assertEquals(new BigDecimal("100.00"), reloaded.getRemainingBudget());
        assertTrue(service.listTrips().get(0).getDays().isEmpty());
    }

    @Test
    public void cannotDeleteAnActivityFromAnotherTrip() throws IOException {
        DerbyTripDao dao = newDao();
        TripCatalogService service = new TripCatalogService(dao);
        LocalDate day = LocalDate.of(2026, 12, 1);
        Trip trip = service.createTrip("Hangzhou", day, day, BigDecimal.TEN);
        Trip other = service.createTrip("Shanghai", day.plusDays(2), day.plusDays(2), BigDecimal.TEN);
        service.addActivity(trip, day, activity(ActivityType.TRANSPORT, "Train", "08:00", "09:00", "2.50"));
        long activityId = trip.getDays().get(0).getActivities().get(0).getId();

        assertThrows(IllegalArgumentException.class, () -> service.deleteActivity(other, activityId));
        dao.deleteActivity(other.getId(), activityId);

        assertEquals(new BigDecimal("2.50"), service.listTrips().get(0).getPlannedCost());
    }

    @Test
    public void databaseDeleteFailurePreservesActivityAndDisplayedBudget() throws IOException, SQLException {
        TripCatalogService service = new TripCatalogService(newDao());
        LocalDate day = LocalDate.of(2026, 12, 1);
        Trip trip = service.createTrip("Hangzhou", day, day, new BigDecimal("10.00"));
        service.addActivity(trip, day, activity(ActivityType.TRANSPORT, "Train", "08:00", "09:00", "2.50"));
        long activityId = trip.getDays().get(0).getActivities().get(0).getId();
        try (Connection connection = DriverManager.getConnection("jdbc:derby:" + database);
             Statement statement = connection.createStatement()) {
            statement.executeUpdate("DROP TABLE trip_activities");
        }

        assertThrows(IOException.class, () -> service.deleteActivity(trip, activityId));

        assertEquals(1, trip.getDays().get(0).getActivities().size());
        assertEquals(new BigDecimal("2.50"), trip.getPlannedCost());
        assertEquals(new BigDecimal("7.50"), trip.getRemainingBudget());
    }

    @Test
    public void rejectsOverlappingTripDatesIncludingSharedStartAndEndDays() throws IOException {
        TripCatalogService service = new TripCatalogService(newDao());
        LocalDate start = LocalDate.of(2026, 12, 10);
        LocalDate end = start.plusDays(2);
        Trip first = service.createTrip("Hangzhou", start, end, BigDecimal.TEN);
        List<List<LocalDate>> overlaps = List.of(
                List.of(start.minusDays(2), start),
                List.of(end, end.plusDays(2)),
                List.of(start.plusDays(1), start.plusDays(1)),
                List.of(start.minusDays(1), end.plusDays(1)),
                List.of(start, end));

        for (List<LocalDate> range : overlaps) {
            IllegalArgumentException conflict = assertThrows(IllegalArgumentException.class,
                    () -> service.createTrip("Shanghai", range.get(0), range.get(1), BigDecimal.TEN));
            assertEquals("These dates overlap with an existing trip from 2026-12-10 to 2026-12-12.",
                    conflict.getMessage());
        }
        assertEquals(List.of(first.getId()), new DerbyTripDao(database).findAll()
                .stream().map(Trip::getId).toList());
    }

    @Test
    public void allowsTripsEndingTheDayBeforeOrStartingTheDayAfterAnExistingTrip() throws IOException {
        TripCatalogService service = new TripCatalogService(newDao());
        LocalDate day = LocalDate.of(2026, 12, 10);
        service.createTrip("Main", day, day.plusDays(2), BigDecimal.TEN);
        service.createTrip("Before", day.minusDays(1), day.minusDays(1), BigDecimal.TEN);
        service.createTrip("After", day.plusDays(3), day.plusDays(3), BigDecimal.TEN);

        assertEquals(List.of("Before", "Main", "After"),
                service.listTrips().stream().map(Trip::getDestination).toList());
    }

    @Test
    public void concurrentTripCreationCannotSaveBothOverlappingTrips() throws Exception {
        TripCatalogService first = new TripCatalogService(newDao());
        TripCatalogService second = new TripCatalogService(new DerbyTripDao(database));
        LocalDate day = LocalDate.of(2026, 12, 10);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService workers = Executors.newFixedThreadPool(2);
        try {
            Future<Boolean> firstSaved = workers.submit(tryTripCreation(first, day, start));
            Future<Boolean> secondSaved = workers.submit(tryTripCreation(second, day.plusDays(1), start));
            start.countDown();

            assertTrue(firstSaved.get(10, TimeUnit.SECONDS) != secondSaved.get(10, TimeUnit.SECONDS));
            assertEquals(1, first.listTrips().size());
        } finally {
            workers.shutdownNow();
        }
    }

    @Test
    public void deletesOnlyTheSelectedTripAndReleasesItsDates() throws IOException, SQLException {
        TripCatalogService service = new TripCatalogService(newDao());
        LocalDate day = LocalDate.of(2026, 12, 1);
        Trip cancelled = service.createTrip("Hangzhou", day, day.plusDays(1), new BigDecimal("100.00"));
        Trip retained = service.createTrip("Shanghai", day.plusDays(2), day.plusDays(2), BigDecimal.TEN);
        Activity train = activity(ActivityType.TRANSPORT, "Train", "08:00", "09:00", "2.50");
        service.addActivity(cancelled, day, train);
        service.addActivity(cancelled, day.plusDays(1), train);
        service.addActivity(retained, day.plusDays(2), train);

        service.deleteTrip(cancelled);

        TripCatalogService reopened = new TripCatalogService(new DerbyTripDao(database));
        assertEquals(List.of(retained.getId()), reopened.listTrips().stream().map(Trip::getId).toList());
        assertEquals(new BigDecimal("2.50"), reopened.listTrips().get(0).getPlannedCost());
        try (Connection connection = DriverManager.getConnection("jdbc:derby:" + database);
             Statement statement = connection.createStatement();
             var rows = statement.executeQuery("SELECT COUNT(*) FROM trip_activities")) {
            assertTrue(rows.next());
            assertEquals(1, rows.getInt(1));
        }
        Trip replacement = reopened.createTrip("Wuzhen", day, day.plusDays(1), BigDecimal.TEN);
        assertTrue(replacement.getDays().isEmpty());
    }

    @Test
    public void restoresActivitiesIfTheTripDeletionCannotComplete() throws IOException, SQLException {
        TripCatalogService service = new TripCatalogService(newDao());
        LocalDate day = LocalDate.of(2026, 12, 1);
        Trip trip = service.createTrip("Hangzhou", day, day, new BigDecimal("10.00"));
        service.addActivity(trip, day, activity(ActivityType.SIGHTSEEING, "Walk", "08:00", "09:00", "2.50"));
        try (Connection connection = DriverManager.getConnection("jdbc:derby:" + database);
             Statement statement = connection.createStatement()) {
            statement.executeUpdate("CREATE TABLE trip_deletion_blockers "
                    + "(trip_id VARCHAR(36) NOT NULL REFERENCES trips (trip_id))");
            try (PreparedStatement insert = connection.prepareStatement("INSERT INTO trip_deletion_blockers VALUES (?)")) {
                insert.setString(1, trip.getId());
                insert.executeUpdate();
            }
        }

        assertThrows(IOException.class, () -> service.deleteTrip(trip));

        Trip restored = service.listTrips().get(0);
        assertEquals(trip.getId(), restored.getId());
        assertEquals(new BigDecimal("2.50"), restored.getPlannedCost());
        assertEquals(new BigDecimal("7.50"), restored.getRemainingBudget());
    }

    @Test
    public void rejectsWhitespaceOnlyFieldsWithoutInsertingRows() throws IOException {
        TripCatalogService service = new TripCatalogService(newDao());
        LocalDate day = LocalDate.of(2026, 12, 1);

        assertThrows(IllegalArgumentException.class,
                () -> service.createTrip("\u3000", day, day, BigDecimal.TEN));
        assertTrue(service.listTrips().isEmpty());

        Trip trip = service.createTrip("Hangzhou", day, day, BigDecimal.TEN);
        assertThrows(IllegalArgumentException.class,
                () -> service.addActivity(trip, day, activity(ActivityType.SIGHTSEEING,
                        "\u3000", "09:00", "10:00", "2.50")));
        assertThrows(IllegalArgumentException.class,
                () -> service.addActivity(trip, day, activity(ActivityType.SIGHTSEEING,
                        "Walk", "09:00", "10:00", "2.50", "\u3000")));

        assertTrue(trip.getDays().isEmpty());
        Trip reloaded = new TripCatalogService(new DerbyTripDao(database)).listTrips().get(0);
        assertTrue(reloaded.getDays().isEmpty());
    }

    @Test
    public void reopensLegacyTripsWithBlankFieldsAndAllowsCorrection() throws IOException, SQLException {
        TripCatalogService service = new TripCatalogService(newDao());
        LocalDate day = LocalDate.of(2026, 12, 1);
        Trip original = service.createTrip("Hangzhou", day, day, new BigDecimal("100.00"));
        service.addActivity(original, day, activity(ActivityType.SIGHTSEEING, "Walk", "09:00", "10:00", "7.50"));
        long activityId = original.getDays().get(0).getActivities().get(0).getId();

        // The old validator accepted a full-width space in every required text field.
        try (Connection connection = DriverManager.getConnection("jdbc:derby:" + database);
             PreparedStatement trip = connection.prepareStatement("UPDATE trips SET destination = ? WHERE trip_id = ?");
             PreparedStatement activity = connection.prepareStatement(
                     "UPDATE trip_activities SET title = ?, details = ? WHERE activity_id = ?")) {
            trip.setString(1, "\u3000");
            trip.setString(2, original.getId());
            assertEquals(1, trip.executeUpdate());
            activity.setString(1, "\u3000");
            activity.setString(2, "\u3000");
            activity.setLong(3, activityId);
            assertEquals(1, activity.executeUpdate());
        }

        TripCatalogService reopened = new TripCatalogService(new DerbyTripDao(database));
        Trip loaded = reopened.listTrips().get(0);
        Activity loadedActivity = loaded.getDays().get(0).getActivities().get(0);
        assertEquals(original.getId(), loaded.getId());
        assertEquals("[Missing destination]", loaded.getDestination());
        assertEquals(day, loaded.getDays().get(0).getDate());
        assertEquals(activityId, loadedActivity.getId());
        assertEquals("[Missing title]", loadedActivity.getTitle());
        assertEquals("[Missing details]", loadedActivity.getDetails());
        assertEquals(new BigDecimal("92.50"), loaded.getRemainingBudget());
        assertThrows(IllegalArgumentException.class,
                () -> reopened.createTrip("\u3000", day.plusDays(1), day.plusDays(1), BigDecimal.TEN));

        Trip edited = reopened.editTrip(loaded, "Hangzhou", day, day, loaded.getBudget());
        reopened.editActivity(edited, activityId, day,
                activity(ActivityType.SIGHTSEEING, "West Lake Walk", "09:00", "10:00", "7.50", "Meet at the gate"));
        Trip corrected = new TripCatalogService(new DerbyTripDao(database)).searchByDestination("Hangzhou").get(0);
        Activity correctedActivity = corrected.getDays().get(0).getActivities().get(0);
        assertEquals(original.getId(), corrected.getId());
        assertEquals(activityId, correctedActivity.getId());
        assertEquals("West Lake Walk", correctedActivity.getTitle());
        assertEquals("Meet at the gate", correctedActivity.getDetails());
        assertEquals(new BigDecimal("92.50"), corrected.getRemainingBudget());
    }

    private static Callable<Boolean> tryTripCreation(
            TripCatalogService service, LocalDate startDay, CountDownLatch start) {
        return () -> {
            start.await();
            try {
                service.createTrip("Hangzhou", startDay, startDay.plusDays(2), BigDecimal.TEN);
                return true;
            } catch (IllegalArgumentException conflict) {
                assertTrue(conflict.getMessage().contains("overlap with an existing trip"));
                return false;
            }
        };
    }

    private static Callable<Boolean> tryActivityCreation(TripCatalogService service, Trip trip, LocalDate date,
                                                         Activity activity, CountDownLatch start) {
        return () -> {
            start.await();
            try {
                service.addActivity(trip, date, activity);
                return true;
            } catch (IllegalArgumentException conflict) {
                assertTrue(conflict.getMessage().contains("Time overlaps"));
                return false;
            }
        };
    }

    private static Activity activity(ActivityType type, String title, String start, String end, String cost) {
        return activity(type, title, start, end, cost, "Gate A, bring the booking");
    }

    private static Activity activity(
            ActivityType type, String title, String start, String end, String cost, String details) {
        return new ActivityFactory().create(type, title, LocalTime.parse(start), LocalTime.parse(end),
                new BigDecimal(cost), details);
    }

    private static void assertEditedActivity(Trip trip, LocalDate date, long activityId) {
        assertEquals(1, trip.getDays().size());
        assertEquals(date, trip.getDays().get(0).getDate());
        Activity activity = trip.getDays().get(0).getActivities().get(0);
        assertEquals(activityId, activity.getId());
        assertEquals(ActivityType.ACCOMMODATION, activity.getType());
        assertEquals("Boutique hotel", activity.getTitle());
        assertEquals(LocalTime.parse("18:15:00.123456789"), activity.getStartTime());
        assertEquals(LocalTime.parse("19:45"), activity.getEndTime());
        assertEquals(new BigDecimal("188.88"), activity.getCost());
        assertEquals("Lobby desk\nLate check-in confirmed", activity.getDetails());
        assertEquals(new BigDecimal("188.88"), trip.getPlannedCost());
        assertEquals(new BigDecimal("311.12"), trip.getRemainingBudget());
    }

    private DerbyTripDao newDao() throws IOException {
        database = folder.getRoot().toPath().resolve("data").resolve("itinerary-db");
        return new DerbyTripDao(database);
    }
}
