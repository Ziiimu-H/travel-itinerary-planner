package com.cjlu.travelplanner.ui;

import com.cjlu.travelplanner.model.Trip;
import com.cjlu.travelplanner.repository.TripRepository;
import com.cjlu.travelplanner.service.ActivityFactory;
import com.cjlu.travelplanner.service.TripService;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;

import static org.junit.Assert.assertTrue;

public class ConsoleAppTest {
    @Test
    public void deleteTripMenuRemovesSelectedTrip() {
        String output = run("1\nKyoto\n2026-10-01\n2026-10-03\n500\n9\n0\n0\n", new MemoryRepository());
        assertTrue(output.contains("Trip deleted."));
    }

    @Test
    public void saveFailureShowsMessageInsteadOfEscaping() {
        String output = run("1\nKyoto\n2026-10-01\n2026-10-03\n500\n0\n", new FailingRepository());
        assertTrue(output.contains("Changes could not be saved"));
    }

    @Test
    public void invalidActivityTypeShowsGuidanceAndAllowsRetry() {
        String output = run(
                "1\nKyoto\n2026-10-01\n2026-10-03\n500\n"
                        + "4\n9\n0\nMuseum\n09:00\n11:00\n50\nArt\n2026-10-01\n0\n",
                new MemoryRepository());

        assertTrue(output.contains("Choose 0, 1, or 2."));
        assertTrue(output.contains("Activity added."));
    }

    @Test
    public void qDuringTripCreationReturnsToMenu() {
        String output = run("1\nq\n0\n", new MemoryRepository());

        assertTrue(output.contains("Input cancelled. Returned to the menu."));
        assertTrue(output.contains("Goodbye."));
    }

    @Test
    public void qDuringActivityCreationReturnsToMenu() {
        String output = run(
                "1\nKyoto\n2026-10-01\n2026-10-03\n500\n4\nq\n0\n",
                new MemoryRepository());

        assertTrue(output.contains("Input cancelled. Returned to the menu."));
        assertTrue(output.contains("Goodbye."));
    }

    private String run(String input, TripRepository repository) {
        PrintStream original = System.out;
        ByteArrayOutputStream captured = new ByteArrayOutputStream();
        System.setOut(new PrintStream(captured));
        try {
            new ConsoleApp(new TripService(repository, new ActivityFactory()), new Scanner(input)).run();
        } finally {
            System.setOut(original);
        }
        return captured.toString();
    }

    private static class MemoryRepository implements TripRepository {
        public List<Trip> loadAll() { return new ArrayList<>(); }
        public void saveAll(List<Trip> trips) throws IOException { }
    }

    private static class FailingRepository extends MemoryRepository {
        @Override
        public void saveAll(List<Trip> trips) throws IOException {
            throw new IOException("Disk unavailable");
        }
    }
}
