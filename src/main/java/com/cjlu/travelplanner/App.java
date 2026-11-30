package com.cjlu.travelplanner;

import com.cjlu.travelplanner.repository.FileTripRepository;
import com.cjlu.travelplanner.service.ActivityFactory;
import com.cjlu.travelplanner.service.TripService;
import com.cjlu.travelplanner.ui.ConsoleApp;

import java.nio.file.Path;
import java.util.Scanner;

public final class App {
    private App() {
    }

    public static void main(String[] args) {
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
