# Assignment 2 Swing and Derby First Milestone

The first milestone is a Swing application that creates a trip, saves it into Derby Embedded, and reads it back the next time the application starts. The existing Java 17 target, Maven build, JUnit 4 tests and console entry point remain available.

- [x] Cover empty database startup, durable creation, duplicate keys and input validation with JUnit 4.
- [x] Add a JDBC DAO for trip records and a service that reuses the existing Trip validation. Preserve the original serialized Trip format for the legacy console.
- [x] Build the Swing trip list, trip details and new-trip dialog. Run database work outside the Swing event thread.
- [x] Run the full Maven test suite and verify the graphical workflow with separate process launches.
- [x] Record the actual AI assistance and UI review decisions for use in the report. Student-authored report sections are outside this plan.
