package com.cjlu.travelplanner.ui;

import com.cjlu.travelplanner.model.Trip;
import com.cjlu.travelplanner.service.TripCatalogService;

import javax.swing.JFrame;
import javax.swing.JTextField;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

final class TripFormDialog extends SaveDialog<Trip> {
    private final TripCatalogService service;
    private final Trip original;
    private final JTextField destination = field("destination");
    private final JTextField startDate = field("startDate");
    private final JTextField endDate = field("endDate");
    private final JTextField budget = field("budget");

    TripFormDialog(JFrame owner, TripCatalogService service, Trip original, Consumer<Trip> onSaved) {
        super(owner, original == null ? "New trip" : "Edit trip",
                original == null ? "Create trip" : "Save trip", onSaved);
        this.service = service;
        this.original = original;
        if (original != null) {
            destination.setText(original.getDestination());
            startDate.setText(original.getStartDate().toString());
            endDate.setText(original.getEndDate().toString());
            budget.setText(original.getBudget().toPlainString());
        }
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
        return original == null
                ? () -> service.createTrip(place, start, end, amount)
                : () -> service.editTrip(original, place, start, end, amount);
    }
}
