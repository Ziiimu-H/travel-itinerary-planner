package com.cjlu.travelplanner.ui;

import com.cjlu.travelplanner.model.Trip;
import com.cjlu.travelplanner.service.TripCatalogService;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.SwingWorker;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

final class NewTripDialog extends JDialog {
    private final TripCatalogService service;
    private final Consumer<Trip> onCreated;
    private final JTextField destination = field("destination");
    private final JTextField startDate = field("startDate");
    private final JTextField endDate = field("endDate");
    private final JTextField budget = field("budget");
    private final JTextArea error = new JTextArea(2, 36);
    private final JButton create = new JButton("Create trip");
    private final JButton cancel = new JButton("Cancel");

    NewTripDialog(JFrame owner, TripCatalogService service, Consumer<Trip> onCreated) {
        super(owner, "New trip", true);
        this.service = service;
        this.onCreated = onCreated;
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);

        JPanel content = new JPanel(new BorderLayout(0, 16));
        content.setBorder(BorderFactory.createEmptyBorder(22, 24, 18, 24));
        JPanel fields = new JPanel(new GridLayout(0, 2, 12, 12));
        addField(fields, "Destination", destination);
        addField(fields, "Start date (YYYY-MM-DD)", startDate);
        addField(fields, "End date (YYYY-MM-DD)", endDate);
        addField(fields, "Budget", budget);
        content.add(fields, BorderLayout.NORTH);

        error.setName("formError");
        error.getAccessibleContext().setAccessibleName("Form feedback");
        error.setEditable(false);
        error.setOpaque(false);
        error.setFocusable(false);
        error.setFont(new JLabel().getFont());
        error.setLineWrap(true);
        error.setWrapStyleWord(true);
        error.setForeground(new Color(0x9D2921));
        content.add(error, BorderLayout.CENTER);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.add(cancel);
        actions.add(create);
        content.add(actions, BorderLayout.SOUTH);

        cancel.addActionListener(event -> dispose());
        create.addActionListener(event -> submit());
        getRootPane().setDefaultButton(create);
        getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
                .put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "cancel");
        getRootPane().getActionMap().put("cancel", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                if (cancel.isEnabled()) {
                    dispose();
                }
            }
        });

        setContentPane(content);
        pack();
        setMinimumSize(getSize());
        setLocationRelativeTo(owner);
    }

    private void submit() {
        String place = destination.getText();
        LocalDate start;
        LocalDate end;
        BigDecimal amount;
        try {
            start = readDate(startDate, "Start date");
            end = readDate(endDate, "End date");
            amount = new BigDecimal(budget.getText().strip());
        } catch (NumberFormatException e) {
            budget.requestFocusInWindow();
            error.setText("Enter a numeric budget, such as 1250.50.");
            return;
        } catch (IllegalArgumentException e) {
            error.setText(e.getMessage());
            return;
        }

        error.setText("");
        setSaving(true);
        new SwingWorker<Trip, Void>() {
            @Override
            protected Trip doInBackground() throws Exception {
                return service.createTrip(place, start, end, amount);
            }

            @Override
            protected void done() {
                try {
                    Trip trip = get();
                    dispose();
                    onCreated.accept(trip);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    error.setText("Could not finish saving the trip.");
                } catch (ExecutionException e) {
                    if (e.getCause() instanceof IllegalArgumentException invalid) {
                        error.setText(invalid.getMessage());
                    } else {
                        e.getCause().printStackTrace(System.err);
                        error.setText("The trip could not be saved. Your entries are still here.");
                    }
                } finally {
                    setSaving(false);
                }
            }
        }.execute();
    }

    private void setSaving(boolean saving) {
        destination.setEditable(!saving);
        startDate.setEditable(!saving);
        endDate.setEditable(!saving);
        budget.setEditable(!saving);
        create.setEnabled(!saving);
        create.setText(saving ? "Saving…" : "Create trip");
        cancel.setEnabled(!saving);
        setDefaultCloseOperation(saving ? DO_NOTHING_ON_CLOSE : DISPOSE_ON_CLOSE);
    }

    private static LocalDate readDate(JTextField field, String label) {
        try {
            return LocalDate.parse(field.getText().strip());
        } catch (DateTimeParseException e) {
            field.requestFocusInWindow();
            throw new IllegalArgumentException(label + " must use YYYY-MM-DD.", e);
        }
    }

    private static JTextField field(String name) {
        JTextField field = new JTextField(20);
        field.setName(name);
        return field;
    }

    private static void addField(JPanel form, String text, JTextField field) {
        JLabel label = new JLabel(text);
        label.setLabelFor(field);
        form.add(label);
        form.add(field);
    }
}
