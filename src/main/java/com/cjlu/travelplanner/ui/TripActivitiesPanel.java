package com.cjlu.travelplanner.ui;

import com.cjlu.travelplanner.model.Activity;
import com.cjlu.travelplanner.model.ItineraryDay;
import com.cjlu.travelplanner.model.Trip;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Font;
import java.awt.FlowLayout;
import java.awt.event.MouseEvent;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;

final class TripActivitiesPanel extends JPanel {
    private static final Color INK = new Color(0x1E342C);
    private static final Color MUTED = new Color(0x56665E);
    private static final Color WARNING = new Color(0x9D2921);
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM uuuu", Locale.ENGLISH);
    private static final int ACTIVITY_COLUMN = 6;
    private final DefaultTableModel rows = new DefaultTableModel(
            new String[]{"Date", "Time", "Activity", "Type", "Cost", "Details", "Activity record"}, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };
    private final CardLayout cards = new CardLayout();
    private final JPanel content = new JPanel(cards);
    private final JLabel status = new JLabel(" ");
    private final JTable table = new JTable(rows) {
        @Override
        public String getToolTipText(MouseEvent event) {
            int row = rowAtPoint(event.getPoint());
            int column = columnAtPoint(event.getPoint());
            return row < 0 || column < 0 ? null : "Value: " + getValueAt(row, column);
        }
    };

    TripActivitiesPanel(Runnable onAdd, BiConsumer<LocalDate, Activity> onEdit,
                        BiConsumer<LocalDate, Activity> onDelete) {
        super(new BorderLayout(0, 8));
        setOpaque(false);
        JPanel header = new JPanel(new BorderLayout());
        header.setOpaque(false);
        JLabel title = new JLabel("Activities");
        title.setForeground(INK);
        title.setFont(new Font("Georgia", Font.PLAIN, 23));
        header.add(title, BorderLayout.CENTER);
        JButton add = new JButton("Add activity");
        add.setMnemonic('A');
        add.addActionListener(event -> onAdd.run());
        JButton edit = new JButton("Edit activity");
        edit.setMnemonic('E');
        edit.setEnabled(false);
        edit.addActionListener(event -> withSelectedActivity(onEdit));
        JButton delete = new JButton("Delete activity");
        delete.setMnemonic('D');
        delete.setEnabled(false);
        delete.addActionListener(event -> withSelectedActivity(onDelete));
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        actions.setOpaque(false);
        actions.add(add);
        actions.add(edit);
        actions.add(delete);
        header.add(actions, BorderLayout.EAST);
        add(header, BorderLayout.NORTH);

        table.getAccessibleContext().setAccessibleName("Trip activities");
        table.setRowHeight(27);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.removeColumn(table.getColumnModel().getColumn(ACTIVITY_COLUMN));
        table.getSelectionModel().addListSelectionListener(event -> {
            boolean hasSelection = table.getSelectedRow() >= 0;
            edit.setEnabled(hasSelection);
            delete.setEnabled(hasSelection);
        });
        table.getTableHeader().setReorderingAllowed(false);
        DefaultTableCellRenderer renderer = new DefaultTableCellRenderer();
        renderer.putClientProperty("html.disable", Boolean.TRUE);
        table.setDefaultRenderer(Object.class, renderer);
        int[] minimumWidths = {96, 94, 80, 101, 61, 65};
        int[] preferredWidths = {102, 110, 120, 105, 65, 126};
        for (int index = 0; index < preferredWidths.length; index++) {
            var column = table.getColumnModel().getColumn(index);
            column.setMinWidth(minimumWidths[index]);
            column.setPreferredWidth(preferredWidths[index]);
        }

        JLabel empty = new JLabel("No activities yet. Select Add activity to plan this trip.");
        empty.setForeground(MUTED);
        empty.setBorder(BorderFactory.createEmptyBorder(8, 0, 0, 0));
        empty.setVerticalAlignment(JLabel.TOP);
        content.setOpaque(false);
        content.add(empty, "empty");
        content.add(new JScrollPane(table), "activities");
        add(content, BorderLayout.CENTER);
        add(status, BorderLayout.SOUTH);
    }

    void showTrip(Trip trip) {
        rows.setRowCount(0);
        for (ItineraryDay day : trip.getDays().stream().sorted(Comparator.comparing(ItineraryDay::getDate)).toList()) {
            for (Activity activity : day.getActivities().stream()
                    .sorted(Comparator.comparing(Activity::getStartTime).thenComparingLong(Activity::getId))
                    .toList()) {
                rows.addRow(new Object[]{
                        day.getDate().format(DATE),
                        activity.getStartTime() + "–" + activity.getEndTime(),
                        activity.getTitle(),
                        ActivityFormDialog.typeLabel(activity.getType()),
                        activity.getCost().setScale(2).toPlainString(),
                        activity.getDetails(),
                        new ScheduledActivity(day.getDate(), activity)
                });
            }
        }
        cards.show(content, rows.getRowCount() == 0 ? "empty" : "activities");
        status.setText(" ");
    }

    void selectActivity(long activityId) {
        for (int row = 0; row < rows.getRowCount(); row++) {
            if (activityAt(row).activity().getId() == activityId) {
                int viewRow = table.convertRowIndexToView(row);
                table.setRowSelectionInterval(viewRow, viewRow);
                table.scrollRectToVisible(table.getCellRect(viewRow, 0, true));
                return;
            }
        }
    }

    private void withSelectedActivity(BiConsumer<LocalDate, Activity> action) {
        int viewRow = table.getSelectedRow();
        if (viewRow >= 0) {
            ScheduledActivity selected = activityAt(table.convertRowIndexToModel(viewRow));
            action.accept(selected.date(), selected.activity());
        }
    }

    private ScheduledActivity activityAt(int row) {
        return (ScheduledActivity) rows.getValueAt(row, ACTIVITY_COLUMN);
    }

    private record ScheduledActivity(LocalDate date, Activity activity) {
    }

    void activityDeleted() {
        status.setForeground(MUTED);
        status.setText("Activity deleted.");
    }

    void activityAdded(List<Activity> conflicts) {
        showSaveStatus("Activity added", conflicts);
    }

    void activityEdited(List<Activity> conflicts) {
        showSaveStatus("Activity updated", conflicts);
    }

    private void showSaveStatus(String message, List<Activity> conflicts) {
        status.setForeground(conflicts.isEmpty() ? MUTED : WARNING);
        status.setText(message + (conflicts.isEmpty() ? "." : " with a time conflict."));
    }
}
