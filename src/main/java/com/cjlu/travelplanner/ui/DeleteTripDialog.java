package com.cjlu.travelplanner.ui;

import com.cjlu.travelplanner.model.Trip;

import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JTextField;
import java.util.concurrent.Callable;

final class DeleteTripDialog extends SaveDialog<Void> {
    private final Callable<Void> delete;

    DeleteTripDialog(JFrame owner, String dates, Trip trip, Callable<Void> delete, Runnable onDeleted) {
        super(owner, "Delete trip", "Delete trip", ignored -> onDeleted.run());
        this.delete = delete;

        JTextField destination = field("tripToDelete");
        destination.setText(trip.getDestination());
        destination.setCaretPosition(0);
        destination.setEditable(false);
        int activityCount = trip.getDays().stream().mapToInt(day -> day.getActivities().size()).sum();

        addField("Trip to delete", destination);
        addField("Dates", new JLabel(dates));
        addField("Activities to delete", new JLabel(Integer.toString(activityCount)));
        defaultToCancel();
        finishLayout();
    }

    @Override
    Callable<Void> prepareSave() {
        return delete;
    }
}
