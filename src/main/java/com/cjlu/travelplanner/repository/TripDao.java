package com.cjlu.travelplanner.repository;

import com.cjlu.travelplanner.model.Activity;
import com.cjlu.travelplanner.model.Trip;

import java.io.IOException;
import java.time.LocalDate;
import java.util.List;

public interface TripDao {
    List<Trip> findAll() throws IOException;

    void insert(Trip trip) throws IOException;

    void insertActivity(String tripId, LocalDate date, Activity activity) throws IOException;
}
