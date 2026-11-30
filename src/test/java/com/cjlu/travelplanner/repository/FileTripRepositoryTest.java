package com.cjlu.travelplanner.repository;

import com.cjlu.travelplanner.model.Trip;
import org.junit.Test;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Collections;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class FileTripRepositoryTest {
    @Test
    public void saveAllThenLoadAllRestoresTrip() throws Exception {
        Path file = Files.createTempFile("trips", ".dat"); Files.deleteIfExists(file);
        TripRepository repository = new FileTripRepository(file);
        repository.saveAll(Collections.singletonList(new Trip("Kyoto", LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 3), new BigDecimal("500"))));
        assertEquals("Kyoto", repository.loadAll().get(0).getDestination());
    }

    @Test
    public void loadAllMissingFileReturnsEmptyList() throws Exception {
        Path directory = Files.createTempDirectory("missing-trips");
        TripRepository repository = new FileTripRepository(directory.resolve("trips.dat"));

        assertTrue(repository.loadAll().isEmpty());
    }

    @Test
    public void saveAllCreatesParentDirectory() throws Exception {
        Path directory = Files.createTempDirectory("trip-parent");
        Path file = directory.resolve("nested").resolve("trips.dat");
        TripRepository repository = new FileTripRepository(file);

        repository.saveAll(Collections.emptyList());

        assertTrue(Files.exists(file));
    }
}
