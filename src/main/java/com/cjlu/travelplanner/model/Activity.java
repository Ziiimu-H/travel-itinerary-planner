package com.cjlu.travelplanner.model;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.Objects;

public abstract class Activity implements Serializable {
    private final String title;
    private final LocalTime startTime;
    private final LocalTime endTime;
    private final BigDecimal cost;
    private final String details;

    protected Activity(String title, LocalTime startTime, LocalTime endTime, BigDecimal cost, String details) {
        this.title = requireText(title, "Title");
        this.startTime = Objects.requireNonNull(startTime, "Start time is required");
        this.endTime = Objects.requireNonNull(endTime, "End time is required");
        if (!endTime.isAfter(startTime)) throw new IllegalArgumentException("End time must be after start time");
        this.cost = Objects.requireNonNull(cost, "Cost is required");
        if (cost.signum() < 0) throw new IllegalArgumentException("Cost cannot be negative");
        this.details = requireText(details, "Details");
    }

    private static String requireText(String value, String label) {
        if (value == null || value.trim().isEmpty()) throw new IllegalArgumentException(label + " is required");
        return value.trim();
    }

    public boolean overlaps(Activity other) {
        return startTime.isBefore(other.endTime) && other.startTime.isBefore(endTime);
    }

    public String getTitle() { return title; }
    public LocalTime getStartTime() { return startTime; }
    public LocalTime getEndTime() { return endTime; }
    public BigDecimal getCost() { return cost; }
    public String getDetails() { return details; }
    public abstract ActivityType getType();
}
