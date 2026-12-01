package com.cjlu.travelplanner.ui;

import com.cjlu.travelplanner.model.Trip;
import com.cjlu.travelplanner.service.TripCatalogService;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.SwingWorker;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

final class TripSearchDialog extends JDialog {
    private final TripCatalogService service;
    private final Consumer<Trip> onOpen;
    private final JComboBox<String> mode = new JComboBox<>(new String[]{"Destination", "Trip date"});
    private final JTextField query = SaveDialog.field("tripSearch");
    private final JLabel queryLabel = new JLabel();
    private final JButton search = new JButton("Search");
    private final JLabel feedback = new JLabel(" ");
    private final DefaultListModel<Trip> matches = new DefaultListModel<>();
    private final JList<Trip> results = new JList<>(matches);
    private final JButton open = new JButton("Open trip");

    TripSearchDialog(JFrame owner, TripCatalogService service, Consumer<Trip> onOpen) {
        super(owner, "Find trips", true);
        this.service = service;
        this.onOpen = onOpen;
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);

        JPanel content = new JPanel(new BorderLayout(0, 12));
        content.setBorder(BorderFactory.createEmptyBorder(16, 18, 14, 18));
        JPanel filters = new JPanel(new GridBagLayout());
        JLabel modeLabel = new JLabel("Search by");
        modeLabel.setLabelFor(mode);
        queryLabel.setLabelFor(query);
        GridBagConstraints position = new GridBagConstraints();
        position.insets = new Insets(0, 0, 0, 8);
        position.anchor = GridBagConstraints.LINE_START;
        filters.add(modeLabel, position);
        filters.add(mode, position);
        filters.add(queryLabel, position);
        position.fill = GridBagConstraints.HORIZONTAL;
        position.weightx = 1;
        filters.add(query, position);
        position.fill = GridBagConstraints.NONE;
        position.weightx = 0;
        position.insets = new Insets(0, 0, 0, 0);
        filters.add(search, position);
        content.add(filters, BorderLayout.NORTH);

        results.setVisibleRowCount(7);
        results.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        results.getAccessibleContext().setAccessibleName("Matching trips");
        results.setCellRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                          boolean selected, boolean focused) {
                putClientProperty("html.disable", Boolean.TRUE);
                Object label = value instanceof Trip trip
                        ? trip.getDestination() + "   ·   " + TripPlannerFrame.formatDates(trip)
                        : value;
                return super.getListCellRendererComponent(list, label, index, selected, focused);
            }
        });
        content.add(new JScrollPane(results), BorderLayout.CENTER);

        JButton close = new JButton("Close");
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.TRAILING, 8, 0));
        actions.add(close);
        actions.add(open);
        JPanel footer = new JPanel(new BorderLayout(0, 8));
        footer.add(feedback, BorderLayout.NORTH);
        footer.add(actions, BorderLayout.SOUTH);
        content.add(footer, BorderLayout.SOUTH);

        search.addActionListener(event -> search());
        open.addActionListener(event -> openSelectedTrip());
        close.addActionListener(event -> dispose());
        results.addListSelectionListener(event -> open.setEnabled(results.getSelectedIndex() >= 0));
        results.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                int row = results.locationToIndex(event.getPoint());
                if (event.getClickCount() == 2 && row >= 0
                        && results.getCellBounds(row, row).contains(event.getPoint())) {
                    openSelectedTrip();
                }
            }
        });
        results.getInputMap(JComponent.WHEN_FOCUSED).put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "openTrip");
        results.getActionMap().put("openTrip", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                openSelectedTrip();
            }
        });
        getRootPane().setDefaultButton(search);
        getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
                .put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "closeSearch");
        getRootPane().getActionMap().put("closeSearch", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                dispose();
            }
        });
        mode.addActionListener(event -> resetSearch());
        resetSearch();
        setContentPane(content);
        pack();
        setMinimumSize(getSize());
        setLocationRelativeTo(owner);
        query.requestFocusInWindow();
    }

    private void resetSearch() {
        queryLabel.setText(mode.getSelectedIndex() == 0 ? "Contains" : "YYYY-MM-DD");
        query.setText("");
        matches.clear();
        open.setEnabled(false);
        feedback.setText(" ");
    }

    private void search() {
        Callable<List<Trip>> lookup;
        try {
            if (mode.getSelectedIndex() == 0) {
                String keyword = query.getText();
                lookup = () -> service.searchByDestination(keyword);
            } else {
                LocalDate date = SaveDialog.readDate(query, "Trip date");
                lookup = () -> service.findTripsOn(date);
            }
        } catch (IllegalArgumentException invalid) {
            matches.clear();
            feedback.setText(invalid.getMessage());
            return;
        }

        matches.clear();
        feedback.setText("Searching…");
        setSearching(true);
        new SwingWorker<List<Trip>, Void>() {
            @Override
            protected List<Trip> doInBackground() throws Exception {
                return lookup.call();
            }

            @Override
            protected void done() {
                if (!isDisplayable()) {
                    return;
                }
                try {
                    List<Trip> found = get();
                    matches.addAll(found);
                    feedback.setText(found.isEmpty() ? "No matching trips." : "Select a trip to open it.");
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    feedback.setText("Could not finish searching.");
                } catch (ExecutionException e) {
                    if (e.getCause() instanceof IllegalArgumentException invalid) {
                        feedback.setText(invalid.getMessage());
                    } else {
                        e.getCause().printStackTrace(System.err);
                        feedback.setText("Could not search your saved trips. Try again.");
                    }
                } finally {
                    setSearching(false);
                }
            }
        }.execute();
    }

    private void setSearching(boolean searching) {
        mode.setEnabled(!searching);
        query.setEnabled(!searching);
        search.setEnabled(!searching);
    }

    private void openSelectedTrip() {
        Trip selected = results.getSelectedValue();
        if (selected != null) {
            dispose();
            onOpen.accept(selected);
        }
    }
}
