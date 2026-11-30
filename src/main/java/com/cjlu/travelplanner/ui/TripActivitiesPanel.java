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
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Font;
import java.awt.event.MouseEvent;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

final class TripActivitiesPanel extends JPanel {
    private static final Color INK = new Color(0x1E342C);
    private static final Color MUTED = new Color(0x56665E);
    private static final Color WARNING = new Color(0x9D2921);
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM uuuu", Locale.ENGLISH);
    private final DefaultTableModel rows = new DefaultTableModel(
            new String[]{"Date", "Time", "Activity", "Type", "Cost", "Details"}, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };
    private final CardLayout cards = new CardLayout();
    private final JPanel content = new JPanel(cards);
    private final JLabel status = new JLabel(" ");

    TripActivitiesPanel(Runnable onAdd) {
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
        header.add(add, BorderLayout.EAST);
        add(header, BorderLayout.NORTH);

        JTable table = new JTable(rows) {
            @Override
            public String getToolTipText(MouseEvent event) {
                int row = rowAtPoint(event.getPoint());
                int column = columnAtPoint(event.getPoint());
                return row < 0 || column < 0 ? null : "Value: " + getValueAt(row, column);
            }
        };
        table.getAccessibleContext().setAccessibleName("Trip activities");
        table.setRowHeight(27);
        table.getTableHeader().setReorderingAllowed(false);
        DefaultTableCellRenderer renderer = new DefaultTableCellRenderer();
        renderer.putClientProperty("html.disable", Boolean.TRUE);
        table.setDefaultRenderer(Object.class, renderer);
        int[] widths = {82, 90, 112, 88, 58, 110};
        for (int index = 0; index < widths.length; index++) {
            table.getColumnModel().getColumn(index).setPreferredWidth(widths[index]);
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
                    .sorted(Comparator.comparing(Activity::getStartTime)).toList()) {
                rows.addRow(new String[]{
                        day.getDate().format(DATE),
                        activity.getStartTime() + "–" + activity.getEndTime(),
                        activity.getTitle(),
                        NewActivityDialog.typeLabel(activity.getType()),
                        activity.getCost().setScale(2).toPlainString(),
                        activity.getDetails()
                });
            }
        }
        cards.show(content, rows.getRowCount() == 0 ? "empty" : "activities");
        status.setText(" ");
    }

    void activityAdded(List<Activity> conflicts) {
        status.setForeground(conflicts.isEmpty() ? MUTED : WARNING);
        status.setText(conflicts.isEmpty() ? "Activity added." : "Activity added with a time conflict.");
    }
}
