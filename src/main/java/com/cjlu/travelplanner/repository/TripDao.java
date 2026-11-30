package com.cjlu.travelplanner.repository;

import com.cjlu.travelplanner.model.Trip;

import java.io.IOException;
import java.util.List;

public interface TripDao {
    List<Trip> findAll() throws IOException;

    void insert(Trip trip) throws IOException;
}
