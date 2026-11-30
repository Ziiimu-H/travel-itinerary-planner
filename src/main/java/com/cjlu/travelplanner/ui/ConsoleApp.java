package com.cjlu.travelplanner.ui;

import com.cjlu.travelplanner.model.Activity;
import com.cjlu.travelplanner.model.ActivityType;
import com.cjlu.travelplanner.model.ItineraryDay;
import com.cjlu.travelplanner.model.Trip;
import com.cjlu.travelplanner.service.TripService;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Scanner;

public final class ConsoleApp {
    private final TripService service;
    private final Scanner scanner;
    private String selectedTripId;

    public ConsoleApp(TripService service, Scanner scanner) {
        this.service = service;
        this.scanner = scanner;
    }

    public void run() {
        System.out.println("Travel Itinerary Planner");
        boolean running = true;
        while (running) {
            try {
                printMenu();
                switch (readInt("Choose an option: ")) {
                    case 1 -> createTrip();
                    case 2 -> listTrips();
                    case 3 -> selectTrip();
                    case 4 -> addActivity();
                    case 5 -> viewSelectedTrip();
                    case 6 -> removeActivity();
                    case 7 -> save();
                    case 8 -> load();
                    case 9 -> deleteSelectedTrip();
                    case 0 -> running = false;
                    default -> System.out.println("Please choose a valid option.");
                }
            } catch (InputCancelledException e) {
                System.out.println("Input cancelled. Returned to the menu.");
            }
        }
        System.out.println("Goodbye.");
    }

    private void printMenu() {
        System.out.println(
                "\n1 Create trip  2 List trips  3 Select trip  4 Add activity"
                        + "  5 View selected trip  6 Remove activity  7 Save  8 Reload"
                        + "  9 Delete selected trip  0 Quit"
                        + "\nType q during any entry to return to this menu.");
    }

    private void createTrip() {
        try {
            Trip trip = service.createTrip(
                    readText("Destination: "),
                    readDate("Start date (YYYY-MM-DD): "),
                    readDate("End date (YYYY-MM-DD): "),
                    readMoney("Budget: "));
            selectedTripId = trip.getId();
            System.out.println("Trip created and selected.");
        } catch (IllegalArgumentException e) {
            System.out.println("Error: " + e.getMessage());
        } catch (IllegalStateException e) {
            System.out.println("Error: " + e.getMessage() + ". Please retry Save later.");
        }
    }

    private void listTrips() {
        if (service.listTrips().isEmpty()) {
            System.out.println("No trips yet.");
            return;
        }
        for (Trip trip : service.listTrips()) {
            System.out.printf(
                    "%s | %s | %s to %s | budget %s%n",
                    trip.getId(),
                    trip.getDestination(),
                    trip.getStartDate(),
                    trip.getEndDate(),
                    trip.getBudget());
        }
    }

    private void selectTrip() {
        listTrips();
        String id = readText("Trip ID: ");
        try {
            service.findTrip(id);
            selectedTripId = id;
            System.out.println("Trip selected.");
        } catch (IllegalArgumentException e) {
            System.out.println(e.getMessage());
        }
    }

    private void addActivity() {
        if (!requireTrip()) {
            return;
        }
        try {
            Activity activity = service.getActivityFactory().create(
                    readActivityType(),
                    readText("Title: "),
                    readTime("Start time (HH:MM): "),
                    readTime("End time (HH:MM): "),
                    readMoney("Cost: "),
                    readText("Details: "));
            TripService.AddActivityResult result = service.addActivity(
                    selectedTripId,
                    readDate("Date (YYYY-MM-DD): "),
                    activity);
            System.out.println(result.hasConflicts()
                    ? "Activity added, but it conflicts with an existing activity."
                    : "Activity added.");
        } catch (InputCancelledException e) {
            throw e;
        } catch (RuntimeException e) {
            System.out.println("Error: " + e.getMessage());
        }
    }

    private void viewSelectedTrip() {
        if (!requireTrip()) {
            return;
        }
        Trip trip = service.findTrip(selectedTripId);
        System.out.printf(
                "%s | Planned: %s | Remaining: %s%n",
                trip.getDestination(),
                trip.getPlannedCost(),
                trip.getRemainingBudget());
        if (trip.getRemainingBudget().signum() < 0) {
            System.out.println("Warning: this trip is over budget.");
        }
        for (ItineraryDay day : trip.getDays()) {
            System.out.println(day.getDate());
            int index = 0;
            for (Activity activity : day.getActivities()) {
                System.out.printf(
                        "  [%d] %s %s-%s %s %s%n",
                        index++,
                        activity.getType(),
                        activity.getStartTime(),
                        activity.getEndTime(),
                        activity.getTitle(),
                        activity.getCost());
            }
        }
    }

    private void removeActivity() {
        if (!requireTrip()) {
            return;
        }
        viewSelectedTrip();
        try {
            service.removeActivity(
                    selectedTripId,
                    readDate("Date (YYYY-MM-DD): "),
                    readInt("Activity number: "));
            System.out.println("Activity removed.");
        } catch (IllegalArgumentException e) {
            System.out.println("Error: " + e.getMessage());
        } catch (IllegalStateException e) {
            System.out.println("Error: " + e.getMessage() + ". Please retry Save later.");
        }
    }

    private void deleteSelectedTrip() {
        if (!requireTrip()) {
            return;
        }
        try {
            service.deleteTrip(selectedTripId);
            selectedTripId = null;
            System.out.println("Trip deleted.");
        } catch (IllegalStateException e) {
            System.out.println("Error: " + e.getMessage() + ". Please retry Save later.");
        }
    }

    private boolean requireTrip() {
        if (selectedTripId == null) {
            System.out.println("Create or select a trip first.");
            return false;
        }
        return true;
    }

    private void save() {
        try {
            service.save();
            System.out.println("Trips saved.");
        } catch (Exception e) {
            System.out.println("Could not save: " + e.getMessage());
        }
    }

    private void load() {
        try {
            service.load();
            selectedTripId = null;
            System.out.println("Trips loaded.");
        } catch (Exception e) {
            System.out.println("Could not load: " + e.getMessage());
        }
    }

    private String readText(String prompt) {
        while (true) {
            System.out.print(prompt);
            String value = scanner.nextLine().trim();
            if (value.equalsIgnoreCase("q")) {
                throw new InputCancelledException();
            }
            if (!value.isEmpty()) {
                return value;
            }
            System.out.println("A value is required.");
        }
    }

    private int readInt(String prompt) {
        while (true) {
            try {
                return Integer.parseInt(readText(prompt));
            } catch (NumberFormatException e) {
                System.out.println("Enter a whole number.");
            }
        }
    }

    private LocalDate readDate(String prompt) {
        while (true) {
            try {
                return LocalDate.parse(readText(prompt));
            } catch (InputCancelledException e) {
                throw e;
            } catch (Exception e) {
                System.out.println("Use YYYY-MM-DD.");
            }
        }
    }

    private LocalTime readTime(String prompt) {
        while (true) {
            try {
                return LocalTime.parse(readText(prompt));
            } catch (InputCancelledException e) {
                throw e;
            } catch (Exception e) {
                System.out.println("Use HH:MM.");
            }
        }
    }

    private BigDecimal readMoney(String prompt) {
        while (true) {
            try {
                BigDecimal value = new BigDecimal(readText(prompt));
                if (value.signum() >= 0) {
                    return value;
                }
                throw new NumberFormatException();
            } catch (InputCancelledException e) {
                throw e;
            } catch (Exception e) {
                System.out.println("Enter a non-negative amount.");
            }
        }
    }

    private ActivityType readActivityType() {
        while (true) {
            int choice = readInt("Type: 0 Sightseeing, 1 Transport, 2 Accommodation: ");
            if (choice >= 0 && choice < ActivityType.values().length) {
                return ActivityType.values()[choice];
            }
            System.out.println("Choose 0, 1, or 2.");
        }
    }

    private static final class InputCancelledException extends RuntimeException {
    }
}
