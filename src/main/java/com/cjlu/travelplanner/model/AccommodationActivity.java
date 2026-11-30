package com.cjlu.travelplanner.model;

import java.math.BigDecimal;
import java.time.LocalTime;

public final class AccommodationActivity extends Activity {
    private static final long serialVersionUID = -9180329465341280611L;

    public AccommodationActivity(String title, LocalTime startTime, LocalTime endTime, BigDecimal cost, String details) {
        super(title, startTime, endTime, cost, details);
    }
    public AccommodationActivity(long id, String title, LocalTime startTime, LocalTime endTime, BigDecimal cost,
                                 String details) {
        super(id, title, startTime, endTime, cost, details);
    }

    @Override public ActivityType getType() { return ActivityType.ACCOMMODATION; }
}
