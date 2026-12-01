package com.cjlu.travelplanner.repository;

import com.cjlu.travelplanner.model.Activity;
import com.cjlu.travelplanner.model.ActivityType;
import com.cjlu.travelplanner.model.Trip;
import com.cjlu.travelplanner.service.ActivityFactory;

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
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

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
    private static final String CREATE_ACTIVITIES = """
            CREATE TABLE trip_activities (
                activity_id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                trip_id VARCHAR(36) NOT NULL REFERENCES trips (trip_id),
                activity_date DATE NOT NULL,
                activity_type VARCHAR(20) NOT NULL,
                title VARCHAR(200) NOT NULL,
                start_time VARCHAR(18) NOT NULL,
                end_time VARCHAR(18) NOT NULL,
                cost DECIMAL(19, 2) NOT NULL CHECK (cost >= 0),
                details CLOB NOT NULL
            )
            """;
    private final String url;
    private final ActivityFactory activityFactory = new ActivityFactory();

    public DerbyTripDao(Path database) throws IOException {
        Path databasePath = database.toAbsolutePath().normalize();
        Files.createDirectories(databasePath.getParent());
        url = "jdbc:derby:" + databasePath;
        initialize();
    }

    @Override
    public List<Trip> findAll() throws IOException {
        String sql = """
                SELECT t.trip_id, t.destination, t.start_date, t.end_date, t.budget,
                       a.activity_id, a.activity_date, a.activity_type, a.title, a.start_time, a.end_time,
                       a.cost, a.details
                FROM trips t
                LEFT JOIN trip_activities a ON t.trip_id = a.trip_id
                ORDER BY t.start_date, t.destination, t.trip_id, a.activity_date, a.start_time, a.activity_id
                """;
        try (Connection connection = DriverManager.getConnection(url);
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet rows = statement.executeQuery()) {
            List<Trip> trips = new ArrayList<>();
            Trip trip = null;
            while (rows.next()) {
                String id = rows.getString("trip_id");
                if (trip == null || !id.equals(trip.getId())) {
                    trip = readTrip(rows);
                    trips.add(trip);
                }
                String activityType = rows.getString("activity_type");
                if (activityType != null) {
                    Activity activity = activityFactory.restore(
                            rows.getLong("activity_id"),
                            ActivityType.valueOf(activityType),
                            rows.getString("title"),
                            LocalTime.parse(rows.getString("start_time")),
                            LocalTime.parse(rows.getString("end_time")),
                            rows.getBigDecimal("cost"),
                            rows.getString("details"));
                    trip.addActivity(LocalDate.parse(rows.getString("activity_date")), activity);
                }
            }
            return trips;
        } catch (SQLException e) {
            throw new IOException("Could not read trips from Derby", e);
        }
    }

    private static Trip readTrip(ResultSet row) throws SQLException {
        return Trip.restore(
                row.getString("trip_id"),
                row.getString("destination"),
                LocalDate.parse(row.getString("start_date")),
                LocalDate.parse(row.getString("end_date")),
                row.getBigDecimal("budget"));
    }

    @Override
    public Optional<Trip> insertOrFindDateConflict(Trip trip) throws IOException {
        try (Connection connection = DriverManager.getConnection(url)) {
            connection.setAutoCommit(false);
            try {
                // Keep the date check and insert atomic across all connections.
                lockTrips(connection);
                Optional<Trip> conflict = findDateConflict(connection, trip);
                if (conflict.isEmpty()) {
                    insertTrip(connection, trip);
                }
                connection.commit();
                return conflict;
            } catch (SQLException | RuntimeException e) {
                rollback(connection, e);
                throw e;
            }
        } catch (SQLException e) {
            throw new IOException("Could not save the trip to Derby", e);
        }
    }

    private static Optional<Trip> findDateConflict(Connection connection, Trip trip) throws SQLException {
        String sql = """
                SELECT trip_id, destination, start_date, end_date, budget
                FROM trips
                WHERE start_date <= CAST(? AS DATE) AND end_date >= CAST(? AS DATE)
                ORDER BY start_date, end_date, trip_id
                FETCH FIRST ROW ONLY
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, trip.getEndDate().toString());
            statement.setString(2, trip.getStartDate().toString());
            try (ResultSet rows = statement.executeQuery()) {
                return rows.next() ? Optional.of(readTrip(rows)) : Optional.empty();
            }
        }
    }

    private static void insertTrip(Connection connection, Trip trip) throws SQLException {
        String sql = """
                INSERT INTO trips (trip_id, destination, start_date, end_date, budget)
                VALUES (?, ?, CAST(? AS DATE), CAST(? AS DATE), ?)
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, trip.getId());
            statement.setString(2, trip.getDestination());
            // ISO text avoids converting a calendar date through the legacy JDBC date API.
            statement.setString(3, trip.getStartDate().toString());
            statement.setString(4, trip.getEndDate().toString());
            statement.setBigDecimal(5, trip.getBudget().setScale(2, RoundingMode.UNNECESSARY));
            statement.executeUpdate();
        }
    }

    @Override
    public void deleteTrip(String tripId) throws IOException {
        try (Connection connection = DriverManager.getConnection(url)) {
            connection.setAutoCommit(false);
            try {
                lockTrips(connection);
                try (PreparedStatement activities = connection.prepareStatement(
                             "DELETE FROM trip_activities WHERE trip_id = ?");
                     PreparedStatement trip = connection.prepareStatement(
                             "DELETE FROM trips WHERE trip_id = ?")) {
                    activities.setString(1, tripId);
                    activities.executeUpdate();
                    trip.setString(1, tripId);
                    trip.executeUpdate();
                }
                connection.commit();
            } catch (SQLException | RuntimeException e) {
                rollback(connection, e);
                throw e;
            }
        } catch (SQLException e) {
            throw new IOException("Could not delete the trip from Derby", e);
        }
    }

    @Override
    public long insertActivity(String tripId, LocalDate date, Activity activity) throws IOException {
        String sql = """
                INSERT INTO trip_activities
                    (trip_id, activity_date, activity_type, title, start_time, end_time, cost, details)
                VALUES (?, CAST(? AS DATE), ?, ?, ?, ?, ?, ?)
                """;
        try (Connection connection = DriverManager.getConnection(url);
             PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, tripId);
            statement.setString(2, date.toString());
            statement.setString(3, activity.getType().name());
            statement.setString(4, activity.getTitle());
            // ISO text preserves fractional seconds and sorts in chronological order.
            statement.setString(5, activity.getStartTime().toString());
            statement.setString(6, activity.getEndTime().toString());
            statement.setBigDecimal(7, activity.getCost().setScale(2, RoundingMode.UNNECESSARY));
            statement.setString(8, activity.getDetails());

            connection.setAutoCommit(false);
            try {
                statement.executeUpdate();
                long id;
                try (ResultSet keys = statement.getGeneratedKeys()) {
                    if (!keys.next()) {
                        throw new SQLException("Derby did not return the activity ID");
                    }
                    id = keys.getLong(1);
                }
                connection.commit();
                return id;
            } catch (SQLException e) {
                rollback(connection, e);
                throw e;
            }
        } catch (SQLException e) {
            throw new IOException("Could not save the activity to Derby", e);
        }
    }

    @Override
    public void deleteActivity(String tripId, long activityId) throws IOException {
        String sql = "DELETE FROM trip_activities WHERE trip_id = ? AND activity_id = ?";
        try (Connection connection = DriverManager.getConnection(url);
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, tripId);
            statement.setLong(2, activityId);
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new IOException("Could not delete the activity from Derby", e);
        }
    }

    private static void lockTrips(Connection connection) throws SQLException {
        try (Statement lock = connection.createStatement()) {
            lock.executeUpdate("LOCK TABLE trips IN EXCLUSIVE MODE");
        }
    }

    private static void rollback(Connection connection, Exception cause) {
        try {
            connection.rollback();
        } catch (SQLException rollbackFailure) {
            cause.addSuppressed(rollbackFailure);
        }
    }

    private void initialize() throws IOException {
        try (Connection connection = DriverManager.getConnection(url + ";create=true");
             Statement statement = connection.createStatement()) {
            createTable(statement, CREATE_TRIPS);
            createTable(statement, CREATE_ACTIVITIES);
        } catch (SQLException e) {
            throw new IOException("Could not initialize the Derby database", e);
        }
    }

    private static void createTable(Statement statement, String sql) throws SQLException {
        try {
            statement.executeUpdate(sql);
        } catch (SQLException e) {
            if (!TABLE_ALREADY_EXISTS.equals(e.getSQLState())) {
                throw e;
            }
        }
    }
}
