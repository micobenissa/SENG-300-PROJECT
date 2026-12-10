# CampusPlan

CampusPlan is our event planning app for SENG 300. In P1, we built a CLI for managing students, filtering rooms, entering availability and creating draft events. In P2, we added scheduling suggestions, room reservations, attendance responses, event lists, roster export and undo/redo. In P3, we added room closures, a NEEDS_REPLAN flag for the events they affect, replacement plans with a preview and a rescheduling history, and loading of P2 save files with a backup. We save the records locally in JSON so they can be loaded again after restarting.

## Repository

[micobenissa/SENG-300-PROJECT](https://github.com/micobenissa/SENG-300-PROJECT)

## Group

| Name | UCID |
| --- | --- |
| Raman Raut | 30247548 |
| Sardar Waheed | 30096015 |
| AbduMalek Ben Issa | 30240712 |
| Divakar Gaba | 30242369 |
| Saarim Ali | 30211679 |
| Selina Vuong | 30241862 |
| Abdullah Warraich | 30245056 |

## Requirements

- JDK 21, with `java` and `javac` on PATH.
- PowerShell on Windows, or a shell on macOS/Linux.
- Internet for the first dependency download; the app itself runs locally.

Check Java in the terminal:

```powershell
java -version
javac -version
```

Both should report version 21. If Java is not recognized, set `JAVA_HOME` to the JDK folder, add its `bin` folder to PATH, and open a new terminal. The wrapper downloads Maven 3.9.11; no separate Maven installation is needed.

## Build and run

Run these from the repository root, where `pom.xml` is located. Exit the CLI before rebuilding; Windows can lock an open JAR.

Build and run the tests:

```powershell
.\mvnw.cmd clean verify
```

Run the CLI:

```powershell
java -jar target\campusplan.jar
```

After editing code, rebuild with `.\mvnw.cmd package`. Use `.\mvnw.cmd test` for tests only.

On macOS/Linux, use `./mvnw clean verify` and `java -jar target/campusplan.jar` instead.

## First run

The app starts empty if there is no save file. Choose **5** to load our sample data before creating records, then **6** to save it.

| Main menu | What it does |
| --- | --- |
| 1 - Students | List, create, edit and search student records |
| 2 - Rooms | List rooms or filter by capacity and required features |
| 3 - Availability | View availability or replace the intervals on one date |
| 4 - Draft events | List, create, edit and view drafts |
| 5 - Load sample data | Import the sample file into an empty application |
| 6 - Save changes | Write the current records to the data file |
| 7 - Scheduling | Suggest times and rooms, record responses, cancel, list events, export a roster, record room closures, reschedule an event, view rescheduling history |
| 8 - Undo | Reverse the last change |
| 9 - Redo | Reapply the change you just undid |
| 0 - Exit | Exit, with a save/discard/cancel prompt if changes are unsaved |

The top counts show loaded records. **Unsaved changes** means edits still need saving. A **NEEDS_REPLAN** line appears when a scheduled event is in a room that has been closed for part of its time. Failed input does not replace existing records.

## Entering a draft

Select 2-20 different existing students using the numbers beside their names, such as `1,3`, rather than names, emails or IDs. The app stores their actual IDs.

**First date/Last date** are the earliest/latest possible dates for one event. The inclusive window is 1-7 days; use the same date twice for one day. Duration is separate: 30-180 minutes in steps of 30.

**Minimum attendance** is how many invitees must be able to attend: 2 through the number invited. Two invitees means enter `2`; six means choose `2` to `6`. Responses start `PENDING`; availability does not count as acceptance.

Features are `WHITEBOARD`, `PROJECTOR` and `ACCESSIBLE`, comma-separated; blank means none. Draft editing replaces all planning fields. Blank name/email fields keep previous values when editing a student.

## Scheduling (P2)

Choose **7 - Scheduling**.

| Option | What it does |
| --- | --- |
| 1 - Suggest times and rooms | Pick a draft. The app shows up to five time/room options with who can and cannot attend and why. Enter a number to book one, or leave it blank to skip. If nothing qualifies, it reports how many options were rejected for room reasons and for too few eligible invitees. |
| 2 - Record a response | Pick a scheduled event, an invitee and `ACCEPTED`, `DECLINED` or `PENDING`. |
| 3 - Cancel an event | Answer `yes` to free the room. The record and responses are kept, and a cancelled event cannot be scheduled again. |
| 4 - List events | Filter by status and date; blank means all. |
| 5 - Export a roster | Writes `student_id,name,email,response` as a UTF-8 CSV. The default is `exports/<event id>.csv`. |
| 6 - View event details | Shows one event with its room, time and responses. |

Booking a suggestion checks every rule again, so an option that has become invalid is rejected and nothing changes. Booking does not accept anyone: all responses stay `PENDING` until you record them. A student cannot accept an overlapping event or edit availability in a way that removes accepted time.

**8 - Undo** and **9 - Redo** reverse and reapply changes made in the current session (at least 20 steps). A new change clears redo. Failed actions and exports are not undo steps, and the history starts empty after a restart. After an undo, **6 - Save** saves the restored state.

## Room closures and replanning (P3)

Choose **7 - Scheduling**. P3 adds three options to that menu.

| Option | What it does |
| --- | --- |
| 7 - Room closures | A submenu: **1** list closures, **2** add a closure, **3** remove a closure, **4** list events needing replan. |
| 8 - Reschedule an event | Pick a scheduled event. The app shows its current plan and up to five other rooms and times. Enter a number to preview one, or leave it blank to keep the current plan. |
| 9 - Rescheduling history | Pick an event to see each earlier plan and the responses recorded when it was moved. |

**Adding a closure.** Pick a room by its list number, then enter the date, the closed-from time and the closed-until time. Times follow the same rules as availability: inside 08:00-22:00, on the hour or half hour, start before end. The same closure cannot be entered twice for a room. Closures that overlap each other are fine and count as one closed period. The app tells you which scheduled events the new closure touches.

**What a closure does.**

- It does not move or cancel anything. An affected event stays SCHEDULED in its room with its responses, and is marked `NEEDS_REPLAN` on the main menu, in event lists and in event details.
- The closed room is no longer suggested and cannot be booked for that time.
- Nobody new can be recorded as `ACCEPTED` for a flagged event. `DECLINED` and `PENDING` still work.
- The mark goes away when you remove the last closure that overlaps the event, move the event, or cancel it.

**Rescheduling.** The alternatives use the event's original invitees, duration, features, minimum attendance and date window. Its current room and time is not offered. After you pick one, the preview shows:

- the current and the proposed room and time,
- who can attend the proposed plan,
- who can attend now but would not be able to,
- which responses would be reset to `PENDING`.

Answer `yes` to confirm or anything else to cancel the preview. Cancelling changes nothing. If the date or start time changes, every response goes back to `PENDING`, because nobody has agreed to the new time. If only the room changes, responses are kept. The old plan and its responses are saved in the rescheduling history, which cannot be edited.

If something changed after the preview (the room was booked or closed, a response was recorded, availability changed), the confirmation is refused with the reason and nothing changes. Preview again.

If no other room and time works, the app says how many options were rejected for room reasons and for too few eligible invitees, and asks whether to cancel the event. Answer `no` to leave it scheduled and flagged.

**8 - Undo** reverses a whole move in one step: the old room and time, the old responses and the history all come back. If the room is still closed, the event is flagged again. **9 - Redo** reapplies the move. Adding and removing a closure can be undone too.

### Quick demo for P3

1. Copy the P2 sample and open it: `java -jar target\campusplan.jar --data data\p3-trial.json` after copying `sample-data\p2-sample.json` to `data\p3-trial.json`. The app says the file is in the P1/P2 format.
2. Choose **7**, **7**, **2**. Pick room **1** (Cedar 101), date `2026-10-24`, from `12:00` until `13:00`. "Project planning" is flagged.
3. Choose **7**, **8**, pick event **1**, preview alternative **1**, answer `no`. Nothing changes.
4. Repeat and answer `yes`. The event moves to Maple 202 and keeps its responses, because only the room changed.
5. Choose **7**, **9**, pick event **1** to see the history. Then **8** to undo (the event is flagged again) and **9** to redo.
6. Choose **6** to save. The app reports where the original P2 file was kept. Exit, start again with the same `--data` path, and the closure, the new room and the history are still there.

### Quick demo

1. Run the app, choose **5** to load the sample data.
2. Choose **4**, then **2** to create a draft with two students, a date window, 60 minutes and minimum attendance `1`. The app rejects it and nothing changes. Repeat with minimum attendance `2`.
3. Choose **6** to save and **0** to exit. Start the app again and list the drafts; the new one is still there.
4. Choose **7**, then **1** to see suggestions for a draft and book one. Record a response, then use **8** and **9**.

## Data and sample files

The default save is `data/campusplan.json`, relative to the launch directory. It stores students, rooms, availability, events, room closures and the rescheduling history as UTF-8 JSON with a format version, and is ignored by Git.

- `sample-data/seed.json`: 12 students, 6 rooms, 7 availability dates and 3 drafts, including a valid planning scenario.
- `sample-data/no-result.json`: the same records with no availability, so no scheduling candidate meets minimum attendance.
- `sample-data/p2-sample.json`: a P2 save with one SCHEDULED event and two drafts. It has not been edited since P2 and is what the migration tests load.
- `sample-data/p3-sample.json`: a P3 save made from the P2 sample, with four closures, the scheduled event moved to another room, its history entry, and the event flagged again by a later closure.

Choose another save/seed file with:

```powershell
java -jar target\campusplan.jar --data data\trial.json
java -jar target\campusplan.jar --data data\no-result-trial.json --seed sample-data\no-result.json
java -jar target\campusplan.jar --help
```

`--seed` selects the source; option **5** imports it only into completely empty state.

## Opening a P1 or P2 save file

P3 save files start with `"version": 3`. Files saved by P1 or P2 have no version, and P3 opens them as they are:

1. Start the app with the old file. It tells you the file is in the P1/P2 format. Nothing is written yet.
2. All students, rooms, availability, events, IDs and responses are loaded. There are no closures and no rescheduling history.
3. The first time you choose **6 - Save**, the app copies the original to `<file name>.p2-backup` in the same folder, then saves in the new format and tells you where the copy is. If that name is taken it uses `.p2-backup-2`, and so on, so an older backup is never replaced.
4. Later saves do not make another backup.

If the old file cannot be read, or breaks a rule (for example an event in a room that does not exist), the app stops with the reason and leaves the file alone. If the backup cannot be written, the save stops and your original is still there. A file with a version this release does not know is not opened.

To go back to P2, close the app and rename the `.p2-backup` file to the original name.

## Backup and reset

Close the app first. To reset the default save without losing it, rename it from the project terminal:

```powershell
Rename-Item .\data\campusplan.json ("campusplan-backup-" + (Get-Date -Format "yyyyMMdd-HHmmss") + ".json")
```

Restart to begin empty; choose **5** for fresh sample data. To restore, close the app, move the current save aside and rename the backup to `campusplan.json` in `data/`. For `--data`, back up the chosen file instead.

Corrupt storage is reported and kept unchanged. Restore a backup or choose another data path. A failed save keeps the old file and completed edits in memory so you can retry.

## Tests

`verify` runs the P1 tests, the P2 tests for suggestions, reservations, responses, export, undo/redo, storage and the CLI, and the P3 tests for closures, affected events, migration, replacement plans and their undo/redo: 299 tests in total. It creates the test report at `target/reports/surefire.html` and the coverage report at `target/site/jacoco/index.html`.

See the [test report](docs/test-report/README.md) for strategy, acceptance steps and regression evidence.

## Project layout

```text
src/main/java/campusplan/
  Main.java       Startup options and application wiring
  cli/            Menus, input and output
  application/    Application operations and date policy
  domain/         Students, rooms, intervals, events, closures, rescheduling history and state validation
  persistence/    Storage interface, JSON files and in-memory storage
src/test/java/    Domain, application, persistence and CLI tests
sample-data/     Positive and no-result datasets, the P2 save and a P3 save
docs/            Requirements, design, plan, decisions and test evidence
```

## Limits

Rooms are read-only; there is no delete-draft or unload menu. Once an event is scheduled, its title, invitees, duration, features, minimum attendance and date window cannot be edited. Its room and time can change through **Reschedule an event**, inside the original date window only. A cancelled event cannot be scheduled again.

A closure cannot be edited: remove it and add it again. Closures have no reason text. The NEEDS_REPLAN mark is worked out from the closures each time, so it is not in the save file. The rescheduling history cannot be edited or cleared. The app makes one backup when it first saves a P1/P2 file and never deletes it.

New availability/draft windows must use today or later. Historical records and fixed-date samples still load/save and can still be planned. Availability is within 08:00-22:00 on 30-minute boundaries; clearing affects only the selected date. Undo history is not saved between runs.

## Documentation

| Submission document | Contents |
| --- | --- |
| [Requirements](docs/requirements.md) | Rules, use cases, acceptance criteria and client answers |
| [Design](docs/design.md) | Architecture, diagrams, contracts and four ADRs, one revised in P3 |
| [Change-impact analysis](docs/change_impact.md) | What CR-01 and CR-02 touched, revised criteria, migration approach and revised decisions |
| [Pattern catalogue](docs/pattern_catalogue.md) | Command and Strategy: problem, files, tradeoffs, tests |
| [Plan](docs/plan.md) | Ownership, backlog, schedule, risks, review evidence and retrospective |
| [Traceability](docs/traceability.csv) | CSV: requirement, acceptance scenario, issue, implementation and test mapping |
| [Test report](docs/test-report/README.md) | Strategy, acceptance checks, results and coverage |
| [Changelog](docs/changelog.md) | P2 and P3 features, fixes and design changes |
| [Release record](docs/release.txt) | Plain text: repository URL, tag, commit hash, Java version and test date |
| [Attribution](attribution.md) | Tools, sources and libraries |

Our written documents are Markdown, except `docs/traceability.csv` and `docs/release.txt`, which use the file names and formats the brief asks for. The test-report folder also includes the reports produced by Maven and JaCoCo.