package com.cjlu.travelplanner.model;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class ItineraryDay implements Serializable {
    private final LocalDate date;
    private final List<Activity> activities = new ArrayList<>();
    public ItineraryDay(LocalDate date) { this.date = date; }
    public void addActivity(Activity activity) { activities.add(activity); }
    public void removeActivity(int index) {
        if (index < 0 || index >= activities.size()) throw new IllegalArgumentException("Activity number is invalid");
        activities.remove(index);
    }
    public LocalDate getDate() { return date; }
    public List<Activity> getActivities() { return Collections.unmodifiableList(activities); }
    public BigDecimal getTotalCost() { return activities.stream().map(Activity::getCost).reduce(BigDecimal.ZERO, BigDecimal::add); }
    public List<Activity> findConflicts(Activity candidate) {
        List<Activity> conflicts = new ArrayList<>();
        for (Activity activity : activities) if (activity.overlaps(candidate)) conflicts.add(activity);
        return conflicts;
    }
}
