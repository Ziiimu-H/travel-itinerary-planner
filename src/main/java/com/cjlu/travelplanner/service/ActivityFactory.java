package com.cjlu.travelplanner.service;

import com.cjlu.travelplanner.model.*;
import java.math.BigDecimal;
import java.time.LocalTime;

public final class ActivityFactory {
    public Activity create(ActivityType type, String title, LocalTime start, LocalTime end, BigDecimal cost, String details) {
        return switch (type) {
            case SIGHTSEEING -> new SightseeingActivity(title, start, end, cost, details);
            case TRANSPORT -> new TransportActivity(title, start, end, cost, details);
            case ACCOMMODATION -> new AccommodationActivity(title, start, end, cost, details);
        };
    }
}
