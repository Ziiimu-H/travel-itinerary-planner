# Assignment 2 Development Record

## Running the planner

Run `mvn compile exec:java` from the project folder. Create a trip with a destination, start date, end date and budget. Close the window and run the same command to see the saved trip. Derby creates `data/itinerary-db` on first launch. When creating a trip, both the start and end days count. If those dates intersect an existing trip, the form shows the conflicting range and keeps the entered values.

Run `mvn clean test` for the JUnit 4 suite. For the legacy console, run `mvn compile exec:java -Dexec.args=--console`. The legacy console reads `data/trips.dat` when present. The two entry points currently use separate stores.

## Adding activities

Select a trip and click **Add activity**. Enter the activity type, title, date, times, cost and details. The Activities table and budget summary update after saving. If another activity in the same trip and day overlaps the proposed time, the form shows the conflicting time and keeps the entered values for correction. Adjacent time slots are allowed. Derby adds the activities table when an existing trip database is opened.

Swing verification checked that rejected dates and overlaps kept the form input. It also verified that a corrected adjacent time saved successfully and that the valid activities and remaining budget were restored in another process.

## Deleting a trip

Select a trip in the sidebar and click **Delete trip**. The confirmation shows the destination, dates and number of activities to delete. Confirming removes the itinerary and its activities in one Derby transaction. Its dates can then be used for a new trip.

## Deleting activities

Select one row and click **Delete activity**. Confirm using the title, date, times and cost shown in the dialog. The list and both budget figures update after the database deletion succeeds. The original trip budget is used to recalculate the remaining amount.

## Finding and editing saved trips

Use **Find trips** to search Derby by a destination substring or to find a trip covering an exact date. The date search includes the start and end dates. Select a result and click **Open trip**. Destination searches ignore case and treat punctuation as text.

Click **Edit trip** to change the selected trip's destination, dates or budget. The form is prefilled. The save is rejected if the new dates overlap another trip or leave an existing activity outside the trip. The form keeps your input and identifies the date that needs attention. Updating a trip preserves its activities.

Select a row and use **Edit activity** to change that activity's date, type, time, cost or details. An edited activity keeps its ID and the budget totals recalculate after saving. The overlap check excludes the edited activity itself and rejects a save that would overlap another activity on the chosen date. The form preserves multiline details.

### Derby operations

| Read operation | Entry point or purpose |
|---|---|
| Load saved trips with their activities | Main window on startup |
| Match destinations by literal substring | Find trips by destination |
| Find trips covering a specific date | Find trips by trip date |
| Check whether dates overlap another trip | Create or edit a trip |
| Find an activity outside the proposed date range | Edit a trip |
| Read the updated trip and its activities by ID | Refresh the trip after saving an edit |
| Read the current trip date range | Validate the activity date during a write |
| Read the saved activity times for the chosen trip and day | Reject a conflicting new activity or edit within the write transaction |

The six write actions are creating, updating and deleting a trip, and creating, updating and deleting an activity. Changes use prepared statements. Derby serializes the date and activity time checks with the writes they validate.

## Initial screen design

```text
Trips                         Selected destination
[Destination and dates]       Start and end dates
[Destination and dates]       Trip budget
[New trip]
```

Selecting a trip changes the details pane. New trip opens a short modal form so the trip list stays in place. Cancel closes the form. Validation feedback appears in the form and keeps the entered values.

```text
New trip
Destination [                    ]
Start date   [YYYY-MM-DD          ]
End date     [YYYY-MM-DD          ]
Budget       [                    ]
[Validation feedback]
                       [Cancel] [Create trip]
```

The activity form opens from the selected trip. In edit mode it opens with the saved date and other fields filled in.

```text
Edit activity                 Selected trip and day
Type         [Sightseeing / Transport / Accommodation]
Title        [                                     ]
Time         [Start] to [End]
Cost         [      ]         Details [            ]
[Time conflict or validation feedback]
                                   [Cancel] [Save changes]
```

## AI usage working notes

| Date | Tool | Task and prompt summary | Result and verification |
|---|---|---|---|
| 2026-11-30 | Codex | Start the agreed first milestone in the existing Maven project. Create a trip in Swing, save it through a Derby JDBC DAO and read it back after restart. | Codex drafted the DAO, service, Swing window and dialog, and wrote tests and a local GUI smoke check. This is an AI assistance record for later student review. |
| 2026-11-30 | Codex | Diagnose why Derby could not initialize the first database. | Generated SQL attempted a two-column date comparison as a column-level check. The startup test returned Derby SQLState 42621. The constraint was corrected and the database tests passed. |
| 2026-11-30 | Codex | Verify input correction in the first Swing form. | The end-before-start scenario showed the generic message “Trip dates are invalid.” The message was made specific, the form retained its input, and the corrected date could be submitted without reopening the dialog. |
| 2026-11-30 | Codex | Add activities to the selected trip in the existing Swing application. | Added the activity form, itinerary table and Derby storage. Verified schema upgrade, same-day conflict warnings, cost totals and relaunch persistence. |
| 2026-11-30 | Codex | Delete the selected activity and update planned cost and remaining budget together. | Used Derby activity IDs to target the selected row. Verified duplicate entries, failed deletions, budget updates and persistence across launches. |
| 2026-12-01 | Codex | Prevent overlapping dates when creating a trip. | Added an inclusive overlap check in the same Derby transaction as the insert. Verified shared-date boundaries, adjacent dates, and concurrent creation from two connections. |
| 2026-12-01 | Codex | Add a way to delete a cancelled trip. | Added a Swing confirmation and a Derby transaction that removes the trip and its activities. Verified that deletion releases its dates and that a database failure restores the activities. |
| 2026-12-01 | Codex | Improve the planner against the Assignment 2 scoring rubric. | Added Derby-backed destination and date searches, prefilled editing forms and regression tests. Reviewed the search layout so the Search button stays on the same row in date mode, and made activity details multiline so an edit preserves previously saved notes. |
| 2026-12-01 | Codex | Block activity creation when the time conflicts with a saved activity. | Added a shared Derby check for creation and editing. Verified rejection from two independent connections, field preservation in Swing, adjacent time slots, and consistent saved rows and budget after restart. |

## Reproducing the Derby initialization defect

The first DAO draft included `end_date DATE NOT NULL CHECK (end_date >= start_date)`. Replacing the corrected table-level constraint with that column declaration in a temporary copy reproduces SQLState `42621` on a clean database.

- Commit containing the correction: `a6e7764` (`Persist trips in embedded Derby`)
- Regression test: `DerbyTripDaoTest.createsAnEmptyDatabaseOnFirstUse`
- Command: `mvn -Dtest=DerbyTripDaoTest#createsAnEmptyDatabaseOnFirstUse test`
- Corrected constraint: `CONSTRAINT valid_trip_dates CHECK (end_date >= start_date)`, declared on the table
