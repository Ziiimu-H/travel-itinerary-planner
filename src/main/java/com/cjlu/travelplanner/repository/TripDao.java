package com.cjlu.travelplanner.repository;

import com.cjlu.travelplanner.model.Activity;
import com.cjlu.travelplanner.model.Trip;

import java.io.IOException;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface TripDao {
    List<Trip> findAll() throws IOException;

    List<Trip> searchByDestination(String keyword) throws IOException;

    List<Trip> findTripsOn(LocalDate date) throws IOException;

    // A present result identifies the existing trip that prevented the insert.
    Optional<Trip> insertOrFindDateConflict(Trip trip) throws IOException;

    Trip updateTrip(Trip trip) throws IOException;

    void deleteTrip(String tripId) throws IOException;

    long insertActivity(String tripId, LocalDate date, Activity activity) throws IOException;

    void updateActivity(String tripId, long activityId, LocalDate date, Activity activity) throws IOException;

    void deleteActivity(String tripId, long activityId) throws IOException;
}
