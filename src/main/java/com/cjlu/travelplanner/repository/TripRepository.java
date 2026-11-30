package com.cjlu.travelplanner.repository;

import com.cjlu.travelplanner.model.Trip;
import java.io.IOException;
import java.util.List;

public interface TripRepository {
    List<Trip> loadAll() throws IOException;
    void saveAll(List<Trip> trips) throws IOException;
}
