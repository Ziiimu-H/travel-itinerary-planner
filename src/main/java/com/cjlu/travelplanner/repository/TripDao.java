package com.cjlu.travelplanner.repository;

import com.cjlu.travelplanner.model.Activity;
import com.cjlu.travelplanner.model.Trip;

import java.io.IOException;
import java.time.LocalDate;
import java.util.List;

public interface TripDao {
    List<Trip> findAll() throws IOException;

    void insert(Trip trip) throws IOException;

    long insertActivity(String tripId, LocalDate date, Activity activity) throws IOException;

    void deleteActivity(String tripId, long activityId) throws IOException;
}
