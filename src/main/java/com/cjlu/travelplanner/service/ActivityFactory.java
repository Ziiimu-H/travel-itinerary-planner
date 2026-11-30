package com.cjlu.travelplanner.service;

import com.cjlu.travelplanner.model.*;
import java.math.BigDecimal;
import java.time.LocalTime;

public final class ActivityFactory {
    public Activity create(ActivityType type, String title, LocalTime start, LocalTime end, BigDecimal cost, String details) {
        return restore(0, type, title, start, end, cost, details);
    }

    public Activity restore(long id, ActivityType type, String title, LocalTime start, LocalTime end,
                            BigDecimal cost, String details) {
        return switch (type) {
            case SIGHTSEEING -> new SightseeingActivity(id, title, start, end, cost, details);
            case TRANSPORT -> new TransportActivity(id, title, start, end, cost, details);
            case ACCOMMODATION -> new AccommodationActivity(id, title, start, end, cost, details);
        };
    }
}
