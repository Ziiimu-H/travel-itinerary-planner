package com.cjlu.travelplanner.model;

import java.math.BigDecimal;
import java.time.LocalTime;

public final class AccommodationActivity extends Activity {
    public AccommodationActivity(String title, LocalTime startTime, LocalTime endTime, BigDecimal cost, String details) {
        super(title, startTime, endTime, cost, details);
    }
    @Override public ActivityType getType() { return ActivityType.ACCOMMODATION; }
}
