package com.cjlu.travelplanner.model;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class Trip implements Serializable {
    private final String id = UUID.randomUUID().toString();
    private final String destination;
    private final LocalDate startDate;
    private final LocalDate endDate;
    private final BigDecimal budget;
    private final Map<LocalDate, ItineraryDay> days = new LinkedHashMap<>();

    public Trip(String destination, LocalDate startDate, LocalDate endDate, BigDecimal budget) {
        if (destination == null || destination.trim().isEmpty()) {
            throw new IllegalArgumentException("Destination is required");
        }
        if (startDate == null || endDate == null || endDate.isBefore(startDate)) {
            throw new IllegalArgumentException("Trip dates are invalid");
        }
        if (budget == null || budget.signum() < 0) {
            throw new IllegalArgumentException("Budget cannot be negative");
        }
        this.destination = destination.trim();
        this.startDate = startDate;
        this.endDate = endDate;
        this.budget = budget;
    }

    public void addActivity(LocalDate date, Activity activity) {
        ensureWithinTrip(date);
        days.computeIfAbsent(date, ItineraryDay::new).addActivity(activity);
    }

    public void removeActivity(LocalDate date, int index) {
        ensureWithinTrip(date);
        if (!days.containsKey(date)) {
            throw new IllegalArgumentException("No activities exist on this date");
        }
        days.get(date).removeActivity(index);
    }

    public List<Activity> findConflicts(LocalDate date, Activity activity) {
        ensureWithinTrip(date);
        return days.containsKey(date)
                ? days.get(date).findConflicts(activity)
                : Collections.emptyList();
    }

    private void ensureWithinTrip(LocalDate date) {
        if (date == null || date.isBefore(startDate) || date.isAfter(endDate)) {
            throw new IllegalArgumentException("Activity date must be within trip dates");
        }
    }

    public BigDecimal getPlannedCost() {
        return days.values().stream()
                .map(ItineraryDay::getTotalCost)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public BigDecimal getRemainingBudget() {
        return budget.subtract(getPlannedCost());
    }

    public String getId() {
        return id;
    }

    public String getDestination() {
        return destination;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public LocalDate getEndDate() {
        return endDate;
    }

    public BigDecimal getBudget() {
        return budget;
    }

    public List<ItineraryDay> getDays() {
        return Collections.unmodifiableList(new ArrayList<>(days.values()));
    }
}
