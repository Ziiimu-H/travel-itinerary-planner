package com.cjlu.travelplanner.service;

import com.cjlu.travelplanner.model.Activity;
import com.cjlu.travelplanner.model.Trip;
import com.cjlu.travelplanner.repository.TripRepository;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class TripService {
    private final TripRepository repository;
    private final ActivityFactory activityFactory;
    private final List<Trip> trips = new ArrayList<>();

    public TripService(TripRepository repository, ActivityFactory activityFactory) {
        this.repository = repository;
        this.activityFactory = activityFactory;
    }

    public Trip createTrip(String destination, LocalDate start, LocalDate end, BigDecimal budget) {
        Trip trip = new Trip(destination, start, end, budget);
        trips.add(trip);
        autoSave();
        return trip;
    }

    public AddActivityResult addActivity(String tripId, LocalDate date, Activity activity) {
        Trip trip = findTrip(tripId);
        List<Activity> conflicts = trip.findConflicts(date, activity);
        trip.addActivity(date, activity);
        autoSave();
        return new AddActivityResult(conflicts);
    }

    public void removeActivity(String tripId, LocalDate date, int index) {
        findTrip(tripId).removeActivity(date, index);
        autoSave();
    }

    public List<Trip> listTrips() {
        return Collections.unmodifiableList(trips);
    }

    public Trip findTrip(String id) {
        return trips.stream()
                .filter(trip -> trip.getId().equals(id))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Trip not found"));
    }

    public void deleteTrip(String id) {
        trips.remove(findTrip(id));
        autoSave();
    }

    public void save() throws IOException {
        repository.saveAll(trips);
    }

    public void load() throws IOException {
        trips.clear();
        trips.addAll(repository.loadAll());
    }

    private void autoSave() {
        try {
            save();
        } catch (IOException e) {
            throw new IllegalStateException("Changes could not be saved", e);
        }
    }

    public ActivityFactory getActivityFactory() {
        return activityFactory;
    }

    public static final class AddActivityResult {
        private final List<Activity> conflicts;

        AddActivityResult(List<Activity> conflicts) {
            this.conflicts = new ArrayList<>(conflicts);
        }

        public boolean hasConflicts() {
            return !conflicts.isEmpty();
        }

        public List<Activity> getConflicts() {
            return Collections.unmodifiableList(conflicts);
        }
    }
}
