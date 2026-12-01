package com.cjlu.travelplanner.ui;

import com.cjlu.travelplanner.model.Activity;
import com.cjlu.travelplanner.model.Trip;
import com.cjlu.travelplanner.service.TripCatalogService;

import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.ListCellRenderer;
import javax.swing.ListSelectionModel;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public final class TripPlannerFrame extends JFrame {
    private static final Color FOREST = new Color(0x203931);
    private static final Color SELECTED = new Color(0x395E4E);
    private static final Color PAPER = new Color(0xF8F5EC);
    private static final Color INK = new Color(0x1E342C);
    private static final Color MUTED = new Color(0x56665E);
    private static final Color RAIL_MUTED = new Color(0xC1D4C6);
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM uuuu", Locale.ENGLISH);
    private static final Comparator<Trip> TRIP_ORDER = Comparator.comparing(Trip::getStartDate)
            .thenComparing(Trip::getDestination)
            .thenComparing(Trip::getId);

    private final TripCatalogService service;
    private final DefaultListModel<Trip> trips = new DefaultListModel<>();
    private final JList<Trip> tripList = new JList<>(trips);
    private final CardLayout cards = new CardLayout();
    private final JPanel detailArea = new JPanel(cards);
    private final JLabel destination = label("", new Font("Georgia", Font.PLAIN, 38), INK);
    private final JLabel dates = label("", new Font(Font.SANS_SERIF, Font.PLAIN, 16), MUTED);
    private final JLabel budget = label("", new Font(Font.SANS_SERIF, Font.BOLD, 22), INK);
    private final JLabel planned = label("", new Font(Font.SANS_SERIF, Font.BOLD, 22), INK);
    private final JLabel remaining = label("", new Font(Font.SANS_SERIF, Font.BOLD, 22), INK);
    private final TripActivitiesPanel activities;

    public TripPlannerFrame(TripCatalogService service, List<Trip> savedTrips) {
        super("Travel Itinerary Planner");
        this.service = service;
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setMinimumSize(new Dimension(880, 540));
        setSize(960, 640);
        setLocationRelativeTo(null);

        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(PAPER);
        root.add(createTripList(), BorderLayout.WEST);
        activities = new TripActivitiesPanel(this::openActivityCreation, this::openActivityEdit,
                this::openActivityDeletion);
        root.add(createDetails(), BorderLayout.CENTER);
        setContentPane(root);

        savedTrips.stream().sorted(TRIP_ORDER).forEach(trips::addElement);
        tripList.addListSelectionListener(event -> {
            if (!event.getValueIsAdjusting()) {
                showSelectedTrip();
            }
        });
        if (!trips.isEmpty()) {
            tripList.setSelectedIndex(0);
        }
        showSelectedTrip();
    }

    private JPanel createTripList() {
        JPanel sidebar = new JPanel(new BorderLayout(0, 19));
        sidebar.setPreferredSize(new Dimension(290, 0));
        sidebar.setBackground(FOREST);
        sidebar.setBorder(BorderFactory.createEmptyBorder(35, 22, 24, 22));
        JLabel heading = label("Trips", new Font("Georgia", Font.PLAIN, 30), Color.WHITE);
        sidebar.add(heading, BorderLayout.NORTH);

        tripList.getAccessibleContext().setAccessibleName("Trip list");
        tripList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        tripList.setBackground(FOREST);
        tripList.setFixedCellHeight(56);
        tripList.setCellRenderer(new TripCellRenderer());
        JScrollPane scroll = new JScrollPane(tripList);
        scroll.setBackground(FOREST);
        scroll.getViewport().setBackground(FOREST);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        sidebar.add(scroll, BorderLayout.CENTER);

        JButton create = new JButton("New trip");
        create.setMnemonic('N');
        create.setMargin(new Insets(8, 12, 8, 12));
        create.addActionListener(event ->
                new TripFormDialog(this, service, null, this::showSavedTrip).setVisible(true));
        JButton find = new JButton("Find trips");
        find.setMnemonic('F');
        find.setMargin(new Insets(8, 12, 8, 12));
        find.addActionListener(event -> new TripSearchDialog(this, service, this::showSavedTrip).setVisible(true));

        JPanel actions = new JPanel(new GridLayout(1, 2, 8, 0));
        actions.setOpaque(false);
        actions.add(create);
        actions.add(find);
        sidebar.add(actions, BorderLayout.SOUTH);
        return sidebar;
    }

    private JPanel createDetails() {
        detailArea.setBackground(PAPER);
        detailArea.setBorder(BorderFactory.createEmptyBorder(30, 34, 29, 34));

        JPanel empty = new JPanel(new BorderLayout(0, 12));
        empty.setOpaque(false);
        empty.add(label("No trips yet", new Font("Georgia", Font.PLAIN, 35), INK), BorderLayout.NORTH);
        JLabel hint = label("Select New trip to plan your first itinerary.",
                new Font(Font.SANS_SERIF, Font.PLAIN, 16), MUTED);
        hint.setVerticalAlignment(JLabel.TOP);
        empty.add(hint, BorderLayout.CENTER);
        detailArea.add(empty, "empty");

        JPanel detail = new JPanel(new BorderLayout(0, 17));
        detail.setOpaque(false);
        JPanel heading = new JPanel(new BorderLayout(0, 10));
        heading.setOpaque(false);
        heading.add(destination, BorderLayout.NORTH);
        JPanel tripActions = new JPanel(new FlowLayout(FlowLayout.TRAILING, 6, 0));
        tripActions.setOpaque(false);
        JButton editTrip = new JButton("Edit trip");
        editTrip.addActionListener(event -> openTripEdit());
        JButton deleteTrip = new JButton("Delete trip");
        deleteTrip.setMnemonic('T');
        deleteTrip.addActionListener(event -> openTripDeletion());
        tripActions.add(editTrip);
        tripActions.add(deleteTrip);
        JPanel datesAndActions = new JPanel(new BorderLayout(8, 0));
        datesAndActions.setOpaque(false);
        datesAndActions.add(dates, BorderLayout.CENTER);
        datesAndActions.add(tripActions, BorderLayout.EAST);
        heading.add(datesAndActions, BorderLayout.CENTER);
        detail.add(heading, BorderLayout.NORTH);

        JPanel body = new JPanel(new BorderLayout(0, 20));
        body.setOpaque(false);
        JPanel summary = new JPanel(new GridLayout(1, 3, 12, 0));
        summary.setBackground(Color.WHITE);
        summary.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(2, 0, 0, 0, SELECTED),
                BorderFactory.createEmptyBorder(18, 21, 18, 21)));
        summary.add(budgetMetric("Trip budget", budget));
        summary.add(budgetMetric("Planned cost", planned));
        summary.add(budgetMetric("Remaining", remaining));
        body.add(summary, BorderLayout.NORTH);
        body.add(activities, BorderLayout.CENTER);
        detail.add(body, BorderLayout.CENTER);
        detailArea.add(detail, "trip");
        return detailArea;
    }

    private static JPanel budgetMetric(String title, JLabel value) {
        JPanel metric = new JPanel(new GridLayout(0, 1, 0, 5));
        metric.setOpaque(false);
        metric.add(label(title, new Font(Font.SANS_SERIF, Font.PLAIN, 15), MUTED));
        metric.add(value);
        return metric;
    }

    private void openActivityCreation() {
        Trip trip = tripList.getSelectedValue();
        if (trip != null) {
            new ActivityFormDialog(this, service, trip, trip.getStartDate(), null, conflicts -> {
                showSelectedTrip();
                activities.activityAdded(conflicts);
            }).setVisible(true);
        }
    }

    private void openActivityEdit(LocalDate date, Activity activity) {
        Trip trip = tripList.getSelectedValue();
        if (trip != null) {
            new ActivityFormDialog(this, service, trip, date, activity, conflicts -> {
                showSelectedTrip();
                activities.selectActivity(activity.getId());
                activities.activityEdited(conflicts);
            }).setVisible(true);
        }
    }

    private void openActivityDeletion(LocalDate date, Activity activity) {
        Trip trip = tripList.getSelectedValue();
        if (trip != null) {
            new DeleteActivityDialog(this, date.format(DATE), activity, () -> {
                service.deleteActivity(trip, activity.getId());
                return null;
            }, () -> {
                showSelectedTrip();
                activities.activityDeleted();
            }).setVisible(true);
        }
    }

    private void openTripEdit() {
        Trip trip = tripList.getSelectedValue();
        if (trip != null) {
            new TripFormDialog(this, service, trip, this::showSavedTrip).setVisible(true);
        }
    }

    private void openTripDeletion() {
        Trip trip = tripList.getSelectedValue();
        if (trip != null) {
            new DeleteTripDialog(this, formatDates(trip), trip, () -> {
                service.deleteTrip(trip);
                return null;
            }, () -> removeTrip(trip)).setVisible(true);
        }
    }

    private void showSelectedTrip() {
        Trip trip = tripList.getSelectedValue();
        if (trip == null) {
            cards.show(detailArea, "empty");
            return;
        }
        destination.setText(trip.getDestination());
        destination.setToolTipText("Destination: " + trip.getDestination());
        dates.setText(formatDates(trip));
        budget.setText(trip.getBudget().setScale(2).toPlainString());
        planned.setText(trip.getPlannedCost().setScale(2).toPlainString());
        BigDecimal remainingBudget = trip.getRemainingBudget();
        remaining.setText(remainingBudget.setScale(2).toPlainString());
        remaining.setForeground(remainingBudget.signum() < 0 ? new Color(0x9D2921) : INK);
        activities.showTrip(trip);
        cards.show(detailArea, "trip");
    }

    private void showSavedTrip(Trip trip) {
        for (int index = 0; index < trips.size(); index++) {
            if (trips.get(index).getId().equals(trip.getId())) {
                trips.remove(index);
                break;
            }
        }
        int position = 0;
        while (position < trips.size() && TRIP_ORDER.compare(trips.get(position), trip) < 0) {
            position++;
        }
        trips.add(position, trip);
        tripList.setSelectedIndex(position);
        tripList.ensureIndexIsVisible(position);
        tripList.requestFocusInWindow();
    }

    private void removeTrip(Trip trip) {
        int position = trips.indexOf(trip);
        if (position < 0) {
            return;
        }
        trips.remove(position);
        if (!trips.isEmpty()) {
            int next = Math.min(position, trips.size() - 1);
            tripList.setSelectedIndex(next);
            tripList.ensureIndexIsVisible(next);
            tripList.requestFocusInWindow();
        }
        showSelectedTrip();
    }

    static String formatDates(Trip trip) {
        String start = trip.getStartDate().format(DATE);
        if (trip.getStartDate().equals(trip.getEndDate())) {
            return start;
        }
        return start + " – " + trip.getEndDate().format(DATE);
    }

    private static JLabel label(String text, Font font, Color foreground) {
        JLabel label = new JLabel(text);
        label.putClientProperty("html.disable", Boolean.TRUE);
        label.setFont(font);
        label.setForeground(foreground);
        return label;
    }

    private static final class TripCellRenderer extends JPanel implements ListCellRenderer<Trip> {
        private final JLabel name = label("", new Font(Font.SANS_SERIF, Font.BOLD, 14), Color.WHITE);
        private final JLabel dates = label("", new Font(Font.SANS_SERIF, Font.PLAIN, 12), RAIL_MUTED);

        TripCellRenderer() {
            super(new GridLayout(2, 1, 0, 2));
            add(name);
            add(dates);
        }

        @Override
        public Component getListCellRendererComponent(
                JList<? extends Trip> list, Trip trip, int index, boolean selected, boolean hasFocus) {
            setBackground(selected ? SELECTED : FOREST);
            setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createMatteBorder(0, 2, 0, 0, hasFocus ? RAIL_MUTED : getBackground()),
                    BorderFactory.createEmptyBorder(8, 10, 8, 8)));
            name.setText(trip.getDestination());
            dates.setText(formatDates(trip));
            getAccessibleContext().setAccessibleName(name.getText() + ", " + dates.getText());
            return this;
        }
    }
}
