package com.cjlu.travelplanner.ui;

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
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

abstract class SaveDialog<T> extends JDialog {
    private final JPanel fields = new JPanel(new GridLayout(0, 2, 12, 12));
    private final List<JComponent> inputs = new ArrayList<>();
    private final JTextArea feedback = new JTextArea(2, 36);
    private final JButton save;
    private final JButton cancel = new JButton("Cancel");
    private final String actionLabel;
    private final Consumer<T> onSaved;

    SaveDialog(JFrame owner, String title, String actionLabel, Consumer<T> onSaved) {
        super(owner, title, true);
        this.actionLabel = actionLabel;
        this.onSaved = onSaved;
        save = new JButton(actionLabel);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);

        JPanel content = new JPanel(new BorderLayout(0, 16));
        content.setBorder(BorderFactory.createEmptyBorder(22, 24, 18, 24));
        content.add(fields, BorderLayout.NORTH);

        feedback.setName("formError");
        feedback.getAccessibleContext().setAccessibleName("Form feedback");
        feedback.setEditable(false);
        feedback.setOpaque(false);
        feedback.setFocusable(false);
        feedback.setFont(new JLabel().getFont());
        feedback.setLineWrap(true);
        feedback.setWrapStyleWord(true);
        feedback.setForeground(new Color(0x9D2921));
        content.add(feedback, BorderLayout.CENTER);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.add(cancel);
        actions.add(save);
        content.add(actions, BorderLayout.SOUTH);

        cancel.addActionListener(event -> dispose());
        save.addActionListener(event -> submit());
        getRootPane().setDefaultButton(save);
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
    }

    final void defaultToCancel() {
        getRootPane().setDefaultButton(cancel);
    }

    final void finishLayout() {
        pack();
        setMinimumSize(getSize());
        setLocationRelativeTo(getOwner());
    }

    // Capture and parse the form on the event thread before doing the save in the background.
    abstract Callable<T> prepareSave();

    private void submit() {
        Callable<T> operation;
        try {
            operation = prepareSave();
        } catch (IllegalArgumentException e) {
            feedback.setText(e.getMessage());
            return;
        }

        feedback.setText("");
        setSaving(true);
        new SwingWorker<T, Void>() {
            @Override
            protected T doInBackground() throws Exception {
                return operation.call();
            }

            @Override
            protected void done() {
                T result;
                try {
                    result = get();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    feedback.setText("Could not finish saving.");
                    return;
                } catch (ExecutionException e) {
                    if (e.getCause() instanceof IllegalArgumentException invalid) {
                        feedback.setText(invalid.getMessage());
                    } else {
                        e.getCause().printStackTrace(System.err);
                        feedback.setText("Could not save your changes. Your entries are still here.");
                    }
                    return;
                } finally {
                    setSaving(false);
                }
                dispose();
                onSaved.accept(result);
            }
        }.execute();
    }

    private void setSaving(boolean saving) {
        for (JComponent input : inputs) {
            input.setEnabled(!saving);
        }
        save.setEnabled(!saving);
        save.setText(saving ? "Saving…" : actionLabel);
        cancel.setEnabled(!saving);
        setDefaultCloseOperation(saving ? DO_NOTHING_ON_CLOSE : DISPOSE_ON_CLOSE);
    }

    static LocalDate readDate(JTextField field, String label) {
        try {
            return LocalDate.parse(field.getText().strip());
        } catch (DateTimeParseException e) {
            field.requestFocusInWindow();
            throw new IllegalArgumentException(label + " must use YYYY-MM-DD.", e);
        }
    }

    static BigDecimal readAmount(JTextField field, String label) {
        try {
            return new BigDecimal(field.getText().strip());
        } catch (NumberFormatException e) {
            field.requestFocusInWindow();
            throw new IllegalArgumentException(label + " must be a number, such as 1250.50.", e);
        }
    }

    static JTextField field(String name) {
        JTextField field = new JTextField(20);
        field.setName(name);
        return field;
    }

    final void addField(String text, JComponent field) {
        addField(text, field, field);
    }

    final void addField(String text, JComponent field, JComponent input) {
        JLabel label = new JLabel(text);
        label.setLabelFor(input);
        inputs.add(input);
        fields.add(label);
        fields.add(field);
    }
}
