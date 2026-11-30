package com.cjlu.travelplanner.ui;

import com.cjlu.travelplanner.model.Activity;
import com.cjlu.travelplanner.model.ActivityType;
import com.cjlu.travelplanner.model.Trip;
import com.cjlu.travelplanner.service.ActivityFactory;
import com.cjlu.travelplanner.service.TripCatalogService;

import javax.swing.DefaultListCellRenderer;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JList;
import javax.swing.JTextField;
import java.awt.Component;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

final class NewActivityDialog extends SaveDialog<List<Activity>> {
    private final TripCatalogService service;
    private final Trip trip;
    private final ActivityFactory activityFactory = new ActivityFactory();
    private final JComboBox<ActivityType> type = new JComboBox<>(ActivityType.values());
    private final JTextField date = field("activityDate");
    private final JTextField title = field("activityTitle");
    private final JTextField start = field("activityStart");
    private final JTextField end = field("activityEnd");
    private final JTextField cost = field("activityCost");
    private final JTextField details = field("activityDetails");

    NewActivityDialog(JFrame owner, TripCatalogService service, Trip trip, Consumer<List<Activity>> onAdded) {
        super(owner, "New activity", "Add activity", onAdded);
        this.service = service;
        this.trip = trip;
        type.setName("activityType");
        type.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(
                    JList<?> list, Object value, int index, boolean selected, boolean focused) {
                Object label = value instanceof ActivityType activityType ? typeLabel(activityType) : value;
                return super.getListCellRendererComponent(list, label, index, selected, focused);
            }
        });
        date.setText(trip.getStartDate().toString());
        cost.setText("0.00");

        addField("Title", title);
        addField("Type", type);
        addField("Date (YYYY-MM-DD)", date);
        addField("Start time (HH:MM)", start);
        addField("End time (HH:MM)", end);
        addField("Cost", cost);
        addField("Details (required)", details);
        finishLayout();
    }

    @Override
    Callable<List<Activity>> prepareSave() {
        LocalDate day = readDate(date, "Activity date");
        LocalTime startTime = readTime(start, "Start time");
        LocalTime endTime = readTime(end, "End time");
        BigDecimal amount = readAmount(cost, "Cost");
        Activity activity = activityFactory.create(
                (ActivityType) type.getSelectedItem(), title.getText(), startTime, endTime, amount, details.getText());
        return () -> service.addActivity(trip, day, activity);
    }

    static String typeLabel(ActivityType type) {
        return switch (type) {
            case SIGHTSEEING -> "Sightseeing";
            case TRANSPORT -> "Transport";
            case ACCOMMODATION -> "Accommodation";
        };
    }

    private static LocalTime readTime(JTextField field, String label) {
        try {
            return LocalTime.parse(field.getText().strip());
        } catch (DateTimeParseException e) {
            field.requestFocusInWindow();
            throw new IllegalArgumentException(label + " must use HH:MM.", e);
        }
    }
}
