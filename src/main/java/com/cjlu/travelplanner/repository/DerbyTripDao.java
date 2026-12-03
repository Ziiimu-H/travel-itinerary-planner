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
    private static final String TRIP_ROWS = """
            SELECT t.trip_id, t.destination, t.start_date, t.end_date, t.budget,
                   a.activity_id, a.activity_date, a.activity_type, a.title, a.start_time, a.end_time,
                   a.cost, a.details
            FROM trips t
            LEFT JOIN trip_activities a ON t.trip_id = a.trip_id
            """;
    private static final String TRIP_ORDER = """
            ORDER BY t.start_date, t.destination, t.trip_id, a.activity_date, a.start_time, a.activity_id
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
        return readTrips("", List.of());
    }

    @Override
    public List<Trip> searchByDestination(String keyword) throws IOException {
        return readTrips("WHERE LOCATE(LOWER(CAST(? AS VARCHAR(200))), LOWER(t.destination)) > 0",
                List.of(keyword));
    }

    @Override
    public List<Trip> findTripsOn(LocalDate date) throws IOException {
        return readTrips("WHERE CAST(? AS DATE) BETWEEN t.start_date AND t.end_date", List.of(date.toString()));
    }

    private List<Trip> readTrips(String filter, List<String> parameters) throws IOException {
        try (Connection connection = DriverManager.getConnection(url)) {
            return readTrips(connection, filter, parameters);
        } catch (SQLException e) {
            throw new IOException("Could not read trips from Derby", e);
        }
    }

    private List<Trip> readTrips(Connection connection, String filter, List<String> parameters) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(TRIP_ROWS + filter + "\n" + TRIP_ORDER)) {
            for (int i = 0; i < parameters.size(); i++) {
                statement.setString(i + 1, parameters.get(i));
            }
            try (ResultSet rows = statement.executeQuery()) {
                return readTripRows(rows);
            }
        }
    }

    private List<Trip> readTripRows(ResultSet rows) throws SQLException {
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
                        legacyText(rows.getString("title"), "[Missing title]"),
                        LocalTime.parse(rows.getString("start_time")),
                        LocalTime.parse(rows.getString("end_time")),
                        rows.getBigDecimal("cost"),
                        legacyText(rows.getString("details"), "[Missing details]"));
                trip.addActivity(LocalDate.parse(rows.getString("activity_date")), activity);
            }
        }
        return trips;
    }

    private static Trip readTrip(ResultSet row) throws SQLException {
        return Trip.restore(
                row.getString("trip_id"),
                legacyText(row.getString("destination"), "[Missing destination]"),
                LocalDate.parse(row.getString("start_date")),
                LocalDate.parse(row.getString("end_date")),
                row.getBigDecimal("budget"));
    }

    private static String legacyText(String stored, String placeholder) {
        // Older versions could save whitespace-only text. Keep these rows editable without rewriting them on read.
        return stored.isBlank() ? placeholder : stored;
    }

    @Override
    public Optional<Trip> insertOrFindDateConflict(Trip trip) throws IOException {
        return inTripTransaction("Could not save the trip to Derby", connection -> {
            Optional<Trip> conflict = findDateConflict(connection, trip, false);
            if (conflict.isEmpty()) {
                String sql = """
                        INSERT INTO trips (destination, start_date, end_date, budget, trip_id)
                        VALUES (?, CAST(? AS DATE), CAST(? AS DATE), ?, ?)
                        """;
                try (PreparedStatement statement = connection.prepareStatement(sql)) {
                    bindTripFields(statement, trip);
                    statement.executeUpdate();
                }
            }
            return conflict;
        });
    }

    @Override
    public Trip updateTrip(Trip trip) throws IOException {
        return inTripTransaction("Could not update the trip in Derby", connection -> {
            Optional<Trip> conflict = findDateConflict(connection, trip, true);
            if (conflict.isPresent()) {
                Trip existing = conflict.get();
                throw new IllegalArgumentException("These dates overlap with an existing trip from "
                        + existing.getStartDate() + " to " + existing.getEndDate() + ".");
            }
            rejectActivitiesOutsideTrip(connection, trip);

            String sql = """
                    UPDATE trips SET destination = ?, start_date = CAST(? AS DATE),
                                     end_date = CAST(? AS DATE), budget = ?
                    WHERE trip_id = ?
                    """;
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                bindTripFields(statement, trip);
                if (statement.executeUpdate() == 0) {
                    throw new IllegalArgumentException("This trip no longer exists.");
                }
            }
            return readTrips(connection, "WHERE t.trip_id = ?", List.of(trip.getId())).get(0);
        });
    }

    private static Optional<Trip> findDateConflict(Connection connection, Trip trip, boolean editing)
            throws SQLException {
        String sql = """
                SELECT trip_id, destination, start_date, end_date, budget
                FROM trips
                WHERE start_date <= CAST(? AS DATE) AND end_date >= CAST(? AS DATE)
                  AND (? = 0 OR trip_id <> ?)
                ORDER BY start_date, end_date, trip_id
                FETCH FIRST ROW ONLY
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, trip.getEndDate().toString());
            statement.setString(2, trip.getStartDate().toString());
            statement.setInt(3, editing ? 1 : 0);
            statement.setString(4, trip.getId());
            try (ResultSet rows = statement.executeQuery()) {
                return rows.next() ? Optional.of(readTrip(rows)) : Optional.empty();
            }
        }
    }

    private static void rejectActivitiesOutsideTrip(Connection connection, Trip trip) throws SQLException {
        String sql = """
                SELECT activity_date
                FROM trip_activities
                WHERE trip_id = ? AND activity_date NOT BETWEEN CAST(? AS DATE) AND CAST(? AS DATE)
                ORDER BY activity_date
                FETCH FIRST ROW ONLY
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, trip.getId());
            statement.setString(2, trip.getStartDate().toString());
            statement.setString(3, trip.getEndDate().toString());
            try (ResultSet rows = statement.executeQuery()) {
                if (rows.next()) {
                    throw new IllegalArgumentException("An activity on " + rows.getString("activity_date")
                            + " would fall outside these dates. Move or delete that activity first.");
                }
            }
        }
    }

    private static void bindTripFields(PreparedStatement statement, Trip trip) throws SQLException {
        statement.setString(1, trip.getDestination());
        // ISO text avoids converting a calendar date through the legacy JDBC date API.
        statement.setString(2, trip.getStartDate().toString());
        statement.setString(3, trip.getEndDate().toString());
        statement.setBigDecimal(4, trip.getBudget().setScale(2, RoundingMode.UNNECESSARY));
        statement.setString(5, trip.getId());
    }

    @Override
    public void deleteTrip(String tripId) throws IOException {
        inTripTransaction("Could not delete the trip from Derby", connection -> {
            try (PreparedStatement activities = connection.prepareStatement(
                         "DELETE FROM trip_activities WHERE trip_id = ?");
                 PreparedStatement trip = connection.prepareStatement("DELETE FROM trips WHERE trip_id = ?")) {
                activities.setString(1, tripId);
                activities.executeUpdate();
                trip.setString(1, tripId);
                trip.executeUpdate();
            }
            return null;
        });
    }

    @Override
    public long insertActivity(String tripId, LocalDate date, Activity activity) throws IOException {
        String sql = """
                INSERT INTO trip_activities
                    (activity_date, activity_type, title, start_time, end_time, cost, details, trip_id)
                VALUES (CAST(? AS DATE), ?, ?, ?, ?, ?, ?, ?)
                """;
        return inTripTransaction("Could not save the activity to Derby", connection -> {
            requireTripDate(connection, tripId, date);
            rejectActivityOverlap(connection, tripId, date, activity, 0);
            try (PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                bindActivityFields(statement, date, activity, tripId);
                statement.executeUpdate();
                try (ResultSet keys = statement.getGeneratedKeys()) {
                    if (!keys.next()) {
                        throw new SQLException("Derby did not return the activity ID");
                    }
                    return keys.getLong(1);
                }
            }
        });
    }

    @Override
    public void updateActivity(String tripId, long activityId, LocalDate date, Activity activity) throws IOException {
        String sql = """
                UPDATE trip_activities SET activity_date = CAST(? AS DATE), activity_type = ?, title = ?,
                                           start_time = ?, end_time = ?, cost = ?, details = ?
                WHERE trip_id = ? AND activity_id = ?
                """;
        inTripTransaction("Could not update the activity in Derby", connection -> {
            requireTripDate(connection, tripId, date);
            rejectActivityOverlap(connection, tripId, date, activity, activityId);
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                bindActivityFields(statement, date, activity, tripId);
                statement.setLong(9, activityId);
                if (statement.executeUpdate() == 0) {
                    throw new IllegalArgumentException("This activity no longer exists in the selected trip.");
                }
            }
            return null;
        });
    }

    private static void requireTripDate(Connection connection, String tripId, LocalDate date) throws SQLException {
        String sql = "SELECT start_date, end_date FROM trips WHERE trip_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, tripId);
            try (ResultSet rows = statement.executeQuery()) {
                if (!rows.next()) {
                    throw new SQLException("This trip no longer exists.");
                }
                LocalDate start = LocalDate.parse(rows.getString("start_date"));
                LocalDate end = LocalDate.parse(rows.getString("end_date"));
                if (date.isBefore(start) || date.isAfter(end)) {
                    throw new IllegalArgumentException("Activity date must be within trip dates.");
                }
            }
        }
    }

    private static void rejectActivityOverlap(Connection connection, String tripId, LocalDate date,
                                              Activity activity, long excludedActivityId) throws SQLException {
        String sql = """
                SELECT start_time, end_time
                FROM trip_activities
                WHERE trip_id = ? AND activity_date = CAST(? AS DATE) AND activity_id <> ?
                ORDER BY start_time, activity_id
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, tripId);
            statement.setString(2, date.toString());
            statement.setLong(3, excludedActivityId);
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    LocalTime start = LocalTime.parse(rows.getString("start_time"));
                    LocalTime end = LocalTime.parse(rows.getString("end_time"));
                    if (activity.overlaps(start, end)) {
                        throw new IllegalArgumentException("Time overlaps with " + start + " to " + end
                                + " on " + date + ". Choose a different time.");
                    }
                }
            }
        }
    }

    private static void bindActivityFields(
            PreparedStatement statement, LocalDate date, Activity activity, String tripId) throws SQLException {
        statement.setString(1, date.toString());
        statement.setString(2, activity.getType().name());
        statement.setString(3, activity.getTitle());
        // ISO text preserves fractional seconds and sorts in chronological order.
        statement.setString(4, activity.getStartTime().toString());
        statement.setString(5, activity.getEndTime().toString());
        statement.setBigDecimal(6, activity.getCost().setScale(2, RoundingMode.UNNECESSARY));
        statement.setString(7, activity.getDetails());
        statement.setString(8, tripId);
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

    private <T> T inTripTransaction(String failureMessage, TripOperation<T> operation) throws IOException {
        try (Connection connection = DriverManager.getConnection(url)) {
            connection.setAutoCommit(false);
            try {
                // Serialize date and time checks with the writes they validate.
                lockTrips(connection);
                T result = operation.run(connection);
                connection.commit();
                return result;
            } catch (SQLException | RuntimeException e) {
                rollback(connection, e);
                throw e;
            }
        } catch (SQLException e) {
            throw new IOException(failureMessage, e);
        }
    }

    @FunctionalInterface
    private interface TripOperation<T> {
        T run(Connection connection) throws SQLException;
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
