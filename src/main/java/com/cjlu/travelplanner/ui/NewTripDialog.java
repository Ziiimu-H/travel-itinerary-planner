package com.cjlu.travelplanner.ui;

import com.cjlu.travelplanner.model.Trip;
import com.cjlu.travelplanner.service.TripCatalogService;

import javax.swing.JFrame;
import javax.swing.JTextField;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

final class NewTripDialog extends SaveDialog<Trip> {
    private final TripCatalogService service;
    private final JTextField destination = field("destination");
    private final JTextField startDate = field("startDate");
    private final JTextField endDate = field("endDate");
    private final JTextField budget = field("budget");

    NewTripDialog(JFrame owner, TripCatalogService service, Consumer<Trip> onCreated) {
        super(owner, "New trip", "Create trip", onCreated);
        this.service = service;
        addField("Destination", destination);
        addField("Start date (YYYY-MM-DD)", startDate);
        addField("End date (YYYY-MM-DD)", endDate);
        addField("Budget", budget);
        finishLayout();
    }

    @Override
    Callable<Trip> prepareSave() {
        String place = destination.getText();
        LocalDate start = readDate(startDate, "Start date");
        LocalDate end = readDate(endDate, "End date");
        BigDecimal amount = readAmount(budget, "Budget");
        return () -> service.createTrip(place, start, end, amount);
    }
}
