package com.cjlu.travelplanner;

import com.cjlu.travelplanner.model.Trip;
import com.cjlu.travelplanner.repository.DerbyTripDao;
import com.cjlu.travelplanner.repository.FileTripRepository;
import com.cjlu.travelplanner.service.ActivityFactory;
import com.cjlu.travelplanner.service.TripCatalogService;
import com.cjlu.travelplanner.service.TripService;
import com.cjlu.travelplanner.ui.ConsoleApp;
import com.cjlu.travelplanner.ui.TripPlannerFrame;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Scanner;

public final class App {
    private App() {
    }

    public static void main(String[] args) {
        if (args.length == 1 && "--console".equals(args[0])) {
            runConsole();
            return;
        }

        try {
            TripCatalogService service = new TripCatalogService(
                    new DerbyTripDao(Path.of("data", "itinerary-db")));
            List<Trip> trips = service.listTrips();
            SwingUtilities.invokeLater(() -> new TripPlannerFrame(service, trips).setVisible(true));
        } catch (IOException e) {
            e.printStackTrace(System.err);
            SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(
                    null,
                    "Your trips could not be opened. Close any other copy of the planner and try again.",
                    "Travel Itinerary Planner",
                    JOptionPane.ERROR_MESSAGE));
        }
    }

    private static void runConsole() {
        TripService service = new TripService(
                new FileTripRepository(Path.of("data", "trips.dat")),
                new ActivityFactory());

        try {
            service.load();
            System.out.println("Saved trips loaded.");
        } catch (Exception e) {
            System.out.println("No saved trips could be loaded. Starting with an empty planner.");
        }

        new ConsoleApp(service, new Scanner(System.in)).run();
    }
}
