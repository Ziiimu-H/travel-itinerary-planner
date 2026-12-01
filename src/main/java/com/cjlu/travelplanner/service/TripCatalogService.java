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

    public List<Trip> searchByDestination(String keyword) throws IOException {
        String query = keyword == null ? "" : keyword.strip();
        if (query.isEmpty() || query.length() > MAX_NAME_LENGTH) {
            throw new IllegalArgumentException("Enter 1 to 200 characters to search for a destination.");
        }
        return dao.searchByDestination(query);
    }

    public List<Trip> findTripsOn(LocalDate date) throws IOException {
        if (date == null || date.getYear() < 1 || date.getYear() > 9999) {
            throw new IllegalArgumentException("Enter a trip date with a year from 0001 to 9999.");
        }
        return dao.findTripsOn(date);
    }

    public Trip createTrip(String destination, LocalDate start, LocalDate end, BigDecimal budget)
            throws IOException {
        Trip trip = new Trip(destination, start, end, budget);
        validateTrip(trip);
        Optional<Trip> conflict = dao.insertOrFindDateConflict(trip);
        if (conflict.isPresent()) {
            Trip existing = conflict.get();
            throw new IllegalArgumentException("These dates overlap with an existing trip from "
                    + existing.getStartDate() + " to " + existing.getEndDate() + ".");
        }
        return trip;
    }

    public Trip editTrip(Trip current, String destination, LocalDate start, LocalDate end, BigDecimal budget)
            throws IOException {
        Trip updated = Trip.restore(current.getId(), destination, start, end, budget);
        validateTrip(updated);
        synchronized (current) {
            return dao.updateTrip(updated);
        }
    }

    private static void validateTrip(Trip trip) {
        if (trip.getDestination().length() > MAX_NAME_LENGTH) {
            throw new IllegalArgumentException("Enter a destination of at most 200 characters.");
        }
        if (trip.getStartDate().getYear() < 1 || trip.getEndDate().getYear() > 9999) {
            throw new IllegalArgumentException("Trip dates must use a year from 0001 to 9999.");
        }
        validateAmount(trip.getBudget(), "Budget");
    }

    public void deleteTrip(Trip trip) throws IOException {
        synchronized (trip) {
            dao.deleteTrip(trip.getId());
        }
    }

    public List<Activity> addActivity(Trip trip, LocalDate date, Activity activity) throws IOException {
        validateActivity(activity);
        synchronized (trip) {
            List<Activity> conflicts = trip.findConflicts(date, activity);
            long id = dao.insertActivity(trip.getId(), date, activity);
            trip.addActivity(date, savedActivity(id, activity));
            return conflicts;
        }
    }

    public List<Activity> editActivity(Trip trip, long activityId, LocalDate date, Activity activity)
            throws IOException {
        validateActivity(activity);
        synchronized (trip) {
            ActivityLocation original = locateActivity(trip, activityId);
            List<Activity> conflicts = trip.findConflicts(date, activity).stream()
                    .filter(conflict -> conflict.getId() != activityId)
                    .toList();
            Activity updated = savedActivity(activityId, activity);
            dao.updateActivity(trip.getId(), activityId, date, updated);
            trip.removeActivity(original.date(), original.index());
            trip.addActivity(date, updated);
            return conflicts;
        }
    }

    public void deleteActivity(Trip trip, long activityId) throws IOException {
        synchronized (trip) {
            ActivityLocation original = locateActivity(trip, activityId);
            dao.deleteActivity(trip.getId(), activityId);
            trip.removeActivity(original.date(), original.index());
        }
    }

    private static ActivityLocation locateActivity(Trip trip, long activityId) {
        for (ItineraryDay day : trip.getDays()) {
            List<Activity> activities = day.getActivities();
            for (int index = 0; index < activities.size(); index++) {
                if (activities.get(index).getId() == activityId) {
                    return new ActivityLocation(day.getDate(), index);
                }
            }
        }
        throw new IllegalArgumentException("Select an activity from this trip.");
    }

    private Activity savedActivity(long id, Activity activity) {
        return activityFactory.restore(id, activity.getType(), activity.getTitle(),
                activity.getStartTime(), activity.getEndTime(), activity.getCost(), activity.getDetails());
    }

    private static void validateActivity(Activity activity) {
        if (activity.getTitle().length() > MAX_NAME_LENGTH) {
            throw new IllegalArgumentException("Enter an activity title of at most 200 characters.");
        }
        validateAmount(activity.getCost(), "Cost");
    }

    private static void validateAmount(BigDecimal amount, String label) {
        if (amount.compareTo(MAX_AMOUNT) > 0 || amount.stripTrailingZeros().scale() > 2) {
            throw new IllegalArgumentException(label + " must have up to 17 whole digits and 2 decimal places.");
        }
    }

    private record ActivityLocation(LocalDate date, int index) {
    }
}
