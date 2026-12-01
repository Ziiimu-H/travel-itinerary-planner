package com.cjlu.travelplanner.service;

import com.cjlu.travelplanner.model.Activity;
import com.cjlu.travelplanner.model.ItineraryDay;
import com.cjlu.travelplanner.model.Trip;
import com.cjlu.travelplanner.repository.TripDao;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public final class TripCatalogService {
    private static final int MAX_NAME_LENGTH = 200;
    private static final BigDecimal MAX_AMOUNT = new BigDecimal("99999999999999999.99");
    private final TripDao dao;
    private final ActivityFactory activityFactory = new ActivityFactory();

    public TripCatalogService(TripDao dao) {
        this.dao = dao;
    }

    public List<Trip> listTrips() throws IOException {
        return dao.findAll();
    }

    public Trip createTrip(String destination, LocalDate start, LocalDate end, BigDecimal budget)
            throws IOException {
        Trip trip = new Trip(destination, start, end, budget);
        if (trip.getDestination().length() > MAX_NAME_LENGTH) {
            throw new IllegalArgumentException("Enter a destination of at most 200 characters.");
        }
        if (start.getYear() < 1 || end.getYear() > 9999) {
            throw new IllegalArgumentException("Trip dates must use a year from 0001 to 9999.");
        }
        validateAmount(budget, "Budget");
        Optional<Trip> conflict = dao.insertOrFindDateConflict(trip);
        if (conflict.isPresent()) {
            Trip existing = conflict.get();
            throw new IllegalArgumentException("These dates overlap with an existing trip from "
                    + existing.getStartDate() + " to " + existing.getEndDate() + ".");
        }
        return trip;
    }

    public void deleteTrip(Trip trip) throws IOException {
        synchronized (trip) {
            dao.deleteTrip(trip.getId());
        }
    }

    public List<Activity> addActivity(Trip trip, LocalDate date, Activity activity) throws IOException {
        if (activity.getTitle().length() > MAX_NAME_LENGTH) {
            throw new IllegalArgumentException("Enter an activity title of at most 200 characters.");
        }
        validateAmount(activity.getCost(), "Cost");
        synchronized (trip) {
            List<Activity> conflicts = trip.findConflicts(date, activity);
            long id = dao.insertActivity(trip.getId(), date, activity);
            Activity saved = activityFactory.restore(id, activity.getType(), activity.getTitle(),
                    activity.getStartTime(), activity.getEndTime(), activity.getCost(), activity.getDetails());
            trip.addActivity(date, saved);
            return conflicts;
        }
    }

    public void deleteActivity(Trip trip, long activityId) throws IOException {
        synchronized (trip) {
            for (ItineraryDay day : trip.getDays()) {
                List<Activity> activities = day.getActivities();
                for (int index = 0; index < activities.size(); index++) {
                    if (activities.get(index).getId() == activityId) {
                        dao.deleteActivity(trip.getId(), activityId);
                        trip.removeActivity(day.getDate(), index);
                        return;
                    }
                }
            }
            throw new IllegalArgumentException("Select an activity from this trip.");
        }
    }

    private static void validateAmount(BigDecimal amount, String label) {
        if (amount.compareTo(MAX_AMOUNT) > 0 || amount.stripTrailingZeros().scale() > 2) {
            throw new IllegalArgumentException(label + " must have up to 17 whole digits and 2 decimal places.");
        }
    }
}
