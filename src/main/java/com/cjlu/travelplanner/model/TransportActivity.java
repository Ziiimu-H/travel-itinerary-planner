package com.cjlu.travelplanner.model;

import java.math.BigDecimal;
import java.time.LocalTime;

public final class TransportActivity extends Activity {
    private static final long serialVersionUID = 1515758689137078014L;

    public TransportActivity(String title, LocalTime startTime, LocalTime endTime, BigDecimal cost, String details) {
        super(title, startTime, endTime, cost, details);
    }
    public TransportActivity(long id, String title, LocalTime startTime, LocalTime endTime, BigDecimal cost,
                                 String details) {
        super(id, title, startTime, endTime, cost, details);
    }

    @Override public ActivityType getType() { return ActivityType.TRANSPORT; }
}
