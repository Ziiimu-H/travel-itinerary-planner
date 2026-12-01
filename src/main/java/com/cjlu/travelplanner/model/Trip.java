package com.cjlu.travelplanner.model;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

public final class Trip implements Serializable {
    // Preserve compatibility with trips saved by the Assignment 1 console.
    private static final long serialVersionUID = -4896097872106239690L;

    private final String id;
    private final String destination;
    private final LocalDate startDate;
    private final LocalDate endDate;
    private final BigDecimal budget;
    private final Map<LocalDate, ItineraryDay> days = new LinkedHashMap<>();

    public Trip(String destination, LocalDate startDate, LocalDate endDate, BigDecimal budget) {
        this(UUID.randomUUID().toString(), destination, startDate, endDate, budget);
    }

    public static Trip restore(
            String id, String destination, LocalDate startDate, LocalDate endDate, BigDecimal budget) {
        return new Trip(id, destination, startDate, endDate, budget);
    }

    private Trip(String id, String destination, LocalDate startDate, LocalDate endDate, BigDecimal budget) {
        if (destination == null || destination.trim().isEmpty()) {
            throw new IllegalArgumentException("Destination is required");
        }
        if (startDate == null || endDate == null) {
            throw new IllegalArgumentException("Start and end dates are required.");
        }
        if (endDate.isBefore(startDate)) {
            throw new IllegalArgumentException("End date must be on or after the start date.");
        }
        if (budget == null || budget.signum() < 0) {
            throw new IllegalArgumentException("Budget cannot be negative");
        }
        this.id = Objects.requireNonNull(id);
        this.destination = destination.trim();
        this.startDate = startDate;
        this.endDate = endDate;
        this.budget = budget;
    }

    public void addActivity(LocalDate date, Activity activity) {
        validateActivityDate(date);
        days.computeIfAbsent(date, ItineraryDay::new).addActivity(activity);
    }

    public void removeActivity(LocalDate date, int index) {
        validateActivityDate(date);
        if (!days.containsKey(date)) {
            throw new IllegalArgumentException("No activities exist on this date");
        }
        ItineraryDay day = days.get(date);
        day.removeActivity(index);
        if (day.getActivities().isEmpty()) {
            days.remove(date);
        }
    }

    public List<Activity> findConflicts(LocalDate date, Activity activity) {
        validateActivityDate(date);
        return days.containsKey(date)
                ? days.get(date).findConflicts(activity)
                : Collections.emptyList();
    }

    public void validateActivityDate(LocalDate date) {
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
