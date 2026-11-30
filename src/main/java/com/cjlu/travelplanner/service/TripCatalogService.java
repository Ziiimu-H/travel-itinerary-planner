package com.cjlu.travelplanner.service;

import com.cjlu.travelplanner.model.Trip;
import com.cjlu.travelplanner.repository.TripDao;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public final class TripCatalogService {
    private static final int MAX_DESTINATION_LENGTH = 200;
    private static final BigDecimal MAX_BUDGET = new BigDecimal("99999999999999999.99");
    private final TripDao dao;

    public TripCatalogService(TripDao dao) {
        this.dao = dao;
    }

    public List<Trip> listTrips() throws IOException {
        return dao.findAll();
    }

    public Trip createTrip(String destination, LocalDate start, LocalDate end, BigDecimal budget)
            throws IOException {
        Trip trip = new Trip(destination, start, end, budget);
        if (trip.getDestination().length() > MAX_DESTINATION_LENGTH) {
            throw new IllegalArgumentException("Enter a destination of at most 200 characters.");
        }
        if (start.getYear() < 1 || end.getYear() > 9999) {
            throw new IllegalArgumentException("Trip dates must use a year from 0001 to 9999.");
        }
        if (budget.compareTo(MAX_BUDGET) > 0 || budget.stripTrailingZeros().scale() > 2) {
            throw new IllegalArgumentException("Enter a budget with up to 17 whole digits and 2 decimal places.");
        }
        dao.insert(trip);
        return trip;
    }
}
