package com.cjlu.travelplanner.repository;

import com.cjlu.travelplanner.model.Trip;
import com.cjlu.travelplanner.service.TripCatalogService;
import org.junit.After;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.LocalDate;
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

    private DerbyTripDao newDao() throws IOException {
        database = folder.getRoot().toPath().resolve("data").resolve("itinerary-db");
        return new DerbyTripDao(database);
    }
}
