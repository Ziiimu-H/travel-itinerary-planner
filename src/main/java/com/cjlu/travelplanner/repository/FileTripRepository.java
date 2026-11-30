package com.cjlu.travelplanner.repository;

import com.cjlu.travelplanner.model.Trip;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class FileTripRepository implements TripRepository {
    private final Path file;
    public FileTripRepository(Path file) { this.file = file; }
    @Override public List<Trip> loadAll() throws IOException {
        if (!Files.exists(file) || Files.size(file) == 0) return new ArrayList<>();
        try (ObjectInputStream input = new ObjectInputStream(Files.newInputStream(file))) {
            Object value = input.readObject();
            if (!(value instanceof List<?>)) throw new IOException("Saved trips file has an invalid format");
            List<Trip> trips = new ArrayList<>();
            for (Object item : (List<?>) value) { if (!(item instanceof Trip)) throw new IOException("Saved trips file has invalid trip data"); trips.add((Trip) item); }
            return trips;
        } catch (ClassNotFoundException e) { throw new IOException("Saved trips file cannot be read", e); }
    }
    @Override public void saveAll(List<Trip> trips) throws IOException {
        Path parent = file.getParent(); if (parent != null) Files.createDirectories(parent);
        try (ObjectOutputStream output = new ObjectOutputStream(Files.newOutputStream(file))) { output.writeObject(new ArrayList<>(trips)); }
    }
}
