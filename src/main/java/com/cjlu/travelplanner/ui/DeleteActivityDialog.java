package com.cjlu.travelplanner.ui;

import com.cjlu.travelplanner.model.Activity;

import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JTextField;
import java.util.concurrent.Callable;

final class DeleteActivityDialog extends SaveDialog<Void> {
    private final Callable<Void> delete;

    DeleteActivityDialog(JFrame owner, String date, Activity activity, Callable<Void> delete, Runnable onDeleted) {
        super(owner, "Delete activity", "Delete activity", ignored -> onDeleted.run());
        this.delete = delete;

        JTextField selected = field("activityToDelete");
        selected.setText(activity.getTitle());
        selected.setCaretPosition(0);
        selected.setEditable(false);
        addField("Activity to delete", selected);
        addField("Date and time", new JLabel(date + " · " + activity.getStartTime() + "–" + activity.getEndTime()));
        addField("Cost to remove", new JLabel(activity.getCost().setScale(2).toPlainString()));
        defaultToCancel();
        finishLayout();
    }

    @Override
    Callable<Void> prepareSave() {
        return delete;
    }
}
