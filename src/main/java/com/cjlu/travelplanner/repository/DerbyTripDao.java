package com.cjlu.travelplanner.repository;

import com.cjlu.travelplanner.model.Trip;

import java.io.IOException;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public final class DerbyTripDao implements TripDao {
    private static final String TABLE_ALREADY_EXISTS = "X0Y32";
    private static final String CREATE_TRIPS = """
            CREATE TABLE trips (
                trip_id VARCHAR(36) NOT NULL PRIMARY KEY,
                destination VARCHAR(200) NOT NULL,
                start_date DATE NOT NULL,
                end_date DATE NOT NULL,
                budget DECIMAL(19, 2) NOT NULL CHECK (budget >= 0),
                CONSTRAINT valid_trip_dates CHECK (end_date >= start_date)
            )
            """;
    private final String url;

    public DerbyTripDao(Path database) throws IOException {
        Path databasePath = database.toAbsolutePath().normalize();
        Files.createDirectories(databasePath.getParent());
        url = "jdbc:derby:" + databasePath;
        initialize();
    }

    @Override
    public List<Trip> findAll() throws IOException {
        String sql = """
                SELECT trip_id, destination, start_date, end_date, budget
                FROM trips
                ORDER BY start_date, destination, trip_id
                """;
        try (Connection connection = DriverManager.getConnection(url);
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet rows = statement.executeQuery()) {
            List<Trip> trips = new ArrayList<>();
            while (rows.next()) {
                trips.add(Trip.restore(
                        rows.getString("trip_id"),
                        rows.getString("destination"),
                        LocalDate.parse(rows.getString("start_date")),
                        LocalDate.parse(rows.getString("end_date")),
                        rows.getBigDecimal("budget")));
            }
            return trips;
        } catch (SQLException e) {
            throw new IOException("Could not read trips from Derby", e);
        }
    }

    @Override
    public void insert(Trip trip) throws IOException {
        String sql = """
                INSERT INTO trips (trip_id, destination, start_date, end_date, budget)
                VALUES (?, ?, CAST(? AS DATE), CAST(? AS DATE), ?)
                """;
        try (Connection connection = DriverManager.getConnection(url);
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, trip.getId());
            statement.setString(2, trip.getDestination());
            // ISO text avoids converting a calendar date through the legacy JDBC date API.
            statement.setString(3, trip.getStartDate().toString());
            statement.setString(4, trip.getEndDate().toString());
            statement.setBigDecimal(5, trip.getBudget().setScale(2, RoundingMode.UNNECESSARY));
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new IOException("Could not save the trip to Derby", e);
        }
    }

    private void initialize() throws IOException {
        try (Connection connection = DriverManager.getConnection(url + ";create=true");
             Statement statement = connection.createStatement()) {
            try {
                statement.executeUpdate(CREATE_TRIPS);
            } catch (SQLException e) {
                if (!TABLE_ALREADY_EXISTS.equals(e.getSQLState())) {
                    throw e;
                }
            }
        } catch (SQLException e) {
            throw new IOException("Could not initialize the Derby database", e);
        }
    }
}
