package com.cjlu.travelplanner.model;

import java.math.BigDecimal;
import java.time.LocalTime;

public final class SightseeingActivity extends Activity {
    private static final long serialVersionUID = -3785308659217873812L;

    public SightseeingActivity(String title, LocalTime startTime, LocalTime endTime, BigDecimal cost, String details) {
        super(title, startTime, endTime, cost, details);
    }
    public SightseeingActivity(long id, String title, LocalTime startTime, LocalTime endTime, BigDecimal cost,
                                 String details) {
        super(id, title, startTime, endTime, cost, details);
    }

    @Override public ActivityType getType() { return ActivityType.SIGHTSEEING; }
}
